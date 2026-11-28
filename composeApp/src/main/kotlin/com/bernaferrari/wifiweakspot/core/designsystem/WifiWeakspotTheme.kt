@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.bernaferrari.wifiweakspot.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.materialkolor.material3.rememberDynamicMaterialThemeState
import com.bernaferrari.wifiweakspot.core.datastore.SettingsRepository
import com.bernaferrari.wifiweakspot.core.platform.PlatformTheme
import org.koin.compose.koinInject
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Preferences already loaded by the app-level theme; screens must not restart at defaults. */
@Immutable
internal data class ThemeSettings(
    val darkMode: Boolean? = null,
    val dynamicColor: Boolean = true,
    val seedColor: Int = 0xFF3F51B5.toInt(),
    val reduceMotion: Boolean = false,
    val colorStyle: ColorStyle = ColorStyle.Expressive,
    val effectiveDark: Boolean = false,
    val resolvedSeed: Color = Color(seedColor)
)

internal val LocalThemeSettings = staticCompositionLocalOf { ThemeSettings() }

@Composable
fun WifiWeakspotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val settingsRepository: SettingsRepository = koinInject()
    val platform: PlatformTheme = koinInject()
    val darkPreference by settingsRepository.isDarkMode.collectAsStateWithLifecycle(initialValue = null)
    val reduceMotionSetting by settingsRepository.reduceMotion.collectAsStateWithLifecycle(initialValue = false)
    val dynamicColor by settingsRepository.dynamicColor.collectAsStateWithLifecycle(initialValue = true)
    val seedColorInt by settingsRepository.seedColor.collectAsStateWithLifecycle(initialValue = 0xFF3F51B5.toInt())
    val colorStyle by settingsRepository.colorStyle.collectAsStateWithLifecycle(initialValue = ColorStyle.Expressive)
    val effectiveDark = darkPreference ?: darkTheme
    val reduceMotion = reduceMotionSetting || platform.systemReducedMotion()
    platform.ApplySystemBars(effectiveDark)

    // Wallpaper colors are used exactly as Android gives them, so the app matches the rest of the phone (Android
    // has its own style setting for them). The color style shapes the app's own colors, as in every app of
    // the family; Settings shows the style row only for those.
    val wallpaperScheme = if (dynamicColor) platform.dynamicColorScheme(effectiveDark) else null
    val resolvedSeed = wallpaperScheme?.primary ?: Color(seedColorInt)
    val colorScheme = wallpaperScheme ?: rememberDynamicMaterialThemeState(
        seedColor = Color(seedColorInt),
        isDark = effectiveDark,
        style = colorStyle.palette
    ).colorScheme

    CompositionLocalProvider(
        LocalThemeSettings provides ThemeSettings(
            darkMode = darkPreference, dynamicColor = dynamicColor, seedColor = seedColorInt,
            reduceMotion = reduceMotionSetting, colorStyle = colorStyle,
            effectiveDark = effectiveDark, resolvedSeed = resolvedSeed
        ),
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reduceMotion) NoMotionScheme else MotionScheme.expressive(),
            shapes = Shapes(),
            typography = WifiWeakspotTypography,
            content = content
        )
    }
}
