package com.teletran01.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletran01.app.sensors.Axes
import com.teletran01.app.sensors.MotionSource
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

val Grid = Color(0xFF333333)
val AxisStyle = BodyStyle.copy(fontSize = 12.sp)

/** Checked for contrast on black and for color blindness. */
private val AxisColors = listOf(Color(0xFF338CED), Color(0xFFE76624), Color(0xFF00A888))

/** [at] runs from 0 to 1. Ticks without a label are short. */
class Tick(val at: Float, val label: String? = null)

/** A scale with a red pointer, like the compass. */
@Composable
fun Meter(value: Float?, ticks: List<Tick>, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 16)
    Canvas(modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp)) {
        val inset = 12.dp.toPx()
        val width = size.width - 2 * inset
        val top = 12.dp.toPx()
        for (tick in ticks) {
            val x = inset + width * tick.at
            val major = tick.label != null
            drawLine(
                if (major) Color.White else Line, Offset(x, top),
                Offset(x, top + (if (major) 12.dp else 7.dp).toPx()),
                (if (major) 2.dp else 1.dp).toPx(),
            )
            tick.label?.let { label(measurer, it, x, top + 14.dp.toPx()) }
        }
        if (value == null) return@Canvas
        val x = inset + width * value.coerceIn(0f, 1f)
        val half = 6.dp.toPx()
        drawPath(
            Path().apply {
                moveTo(x, top - 1.dp.toPx())
                lineTo(x - half, 0f)
                lineTo(x + half, 0f)
                close()
            },
            Accent,
        )
    }
}

/** Centered on [centerX], but kept inside the drawing. */
fun DrawScope.label(measurer: TextMeasurer, text: String, centerX: Float, top: Float) {
    val layout = measurer.measure(text, AxisStyle)
    val left = (centerX - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
    drawText(layout, topLeft = Offset(left, top))
}

/** The three values, each beside the color of its line in [AxisGraph]. */
@Composable
fun AxisValues(
    axes: Axes?, decimals: Int, modifier: Modifier = Modifier, swatches: Boolean = true,
) {
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        listOf("X" to axes?.x, "Y" to axes?.y, "Z" to axes?.z).forEachIndexed { i, (name, value) ->
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (swatches) {
                    Box(Modifier.padding(end = 6.dp).size(10.dp).background(AxisColors[i]))
                }
                Field(name, value?.let { fixed(it, decimals) } ?: "–", BodyStyle)
            }
        }
    }
}

/** The last ten seconds of a three-axis sensor. The scale widens to fit. */
@Composable
fun AxisGraph(name: String, values: List<Axes>) {
    val measurer = rememberTextMeasurer(cacheSize = 16)
    Canvas(
        Modifier.fillMaxWidth().height(76.dp)
            .semantics { contentDescription = "Graph of $name over the last 10 seconds" },
    ) {
        val left = 34.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - top
        val middle = size.height / 2
        val range = niceRange(values.maxOfOrNull { maxOf(abs(it.x), abs(it.y), abs(it.z)) } ?: 0f)
        listOf(range to top, 0 to middle, -range to bottom).forEach { (value, y) ->
            drawLine(if (value == 0) Line else Grid, Offset(left, y), Offset(size.width, y), 1.dp.toPx())
            val text = measurer.measure("$value", AxisStyle)
            drawText(
                text,
                topLeft = Offset(left - 6.dp.toPx() - text.size.width, y - text.size.height / 2f),
            )
        }
        val step = (size.width - left) / (MotionSource.HISTORY_SIZE - 1)
        listOf(Axes::x, Axes::y, Axes::z).forEachIndexed { i, axis ->
            val path = Path()
            values.forEachIndexed { n, axes ->
                val x = size.width - (values.lastIndex - n) * step
                val y = middle - (middle - top) * axis(axes) / range
                if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, AxisColors[i], style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

/** The next of 2, 5, 10, 20, 50, 100... that holds [largest]. */
fun niceRange(largest: Float): Int = generateSequence(0) { it + 1 }
    .map { (listOf(2.0, 5.0, 10.0)[it % 3] * 10.0.pow(it / 3)).roundToInt() }
    .first { it >= largest || it >= 1_000_000 }

/** Rounds without ever printing "-0". */
fun fixed(value: Float, decimals: Int): String {
    val scale = 10f.pow(decimals)
    val rounded = (value * scale).roundToInt() / scale
    return "%.${decimals}f".format(if (rounded == 0f) 0f else rounded)
}
