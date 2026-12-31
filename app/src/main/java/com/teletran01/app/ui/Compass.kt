package com.teletran01.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.teletran01.app.sensors.HeadingReading
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

/** The dial turns so that the direction the phone faces sits under the red pointer. */
@Composable
fun Compass(heading: HeadingReading?, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 24)
    Box(
        modifier.aspectRatio(1f).background(Color(0xFF1C1C1C), RoundedCornerShape(15)),
        contentAlignment = Alignment.Center,
    ) {
        val degrees = heading?.degrees ?: 0f
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = -degrees }) { dial(measurer) }
        Canvas(Modifier.fillMaxSize()) { pointerAndHub() }
        Text(
            heading?.let(::headingText) ?: "No\ncompass",
            style = TextStyle(
                color = Color.White, fontSize = 15.sp, lineHeight = 17.sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

fun headingText(heading: HeadingReading): String {
    val degrees = heading.degrees.roundToInt() % 360
    val point = Points[(heading.degrees / 45f).roundToInt() % 8]
    return "$degrees° $point\n${if (heading.trueNorth) "true" else "magnetic"}"
}

private fun DrawScope.dial(measurer: TextMeasurer) {
    val r = size.width / 2
    for (angle in 0 until 360 step 10) {
        val major = angle % 30 == 0
        rotate(angle.toFloat()) {
            drawLine(
                Color.White,
                Offset(center.x, center.y - r * 0.73f),
                Offset(center.x, center.y - r * if (major) 0.62f else 0.66f),
                strokeWidth = r * if (major) 0.016f else 0.008f,
            )
        }
        if (major) label(measurer, "$angle", angle, r * 0.86f, Color.White, r * 0.085f)
    }
    listOf("N", "E", "S", "W").forEachIndexed { i, point ->
        label(measurer, point, i * 90, r * 0.46f, if (i == 0) Accent else Color.White, r * 0.16f)
    }
}

private fun DrawScope.label(
    measurer: TextMeasurer, text: String, angle: Int, distance: Float, color: Color, px: Float,
) {
    val style = TextStyle(color = color, fontSize = px.toSp(), fontWeight = FontWeight.Bold)
    val layout = measurer.measure(text, style)
    val radians = Math.toRadians(angle.toDouble())
    val at = Offset(
        center.x + distance * sin(radians).toFloat(),
        center.y - distance * cos(radians).toFloat(),
    )
    rotate(angle.toFloat(), at) {
        drawText(layout, topLeft = at - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }
}

private fun DrawScope.pointerAndHub() {
    val r = size.width / 2
    val tip = center.y - r * 0.80f
    drawPath(
        Path().apply {
            moveTo(center.x, tip)
            lineTo(center.x + r * 0.04f, tip + r * 0.07f)
            lineTo(center.x - r * 0.04f, tip + r * 0.07f)
            close()
        },
        Accent,
    )
    drawCircle(Color(0xFF2B2B2B), r * 0.25f)
    drawCircle(Color(0xFF666666), r * 0.25f, style = Stroke(r * 0.006f))
}
