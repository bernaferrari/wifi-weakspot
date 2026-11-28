package com.bernaferrari.wifiweakspot.core.designsystem

import android.app.Activity
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.bernaferrari.wifiweakspot.core.platform.PlatformTheme

private val DefaultLightScrim = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DefaultDarkScrim = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class AndroidPlatformTheme : PlatformTheme {
    @Composable
    override fun dynamicColorScheme(dark: Boolean): ColorScheme? = getSystemColorScheme(dark)

    @Composable
    override fun ApplySystemBars(dark: Boolean) {
        val view = LocalView.current
        DisposableEffect(view, dark) {
            var context = view.context
            while (context is ContextWrapper && context !is Activity) context = context.baseContext
            val activity = context as? ComponentActivity
            if (activity != null) {
                activity.enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(DefaultLightScrim, DefaultDarkScrim) { dark }
                )
            } else {
                (context as? Activity)?.window?.let { window ->
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }
            onDispose { }
        }
    }

    @Composable
    override fun systemReducedMotion(): Boolean = rememberSystemMotionReduced()
}
