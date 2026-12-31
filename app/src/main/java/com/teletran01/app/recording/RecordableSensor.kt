package com.teletran01.app.recording

import com.teletran01.app.sensors.Readings
import java.math.RoundingMode

/** A fix older than this is recorded as a blank cell instead of repeating an old position. */
private const val MAX_FIX_AGE_MS = 10_000

/** Likewise for sound, which is measured several times a second. */
private const val MAX_SOUND_AGE_MS = 2_000

/** One row for one worksheet. Values are Number, String or null (blank cell). */
data class SheetRow(
    val key: String,
    val title: String,
    val headers: List<String>,
    val values: List<Any?>,
)

enum class RecordableSensor(val label: String, val detail: String) {
    LOCATION("Location", "Latitude and longitude"),
    ALTITUDE("Altitude", "Meters"),
    HEADING("Compass", "Heading in degrees"),
    BLUETOOTH("Bluetooth", "One worksheet per connected device"),
    WIFI("Wi-Fi", "Signal strength and network"),
    CELLULAR("Cellular", "Signal strength and network"),
    SOUND("Sound", "Level in dBA and strongest tone");

    fun rows(readings: Readings, nowMs: Long): List<SheetRow> {
        val fix = readings.location?.takeIf { nowMs - it.elapsedMs <= MAX_FIX_AGE_MS }
        fun row(headers: List<String>, vararg values: Any?) =
            listOf(SheetRow(name, label, headers, values.toList()))
        return when (this) {
            LOCATION -> row(listOf("Latitude", "Longitude"), fix?.latitude, fix?.longitude)
            ALTITUDE -> row(
                listOf("Altitude (m)", "Measured from"),
                fix?.altitudeMeters,
                fix?.altitudeMeters?.let {
                    if (fix.altitudeIsSeaLevel) "Sea level" else "WGS84 ellipsoid"
                },
            )
            HEADING -> row(
                listOf("Heading (degrees)", "North"),
                readings.heading?.degrees,
                readings.heading?.let { if (it.trueNorth) "True" else "Magnetic" },
            )
            WIFI -> row(
                listOf("Signal (dBm)", "Network"), readings.wifi?.signalDbm, readings.wifi?.name,
            )
            CELLULAR -> row(
                listOf("Signal (dBm)", "Network"),
                readings.cellular?.signalDbm, readings.cellular?.name,
            )
            SOUND -> {
                val sound = readings.sound?.takeIf { nowMs - it.elapsedMs <= MAX_SOUND_AGE_MS }
                row(
                    listOf("Level (dBA)", "Strongest tone (Hz)"),
                    sound?.level?.let(::oneDecimal), sound?.toneHz?.let(::oneDecimal),
                )
            }
            BLUETOOTH -> readings.bluetooth.map {
                SheetRow(
                    key = "$name ${it.address}",
                    title = "BT ${it.name}",
                    headers = listOf("Signal (dBm)", "Battery (%)"),
                    values = listOf(it.signalDbm, it.batteryPercent),
                )
            }
        }
    }
}

private fun oneDecimal(value: Float) = value.toBigDecimal().setScale(1, RoundingMode.HALF_UP)
