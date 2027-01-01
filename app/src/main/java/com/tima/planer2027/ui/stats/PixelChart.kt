package com.tima.planer2027.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.tima.planer2027.Words
import com.tima.planer2027.ui.pixel.Lavender
import com.tima.planer2027.ui.pixel.Pixel
import kotlin.math.floor
import kotlin.math.roundToInt

/** Slim bars with pixel-cut tops (or squares at their height for mood); the [selected] one is magenta. Tap or slide to select a column. */
@Composable
fun PixelChart(period: Period, series: Series, color: Color, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val kind = series.kind
    val points = series.points
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val style = MaterialTheme.typography.labelSmall.copy(color = Pixel.TextSoft)
    val density = LocalDensity.current
    val lines = series.axis.lines
    val yLabels = remember(series, Words.lang, style, density) { lines.map { measurer.measure(kind.axisText(it), style, softWrap = false) } }
    val xLabels = remember(series, Words.lang, style, density) { points.map { measurer.measure(pointLabel(period, it), style, softWrap = false) } }
    val u = with(density) { Pixel.Unit.roundToPx().coerceAtLeast(1).toFloat() }
    val left = yLabels.maxOf { it.size.width } + 4 * u
    val lineHeight = yLabels.maxOf { it.size.height }.toFloat()
    val chartHeight = with(density) { 136.dp + (lineHeight * 1.5f + 4 * u).toDp() }
    val select by rememberUpdatedState(onSelect)
    val description = remember(series, period, Words.lang) { chartDescription(period, series) }

    fun indexAt(x: Float, width: Int) = ((x - left) / ((width - left) / points.size)).toInt().coerceIn(points.indices)

    Canvas(
        modifier.fillMaxWidth().height(chartHeight)
            .semantics { contentDescription = description }
            .pointerInput(points.size, left) { detectTapGestures { select(indexAt(it.x, size.width)) } }
            .pointerInput(points.size, left) { detectHorizontalDragGestures { change, _ -> change.consume(); select(indexAt(change.position.x, size.width)) } },
    ) {
        val top = lineHeight / 2
        val bottom = size.height - lineHeight - 4 * u
        val slot = (size.width - left) / points.size
        fun y(v: Double) = snap(bottom - ((v / series.axis.top).coerceIn(0.0, 1.0) * (bottom - top)).toFloat(), bottom, u)

        if (selected != null && selected in points.indices) drawRoundRect(Pixel.Elevated, Offset(left + selected * slot, top), Size(slot, bottom - top), CornerRadius(minOf(slot / 2, 3 * u)))
        val hair = 1.dp.toPx().roundToInt().coerceAtLeast(1).toFloat()
        val dash = 1.5.dp.toPx().roundToInt().coerceAtLeast(1).toFloat()
        lines.forEachIndexed { i, v ->
            drawRect(Pixel.Border.copy(alpha = if (v == 0) 1f else 0.6f), Offset(left, y(v.toDouble())), Size(size.width - left, hair))
            drawText(yLabels[i], topLeft = Offset(left - 4 * u - yLabels[i].size.width, y(v.toDouble()) - yLabels[i].size.height / 2))
        }

        val bar = (floor(slot * 0.62f / u) * u).coerceIn(u, 8 * u)
        points.forEachIndexed { i, p ->
            val v = p.value ?: return@forEachIndexed
            val x = (left + i * slot + (slot - bar) / 2).roundToInt().toFloat()
            val at = y(v)
            val ink = if (i == selected) Pixel.Accent else color
            if (kind == StatKind.MOOD) {
                val side = bar.coerceAtMost(5 * u)
                block(Offset(x + (bar - side) / 2, at - side / 2), Size(side, side), ink, p.running, u)
            } else {
                // Zero is a real value: a stub, unlike the gap of a day without data.
                val h = (bottom - at).coerceAtLeast(u)
                block(Offset(x, bottom - h), Size(bar, h), ink, p.running, u)
            }
        }

        series.goal?.let { goal ->
            val at = y(goal.toDouble())
            var x = left
            while (x < size.width) {
                val w = minOf(2 * u, size.width - x)
                // A dark rim keeps the dashes visible on top of bars.
                drawRect(Pixel.Card, Offset(x - hair, at - hair), Size(w + 2 * hair, dash + 2 * hair))
                drawRect(Lavender, Offset(x, at), Size(w, dash))
                x += 4 * u
            }
        }

        val every = labelStep(xLabels.maxOf { it.size.width } + 2 * u, slot)
        for (i in points.indices step every) {
            val w = xLabels[i].size.width
            val x = (left + i * slot + (slot - w) / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
            drawText(xLabels[i], if (i == selected) Pixel.Text else Pixel.TextSoft, topLeft = Offset(x, size.height - lineHeight))
        }
    }
}

/** Keeps heights on the art-pixel grid, counted from the baseline. */
private fun snap(y: Float, base: Float, u: Float) = base - ((base - y) / u).roundToInt() * u

/** Hollow while the day is still running. */
private fun DrawScope.block(at: Offset, size: Size, color: Color, hollow: Boolean, u: Float) {
    cut(at, size, color, u)
    if (hollow && size.width > 2 * u && size.height > 2 * u) cut(at + Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u), lerp(Pixel.Card, color, 0.2f), u)
}

/** A rectangle without its two upper corner pixels, where it is big enough to lose them. */
private fun DrawScope.cut(at: Offset, size: Size, color: Color, u: Float) {
    if (size.width < 4 * u || size.height < 3 * u) return drawRect(color, at, size)
    drawRect(color, at + Offset(u, 0f), Size(size.width - 2 * u, u))
    drawRect(color, at + Offset(0f, u), Size(size.width, size.height - u))
}
