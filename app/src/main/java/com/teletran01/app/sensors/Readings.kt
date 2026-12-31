package com.teletran01.app.sensors

data class LocationReading(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    /** True if altitude is above sea level, false if above the WGS84 ellipsoid. */
    val altitudeIsSeaLevel: Boolean,
    /** SystemClock.elapsedRealtime() of the fix. */
    val elapsedMs: Long,
)

data class HeadingReading(val degrees: Float, val trueNorth: Boolean)

data class BluetoothReading(
    val address: String,
    val name: String,
    val batteryPercent: Int?,
    val signalDbm: Int?,
)

data class NetworkReading(
    /** Null when connected but Android will not reveal the name. */
    val name: String?,
    val signalDbm: Int?,
    /** SystemClock.elapsedRealtime() when the app first saw this connection. */
    val connectedSinceMs: Long,
    /** False if the connection predates the app, so its real age is unknown. */
    val sawConnect: Boolean,
)

data class Readings(
    val location: LocationReading? = null,
    val heading: HeadingReading? = null,
    val tilt: Tilt? = null,
    /** Holds only the sensors this phone has. */
    val motion: Map<MotionSensor, AxisHistory> = emptyMap(),
    /** In lux. */
    val light: Float? = null,
    val proximity: ProximityReading? = null,
    /** In microtesla. */
    val magnetic: Axes? = null,
    val battery: BatteryReading? = null,
    /** An index into [THERMAL_LEVELS]. */
    val thermalLevel: Int? = null,
    val bluetooth: List<BluetoothReading> = emptyList(),
    val wifi: NetworkReading? = null,
    val cellular: NetworkReading? = null,
    /** Null unless something is listening, see [SensorHub.listen]. */
    val sound: SoundReading? = null,
    val watch: WatchReading = WatchReading(),
)

/** Works out how long a polled connection has been up. Not thread safe. */
class ConnectionTimer {
    private var polled = false
    private var key: String? = null
    private var sinceMs = 0L
    private var sawConnect = false

    /** [key] identifies the current connection, or is null when disconnected. */
    fun update(key: String?, nowMs: Long): Pair<Long, Boolean>? {
        if (key != this.key) {
            this.key = key
            sinceMs = nowMs
            sawConnect = polled
        }
        polled = true
        return if (key == null) null else sinceMs to sawConnect
    }

    /** Call when polling stops: whatever happens next goes unseen. */
    fun reset() {
        polled = false
        key = null
    }
}
