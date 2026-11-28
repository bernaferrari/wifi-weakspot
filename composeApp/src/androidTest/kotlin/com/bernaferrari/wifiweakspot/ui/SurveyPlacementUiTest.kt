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
    fun tappingCanvasAddsPointAtNormalizedCenter() {
        var added: Pair<Float, Float>? = null
        composeRule.setWifiWeakspotContent {
            SurveyCanvas(
                points = emptyList(),
                onPointAdded = { x, y -> added = x to y },
                modifier = Modifier.size(300.dp),
                canMeasure = true
            )
        }

        composeRule.onNodeWithContentDescription(EnStrings.survey.coverageMapDescription(0))
            .assertIsDisplayed()
            .performTouchInput { click(center) }
        composeRule.waitForIdle()

        val point = added ?: error("Canvas click did not add a point")
        assertTrue(abs(point.first - 0.5f) < 0.02f)
        assertTrue(abs(point.second - 0.5f) < 0.02f)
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
