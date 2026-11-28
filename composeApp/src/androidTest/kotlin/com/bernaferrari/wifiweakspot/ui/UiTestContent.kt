package com.bernaferrari.wifiweakspot.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import com.bernaferrari.wifiweakspot.core.designsystem.LocalHapticsEnabled
import com.bernaferrari.wifiweakspot.core.designsystem.LocalReduceMotion
import com.bernaferrari.wifiweakspot.core.designsystem.NoMotionScheme
import com.bernaferrari.wifiweakspot.core.designsystem.WifiWeakspotTypography
import com.bernaferrari.wifiweakspot.core.i18n.LocalStrings
import com.bernaferrari.wifiweakspot.core.i18n.en.EnStrings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ComposeContentTestRule.setWifiWeakspotContent(content: @Composable () -> Unit) {
    setContent {
        CompositionLocalProvider(
            LocalStrings provides EnStrings,
            LocalHapticsEnabled provides false,
            LocalReduceMotion provides true
        ) {
            MaterialExpressiveTheme(
                motionScheme = NoMotionScheme,
                typography = WifiWeakspotTypography,
                content = content
            )
        }
    }
}
