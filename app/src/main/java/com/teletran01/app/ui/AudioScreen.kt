package com.teletran01.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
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
import com.teletran01.app.sensors.OCTAVE_BANDS
import com.teletran01.app.sensors.SoundAnalyzer
import com.teletran01.app.sensors.SoundReading
import kotlin.math.log2
import kotlin.math.roundToInt

private val Grid = Color(0xFF333333)
private val Mark = Color(0xFFC8C8C8)
private val AxisStyle = BodyStyle.copy(fontSize = 12.sp)
private const val MIN_DB = 20f
private const val MAX_DB = 120f

@Composable
fun AudioScreen(sound: SoundReading?, access: Access) {
    val measurer = rememberTextMeasurer(cacheSize = 40)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Panel {
            Text("Sound level:", style = TitleStyle)
            if (!access.granted) {
                BoxButton("Allow microphone access", access.request, Modifier.padding(vertical = 12.dp))
                Text("Sound is measured, never saved.", style = BodyStyle)
            } else {
                Text(
                    sound?.let { "${it.level.roundToInt()} dBA" } ?: "– dBA",
                    style = TitleStyle.copy(fontSize = 52.sp, color = ValueColor),
                )
                Text(sound?.let { loudness(it.level) } ?: "Waiting for the microphone", style = BodyStyle)
                Canvas(Modifier.fillMaxWidth().padding(top = 8.dp).height(44.dp)) {
                    meter(measurer, sound?.level)
                }
            }
        }
        Panel {
            Text("Since listening began:", style = HeadingStyle)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Field("Low", db(sound?.quietest), BodyStyle)
                Field("Average", db(sound?.average), BodyStyle)
                Field("High", db(sound?.loudest), BodyStyle)
            }
        }
        Panel {
            Text("Last 60 seconds (dBA):", style = HeadingStyle)
            Canvas(
                Modifier.fillMaxWidth().padding(top = 8.dp).height(130.dp).semantics {
                    contentDescription = "Graph of sound level over the last 60 seconds"
                },
            ) { history(measurer, sound?.history.orEmpty()) }
        }
        Panel {
            Text("Frequencies (dBA):", style = HeadingStyle)
            Field(
                "Strongest tone", sound?.let { it.toneHz?.let(::toneText) ?: "No clear tone" } ?: "–",
                BodyStyle,
            )
            Canvas(
                Modifier.fillMaxWidth().padding(top = 8.dp).height(150.dp).semantics {
                    contentDescription = sound?.let {
                        val band = it.bands.indices.maxBy { i -> it.bands[i] }
                        "Graph of sound by frequency, strongest around ${bandLabel(band)} hertz"
                    } ?: "Graph of sound by frequency"
                },
            ) { bands(measurer, sound?.bands) }
        }
    }
}

private fun db(level: Float?) = level?.let { "${it.roundToInt()} dBA" } ?: "–"

fun loudness(level: Float) = when {
    level < 30 -> "Very quiet, like a whisper"
    level < 50 -> "Quiet, like a library"
    level < 65 -> "Moderate, like conversation"
    level < 75 -> "Loud, like a busy restaurant"
    level < 85 -> "Very loud, like heavy traffic"
    else -> "Can harm hearing over time"
}

private val Notes = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** The frequency and the nearest musical note, for example "440 Hz (A4)". */
fun toneText(hz: Float): String {
    val midi = (69 + 12 * log2(hz / 440f)).roundToInt()
    return "${hz.roundToInt()} Hz (${Notes[midi.mod(12)]}${midi.floorDiv(12) - 1})"
}

private fun bandLabel(index: Int): String {
    val hz = OCTAVE_BANDS[index].toInt()
    return if (hz >= 1000) "${hz / 1000}k" else "$hz"
}

private fun fraction(level: Float) = ((level - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)

/** A scale with a red pointer, like the compass. */
private fun DrawScope.meter(measurer: TextMeasurer, level: Float?) {
    val inset = 12.dp.toPx()
    val width = size.width - 2 * inset
    val top = 12.dp.toPx()
    for (db in 20..120 step 5) {
        val x = inset + width * fraction(db.toFloat())
        val major = db % 20 == 0
        drawLine(
            if (major) Color.White else Line, Offset(x, top),
            Offset(x, top + (if (major) 12.dp else 7.dp).toPx()), (if (major) 2.dp else 1.dp).toPx(),
        )
        if (major) label(measurer, "$db", x, top + 14.dp.toPx())
    }
    if (level == null) return
    val x = inset + width * fraction(level)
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

private fun DrawScope.history(measurer: TextMeasurer, levels: List<Float>) {
    val plot = plotArea(measurer)
    label(measurer, "60 s ago", plot.left + 24.dp.toPx(), plot.bottom + 3.dp.toPx())
    label(measurer, "Now", plot.right - 14.dp.toPx(), plot.bottom + 3.dp.toPx())
    if (levels.isEmpty()) return
    val step = plot.width / (SoundAnalyzer.HISTORY_SIZE - 1)
    fun point(i: Int) = Offset(
        plot.right - (levels.lastIndex - i) * step, plot.bottom - plot.height * fraction(levels[i]),
    )
    val path = Path()
    levels.indices.forEach { i ->
        val p = point(i)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, Mark, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
    drawCircle(Color.Black, 6.dp.toPx(), point(levels.lastIndex))
    drawCircle(Accent, 4.dp.toPx(), point(levels.lastIndex))
}

private fun DrawScope.bands(measurer: TextMeasurer, levels: List<Float>?) {
    val plot = plotArea(measurer)
    val slot = plot.width / OCTAVE_BANDS.size
    val bar = minOf(slot - 2.dp.toPx(), 20.dp.toPx())
    OCTAVE_BANDS.indices.forEach { i ->
        val x = plot.left + slot * (i + 0.5f)
        label(measurer, bandLabel(i), x, plot.bottom + 3.dp.toPx())
        val height = levels?.let { plot.height * fraction(it[i]) } ?: 0f
        if (height > 0f) {
            val round = CornerRadius(minOf(4.dp.toPx(), height))
            val shape = Rect(Offset(x - bar / 2, plot.bottom - height), Size(bar, height))
            drawPath(
                Path().apply { addRoundRect(RoundRect(shape, topLeft = round, topRight = round)) },
                Mark,
            )
        }
    }
}

/** Draws the level axis and grid shared by both graphs, and returns the space left for data. */
private fun DrawScope.plotArea(measurer: TextMeasurer): Rect {
    val plot = Rect(30.dp.toPx(), 8.dp.toPx(), size.width - 6.dp.toPx(), size.height - 20.dp.toPx())
    for (db in 20..120 step 20) {
        val y = plot.bottom - plot.height * fraction(db.toFloat())
        drawLine(if (db == 20) Line else Grid, Offset(plot.left, y), Offset(plot.right, y), 1.dp.toPx())
        if (db % 40 == 0) {
            val text = measurer.measure("$db", AxisStyle)
            drawText(
                text,
                topLeft = Offset(plot.left - 6.dp.toPx() - text.size.width, y - text.size.height / 2f),
            )
        }
    }
    return plot
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, centerX: Float, top: Float) {
    val layout = measurer.measure(text, AxisStyle)
    drawText(layout, topLeft = Offset(centerX - layout.size.width / 2f, top))
}
