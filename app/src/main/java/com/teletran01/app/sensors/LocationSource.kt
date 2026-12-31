package com.teletran01.app.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.location.altitude.AltitudeConverter
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

class LocationSource(
    private val context: Context,
    private val onReading: (LocationReading) -> Unit,
) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var running = false

    // Sea-level conversion reads a geoid model from disk, so fixes arrive on a worker thread.
    private val listener = LocationListener { fix -> publish(fix) }

    @SuppressLint("MissingPermission") // SensorHub checks before calling
    fun start() {
        if (running) return
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull(manager::hasProvider) ?: return
        running = true
        manager.getLastKnownLocation(provider)?.let { worker.execute { publish(it) } }
        val request = LocationRequest.Builder(1000)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .build()
        manager.requestLocationUpdates(provider, request, worker, listener)
    }

    fun stop() {
        if (!running) return
        running = false
        manager.removeUpdates(listener)
    }

    private fun publish(fix: Location) {
        val seaLevel = seaLevelAltitude(fix)
        val reading = LocationReading(
            latitude = fix.latitude,
            longitude = fix.longitude,
            altitudeMeters = seaLevel ?: fix.altitude.takeIf { fix.hasAltitude() },
            altitudeIsSeaLevel = seaLevel != null,
            elapsedMs = fix.elapsedRealtimeNanos / 1_000_000,
        )
        main.post { onReading(reading) }
    }

    /** GPS altitude is above the ellipsoid, which can be tens of meters off sea level. */
    private fun seaLevelAltitude(fix: Location): Double? {
        if (Build.VERSION.SDK_INT < 34 || !fix.hasAltitude()) return null
        if (!fix.hasMslAltitude()) {
            try {
                converter.addMslAltitudeToLocation(context, fix)
            } catch (_: Exception) {
                return null // geoid model unavailable; the caller falls back to the raw value
            }
        }
        return if (fix.hasMslAltitude()) fix.mslAltitudeMeters else null
    }

    private val converter by lazy {
        @SuppressLint("NewApi") // only reached on API 34+
        AltitudeConverter()
    }
}
