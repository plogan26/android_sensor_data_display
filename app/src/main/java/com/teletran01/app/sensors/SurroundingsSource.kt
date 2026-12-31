package com.teletran01.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/** Many phones, Samsung's included, only tell near from far, so [cm] may take just two values. */
data class ProximityReading(val cm: Float, val near: Boolean)

/** Light and proximity report only when they change, so an old value is still the current one. */
class SurroundingsSource(
    context: Context,
    private val onLight: (Float) -> Unit,
    private val onProximity: (ProximityReading) -> Unit,
    private val onMagnetic: (Axes) -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)

    fun start() = listOf(Sensor.TYPE_LIGHT, Sensor.TYPE_PROXIMITY, Sensor.TYPE_MAGNETIC_FIELD)
        .mapNotNull(manager::getDefaultSensor)
        .forEach { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        when (event.sensor.type) {
            Sensor.TYPE_LIGHT -> onLight(v[0])
            Sensor.TYPE_PROXIMITY ->
                onProximity(ProximityReading(v[0], near = v[0] < event.sensor.maximumRange))
            Sensor.TYPE_MAGNETIC_FIELD -> onMagnetic(Axes(v[0], v[1], v[2]))
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
