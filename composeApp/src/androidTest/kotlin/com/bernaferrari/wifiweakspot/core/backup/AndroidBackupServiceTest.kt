package com.bernaferrari.wifiweakspot.core.backup

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.wifiweakspot.core.database.WifiWeakspotDatabase
import com.bernaferrari.wifiweakspot.core.database.entities.BackupImportEntity
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyProjectEntity
import com.bernaferrari.wifiweakspot.core.database.entities.toEntity
import com.bernaferrari.wifiweakspot.core.rooms.RoomCheckRepository
import com.bernaferrari.wifiweakspot.core.rooms.RoomReading
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real driver, ContentResolver, image decoder and atomic Room backup writes on Android. */
@RunWith(AndroidJUnit4::class)
class AndroidBackupServiceTest {
    private lateinit var root: File
    private lateinit var context: Context
    private val databases = mutableListOf<WifiWeakspotDatabase>()

    @Before fun setUp() {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        root = File(base.cacheDir, "backup-instrumentation-${UUID.randomUUID()}").apply { check(mkdirs()) }
        context = isolatedContext(base, root)
    }

    @After fun tearDown() {
        databases.forEach { it.close() }
        root.deleteRecursively()
    }

    @Test(timeout = 60_000) fun oldRouterIdsDoNotMergeDifferentChecksOrDuplicateOverlappingBackups() = runBlocking {
        val source = database()
        val rooms = RoomCheckRepository(source.dao())
        rooms.save(room("router-result-1", "Bedroom"))
        val exporter = AndroidBackupService(context, source, rooms)
        val destination = database(isolatedContext(context, File(root, "other")))
        val local = RoomCheckRepository(destination.dao())
        local.save(room("router-result-1", "Kitchen").copy(timestamp = 800))
        val importer = AndroidBackupService(context, destination, local)
        repeat(2) {
            val file = File(root, "overlap-$it.zip")
            exporter.writeArchiveTo(file)
            assertEquals(RestoreResult.Restored, importer.restoreFrom(Uri.fromFile(file).toString()))
        }
        assertEquals(listOf("Bedroom", "Kitchen"), local.readings.first().map { it.name })
        local.delete("router-result-1")
        assertEquals(RestoreResult.AlreadyRestored, importer.restoreFrom(Uri.fromFile(File(root, "overlap-1.zip")).toString()))
        assertEquals("Bedroom", local.readings.first().single().name)
    }

    @Test(timeout = 60_000) fun exportRestoreRoundTripPreservesExistingDataLabelsBasementImagesAndRooms() = runBlocking {
        val source = database()
        val sourceRooms = RoomCheckRepository(source.dao())
        val image = createFloorplan()
        val original = project("Imported map", image.absolutePath)
        val projectId = source.dao().insertSurveyProject(original)
        source.dao().insertSurveyPoint(point(projectId, label = "Basement desk"))
        sourceRooms.save(room("source-reading", "Office"))
        sourceRooms.save(room("shared-id", "Archive version"))
        val archive = File(root, "roundtrip.zip")
        AndroidBackupService(context, source, sourceRooms).writeArchiveTo(archive)
        assertTrue(archive.length() > 0)

        // Import into a separate real Room instance, with independently owned files and existing data.
        val destinationContext = isolatedContext(context, File(root, "destination"))
        val destination = database(destinationContext)
        val existingProject = destination.dao().insertSurveyProject(project("Keep this map"))
        destination.dao().insertSurveyPoint(point(existingProject, "Keep this point"))
        val destinationRooms = RoomCheckRepository(destination.dao())
        val localReading = room("shared-id", "Local version")
        destinationRooms.save(localReading)
        destinationRooms.save(room("local-only", "Kitchen"))
        val service = AndroidBackupService(destinationContext, destination, destinationRooms)

        assertEquals(RestoreResult.Restored, service.restoreFrom(Uri.fromFile(archive).toString()))
        val projects = destination.dao().snapshotSurveyProjects()
        assertEquals(2, projects.size)
        assertTrue(projects.any { it.id == existingProject && it.name == "Keep this map" })
        val restored = projects.single { it.name == original.name }
        assertNotEquals(existingProject, restored.id)
        assertEquals(original.widthMeters, restored.widthMeters, 0f)
        assertEquals(original.heightMeters, restored.heightMeters, 0f)
        assertEquals(original.targetBssid, restored.targetBssid)
        val restoredImage = File(requireNotNull(restored.imagePath))
        assertEquals(File(destinationContext.filesDir, "survey_floorplans").canonicalFile, requireNotNull(restoredImage.parentFile).canonicalFile)
        assertArrayEquals(image.readBytes(), restoredImage.readBytes())
        val bitmap = requireNotNull(BitmapFactory.decodeFile(restoredImage.absolutePath))
        assertNotNull(bitmap)
        assertEquals(8, bitmap.width)
        assertEquals(4, bitmap.height)
        bitmap.recycle()
        val points = destination.dao().snapshotSurveyPoints()
        assertEquals(2, points.size)
        val restoredPoint = points.single { it.projectId == restored.id }
        assertEquals(0, restoredPoint.floorId)
        assertEquals("Basement desk", restoredPoint.label)
        assertEquals(0.25f, restoredPoint.x, 0f)
        assertEquals(0.75f, restoredPoint.y, 0f)
        assertEquals(-67, restoredPoint.rssi)
        val readings = destinationRooms.readings.first()
        assertEquals(3, readings.size)
        assertEquals(localReading, readings.single { it.id == "shared-id" })
        assertTrue(readings.any { it.id == "source-reading" })

        assertEquals(RestoreResult.AlreadyRestored, service.restoreFrom(Uri.fromFile(archive).toString()))
        assertEquals(projects, destination.dao().snapshotSurveyProjects())
        assertEquals(points, destination.dao().snapshotSurveyPoints())
        assertEquals(readings, destinationRooms.readings.first())
        assertTrue(destination.dao().getPendingBackupImports().isEmpty())
        assertEquals(1, File(destinationContext.filesDir, "survey_floorplans").listFiles()!!.size)
    }

    @Test(timeout = 60_000) fun repeatRestoreRecoversOnlyMissingMapsAndReadings() = runBlocking {
        val source = database()
        val rooms = RoomCheckRepository(source.dao())
        val image = createFloorplan()
        val id = source.dao().insertSurveyProject(project("First", image.absolutePath))
        source.dao().insertSurveyPoint(point(id, "Desk"))
        source.dao().insertSurveyProject(project("Second"))
        rooms.save(room("missing", "Kitchen"))
        val archive = File(root, "recovery.zip")
        AndroidBackupService(context, source, rooms).writeArchiveTo(archive)
        val uri = Uri.fromFile(archive).toString()
        val destination = database()
        val dao = destination.dao()
        val local = RoomCheckRepository(dao)
        val service = AndroidBackupService(context, destination, local)
        assertEquals(RestoreResult.Restored, service.restoreFrom(uri))
        val first = dao.snapshotSurveyProjects().single { it.name == "First" }
        val second = dao.snapshotSurveyProjects().single { it.name == "Second" }.copy(name = "Edited")
        dao.updateSurveyProject(second)
        dao.deleteProject(first)
        File(requireNotNull(first.imagePath)).delete()
        local.delete("missing")
        assertEquals(RestoreResult.Restored, service.restoreFrom(uri))
        val projects = dao.snapshotSurveyProjects()
        assertEquals(2, projects.size)
        assertTrue(second in projects)
        val recovered = projects.single { it.name == "First" }
        assertNotEquals(first.id, recovered.id)
        assertArrayEquals(image.readBytes(), File(requireNotNull(recovered.imagePath)).readBytes())
        assertEquals(recovered.id, dao.snapshotSurveyPoints().single().projectId)
        assertEquals("missing", local.readings.first().single().id)
        assertEquals(RestoreResult.AlreadyRestored, service.restoreFrom(uri))
        local.delete("missing")
        assertEquals(RestoreResult.Restored, service.restoreFrom(uri))
        assertEquals(projects, dao.snapshotSurveyProjects())
        assertEquals("missing", local.readings.first().single().id)
    }

    @Test(timeout = 60_000) fun legacyImportNeedsConsentBeforeAddingUntrackedMapCopies() = runBlocking {
        val source = database()
        source.dao().insertSurveyProject(project("Legacy"))
        val archive = File(root, "legacy.zip")
        AndroidBackupService(context, source, RoomCheckRepository(source.dao())).writeArchiveTo(archive)
        val uri = Uri.fromFile(archive).toString()
        val staging = File(root, "decoded").apply { mkdirs() }
        val id = archive.inputStream().use { BackupZip.read(it, staging).archive.archiveId }
        val destination = database()
        val dao = destination.dao()
        dao.insertBackupImport(BackupImportEntity(id, "[]", completed = true))
        val service = AndroidBackupService(context, destination, RoomCheckRepository(dao))
        assertEquals(RestoreResult.ConfirmLegacyCopies, service.restoreFrom(uri))
        assertTrue(dao.snapshotSurveyProjects().isEmpty())
        assertEquals(RestoreResult.Restored, service.restoreFrom(uri, confirmLegacyCopies = true))
        assertEquals(RestoreResult.AlreadyRestored, service.restoreFrom(uri))
        assertEquals("Legacy", dao.snapshotSurveyProjects().single().name)
    }

    @Test(timeout = 60_000) fun malformedArchiveCannotMutateExistingDatabaseOrRoomData() = runBlocking {
        val db = database()
        val rooms = RoomCheckRepository(db.dao())
        val id = db.dao().insertSurveyProject(project("Keep"))
        db.dao().insertSurveyPoint(point(id, "Keep point"))
        rooms.save(room("keep-room", "Keep room"))
        val originalProjects = db.dao().snapshotSurveyProjects()
        val originalPoints = db.dao().snapshotSurveyPoints()
        val originalRooms = rooms.readings.first()
        val malformed = File(root, "bad.zip").apply { writeText("This is not a backup archive") }
        expectFailure { AndroidBackupService(context, db, rooms).restoreFrom(Uri.fromFile(malformed).toString()) }
        assertEquals(originalProjects, db.dao().snapshotSurveyProjects())
        assertEquals(originalPoints, db.dao().snapshotSurveyPoints())
        assertEquals(originalRooms, rooms.readings.first())
        assertTrue(db.dao().getPendingBackupImports().isEmpty())
        assertTrue(context.cacheDir.listFiles().orEmpty().none { it.name.startsWith("restore-") })
    }

    @Test(timeout = 60_000) fun failedRestoreMarkerRollsBackMapsAndRoomReadings() = runBlocking {
        val source = database()
        val sourceRooms = RoomCheckRepository(source.dao())
        val projectId = source.dao().insertSurveyProject(project("Rollback map"))
        source.dao().insertSurveyPoint(point(projectId, "Rollback point"))
        sourceRooms.save(room("rollback-room", "Kitchen"))
        val archive = File(root, "rollback.zip")
        AndroidBackupService(context, source, sourceRooms).writeArchiveTo(archive)

        val destination = database()
        val destinationRooms = RoomCheckRepository(destination.dao())
        destination.useWriterConnection { connection ->
            connection.usePrepared(
                "CREATE TRIGGER fail_backup_import BEFORE INSERT ON backup_imports BEGIN SELECT RAISE(ABORT, 'Simulated restore failure'); END"
            ) { it.step() }
        }

        expectFailure {
            AndroidBackupService(context, destination, destinationRooms).restoreFrom(Uri.fromFile(archive).toString())
        }

        assertTrue(destination.dao().snapshotSurveyProjects().isEmpty())
        assertTrue(destination.dao().snapshotSurveyPoints().isEmpty())
        assertTrue(destination.dao().snapshotRoomReadings().isEmpty())
        assertTrue(destination.dao().getPendingBackupImports().isEmpty())
    }

    @Test(timeout = 60_000) fun legacyPendingImportReplaysIntoRoomOnlyOnce() = runBlocking {
        val destination = database()
        val destinationRooms = RoomCheckRepository(destination.dao())
        val imported = room("legacy-room", "Bedroom")
        destination.dao().insertBackupImport(
            BackupImportEntity("legacy-archive", backupJson.encodeToString(listOf(imported)), completed = false)
        )
        val service = AndroidBackupService(context, destination, destinationRooms)

        service.recoverPendingImports()
        service.recoverPendingImports()

        assertTrue(destination.dao().getPendingBackupImports().isEmpty())
        assertEquals(listOf(imported), destinationRooms.readings.first())
        assertNotNull(destination.dao().getBackupImport("legacy-archive"))
    }

    private suspend fun AndroidBackupService.writeArchiveTo(archive: File) {
        val backup = prepareExport()
        try { backup.writeTo(Uri.fromFile(archive).toString()) }
        finally { backup.discard() }
    }

    private fun database(ctx: Context = context): WifiWeakspotDatabase =
        Room.inMemoryDatabaseBuilder(ctx, WifiWeakspotDatabase::class.java)
            .setDriver(BundledSQLiteDriver()).build().also { databases += it }

    private fun createFloorplan(): File {
        val folder = File(context.filesDir, "survey_floorplans").apply { check(mkdirs()) }
        val file = File(folder, "plan.png")
        val bitmap = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        try { file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
        finally { bitmap.recycle() }
        return file
    }

    private fun project(name: String, imagePath: String? = null) = SurveyProjectEntity(
        name = name, description = "A measured home", imagePath = imagePath, createdAt = 100, updatedAt = 200,
        targetSsid = "Home", targetBssid = "aa:bb:cc:dd:ee:ff", widthMeters = 20f, heightMeters = 10f)

    private fun point(projectId: Long, label: String) = SurveyPointEntity(
        projectId = projectId, x = 0.25f, y = 0.75f, rssi = -67, ssid = "Home", bssid = "aa:bb:cc:dd:ee:ff",
        floorId = 0, timestamp = 300, label = label)

    private fun room(id: String, name: String) = RoomReading(id, name, -60, -65, 300, 5180,
        "Home", "aa:bb:cc:dd:ee:ff", 3, 400, routerMs = 4f)

    private suspend fun expectFailure(action: suspend () -> Unit) {
        try { action() } catch (_: Exception) { return }
        fail("Expected operation to fail")
    }

    private fun isolatedContext(base: Context, directory: File): Context {
        val files = File(directory, "files").apply { check(isDirectory || mkdirs()) }
        val cache = File(directory, "cache").apply { check(isDirectory || mkdirs()) }
        return object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = files
            override fun getCacheDir(): File = cache
        }
    }
}
