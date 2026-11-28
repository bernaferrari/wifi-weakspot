package com.bernaferrari.wifiweakspot.core.rooms

import com.bernaferrari.wifiweakspot.core.i18n.Strings
import com.bernaferrari.wifiweakspot.core.i18n.appStrings
import com.bernaferrari.wifiweakspot.core.wifi.bandLabel

data class CoverageSummary(
    /** Weakest first. */
    val rankedRooms: List<RoomReading>,
    val weakRooms: List<RoomReading>,
    val best: RoomReading?,
    val worst: RoomReading?,
    val accessPointCount: Int,
    val history: List<RoomReading> = emptyList()
) {
    /** A summary of what was checked, never a claim about where the phone is right now. */
    val headline: String get() = headline(appStrings)

    fun headline(strings: Strings): String = when {
        rankedRooms.isEmpty() -> strings.domain.coverageNoRooms
        weakRooms.size == 1 -> strings.domain.coverageWeakInRoom(weakRooms.first().name)
        weakRooms.size > 1 -> strings.domain.coverageWeakInRooms(weakRooms.size)
        else -> strings.domain.coverageRoomsCheckedNoneWeak(rankedRooms.size)
    }

    val tips: List<String> get() = tips(appStrings)

    fun tips(strings: Strings): List<String> = buildList {
        val highBandWeak = weakRooms.firstOrNull { it.frequencyMhz >= 5000 }
        if (highBandWeak != null) {
            add(strings.domain.tipHighBandWeak(highBandWeak.name, bandLabel(highBandWeak.frequencyMhz, strings)))
        }
        if (best != null && worst != null && best !== worst && best.averageRssi - worst.averageRssi >= 20 && weakRooms.isNotEmpty()) {
            add(strings.domain.tipSignalDrop(best.averageRssi - worst.averageRssi, best.name, worst.name))
        }
        if (accessPointCount > 1) {
            add(strings.domain.tipMultipleAccessPoints(accessPointCount))
        }
        if (weakRooms.isNotEmpty()) {
            add(strings.domain.tipRouterPlacement)
        }
    }
}

fun coverageSummary(readings: List<RoomReading>): CoverageSummary {
    val ranked = readings.sortedByDescending { it.timestamp }.distinctBy { it.spotKey }
        .sortedWith(compareBy({ it.averageRssi }, { it.name }))
    val weak = ranked.filter { it.quality.isProblem }
    val best = ranked.lastOrNull()
    val worst = ranked.firstOrNull()
    val accessPoints = ranked.map { it.bssid.lowercase() }.filter { it.isNotBlank() && it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00" }.toSet().size
    return CoverageSummary(ranked, weak, best, worst, accessPoints, readings)
}

/**
 * Ready-made names so checking a room is two taps. In the current language; a picked name is
 * saved as typed, so rooms saved in another language keep their original name.
 */
val RoomSuggestions: List<String> get() = roomSuggestions(appStrings)

fun roomSuggestions(strings: Strings): List<String> = strings.domain.roomSuggestions

/** Changes in signal are meaningful only with their measurement context visible. */
fun spotComparison(current: RoomReading, previous: RoomReading?, strings: Strings = appStrings): String {
    if (previous == null) return strings.domain.spotFirstReading
    if (current.spotKey != previous.spotKey) return strings.domain.spotDifferentNetwork
    return strings.domain.spotComparison(
        deltaDb = current.averageRssi - previous.averageRssi,
        accessPointChanged = current.bssid != previous.bssid,
        bandChanged = bandLabel(current.frequencyMhz, strings) != bandLabel(previous.frequencyMhz, strings)
    )
}
