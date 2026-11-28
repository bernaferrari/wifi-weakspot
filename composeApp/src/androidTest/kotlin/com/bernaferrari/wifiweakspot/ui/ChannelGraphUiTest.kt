package com.bernaferrari.wifiweakspot.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings
import com.bernaferrari.wifiweakspot.core.wifi.SignalQuality
import com.bernaferrari.wifiweakspot.core.wifi.WifiNetwork
import com.bernaferrari.wifiweakspot.core.wifi.frequencyToChannel
import com.bernaferrari.wifiweakspot.feature.analyze.ChannelGraph
import com.bernaferrari.wifiweakspot.feature.analyze.FrequencyBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChannelGraphUiTest {
    @get:Rule val composeRule = createComposeRule()

    private fun network(ssid: String, bssid: String, frequency: Int, rssi: Int) = WifiNetwork(
        ssid = ssid,
        bssid = bssid,
        rssi = rssi,
        frequency = frequency,
        channelWidth = 20,
        security = "WPA2",
        capabilities = "[WPA2-PSK-CCMP]",
        timestamp = 1L
    )

    private fun graphDescription(networks: List<WifiNetwork>): String {
        val busiest = networks.groupBy { frequencyToChannel(it.frequency) }.maxByOrNull { it.value.size }
        return EnStrings.analyze.channelGraphDescription(networks.size, busiest?.key, busiest?.value?.size ?: 0)
    }

    @Test
    fun selectionModeExposesDescriptionAndAccessibilitySelection() {
        val strongest = network("Home", "00:11:22:33:44:01", 2412, -42)
        val networks = listOf(
            strongest,
            network("Home Guest", "00:99:22:33:44:02", 2412, -62),
            network("Neighbor", "00:11:22:33:44:06", 2437, -76)
        )
        var selected by mutableStateOf<WifiNetwork?>(null)
        composeRule.setWifiWeakspotContent {
            ChannelGraph(
                networks = networks,
                selectedBand = FrequencyBand.BAND_2_4,
                selectedNetwork = selected,
                onNetworkSelected = { selected = it },
                animateEntrance = false,
                modifier = Modifier.fillMaxWidth().height(280.dp)
            )
        }
        val description = graphDescription(networks)
        val graph = composeRule.onNodeWithContentDescription(description)
        graph.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, EnStrings.analyze.chooseNetwork))

        graph.performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0f) }

        composeRule.runOnIdle {
            assertNotNull(selected)
            assertEquals(strongest.bssid, selected?.bssid)
        }
        val expectedState = EnStrings.analyze.chartNetworkLabel(strongest.ssid, false, 0) + ", " +
            EnStrings.analyze.selectedNetworkSummary(
                "${strongest.rssi} dBm",
                SignalQuality.of(strongest.rssi).label(EnStrings),
                frequencyToChannel(strongest.frequency)
            )
        graph.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expectedState))
    }

    @Test
    fun exploreModeSetProgressReportsChannelAndOverlappingNetworks() {
        val channelOne = network("One", "00:11:22:33:44:11", 2412, -40)
        val channelTwo = network("Two", "00:11:22:33:44:12", 2417, -65)
        val channelEleven = network("Eleven", "00:11:22:33:44:13", 2462, -45)
        val networks = listOf(channelOne, channelTwo, channelEleven)
        var exploredChannel: Int? = null
        var exploredNetworks: List<WifiNetwork> = emptyList()
        composeRule.setWifiWeakspotContent {
            ChannelGraph(
                networks = networks,
                selectedBand = FrequencyBand.BAND_2_4,
                onExplore = { channel, overlapping ->
                    exploredChannel = channel
                    exploredNetworks = overlapping
                },
                animateEntrance = false,
                modifier = Modifier.fillMaxWidth().height(280.dp)
            )
        }
        val graph = composeRule.onNodeWithContentDescription(graphDescription(networks))
        graph.performSemanticsAction(SemanticsActions.SetProgress) { setProgress -> setProgress(0f) }
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertEquals(1, exploredChannel)
            assertEquals(listOf(channelOne.bssid, channelTwo.bssid), exploredNetworks.map { it.bssid })
        }
        graph.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, EnStrings.analyze.channelShort(1)))
    }
}
