package com.teletran01.app.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import kotlin.math.abs

data class BatteryReading(
    val percent: Int?,
    /** For example "Charging". */
    val state: String,
    val celsius: Float?,
    val volts: Float?,
    val milliamps: Int?,
)

/** Thermal levels by Android's number for them, from 0 to 6. */
val THERMAL_LEVELS =
    listOf("Normal", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown")

class DeviceSource(private val context: Context) {
    private val batteries = context.getSystemService(BatteryManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    fun battery(): BatteryReading? {
        // Android keeps the latest battery broadcast, so this returns it without registering.
        val info = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return null
        fun number(key: String) = info.getIntExtra(key, -1).takeIf { it > 0 }
        val level = info.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val full = number(BatteryManager.EXTRA_SCALE)
        return BatteryReading(
            percent = if (level >= 0 && full != null) level * 100 / full else null,
            state = when (info.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
                BatteryManager.BATTERY_STATUS_FULL -> "Full"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "On battery"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Plugged in, not charging"
                else -> "Unknown"
            },
            celsius = info.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                .takeIf { it != Int.MIN_VALUE }?.let { it / 10f },
            volts = number(BatteryManager.EXTRA_VOLTAGE)?.let { it / 1000f },
            milliamps = milliamps(
                batteries.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
            ),
        )
    }

    fun thermalLevel(): Int = power.currentThermalStatus
}

/**
 * Android specifies microamps, but many Samsung phones report milliamps. A running phone draws well
 * over 20 mA (20,000 microamps), so a smaller number must already be in milliamps.
 */
fun milliamps(raw: Int): Int? = when {
    raw == Int.MIN_VALUE || raw == 0 -> null // not supported
    abs(raw) < 20_000 -> raw
    else -> raw / 1000
}
