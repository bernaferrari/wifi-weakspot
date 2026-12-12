package com.bernaferrari.wifiweakspot.feature.survey

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.materialkolor.hct.Hct
import com.materialkolor.ktx.toColor
import com.materialkolor.ktx.toHct
import com.bernaferrari.wifiweakspot.core.wifi.SignalQuality
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A reading on the plan: [x] and [y] are 0..1 across the plan, [rssi] in dBm. */
internal data class PlanReading(val x: Float, val y: Float, val rssi: Int)

/**
 * Signal estimated cell by cell. [rssi] is NaN when there are no readings.
 * [reach] fades with distance from the nearest reading.
 */
internal class CoverageGrid(val columns: Int, val rows: Int, val rssi: FloatArray, val reach: FloatArray)

// The tint falls halfway toward its minimum at 30% of the plan's shorter side.
private const val HALF_REACH_DISTANCE = 0.30f
private const val MAX_OVERLAY_ALPHA = 0.62f

/** A canonical field in physical map space. Rendering size must never change its predictions. */
internal fun coverageGridForMap(
    readings: List<PlanReading>,
    widthMeters: Float,
    heightMeters: Float,
    checkActive: () -> Unit = {}
): CoverageGrid {
    val aspect = mapAspectRatio(widthMeters, heightMeters)
    return coverageGrid(readings, aspect, checkActive = checkActive)
}

/**
 * Inverse-distance weighting over the readings, measured in units of the plan's shorter side so a
 * wide plan doesn't stretch coverage sideways. Estimates far from readings use a faint tint.
 */
internal fun coverageGrid(
    readings: List<PlanReading>,
    aspect: Float,
    columns: Int = 56,
    checkActive: () -> Unit = {}
): CoverageGrid {
    val safeAspect = aspect.takeIf { it.isFinite() && it > 0f } ?: 1f
    // Bound raster size separately from physical distances, including long narrow maps.
    val rows = max(1, (columns / safeAspect.coerceIn(0.2f, 5f)).roundToInt())
    // Scale each axis so distances are measured against the plan's shorter side.
    val shorter = min(safeAspect, 1f)
    val sx = safeAspect / shorter
    val sy = 1f / shorter
    val halfReachSquared = HALF_REACH_DISTANCE * HALF_REACH_DISTANCE
    val rssi = FloatArray(columns * rows) { Float.NaN }
    val reach = FloatArray(columns * rows)
    if (readings.isEmpty()) return CoverageGrid(columns, rows, rssi, reach)
    for (j in 0 until rows) {
        checkActive()
        val cy = (j + 0.5f) / rows
        for (i in 0 until columns) {
            val cx = (i + 0.5f) / columns
            var weighted = 0f
            var total = 0f
            var nearest = Float.MAX_VALUE
            readings.forEach { r ->
                val dx = (r.x - cx) * sx
                val dy = (r.y - cy) * sy
                val d2 = dx * dx + dy * dy
                nearest = min(nearest, d2)
                val w = 1f / (d2 + 1e-4f)
                weighted += w * r.rssi
                total += w
            }
            val index = j * columns + i
            rssi[index] = weighted / total
            reach[index] = halfReachSquared / (halfReachSquared + nearest)
        }
    }
    return CoverageGrid(columns, rows, rssi, reach)
}

/** Transparent beyond 30% of the shorter map side from the nearest measurement. */
internal fun coverageOpacity(reach: Float): Float {
    val strength = ((reach - 0.5f) * 2f).coerceIn(0f, 1f)
    return MAX_OVERLAY_ALPHA * strength * strength * (3f - 2f * strength)
}

/** Paints the grid one pixel per cell; drawn scaled up with filtering it reads as a smooth field. */
internal fun CoverageGrid.toBitmap(color: (Float) -> Color, checkActive: () -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(columns, rows)
    val canvas = Canvas(bitmap)
    val paint = Paint()
    // Reuse the perceptual color blend for cells within the same quarter dB.
    val blendedColors = mutableMapOf<Int, Color>()
    for (j in 0 until rows) {
        checkActive()
        for (i in 0 until columns) {
            val index = j * columns + i
            val value = rssi[index]
            if (!value.isFinite()) continue
            val quarterDbm = (value * 4f).roundToInt()
            val tint = blendedColors.getOrPut(quarterDbm) { color(quarterDbm / 4f) }
            paint.color = tint.copy(alpha = coverageOpacity(reach[index]))
            canvas.drawRect(i.toFloat(), j.toFloat(), i + 1f, j + 1f, paint)
        }
    }
    return bitmap
}

/**
 * A continuous version of the app's signal palette: each quality's colour sits at the middle of
 * its band, and readings in between blend, so the map shows gradients instead of hard steps.
 */
internal fun signalGradient(colors: Map<SignalQuality, Color>): (Float) -> Color {
    val stops = listOf(
        -90f to colors.getValue(SignalQuality.DeadZone),
        -78.5f to colors.getValue(SignalQuality.Weak),
        -71f to colors.getValue(SignalQuality.Fair),
        -61f to colors.getValue(SignalQuality.Good),
        -50f to colors.getValue(SignalQuality.Excellent)
    )
    val hctStops = stops.map { (rssi, color) -> rssi to color.toHct() }
    return { rssi ->
        when {
            rssi <= stops.first().first -> stops.first().second
            rssi >= stops.last().first -> stops.last().second
            else -> {
                val upper = hctStops.indexOfFirst { it.first >= rssi }
                val (a, ca) = hctStops[upper - 1]
                val (b, cb) = hctStops[upper]
                hueLerp(ca, cb, (rssi - a) / (b - a))
            }
        }
    }
}

/**
 * Blends around the hue circle (HCT, a perceptual space like OKLCH) rather than straight across
 * it, so teal to amber passes through lime instead of a muddy grey.
 */
private fun hueLerp(a: Hct, b: Hct, t: Float): Color {
    var delta = b.hue - a.hue
    if (delta > 180) delta -= 360
    if (delta < -180) delta += 360
    val hue = (a.hue + delta * t + 360) % 360
    return Hct.from(hue, a.chroma + (b.chroma - a.chroma) * t, a.tone + (b.tone - a.tone) * t).toColor()
}

/**
 * The map's size in meters, reshaped to [aspect] (width / height) while keeping its area. An imported
 * photo decides the shape; the stored size only says how large the home is. An unusable
 * aspect keeps the stored size.
 */
internal fun fieldMetersForAspect(widthMeters: Float, heightMeters: Float, aspect: Float): Pair<Float, Float> {
    if (!aspect.isFinite() || aspect <= 0f) return widthMeters to heightMeters
    val area = (widthMeters * heightMeters).takeIf { it.isFinite() && it > 0f } ?: 100f
    return sqrt(area * aspect) to sqrt(area / aspect)
}

/** A map keeps its calibrated aspect on every viewport. Invalid imported sizes fall back to a square. */
internal fun mapAspectRatio(widthMeters: Float, heightMeters: Float): Float =
    if (widthMeters.isFinite() && heightMeters.isFinite() && widthMeters > 0f && heightMeters > 0f)
        (widthMeters / heightMeters).takeIf { it.isFinite() && it > 0f } ?: 1f
    else 1f

internal data class FittedMapSize(val width: Float, val height: Float)

internal fun fittedMapSize(viewportWidth: Float, viewportHeight: Float, widthMeters: Float, heightMeters: Float): FittedMapSize {
    val aspect = mapAspectRatio(widthMeters, heightMeters)
    val width = minOf(viewportWidth.coerceAtLeast(0f), viewportHeight.coerceAtLeast(0f) * aspect)
    return FittedMapSize(width, width / aspect)
}

/** Prefer the largest gap, staying clear of the edges so the cursor is easy to see. */
internal fun CoverageGrid.suggestPosition(): SurveyPosition? {
    var best = 0.5f // Beyond the heat field's cutoff.
    var position: SurveyPosition? = null
    for (i in reach.indices) {
        if (reach[i] >= best || !rssi[i].isFinite()) continue
        val x = (i % columns + 0.5f) / columns
        val y = (i / columns + 0.5f) / rows
        if (x in 0.1f..0.9f && y in 0.1f..0.9f) {
            best = reach[i]
            position = SurveyPosition(x, y)
        }
    }
    return position
}

// Sequential luminance and a blue/yellow hue contrast, shared by the pins, field and legend.
internal fun blueYellowSignal(rssi: Float): Color = androidx.compose.ui.graphics.lerp(
    Color(0xFF163576), Color(0xFFFFE45C), SignalQuality.percentage(rssi) / 100f
)
