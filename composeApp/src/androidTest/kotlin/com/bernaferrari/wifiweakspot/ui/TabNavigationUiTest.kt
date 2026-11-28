package com.bernaferrari.wifiweakspot.ui

import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings
import com.bernaferrari.wifiweakspot.navigation.FloorPlanDestination
import com.bernaferrari.wifiweakspot.navigation.HomeDestination
import com.bernaferrari.wifiweakspot.navigation.NavigationState
import com.bernaferrari.wifiweakspot.navigation.NetworksDestination
import com.bernaferrari.wifiweakspot.navigation.SettingsDestination
import com.bernaferrari.wifiweakspot.navigation.WalkDestination
import com.bernaferrari.wifiweakspot.navigation.WifiWeakspotNavigationSuite
import com.bernaferrari.wifiweakspot.navigation.rememberNavigationState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TabNavigationUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun tabsSwitchAndImmersiveDestinationHidesNavigationBar() {
        lateinit var navigation: NavigationState
        composeRule.setWifiWeakspotContent {
            val state = rememberNavigationState()
            navigation = state
            WifiWeakspotNavigationSuite(state) {
                val destination = when (state.currentDestination) {
                    HomeDestination -> "home"
                    NetworksDestination -> "networks"
                    WalkDestination -> "rooms"
                    SettingsDestination -> "settings"
                    FloorPlanDestination -> "floorplan"
                    else -> "other"
                }
                Text(destination, Modifier.testTag("destination"))
            }
        }

        composeRule.onNodeWithTag("destination").assertTextEquals("home")
        composeRule.onNodeWithText(EnStrings.common.tabNetworks).performClick()
        composeRule.onNodeWithTag("destination").assertTextEquals("networks")
        composeRule.onNodeWithText(EnStrings.common.tabRooms).performClick()
        composeRule.onNodeWithTag("destination").assertTextEquals("rooms")
        composeRule.onNodeWithText(EnStrings.common.tabSettings).performClick()
        composeRule.onNodeWithTag("destination").assertTextEquals("settings")
        composeRule.onNodeWithText(EnStrings.common.tabHome).performClick()
        composeRule.onNodeWithTag("destination").assertTextEquals("home")

        composeRule.runOnIdle { navigation.open(FloorPlanDestination) }
        composeRule.onNodeWithTag("destination").assertTextEquals("floorplan")
        composeRule.onNodeWithText(EnStrings.common.tabHome).assertDoesNotExist()
        composeRule.onNodeWithText(EnStrings.common.tabNetworks).assertDoesNotExist()

        composeRule.runOnIdle { navigation.pop() }
        composeRule.onNodeWithTag("destination").assertTextEquals("home")
        composeRule.onNodeWithText(EnStrings.common.tabHome).assertExists()
        composeRule.onNodeWithText(EnStrings.common.tabNetworks).assertExists()
    }
}
