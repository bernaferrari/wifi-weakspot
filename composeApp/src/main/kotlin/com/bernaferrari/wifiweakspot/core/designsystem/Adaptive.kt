package com.bernaferrari.wifiweakspot.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Window widths from Material's size classes. */
object WindowWidth {
    val Medium = 600.dp
    val Expanded = 840.dp
}

/** Keeps single-column screens at a comfortable reading width on large windows. */
@Composable
fun ReadableWidth(maxWidth: Dp = 720.dp, content: @Composable () -> Unit) {
    // Opaque, so the screen underneath never shows through the margins mid-transition.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth).fillMaxHeight()) { content() }
    }
}

/**
 * One scrolling column on phones; two side-by-side columns on wide windows, so
 * dashboards use the space instead of stretching cards edge to edge.
 */
@Composable
fun AdaptiveColumns(
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    modifier: Modifier = Modifier,
    primary: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
    secondary: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    val spacing = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (maxWidth >= WindowWidth.Expanded) {
            Row(
                Modifier.widthIn(max = 1240.dp).fillMaxSize(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), contentPadding = contentPadding, verticalArrangement = spacing, content = primary)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f), contentPadding = contentPadding, verticalArrangement = spacing, content = secondary)
            }
        } else {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = spacing) {
                primary()
                secondary()
            }
        }
    }
}

/**
 * Scaffold padding without its bottom edge. On rail layouts the bottom is the gesture bar: pad the
 * container with this and add [PaddingValues.calculateBottomPadding] to the scroll's own padding,
 * so content passes under the bar and still ends clear of it.
 */
@Composable
fun androidx.compose.foundation.layout.PaddingValues.exceptBottom(): androidx.compose.foundation.layout.PaddingValues {
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    return androidx.compose.foundation.layout.PaddingValues(
        start = calculateStartPadding(direction),
        top = calculateTopPadding(),
        end = calculateEndPadding(direction)
    )
}
