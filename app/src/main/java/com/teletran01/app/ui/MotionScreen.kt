package com.teletran01.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teletran01.app.sensors.MotionSensor
import com.teletran01.app.sensors.Readings
import com.teletran01.app.sensors.Tilt
import kotlin.math.abs
import kotlin.math.hypot

@Composable
fun MotionScreen(readings: Readings) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rotation:", style = TitleStyle)
                    val tilt = readings.tilt
                    Field("Pitch", tilt?.let { "${fixed(it.pitch, 1)}°" } ?: "–", HeadingStyle)
                    Text(tilt?.let { lean(it.pitch, "Top", "Bottom") } ?: "", style = BodyStyle)
                    Field("Roll", tilt?.let { "${fixed(it.roll, 1)}°" } ?: "–", HeadingStyle)
                    Text(tilt?.let { lean(it.roll, "Left", "Right") } ?: "", style = BodyStyle)
                }
                BubbleLevel(readings.tilt)
            }
        }
        MotionSensor.entries.forEach { sensor ->
            val history = readings.motion[sensor]
            Panel {
                Text("${sensor.label} (${sensor.unit}):", style = HeadingStyle)
                AxisValues(
                    history?.latest, if (sensor == MotionSensor.GYROSCOPE) 0 else 1,
                    Modifier.padding(vertical = 2.dp),
                )
                AxisGraph(sensor.label, history?.values.orEmpty())
            }
        }
    }
}

private fun lean(degrees: Float, ifPositive: String, ifNegative: String) = when {
    abs(degrees) < 1 -> "Level"
    degrees > 0 -> "$ifPositive edge raised"
    else -> "$ifNegative edge raised"
}

/** The bubble floats toward the raised edge and reaches the rim at 45 degrees. */
@Composable
private fun BubbleLevel(tilt: Tilt?) {
    Canvas(
        Modifier.padding(8.dp).size(128.dp).semantics { contentDescription = "Bubble level" },
    ) {
        val r = size.width / 2 - 2.dp.toPx()
        drawCircle(Selected, r)
        drawCircle(Line, r, style = Stroke(2.dp.toPx()))
        drawCircle(Line, 14.dp.toPx(), style = Stroke(1.dp.toPx()))
        drawLine(Line, center - Offset(r, 0f), center + Offset(r, 0f), 1.dp.toPx())
        drawLine(Line, center - Offset(0f, r), center + Offset(0f, r), 1.dp.toPx())
        if (tilt == null) return@Canvas
        val offset = Offset(-tilt.roll, -tilt.pitch) / 45f
        val distance = hypot(offset.x, offset.y).coerceAtLeast(1f)
        val bubble = 10.dp.toPx()
        drawCircle(Accent, bubble, center + offset / distance * (r - bubble))
    }
}
