package com.bernaferrari.wifiweakspot.feature.survey

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity
import com.bernaferrari.wifiweakspot.core.database.entities.SurveyProjectEntity
import com.bernaferrari.wifiweakspot.core.designsystem.LocalSignalDisplay
import com.bernaferrari.wifiweakspot.core.i18n.strings
import com.bernaferrari.wifiweakspot.core.wifi.accessPointAddress
import com.bernaferrari.wifiweakspot.core.wifi.signalChange

internal fun comparisonTarget(ssid: String?, bssid: String?, unknown: String): String {
    val address = accessPointAddress(bssid) ?: unknown
    return ssid?.takeIf { it.isNotBlank() }?.let { "$it · $address" } ?: address
}

internal data class PointComparison(val name: String, val baseline: Int, val current: Int)

internal fun compareFloor(
    baseline: List<SurveyPointEntity>,
    current: List<SurveyPointEntity>,
    floor: Int
): List<PointComparison> {
    fun unique(points: List<SurveyPointEntity>) = points
        .filter { it.floorId == floor && !it.label.isNullOrBlank() }
        .groupBy { it.label!!.trim().lowercase() }
        .filterValues { it.size == 1 }
        .mapValues { it.value.single() }

    val before = unique(baseline)
    return unique(current).mapNotNull { (key, point) ->
        val other = before[key] ?: return@mapNotNull null
        PointComparison(point.label!!, other.rssi, point.rssi)
    }.sortedBy { it.current - it.baseline }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SurveyComparison(
    viewModel: SurveyViewModel,
    projects: List<SurveyProjectEntity>,
    current: SurveyProjectEntity,
    points: List<SurveyPointEntity>,
    floor: Int,
    onDismiss: () -> Unit
) {
    val options = projects.filter { it.id != current.id }
    var selected by remember { mutableStateOf<Long?>(null) }
    val baseline = options.find { it.id == selected } ?: options.firstOrNull() ?: return
    val s = strings.survey
    val display = LocalSignalDisplay.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        key(baseline.id) {
            val source = remember(baseline.id) { viewModel.comparisonPoints(baseline.id) }
            val other by source.collectAsStateWithLifecycle(initialValue = emptyList())
            val matches = remember(other, points, floor) { compareFloor(other, points, floor) }
            LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(s.compareMaps, style = MaterialTheme.typography.headlineSmall)
                    if (matches.isEmpty()) Text(s.matchLabels, style = MaterialTheme.typography.bodyMedium)
                }
                item {
                    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(options, key = { it.id }) { project ->
                            FilterChip(
                                selected = project.id == baseline.id,
                                onClick = { selected = project.id },
                                label = { Text(project.name) }
                            )
                        }
                    }
                    Text("${s.floorName(floor)} · ${baseline.name} → ${current.name}", style = MaterialTheme.typography.titleMedium)
                    val before = accessPointAddress(baseline.targetBssid)
                    val after = accessPointAddress(current.targetBssid)
                    if (before != after || baseline.targetSsid != current.targetSsid) {
                        if (before != null && after != null && before != after) {
                            Text(s.differentAccessPoints, style = MaterialTheme.typography.labelLarge)
                        }
                        val unknown = strings.common.unknown
                        Text(comparisonTarget(baseline.targetSsid, before, unknown), style = MaterialTheme.typography.bodyMedium)
                        Text("→ ${comparisonTarget(current.targetSsid, after, unknown)}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(matches) { match ->
                    val delta = match.current - match.baseline
                    Column {
                        Text(match.name, style = MaterialTheme.typography.titleMedium)
                        Text("${display.reading(match.baseline)} → ${display.reading(match.current)}",
                            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(s.signalChange(delta))
                    }
                }
            }
        }
    }
}
