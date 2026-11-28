@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.bernaferrari.wifiweakspot.feature.analyze

import com.bernaferrari.wifiweakspot.core.i18n.strings
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bernaferrari.wifiweakspot.core.designsystem.component.WifiBadge
import com.bernaferrari.wifiweakspot.core.wifi.WifiNetwork
import com.bernaferrari.wifiweakspot.core.wifi.frequencyToChannel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The channel chart, as big as the screen allows. Drag across it and a cursor snaps from channel
 * to channel; underneath, every network using that channel, strongest first.
 */
@Composable
internal fun ChartExplorer(
    networks: List<WifiNetwork>,
    band: FrequencyBand,
    onBandChange: (FrequencyBand) -> Unit,
    connectedBssid: String?,
    connectedFrequency: Int?,
    history: SignalTimeline = emptyMap(),
    showHistory: Boolean,
    selectedNetwork: WifiNetwork?,
    chartKey: Any,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onDismiss: () -> Unit
) {
    var here by remember { mutableStateOf<Pair<Int, List<WifiNetwork>>?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<WifiNetwork?>(null) }
    val scheme = MaterialTheme.colorScheme
    // Start where it matters: your own channel, or the strongest network when you're on another band.
    val connectedChannel = selectedNetwork?.frequency?.takeIf(band::contains)?.let(::frequencyToChannel)
        ?: connectedFrequency?.takeIf(band::contains)?.let(::frequencyToChannel)
        ?: networks.maxByOrNull { it.rssi }?.let { frequencyToChannel(it.frequency) }
    com.bernaferrari.wifiweakspot.core.platform.LocalBackHandler.current(true, onDismiss)
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { closeFocus.requestFocus() }
    Surface(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                onDismiss()
                true
            } else false
        },
        color = scheme.surface,
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            TopAppBar(
                // The band is the title: switch without leaving, and the Networks screen follows.
                title = { CompactBandSelector(band) { here = null; onBandChange(it) } },
                navigationIcon = { IconButton(onClick = onDismiss, modifier = Modifier.focusRequester(closeFocus)) { Icon(Icons.Rounded.Close, strings.common.close) } },
                actions = { IconButton(onClick = { showHelp = true }) { Icon(Icons.Outlined.Info, strings.analyze.howToReadThisChart) } }
            )
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                // Landscape: chart on the left, the channel's networks beside it.
                val sideBySide = maxWidth > maxHeight
                if (showHistory) {
                    SignalHistoryGraph(
                        history, networks, selectedNetwork = selectedNetwork, connectedBssid = connectedBssid,
                        modifier = Modifier.fillMaxSize().padding(12.dp).chartSharedBounds(animatedVisibilityScope, chartKey, expanded = true), allowVerticalScrubbing = true
                    )
                    return@BoxWithConstraints
                }
                val chart = @Composable { modifier: Modifier ->
                    ChannelGraph(
                        networks = networks,
                        selectedBand = band,
                        connectedBssid = connectedBssid,
                        modifier = modifier.chartSharedBounds(animatedVisibilityScope, chartKey, expanded = true),
                        animateEntrance = false,
                        onExplore = { channel, list -> here = channel to list },
                        initialChannel = connectedChannel
                    )
                }
                if (sideBySide) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    chart(Modifier.weight(1.6f).fillMaxHeight().padding(bottom = 12.dp))
                    ChannelNetworks(here, Modifier.weight(1f).fillMaxHeight(), onOpen = { detail = it })
                } else {
                    // Portrait: the chart keeps the whole screen; the channel's networks live in a
                    // sheet that peeks with its count and pulls up for the list.
                    val peek = 132.dp
                    val sheetMax = maxHeight * 0.6f
                    BottomSheetScaffold(
                        scaffoldState = rememberBottomSheetScaffoldState(rememberBottomSheetState(initialValue = SheetValue.PartiallyExpanded)),
                        sheetPeekHeight = peek,
                        containerColor = scheme.surface,
                        sheetContainerColor = scheme.surfaceContainerLow,
                        sheetContent = { ChannelNetworks(here, Modifier.fillMaxWidth().height(sheetMax), onOpen = { detail = it }) }
                    ) {
                        chart(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = peek))
                    }
                }
            }
        }
    }
    if (showHelp) ChartGuideSheet { showHelp = false }
    // Same details as tapping a network in the list on the Networks screen.
    detail?.let { network ->
        val settings: com.bernaferrari.wifiweakspot.core.datastore.SettingsRepository = org.koin.compose.koinInject()
        val favorites by settings.favoriteBssids.collectAsStateWithLifecycle(initialValue = emptySet())
        val scope = rememberCoroutineScope()
        ModalBottomSheet(onDismissRequest = { detail = null }, sheetState = androidx.compose.material3.rememberBottomSheetState(initialValue = androidx.compose.material3.SheetValue.Hidden, enabledValues = setOf(androidx.compose.material3.SheetValue.Hidden, androidx.compose.material3.SheetValue.Expanded))) {
            WifiDetailScreen(
                network = network,
                onBack = { detail = null },
                isFavorite = network.bssid in favorites,
                onToggleFavorite = { scope.launch { settings.toggleFavorite(network.bssid) } }
            )
        }
    }
}

@Composable
private fun ChannelNetworks(here: Pair<Int, List<WifiNetwork>>?, modifier: Modifier = Modifier, onOpen: (WifiNetwork) -> Unit = {}) {
    val display = com.bernaferrari.wifiweakspot.core.designsystem.LocalSignalDisplay.current
    val reduceMotion = com.bernaferrari.wifiweakspot.core.designsystem.LocalReduceMotion.current
    val (channel, list) = here ?: (0 to emptyList())
    val common = strings.common
    val s = strings.analyze
    LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        item(key = "header") {
            Text(
                s.channelOverlapHeading(list.size, channel),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )
        }
        itemsIndexed(list, key = { _, n -> n.bssid }) { index, network ->
            SegmentedListItem(
                onClick = { onOpen(network) },
                trailingContent = { Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                shapes = ListItemDefaults.segmentedShapes(index = index, count = list.size),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer, disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer, disabledContentColor = MaterialTheme.colorScheme.onSurface),
                leadingContent = { WifiBadge(network.rssi, size = 40.dp) },
                supportingContent = {
                    val home = frequencyToChannel(network.frequency)
                    // Wide networks reach this channel from another one; say where they actually sit.
                    Text(if (home == channel) listOf(com.bernaferrari.wifiweakspot.core.wifi.SignalQuality.of(network.rssi).label(strings), display.reading(network.rssi)).joinToString(" · ") else s.fromChannel(home, display.reading(network.rssi)))
                },
                modifier = if (reduceMotion) Modifier else Modifier.animateItem()
            ) { Text(network.ssid.ifEmpty { common.hiddenNetwork }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
