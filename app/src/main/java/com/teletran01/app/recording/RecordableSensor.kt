package com.teletran01.app.recording

import com.teletran01.app.sensors.MotionSensor
import com.teletran01.app.sensors.Readings
import com.teletran01.app.sensors.THERMAL_LEVELS
import com.teletran01.app.shared.WatchLink
import java.math.RoundingMode

/** A fix older than this is recorded as a blank cell instead of repeating an old position. */
private const val MAX_FIX_AGE_MS = 10_000

/** Likewise for sound, which is measured several times a second. */
private const val MAX_SOUND_AGE_MS = 2_000

/** The watch sends heart rate about once a second, but the battery only with each request. */
private const val MAX_HEART_AGE_MS = 15_000

/** One row for one worksheet. Values are Number, String or null (blank cell). */
data class SheetRow(
    val key: String,
    val title: String,
    val headers: List<String>,
    val values: List<Any?>,
)

/** In the order of the app's tabs, which is also the order of the worksheets. */
enum class RecordableSensor(val group: String, val label: String) {
    LOCATION("Location", "Latitude, longitude"),
    ALTITUDE("Location", "Altitude"),
    HEADING("Location", "Compass"),
    ROTATION("Motion", "Pitch and roll"),
    ACCELEROMETER("Motion", "Accelerometer"),
    GYROSCOPE("Motion", "Gyroscope"),
    GRAVITY("Motion", "Gravity"),
    LINEAR_ACCELERATION("Motion", "Linear accel."),
    LIGHT("Surroundings", "Light"),
    PROXIMITY("Surroundings", "Proximity"),
    MAGNETIC("Surroundings", "Magnetic field"),
    BLUETOOTH("Signals", "Bluetooth"),
    WIFI("Signals", "Wi-Fi"),
    CELLULAR("Signals", "Cellular"),
    SOUND("Audio", "Sound level"),
    WATCH_BATTERY("Watch", "Watch battery"),
    HEART_RATE("Watch", "Heart rate"),
    BATTERY("Device", "Battery"),
    THERMAL("Device", "Thermal status");

    fun rows(readings: Readings, nowMs: Long): List<SheetRow> {
        val fix = readings.location?.takeIf { nowMs - it.elapsedMs <= MAX_FIX_AGE_MS }
        fun row(title: String, headers: List<String>, vararg values: Any?) =
            listOf(SheetRow(name, title, headers, values.toList()))
        fun motion(sensor: MotionSensor): List<SheetRow> {
            val axes = readings.motion[sensor]?.latest
            return row(
                "Motion - ${sensor.label}", listOf("X", "Y", "Z").map { "$it (${sensor.unit})" },
                axes?.x, axes?.y, axes?.z,
            )
        }
        return when (this) {
            LOCATION -> row("Location", listOf("Latitude", "Longitude"), fix?.latitude, fix?.longitude)
            ALTITUDE -> row(
                "Altitude",
                listOf("Altitude (m)", "Measured from"),
                fix?.altitudeMeters,
                fix?.altitudeMeters?.let {
                    if (fix.altitudeIsSeaLevel) "Sea level" else "WGS84 ellipsoid"
                },
            )
            HEADING -> row(
                "Compass",
                listOf("Heading (degrees)", "North"),
                readings.heading?.degrees,
                readings.heading?.let { if (it.trueNorth) "True" else "Magnetic" },
            )
            // Pitch and roll also show on the Location tab, but are recorded only here.
            ROTATION -> row(
                "Motion - Rotation", listOf("Pitch (degrees)", "Roll (degrees)"),
                readings.tilt?.pitch, readings.tilt?.roll,
            )
            ACCELEROMETER -> motion(MotionSensor.ACCELEROMETER)
            GYROSCOPE -> motion(MotionSensor.GYROSCOPE)
            GRAVITY -> motion(MotionSensor.GRAVITY)
            LINEAR_ACCELERATION -> motion(MotionSensor.LINEAR_ACCELERATION)
            LIGHT -> row("Light", listOf("Light (lux)"), readings.light)
            PROXIMITY -> row(
                "Proximity", listOf("State", "Distance (cm)"),
                readings.proximity?.let { if (it.near) "Near" else "Clear" }, readings.proximity?.cm,
            )
            MAGNETIC -> row(
                "Magnetic field", listOf("Strength (µT)", "X (µT)", "Y (µT)", "Z (µT)"),
                readings.magnetic?.strength, readings.magnetic?.x, readings.magnetic?.y,
                readings.magnetic?.z,
            )
            BATTERY -> row(
                "Battery",
                listOf("Level (%)", "State", "Temperature (°C)", "Voltage (V)", "Current (mA)"),
                readings.battery?.percent, readings.battery?.state, readings.battery?.celsius,
                readings.battery?.volts, readings.battery?.milliamps,
            )
            WATCH_BATTERY -> {
                val watch = readings.watch.takeIf {
                    nowMs - it.elapsedMs <= WatchLink.REQUEST_LASTS_MS
                }?.data
                row(
                    "Watch - Battery", listOf("Level (%)", "Charging"), watch?.batteryPercent,
                    watch?.charging?.let { if (it) "Yes" else "No" },
                )
            }
            HEART_RATE -> {
                val watch = readings.watch.takeIf { nowMs - it.elapsedMs <= MAX_HEART_AGE_MS }?.data
                row(
                    "Watch - Heart rate", listOf("Heart rate (bpm)", "On wrist"), watch?.heartRate,
                    watch?.onWrist?.let { if (it) "Yes" else "No" },
                )
            }
            THERMAL -> row(
                "Thermal status", listOf("Level (0-6)", "Status"),
                readings.thermalLevel, readings.thermalLevel?.let(THERMAL_LEVELS::getOrNull),
            )
            WIFI -> row(
                "Wi-Fi",
                listOf("Signal (dBm)", "Network"), readings.wifi?.signalDbm, readings.wifi?.name,
            )
            CELLULAR -> row(
                "Cellular",
                listOf("Signal (dBm)", "Network"),
                readings.cellular?.signalDbm, readings.cellular?.name,
            )
            SOUND -> {
                val sound = readings.sound?.takeIf { nowMs - it.elapsedMs <= MAX_SOUND_AGE_MS }
                row(
                    "Sound",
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
