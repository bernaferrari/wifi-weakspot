package com.bernaferrari.wifiweakspot.core.backup

import com.bernaferrari.wifiweakspot.core.rooms.RoomReading
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupZipTest {
    @get:Rule val temporary = TemporaryFolder()
    private val project = BackupProject(
        name = "Home", description = "A map", imageEntry = "images/0.bin", createdAt = 1, updatedAt = 2,
        targetSsid = "Home Wi-Fi", targetBssid = "00:11:22:33:44:55", widthMeters = 12f, heightMeters = 8f,
        stepLengthMeters = .7f, mapTopBearingDegrees = 30f,
        points = listOf(BackupPoint(.2f, .7f, -66, "Home Wi-Fi", "00:11:22:33:44:55", 0, 3, "Basement desk"))
    )
    private val archive = BackupArchive(archiveId = "01234567-89ab-cdef-0123-456789abcdef", createdAt = 4,
        projects = listOf(project), roomReadings = listOf(
            RoomReading("room-1", "Kitchen", -60, -65, 144, 5180, "Home Wi-Fi", "ap", 4, 3, routerMs = 4f)
        ))

    @Test fun archiveRoundTripsGeometryLabelsBasementRoomsAndImageBytes() {
        val asset = temporary.newFile().apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val output = ByteArrayOutputStream()
        BackupZip.write(output, archive, mapOf("images/0.bin" to asset))
        val decoded = BackupZip.read(ByteArrayInputStream(output.toByteArray()), temporary.newFolder())
        assertEquals(archive, decoded.archive)
        assertArrayEquals(asset.readBytes(), decoded.images.getValue("images/0.bin").readBytes())
        val restored = decoded.archive.projects.single().toEntity("/owned/new-image")
        assertEquals(0L, restored.id)
        assertEquals(12f, restored.widthMeters)
        val point = decoded.archive.projects.single().points.single().toEntity(100)
        assertEquals(100L, point.projectId)
        assertEquals(0L, point.id)
        assertEquals("Basement desk", point.label)
        assertEquals(0, point.floorId)
    }

    @Test fun eachFloorKeepsItsOwnImageAcrossBackup() {
        val floors = mapOf(0 to "images/1.bin", 1 to "images/0.bin")
        val multi = archive.copy(projects = listOf(project.copy(additionalFloorEntries = floors - 1)))
        val assets = floors.values.associateWith { entry -> temporary.newFile().apply { writeText(entry) } }
        val output = ByteArrayOutputStream()
        BackupZip.write(output, multi, assets)
        val decoded = BackupZip.read(ByteArrayInputStream(output.toByteArray()), temporary.newFolder())
        assertEquals(multi, decoded.archive)
        for ((_, entry) in floors) assertEquals(entry, decoded.images.getValue(entry).readText())
        val map = project.toEntity(null).withFloorImages(floors)
        assertEquals(floors, map.floorImages())
        assertEquals(mapOf(0 to "images/1.bin"), map.withFloorImages(floors - 1).floorImages())
    }

    @Test fun rejectsFutureVersionsAndInvalidCoordinatesBeforeRestoring() {
        assertThrows(IllegalArgumentException::class.java) { archive.copy(version = 2).validate() }
        assertThrows(IllegalArgumentException::class.java) {
            archive.copy(projects = listOf(project.copy(points = listOf(project.points.first().copy(x = 1.1f))))).validate()
        }
        assertThrows(IllegalArgumentException::class.java) { archive.copy(projects = listOf(project.copy(widthMeters = Float.NaN))).validate() }
    }

    @Test fun pathTraversalAndAbsoluteEntriesAreNeverExtracted() {
        for (name in listOf("../escape", "/tmp/escape", "images/../escape", "images\\escape")) {
            val folder = temporary.newFolder()
            assertThrows(IllegalArgumentException::class.java) { BackupZip.read(zip(name to byteArrayOf(1)), folder) }
            assertTrue(folder.listFiles()!!.isEmpty())
        }
    }

    @Test fun missingAndUnreferencedImagesAreRejected() {
        val manifest = backupJson.encodeToString(archive).encodeToByteArray()
        assertThrows(IllegalArgumentException::class.java) { BackupZip.read(zip("manifest.json" to manifest), temporary.newFolder()) }
        assertThrows(IllegalArgumentException::class.java) {
            BackupZip.read(zip("manifest.json" to manifest, "images/0.bin" to byteArrayOf(1), "images/1.bin" to byteArrayOf(2)), temporary.newFolder())
        }
    }

    @Test fun exportsSeveralFloorPlansBeyondTheFormerArchiveLimit() {
        val projects = (0..3).map { project.copy(imageEntry = "images/$it.bin") }
        val images = projects.associate { item ->
            item.imageEntry!! to temporary.newFile().apply {
                java.io.RandomAccessFile(this, "rw").use { it.setLength(17L * 1024 * 1024) }
            }
        }
        val output = ByteArrayOutputStream()
        BackupZip.write(output, archive.copy(projects = projects), images)
        val decoded = BackupZip.read(ByteArrayInputStream(output.toByteArray()), temporary.newFolder())
        assertEquals(images.mapValues { it.value.length() }, decoded.images.mapValues { it.value.length() })
    }

    @Test fun sizeLimitCountsExpandedBytesOfHighlyCompressedData() {
        val bytes = ByteArray(BackupZip.MAX_METADATA_BYTES + 1) { ' '.code.toByte() }
        assertThrows(IllegalArgumentException::class.java) {
            BackupZip.read(zip("manifest.json" to bytes), temporary.newFolder())
        }
    }

    @Test fun duplicateRoomIdsAndUnsafeImageReferencesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { archive.copy(projects = listOf(project, project.copy(name = "Other map"))).validate() }
        assertThrows(IllegalArgumentException::class.java) { archive.copy(roomReadings = archive.roomReadings + archive.roomReadings).validate() }
        assertThrows(IllegalArgumentException::class.java) { archive.copy(projects = listOf(project.copy(imageEntry = "../../file"))).validate() }
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArrayInputStream {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
        }
        return ByteArrayInputStream(output.toByteArray())
    }
}
