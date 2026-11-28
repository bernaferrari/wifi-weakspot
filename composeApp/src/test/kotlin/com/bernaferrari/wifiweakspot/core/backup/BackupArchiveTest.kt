package com.bernaferrari.wifiweakspot.core.backup

import com.bernaferrari.wifiweakspot.core.rooms.RoomReading
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupArchiveTest {

    private fun archiveWith(speedMbps: Float?) = BackupArchive(
        archiveId = "abcdef0123456789",
        createdAt = 1L,
        projects = emptyList(),
        roomReadings = listOf(
            RoomReading(
                id = "reading-1",
                name = "Kitchen",
                averageRssi = -50,
                minRssi = -60,
                linkSpeedMbps = 100,
                frequencyMhz = 2412,
                ssid = "ssid",
                bssid = "bssid",
                samples = 3,
                timestamp = 1L,
                speedMbps = speedMbps
            )
        )
    )

    @Test
    fun negativeSpeedMbpsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { archiveWith(-1f).validate() }
    }

    @Test
    fun finitePositiveSpeedMbpsIsAccepted() {
        archiveWith(25f).validate()
        archiveWith(null).validate()
    }
}
