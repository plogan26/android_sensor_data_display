package com.teletran01.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.teletran01.app.sensors.LocationReading
import com.teletran01.app.sensors.Readings
import kotlin.math.roundToInt

@Composable
fun LocationScreen(readings: Readings, access: Access, mapState: MapState) {
    val fix = readings.location
    val waiting = if (access.granted) "Waiting for GPS" else "No access"
    Column(Modifier.fillMaxSize()) {
        Panel {
            Field("Longitude", fix?.let { "%.6f°".format(it.longitude) } ?: waiting, TitleStyle)
            Field("Latitude", fix?.let { "%.6f°".format(it.latitude) } ?: waiting, TitleStyle)
        }
        Box(Modifier.fillMaxWidth().height(206.dp)) {
            LocationMap(fix, mapState)
            if (!access.granted) {
                BoxButton("Allow location access", access.request, Modifier.align(Alignment.Center))
            }
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).border(2.dp, Line).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Compass(readings.heading)
        }
        Panel {
            Field("Altitude", fix?.let(::altitudeText) ?: waiting, TitleStyle)
            val note = when {
                fix?.altitudeMeters == null -> ""
                fix.altitudeIsSeaLevel -> "Above sea level"
                else -> "Above the GPS reference ellipsoid, not sea level"
            }
            Text(note, style = BodyStyle)
        }
    }
}

private fun altitudeText(fix: LocationReading): String {
    val meters = fix.altitudeMeters ?: return "Not reported"
    return "${meters.roundToInt()} m (${(meters * 3.28084).roundToInt()} ft)"
}
