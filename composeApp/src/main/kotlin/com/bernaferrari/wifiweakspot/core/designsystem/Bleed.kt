package com.bernaferrari.wifiweakspot.core.designsystem

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lets a horizontally scrolling row reach past its parent's side padding to the screen edges,
 * so chips slide off the edge instead of being cut short inside the margin. Pair it with the
 * same [margin] as inner padding so the first item still lines up with the content above.
 */
fun Modifier.bleed(margin: Dp = 16.dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx() * 2
    val widenedMax = if (constraints.hasBoundedWidth) {
        (constraints.maxWidth.toLong() + extra).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    } else Constraints.Infinity
    val widened = constraints.copy(
        minWidth = if (constraints.hasBoundedWidth) (constraints.minWidth + extra).coerceAtMost(widenedMax) else constraints.minWidth,
        maxWidth = widenedMax
    )
    val placeable = measurable.measure(widened)
    layout((placeable.width - extra).coerceAtLeast(0), placeable.height) { placeable.place(-extra / 2, 0) }
}
