package com.bernaferrari.wifiweakspot.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.pinch
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings
import com.bernaferrari.wifiweakspot.feature.survey.SurveyCanvas
import com.bernaferrari.wifiweakspot.feature.survey.SurveyPlacementControls
import com.bernaferrari.wifiweakspot.feature.survey.SurveyPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class SurveyPlacementUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun tappingRectangularViewportSelectsPointWithoutTakingReading() {
        var added = false
        var selected: SurveyPosition? = null
        composeRule.setWifiWeakspotContent {
            SurveyCanvas(
                points = emptyList(),
                onPointAdded = { _, _ -> added = true },
                onPositionChanged = { selected = it },
                modifier = Modifier.size(160.dp, 300.dp),
                canMeasure = true
            )
        }

        composeRule.onNodeWithContentDescription(EnStrings.survey.coverageMapDescription(0))
            .assertIsDisplayed()
            .performTouchInput {
                assertEquals(width, height)
                click(center)
            }
        composeRule.waitForIdle()

        assertEquals(false, added)
        val point = requireNotNull(selected)
        assertTrue(abs(point.x - 0.5f) < 0.02f)
        assertTrue(abs(point.y - 0.5f) < 0.02f)
    }

    @Test
    fun focusRequestPansZoomedMapToTheNewCursor() {
        val focus = mutableIntStateOf(0)
        val requested = SurveyPosition(0.7f, 0.3f)
        var tapped: SurveyPosition? = null
        composeRule.setWifiWeakspotContent {
            SurveyCanvas(
                points = emptyList(), onPointAdded = { _, _ -> },
                modifier = Modifier.size(240.dp),
                cursor = requested, focusRequest = focus.intValue,
                onPositionChanged = { tapped = it }
            )
        }
        val canvas = composeRule.onNodeWithContentDescription(EnStrings.survey.coverageMapDescription(0))
        canvas.performTouchInput {
            val inner = Offset(width * 0.1f, 0f)
            val outer = Offset(width * 0.4f, 0f)
            pinch(center - inner, center + inner, center - outer, center + outer)
        }
        composeRule.runOnIdle { focus.intValue++ }
        composeRule.waitForIdle()
        canvas.performTouchInput { click(center) }
        composeRule.runOnIdle {
            val position = requireNotNull(tapped)
            assertEquals(requested.x, position.x, 0.03f)
            assertEquals(requested.y, position.y, 0.03f)
        }
    }

    @Test
    fun selectedPinShowsItsLabelAndReadingOnTheMap() {
        val point = com.bernaferrari.wifiweakspot.core.database.entities.SurveyPointEntity(
            id = 7, projectId = 1, x = 0.98f, y = 0.02f, rssi = -72,
            ssid = null, bssid = null, timestamp = 1, label = "Kitchen"
        )
        composeRule.setWifiWeakspotContent {
            SurveyCanvas(points = listOf(point), selectedPointId = point.id, onPointAdded = { _, _ -> },
                modifier = Modifier.size(200.dp))
        }
        composeRule.onNodeWithText("Kitchen · ", substring = true).assertIsDisplayed()
    }

    @Test
    fun measureButtonUsesCurrentCursorPosition() {
        val cursor = SurveyPosition(0.25f, 0.75f)
        var measuredAt: SurveyPosition? = null
        composeRule.setWifiWeakspotContent {
            SurveyPlacementControls(
                cursor = cursor,
                selectedPoint = null,
                enabled = true,
                canRename = false,
                onPositionChanged = {},
                onMeasure = { measuredAt = cursor },
                onRename = {}
            )
        }

        composeRule.onNodeWithText(EnStrings.survey.measureHere).assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertEquals(cursor, measuredAt) }
    }
}
