package com.teletran01.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletran01.app.sensors.Readings
import kotlin.math.log10

private val BigStyle = TitleStyle.copy(fontSize = 40.sp, color = ValueColor)
private const val MAX_FIELD = 200f

// Light spans moonlight to full sun, so each labeled step is ten times the last.
private val LightTicks = listOf("1", "10", "100", "1k", "10k", "100k")
    .mapIndexed { i, label -> Tick(i / 5f, label) }
private val FieldTicks = (0..200 step 10).map { Tick(it / MAX_FIELD, if (it % 50 == 0) "$it" else null) }

@Composable
fun SurroundingsScreen(readings: Readings) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Panel {
            val lux = readings.light
            Text("Light:", style = TitleStyle)
            Text(lux?.let { "${fixed(it, 0)} lux" } ?: "– lux", style = BigStyle)
            Text(lux?.let(::brightness) ?: "Waiting for the sensor", style = BodyStyle)
            Meter(lux?.let { log10(it.coerceAtLeast(1f)) / 5 }, LightTicks)
        }
        Panel {
            val proximity = readings.proximity
            Text("Proximity:", style = TitleStyle)
            Text(proximity?.let { if (it.near) "Near" else "Clear" } ?: "–", style = BigStyle)
            val note = proximity?.let {
                if (it.near) "Something is close to the top of the screen"
                else "Nothing close to the top of the screen"
            }
            Text(note ?: "Waiting for the sensor", style = BodyStyle)
        }
        Panel {
            val field = readings.magnetic
            Text("Magnetic field:", style = TitleStyle)
            Text(field?.let { "${fixed(it.strength, 0)} µT" } ?: "– µT", style = BigStyle)
            val note = field?.let {
                when {
                    it.strength < 20 -> "Weaker than Earth's field"
                    it.strength <= 70 -> "About Earth's normal field"
                    else -> "Magnet or metal nearby, so the compass may be off"
                }
            }
            Text(note ?: "Waiting for the sensor", style = BodyStyle)
            Meter(field?.let { it.strength / MAX_FIELD }, FieldTicks)
            AxisValues(field, 0, Modifier.padding(top = 4.dp), swatches = false)
        }
    }
}

fun brightness(lux: Float) = when {
    lux < 1 -> "Dark"
    lux < 50 -> "Dim, like a room at night"
    lux < 300 -> "Like a living room"
    lux < 1_000 -> "Like a bright office"
    lux < 10_000 -> "Like an overcast day"
    lux < 30_000 -> "Like daylight in the shade"
    else -> "Direct sunlight"
}
