package com.bernaferrari.wifiweakspot.core.rooms

import com.bernaferrari.wifiweakspot.core.router.LinkVerdict
import org.junit.Assert.*
import com.bernaferrari.wifiweakspot.core.wifi.signalChange
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings
import org.junit.Test

class CoverageTrustTest {
    @Test fun redactedDisplayNamesCannotCreateAGlobalRoomIdentity() {
        listOf("Your Wi-Fi", "Wi-Fi network", "<unknown ssid>", "Connected Wi-Fi").forEach { placeholder ->
            assertNull(roomNetworkKey(placeholder, "02:00:00:00:00:00"))
            assertEquals("ap:aa:bb:cc:dd:ee:01", roomNetworkKey(placeholder, "AA:BB:CC:DD:EE:01"))
        }
        assertNull(roomNetworkKey("\"<unknown ssid>\"", ""))
    }

    @Test fun sameNameDoesNotProveTwoAccessPointsAreOneHome() {
        assertNull(roomNetworkKey("Home", "02:00:00:00:00:00"))
        assertEquals(roomNetworkKey("Home", "AP-ONE"), roomNetworkKey("Home", "ap-one"))
        assertNotEquals(roomNetworkKey("Home", "ap-one"), roomNetworkKey("Home", "ap-two"))
    }

    private fun reading(id: String, ssid: String = "Home", time: Long = 1) =
        RoomReading(id, "Bedroom", -60, -62, 300, 5180, ssid, "ap-$ssid", 4, time)

    @Test fun recheckKeepsEarlierMeasurement() {
        val history = listOf(reading("before")).upsert(reading("after", time = 2))
        assertEquals(2, history.size)
    }

    @Test fun differentHomesDoNotReplaceEachOther() {
        val history = listOf(reading("home")).upsert(reading("office", "Office"))
        assertEquals(2, history.size)
    }

    @Test fun multipleAccessPointsDoNotProveWorkingRoaming() {
        val summary = coverageSummary(listOf(reading("a"), reading("b").copy(name = "Office", bssid = "other")))
        assertFalse(summary.tips.any { it.contains("roaming is working") })
    }

    @Test fun localRouterVerdictDoesNotPromiseInternetPerformance() {
        assertFalse(LinkVerdict.Great.explanation.contains("4K"))
        assertFalse(LinkVerdict.Unreliable.explanation.contains("needs a closer"))
    }

    @Test fun summaryShowsLatestPerNetworkAndKeepsRecheckHistory() {
        val before = reading("before").copy(averageRssi = -85)
        val after = reading("after", time = 2).copy(averageRssi = -60)
        val other = reading("other", "Office")
        val history = listOf(before, after, other)
        val summary = coverageSummary(history.forNetwork("Home", "ap-Home"))
        assertEquals(listOf(after), summary.rankedRooms)
        assertEquals(2, summary.history.size)
        assertTrue(spotComparison(after, before).contains("25 dB stronger"))
        assertTrue(spotComparison(after.copy(frequencyMhz = 2437), before).contains("band changed"))
        assertTrue(history.forNetwork("", "02:00:00:00:00:00").isEmpty())
    }


    @Test fun mapsAndRoomsAgreeAtBothNoiseBoundaries() {
        val survey = EnStrings.survey
        val before = reading("a")
        for (delta in -4..4) {
            val after = before.copy(id = "b", averageRssi = before.averageRssi + delta)
            val full = spotComparison(after, before, EnStrings)
            val short = survey.signalChange(delta)
            when (delta) {
                -4 -> assertTrue(full.contains("4 dB weaker") && short == survey.dbWeaker(4))
                4 -> assertTrue(full.contains("4 dB stronger") && short == survey.dbStronger(4))
                else -> assertTrue(full.contains("about the same") && short == survey.sameAsLastTime)
            }
        }
    }

    @Test fun blankRoomNameProducesNoReading() {
        assertNull(summarizeRoom("id", "   ", listOf(-50), listOf(100), 5180, "Home", "aa:bb:cc:dd:ee:01", 1L))
    }

    @Test fun invalidRouterLatencyIsDropped() {
        val reading = summarizeRoom("id", "Bedroom", listOf(-50), listOf(100), 5180, "Home", "aa:bb:cc:dd:ee:01", 1L, routerMs = -2f)
        assertNull(reading?.routerMs)
        val nan = summarizeRoom("id", "Bedroom", listOf(-50), listOf(100), 5180, "Home", "aa:bb:cc:dd:ee:01", 1L, routerMs = Float.NaN)
        assertNull(nan?.routerMs)
        val valid = summarizeRoom("id", "Bedroom", listOf(-50), listOf(100), 5180, "Home", "aa:bb:cc:dd:ee:01", 1L, routerMs = 4f)
        assertEquals(4f, valid?.routerMs)
    }

    @Test fun zeroBssidCannotCreateARoomNetworkIdentity() {
        assertNull(roomNetworkKey("<unknown ssid>", "00:00:00:00:00:00"))
    }

}
