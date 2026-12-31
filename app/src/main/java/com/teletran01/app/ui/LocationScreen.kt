package com.teletran01.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.teletran01.app.sensors.LocationReading
import com.teletran01.app.sensors.Readings
import kotlin.math.roundToInt

@Composable
fun LocationScreen(
    readings: Readings,
    access: Access,
    mapState: MapState,
    mapKey: String,
    onMapKey: (String) -> Unit,
) {
    var editingKey by rememberSaveable { mutableStateOf(false) }
    val fix = readings.location
    val waiting = if (access.granted) "Waiting for GPS" else "No access"
    Column(Modifier.fillMaxSize()) {
        Panel {
            Field("Longitude", fix?.let { "%.6f°".format(it.longitude) } ?: waiting, TitleStyle)
            Field("Latitude", fix?.let { "%.6f°".format(it.latitude) } ?: waiting, TitleStyle)
        }
        Box(Modifier.fillMaxWidth().height(180.dp)) {
            if (editingKey) {
                MapKeyForm(
                    current = mapKey,
                    onSave = {
                        onMapKey(it)
                        editingKey = false
                    },
                    onCancel = { editingKey = false },
                )
            } else if (mapKey.isNotEmpty()) {
                key(mapKey) { LocationMap(fix, mapState, mapKey) }
                BoxButton(
                    "Map key", { editingKey = true }, Modifier.align(Alignment.TopStart).padding(8.dp),
                )
            } else if (access.granted) {
                Column(
                    Modifier.align(Alignment.Center),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterHorizontally,
                ) {
                    Text("The map needs a free CARTO key", style = BodyStyle)
                    BoxButton("Enter map key", { editingKey = true })
                }
            }
            if (!access.granted && !editingKey) {
                BoxButton("Allow location access", access.request, Modifier.align(Alignment.Center))
            }
        }
        Panel(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth()) {
                val tilt = readings.tilt
                Field(
                    "Pitch", tilt?.let { "${fixed(it.pitch, 0)}°" } ?: "–", HeadingStyle,
                    Modifier.weight(1f),
                )
                Field(
                    "Roll", tilt?.let { "${fixed(it.roll, 0)}°" } ?: "–", HeadingStyle,
                    Modifier.weight(1f),
                )
            }
            Box(Modifier.fillMaxSize().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Compass(readings.heading)
            }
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

/** Shown in place of the map while the key is being entered. */
@Composable
private fun MapKeyForm(current: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(current) }
    Panel(Modifier.fillMaxSize()) {
        Text("Paste your key from carto.com/basemaps/apikey", style = BodyStyle)
        Text("It is stored only on this phone.", style = BodyStyle)
        BasicTextField(
            text,
            { text = it },
            Modifier.fillMaxWidth().padding(vertical = 10.dp).border(2.dp, Line).padding(10.dp)
                .semantics { contentDescription = "CARTO map key" },
            textStyle = HeadingStyle.copy(color = ValueColor),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
            ),
            singleLine = true,
            cursorBrush = SolidColor(ValueColor),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxButton("Save", { onSave(text) }, Modifier.weight(1f))
            BoxButton("Cancel", onCancel, Modifier.weight(1f))
        }
    }
}

private fun altitudeText(fix: LocationReading): String {
    val meters = fix.altitudeMeters ?: return "Not reported"
    return "${meters.roundToInt()} m (${(meters * 3.28084).roundToInt()} ft)"
}
