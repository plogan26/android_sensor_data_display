package com.teletran01.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.teletran01.app.sensors.BluetoothReading
import com.teletran01.app.sensors.NetworkReading
import com.teletran01.app.sensors.Readings
import kotlinx.coroutines.delay

private val PanelHeight = Modifier.heightIn(min = 136.dp)

@Composable
fun SignalsScreen(readings: Readings, bluetoothAccess: Access) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Panel(PanelHeight) {
            Text("Bluetooth:", style = TitleStyle)
            Text("Connected devices:", Modifier.padding(top = 6.dp), style = HeadingStyle)
            if (!bluetoothAccess.granted) {
                BoxButton(
                    "Allow Bluetooth access", bluetoothAccess.request, Modifier.padding(top = 8.dp),
                )
            } else if (readings.bluetooth.isEmpty()) {
                Text("None", style = BodyStyle.copy(color = ValueColor))
            }
            readings.bluetooth.forEach {
                Text(deviceText(it), style = BodyStyle.copy(color = ValueColor))
            }
        }
        NetworkPanel("Wi-Fi", readings.wifi, "Name hidden (needs location access)")
        NetworkPanel("Cellular", readings.cellular, "Unknown")
    }
}

fun deviceText(device: BluetoothReading): String {
    val battery = device.batteryPercent?.let { "$it%" } ?: "battery n/a"
    val signal = device.signalDbm?.let { "$it dBm" } ?: "signal n/a"
    return "${device.name} ($battery / $signal)"
}

@Composable
private fun NetworkPanel(title: String, network: NetworkReading?, unnamed: String) {
    val now by produceState(SystemClock.elapsedRealtime()) {
        while (true) {
            value = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    Panel(PanelHeight) {
        Text("$title:", style = TitleStyle)
        val name = if (network == null) "Not connected" else network.name ?: unnamed
        Field("Network", name, HeadingStyle, Modifier.padding(top = 6.dp))
        val signal = network?.let { it.signalDbm?.let { dbm -> "$dbm dBm" } ?: "Not reported" }
        Field("Signal strength", signal ?: "–", BodyStyle)
        Field("Connection time", network?.let { connectionText(it, now) } ?: "–", BodyStyle)
    }
}

/** Android does not say when a connection began, so one already up is only known to be "at least". */
fun connectionText(network: NetworkReading, nowMs: Long): String {
    val time = formatDuration((nowMs - network.connectedSinceMs).coerceAtLeast(0))
    return if (network.sawConnect) time else "at least $time"
}
