package com.bernaferrari.wifiweakspot.feature.overview

import com.bernaferrari.wifiweakspot.core.i18n.Strings
import com.bernaferrari.wifiweakspot.core.i18n.appStrings
import com.bernaferrari.wifiweakspot.core.wifi.WifiNetwork
import com.bernaferrari.wifiweakspot.core.wifi.competitorsOf
import com.bernaferrari.wifiweakspot.core.wifi.frequencyToChannel
import com.bernaferrari.wifiweakspot.core.wifi.groupByRadio
import com.bernaferrari.wifiweakspot.core.wifi.occupiedFrequencySegments

internal data class NearbyAdvice(val fresh: Boolean, val detail: String, val networkCount: Int)

/** Scan observations describe overlap, not traffic, throughput or router channel support. */
internal fun nearbyAdvice(
    networks: List<WifiNetwork>,
    connectedBssid: String?,
    connectedFrequency: Int,
    nowMillis: Long,
    strings: Strings = appStrings
): NearbyAdvice {
    val latest = networks.maxOfOrNull { it.timestamp } ?: 0L
    val fresh = latest > 0 && nowMillis - latest in 0..45_000
    if (!fresh) return NearbyAdvice(false, strings.analyze.nearbyStale, networks.size)
    val recent = networks.filter { it.timestamp > 0 && nowMillis - it.timestamp in 0..45_000 }
    val connected = recent.firstOrNull {
        it.bssid.equals(connectedBssid, ignoreCase = true) &&
            it.frequency == connectedFrequency && nowMillis - it.timestamp in 0..45_000
    } ?: return NearbyAdvice(true, strings.analyze.nearbyNoConnection, recent.size)
    val occupied = occupiedFrequencySegments(connected)
    val overlap = groupByRadio(recent.competitorsOf(connectedBssid, connectedFrequency))
        .count { radio ->
            occupiedFrequencySegments(radio.lead).any { other ->
                occupied.any { own -> own.lowerMhz < other.upperMhz && own.upperMhz > other.lowerMhz }
            }
        }
    val channel = frequencyToChannel(connectedFrequency)
    return NearbyAdvice(true, strings.analyze.nearbyOverlap(overlap, channel), recent.size)
}
