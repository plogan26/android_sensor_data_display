package com.teletran01.app.ui

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.teletran01.app.sensors.BatteryReading
import com.teletran01.app.sensors.Readings
import com.teletran01.app.sensors.THERMAL_LEVELS
import kotlin.math.roundToInt

private val ThermalTicks = THERMAL_LEVELS.mapIndexed { i, name ->
    Tick(i / 6f, name.takeIf { i % 3 == 0 })
}

@Composable
fun DeviceScreen(readings: Readings) {
    Column(Modifier.fillMaxSize()) {
        BatteryPanel(readings.battery)
        Panel {
            val level = readings.thermalLevel
            Field("Thermal status", level?.let(THERMAL_LEVELS::getOrNull) ?: "–", TitleStyle)
            Text(level?.let(::thermalNote) ?: "", style = BodyStyle)
            Meter(level?.let { it / 6f }, ThermalTicks)
        }
        TouchPanel(Modifier.weight(1f))
    }
}

@Composable
private fun BatteryPanel(battery: BatteryReading?) {
    Panel {
        Field("Battery", battery?.percent?.let { "$it%" } ?: "–", TitleStyle)
        Text(battery?.state ?: "", style = BodyStyle)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
            val celsius = battery?.celsius
            Field(
                "Temp",
                celsius?.let { "${fixed(it, 1)}°C (${(it * 1.8f + 32).roundToInt()}°F)" } ?: "–",
                BodyStyle,
            )
            Field("Volts", battery?.volts?.let { fixed(it, 2) } ?: "–", BodyStyle)
            Field("mA", battery?.milliamps?.toString() ?: "–", BodyStyle)
        }
    }
}

private fun thermalNote(level: Int) = when (level) {
    0 -> "Not overheating"
    1, 2 -> "Warm, and may slow down a little"
    3, 4 -> "Hot, and slowing down to cool off"
    else -> "Too hot, and about to turn off"
}

private data class Touch(val at: Offset, val pressure: Float, val pen: Boolean)

/** Android shows an app only the touches made on the app itself, so this is a pad to touch. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TouchPanel(modifier: Modifier) {
    var touches by remember { mutableStateOf(emptyList<Touch>()) }
    Panel(modifier) {
        Field("Touch", touchCount(touches), TitleStyle)
        val first = touches.firstOrNull()
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Field("X", first?.let { fixed(it.at.x, 0) } ?: "–", BodyStyle, Modifier.weight(1f))
            Field("Y", first?.let { fixed(it.at.y, 0) } ?: "–", BodyStyle, Modifier.weight(1f))
            Field("Pressure", first?.let { fixed(it.pressure, 2) } ?: "–", BodyStyle, Modifier.weight(1.4f))
        }
        Box(
            Modifier.fillMaxSize().padding(top = 6.dp).clipToBounds().background(Selected)
                .testTag("touch pad")
                .pointerInteropFilter { event ->
                    touches = touchesIn(event)
                    true
                },
            contentAlignment = Alignment.Center,
        ) {
            if (touches.isEmpty()) Text("Touch here with fingers or the S Pen", style = BodyStyle)
            Canvas(Modifier.fillMaxSize()) {
                touches.forEach {
                    if (it.pen) {
                        drawCircle(Accent, (4 + 16 * it.pressure).dp.toPx(), it.at)
                    } else {
                        drawCircle(Accent, 34.dp.toPx(), it.at, style = Stroke(3.dp.toPx()))
                    }
                }
            }
        }
    }
}

private fun touchCount(touches: List<Touch>) = when {
    touches.isEmpty() -> "None"
    touches.any { it.pen } -> "S Pen"
    touches.size == 1 -> "1 finger"
    else -> "${touches.size} fingers"
}

private fun touchesIn(event: MotionEvent): List<Touch> {
    val lifted = when (event.actionMasked) {
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return emptyList()
        MotionEvent.ACTION_POINTER_UP -> event.actionIndex
        else -> -1
    }
    return (0 until event.pointerCount).filter { it != lifted }.map {
        Touch(
            Offset(event.getX(it), event.getY(it)), event.getPressure(it),
            pen = event.getToolType(it) == MotionEvent.TOOL_TYPE_STYLUS,
        )
    }
}
