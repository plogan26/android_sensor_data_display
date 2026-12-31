package com.teletran01.app.sensors

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/** Compass heading and tilt from the fused accelerometer, gyroscope and magnetometer. */
class CompassSource(
    context: Context,
    private val location: () -> LocationReading?,
    private val onReading: (HeadingReading, Tilt) -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val rotation = FloatArray(9)
    private val upright = FloatArray(9)
    private val angles = FloatArray(3)

    fun start() {
        val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotation, event.values)
        // Held upright, the direction that matters is out of the back, not out of the top edge.
        if (abs(rotation[8]) < 0.5f) {
            SensorManager.remapCoordinateSystem(
                rotation, SensorManager.AXIS_X, SensorManager.AXIS_Z, upright,
            )
            SensorManager.getOrientation(upright, angles)
        } else {
            SensorManager.getOrientation(rotation, angles)
        }
        val magnetic = Math.toDegrees(angles[0].toDouble()).toFloat()
        val fix = location()
        val declination = fix?.let {
            GeomagneticField(
                it.latitude.toFloat(), it.longitude.toFloat(),
                (it.altitudeMeters ?: 0.0).toFloat(), System.currentTimeMillis(),
            ).declination
        } ?: 0f
        onReading(HeadingReading((magnetic + declination + 360f) % 360f, fix != null), tiltFrom(rotation))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
