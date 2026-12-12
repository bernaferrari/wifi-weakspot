package com.bernaferrari.wifiweakspot.core.backup

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.net.toUri
import android.provider.DocumentsContract
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.room.Transactor.SQLiteTransactionType
import com.bernaferrari.wifiweakspot.core.database.WifiWeakspotDatabase
import com.bernaferrari.wifiweakspot.core.database.entities.BackupImportEntity
import com.bernaferrari.wifiweakspot.core.database.entities.toEntity
import com.bernaferrari.wifiweakspot.core.database.entities.toRoomReading
import com.bernaferrari.wifiweakspot.core.rooms.RoomCheckRepository
import java.io.File
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AndroidBackupService(
    private val context: Context,
    private val database: WifiWeakspotDatabase,
    private val rooms: RoomCheckRepository
) : BackupService {
    private val mutex = Mutex()
    private val dao get() = database.dao()

    override suspend fun prepareExport(): PreparedBackup {
        var temporary: File? = null
        try {
            return withContext(Dispatchers.IO) {
                mutex.withLock {
                    pruneStaleTemporaryFiles()
                    rooms.migrateLegacyIfNeeded()
                    recoverPendingImportsLocked()
                    val images = mutableMapOf<String, File>()
                    val (projects, roomReadings) = database.useReaderConnection { connection ->
                        connection.withTransaction(SQLiteTransactionType.DEFERRED) {
                            val points = dao.snapshotSurveyPoints().groupBy { it.projectId }
                            val owned = File(context.filesDir, "survey_floorplans").canonicalFile
                            val exportedProjects = dao.snapshotSurveyProjects().map { project ->
                                val entries = project.floorImages().mapValues { (_, path) ->
                                    val file = File(path).canonicalFile
                                    require(file.parentFile == owned && file.isFile) { "Floor plan unavailable" }
                                    "images/${images.size}.bin".also { images[it] = file }
                                }
                                project.backup(points[project.id].orEmpty(), entries[1]).copy(additionalFloorEntries = entries - 1)
                            }
                            exportedProjects to dao.snapshotRoomReadings().map { it.toRoomReading() }
                        }
                    }
                    val archive = BackupArchive(
                        archiveId = UUID.randomUUID().toString(), createdAt = System.currentTimeMillis(),
                        projects = projects, roomReadings = roomReadings
                    )
                    val file = File.createTempFile("backup-", ".zip", context.cacheDir)
                    temporary = file
                    file.outputStream().use { BackupZip.write(it, archive, images) }
                    Export(file)
                }
            }
        } catch (failure: Exception) {
            temporary?.delete()
            throw failure
        }
    }

    override suspend fun discardExportDestination(destination: String) {
        val uri = destination.toUri()
        // The system create-document picker never overwrites an existing file.
        withContext(NonCancellable + Dispatchers.IO) {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
        }
    }


    private fun pruneStaleTemporaryFiles() {
        runCatching {
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            context.cacheDir.listFiles { file ->
                file.lastModified() < cutoff &&
                    ((file.name.startsWith("backup-") && file.name.endsWith(".zip")) || file.name.startsWith("restore-"))
            }?.forEach { if (it.isDirectory) it.deleteRecursively() else it.delete() }
        }
    }

    private inner class Export(private val file: File) : PreparedBackup {
        override suspend fun writeTo(destination: String) {
            var written = false
            try {
                withContext(Dispatchers.IO) {
                    val uri = destination.toUri()
                    context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                        file.inputStream().use { it.copyTo(output) }
                    } ?: error("Backup destination unavailable")
                    written = true
                }
            } catch (failure: Exception) {
                if (!written) discardExportDestination(destination)
                throw failure
            }
        }

        override fun discard() { file.delete() }
    }

    override suspend fun restoreFrom(source: String, confirmLegacyCopies: Boolean): RestoreResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            pruneStaleTemporaryFiles()
            rooms.migrateLegacyIfNeeded()
            recoverPendingImportsLocked()
            val staging = File(context.cacheDir, "restore-${UUID.randomUUID()}").apply { check(mkdirs()) }
            val ownedImages = mutableListOf<File>()
            var committed = false
            try {
                val decoded = context.contentResolver.openInputStream(source.toUri())?.use {
                    BackupZip.read(it, staging)
                } ?: error("Backup source unavailable")
                val archive = decoded.archive
                val previous = dao.getBackupImport(archive.archiveId)
                val priorIds = previous?.projectIdsJson?.let { Json.decodeFromString<List<Long>>(it) }
                if (previous != null && priorIds == null && archive.projects.isNotEmpty() && !confirmLegacyCopies) {
                    return@withLock RestoreResult.ConfirmLegacyCopies
                }
                require(priorIds == null || priorIds.size == archive.projects.size)
                val existingIds = dao.snapshotSurveyProjects().mapTo(mutableSetOf()) { it.id }
                val missing = archive.projects.indices.filter { priorIds?.get(it) !in existingIds }
                val needed = missing.flatMap { archive.projects[it].imageEntries() }.toSet()
                val images = decoded.images.filterKeys { it in needed }
                images.values.forEach { file ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Invalid floor plan" }
                    require(bounds.outWidth.toLong() * bounds.outHeight <= 100_000_000) { "Floor plan too large" }
                }
                val folder = File(context.filesDir, "survey_floorplans").apply { check(isDirectory || mkdirs()) }
                val paths = images.mapValues { (_, staged) ->
                    val file = File(folder, "restored-${UUID.randomUUID()}.bin")
                    ownedImages += file
                    staged.copyTo(file)
                    file.absolutePath
                }
                // NonCancellable keeps cancellation from deleting files after a successful commit.
                currentCoroutineContext().ensureActive()
                val changed = withContext(NonCancellable) {
                    val inserted = database.useWriterConnection { connection ->
                        connection.withTransaction(SQLiteTransactionType.IMMEDIATE) {
                            val projectIds = priorIds?.toMutableList() ?: MutableList(archive.projects.size) { 0L }
                            for (index in missing) {
                                val project = archive.projects[index]
                                val restored = project.toEntity(project.imageEntry?.let(paths::getValue))
                                val floors = project.additionalFloorEntries.mapValues { paths.getValue(it.value) }
                                val id = dao.insertSurveyProject(restored.withFloorImages(restored.floorImages() + floors))
                                projectIds[index] = id
                                project.points.forEach { dao.insertSurveyPoint(it.toEntity(id)) }
                            }
                            // Old releases derived tagged reading IDs from a device-local row number.
                            // Keep unrelated checks from two installs, even across overlapping backups.
                            val existing = if (archive.roomReadings.isEmpty()) emptyMap() else
                                dao.snapshotRoomReadings().associateBy { it.id }
                            val readings = archive.roomReadings.mapNotNull { reading ->
                                val local = existing[reading.id]
                                if (reading.id.startsWith("router-result-")) {
                                    val identity = "${reading.id}:${reading.timestamp}:${reading.bssid}"
                                    val alternateId = UUID.nameUUIDFromBytes(identity.encodeToByteArray()).toString()
                                    // The original conflicting local row may have been deleted since import.
                                    if (alternateId in existing) return@mapNotNull null
                                    if (local != null && (local.timestamp != reading.timestamp || local.bssid != reading.bssid)) {
                                        return@mapNotNull reading.copy(id = alternateId).toEntity()
                                    }
                                }
                                if (local == null) reading.toEntity() else null
                            }
                            if (readings.isNotEmpty()) dao.insertMissingRoomReadings(readings)
                            if (previous == null || missing.isNotEmpty()) {
                                dao.insertBackupImport(BackupImportEntity(
                                    archive.archiveId, roomsJson = "[]", completed = true,
                                    projectIdsJson = Json.encodeToString(projectIds)
                                ))
                            }
                            previous == null || missing.isNotEmpty() || readings.isNotEmpty()
                        }
                    }
                    committed = true
                    inserted
                }
                if (changed) RestoreResult.Restored else RestoreResult.AlreadyRestored
            } finally {
                if (!committed) ownedImages.forEach { it.delete() }
                staging.deleteRecursively()
            }
        }
    }

    suspend fun recoverPendingImports() = withContext(Dispatchers.IO) {
        mutex.withLock { recoverPendingImportsLocked() }
    }

    private suspend fun recoverPendingImportsLocked() {
        replayPendingBackupImports(dao, rooms)
    }
}
