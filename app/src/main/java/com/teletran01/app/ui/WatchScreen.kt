package com.teletran01.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletran01.app.sensors.WatchReading
import com.teletran01.app.sensors.WatchStatus

private const val MIN_BPM = 40
private const val MAX_BPM = 200
private val HeartTicks = (MIN_BPM..MAX_BPM step 10).map {
    Tick((it - MIN_BPM) / (MAX_BPM - MIN_BPM).toFloat(), if (it % 40 == 0) "$it" else null)
}

@Composable
fun WatchScreen(watch: WatchReading, accept: Boolean, onAccept: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Panel {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(accept, role = Role.Switch, onValueChange = onAccept),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Accept watch data", Modifier.weight(1f), style = TitleStyle)
                Switch(
                    accept, null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black, checkedTrackColor = ValueColor,
                        uncheckedThumbColor = Line, uncheckedTrackColor = Color.Black,
                        uncheckedBorderColor = Line,
                    ),
                )
            }
            Text(statusText(watch), style = BodyStyle)
        }
        if (!accept) return@Column
        val data = watch.data
        Panel {
            Field("Battery", data.batteryPercent?.let { "$it%" } ?: "–", TitleStyle)
            val note = data.charging?.let { if (it) "Charging" else "On battery" }
            Text(note ?: "Waiting for the watch", style = BodyStyle)
            Meter(data.batteryPercent?.let { it / 100f }, BatteryTicks)
        }
        Panel {
            Text("Heart rate:", style = TitleStyle)
            Text(
                data.heartRate?.let { "$it bpm" } ?: "– bpm",
                style = TitleStyle.copy(fontSize = 40.sp, color = ValueColor),
            )
            val note = when {
                watch.status != WatchStatus.CONNECTED -> "Waiting for the watch"
                !data.measuring -> "Open the app on your watch and tap Start"
                data.onWrist == false -> "The watch is off your wrist"
                data.heartRate == null -> "Measuring…"
                else -> "Live from your watch"
            }
            Text(note, style = BodyStyle)
            Meter(
                data.heartRate?.let { (it - MIN_BPM) / (MAX_BPM - MIN_BPM).toFloat() }, HeartTicks,
            )
        }
    }
}

private val BatteryTicks = (0..100 step 5).map { Tick(it / 100f, if (it % 25 == 0) "$it" else null) }

fun statusText(watch: WatchReading): String {
    val name = watch.name ?: "your watch"
    return when (watch.status) {
        WatchStatus.OFF -> "Off. Nothing is requested from your watch."
        WatchStatus.SEARCHING -> "Looking for your watch…"
        WatchStatus.NO_WATCH -> "No watch is connected to this phone"
        WatchStatus.NO_WATCH_APP -> "Connected to $name, but this app isn't installed on it"
        WatchStatus.WAITING -> "Waiting for $name to answer…"
        WatchStatus.CONNECTED -> "Receiving from $name"
        WatchStatus.UNAVAILABLE -> "Can't reach Wear OS on this phone. Trying again soon."
    }
}
