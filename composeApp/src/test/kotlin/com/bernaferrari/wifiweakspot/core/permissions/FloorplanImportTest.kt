package com.bernaferrari.wifiweakspot.core.permissions

import com.bernaferrari.wifiweakspot.core.platform.FloorplanPick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FloorplanImportTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun missingAndOversizedImagesReportDifferentFailuresAndLeaveNoFiles() {
        val folder = temp.newFolder()
        assertEquals(FloorplanPick.Unreadable, importFloorplan(folder, 1) { null })
        assertEquals(FloorplanPick.TooLarge, importFloorplan(folder, 1) {
            ByteArray(20 * 1024 * 1024 + 1).inputStream()
        })
        assertTrue(folder.listFiles()!!.isEmpty())
    }
}
