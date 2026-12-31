package com.teletran01.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.sqrt

/** Along the phone: x to the right edge, y to the top edge, z out of the screen. */
data class Axes(val x: Float, val y: Float, val z: Float) {
    val strength get() = sqrt(x * x + y * y + z * z)
}

enum class MotionSensor(val label: String, val unit: String, val type: Int, val scale: Float = 1f) {
    ACCELEROMETER("Accelerometer", "m/s²", Sensor.TYPE_ACCELEROMETER),
    // Android reports radians.
    GYROSCOPE("Gyroscope", "°/s", Sensor.TYPE_GYROSCOPE, (180 / PI).toFloat()),
    GRAVITY("Gravity", "m/s²", Sensor.TYPE_GRAVITY),
    LINEAR_ACCELERATION("Linear acceleration", "m/s²", Sensor.TYPE_LINEAR_ACCELERATION),
}

/** The latest value is last. Never empty. */
data class AxisHistory(val values: List<Axes>) {
    val latest get() = values.last()
}

/**
 * How far the top and right edges lean from horizontal, from -90 to 90 degrees. Unlike the angles
 * from SensorManager.getOrientation, neither one jumps when the phone is held upright.
 */
data class Tilt(
    /** Positive with the top edge raised: 0 flat, 90 upright. */
    val pitch: Float,
    /** Positive with the right edge lowered: 0 level, 90 on its right side. */
    val roll: Float,
)

/** [rotation] is a 3x3 matrix from SensorManager. Its last row is "up" as seen by the phone. */
fun tiltFrom(rotation: FloatArray): Tilt {
    fun degrees(sine: Float) = Math.toDegrees(asin(sine.coerceIn(-1f, 1f).toDouble())).toFloat()
    return Tilt(pitch = degrees(rotation[7]), roll = degrees(-rotation[6]))
}

class MotionSource(
    context: Context,
    private val onReading: (Map<MotionSensor, AxisHistory>) -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val latest = mutableMapOf<MotionSensor, Axes>()
    private val history = mutableMapOf<MotionSensor, ArrayDeque<Axes>>()
    private var publishedNanos = 0L

    fun start() = MotionSensor.entries.forEach { sensor ->
        manager.getDefaultSensor(sensor.type)?.let {
            manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        manager.unregisterListener(this)
        latest.clear()
        history.clear()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val sensor = MotionSensor.entries.first { it.type == event.sensor.type }
        val (x, y, z) = event.values.map { it * sensor.scale }
        latest[sensor] = Axes(x, y, z)
        // Four sensors report separately. Publish them together, at an even rate for the graphs.
        if (event.timestamp - publishedNanos < 1_000_000_000L / PER_SECOND) return
        publishedNanos = event.timestamp
        latest.forEach { (key, axes) ->
            val values = history.getOrPut(key) { ArrayDeque() }
            values.addLast(axes)
            if (values.size > HISTORY_SIZE) values.removeFirst()
        }
        onReading(history.mapValues { AxisHistory(it.value.toList()) })
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        const val PER_SECOND = 10
        const val HISTORY_SIZE = 10 * PER_SECOND
    }
}
