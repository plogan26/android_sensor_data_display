package com.teletran01.app.sensors

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.RECORD_AUDIO
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

fun Context.has(permission: String) = checkSelfPermission(permission) == PERMISSION_GRANTED

/**
 * Runs every sensor source while at least one user (the visible app, a recording) holds it,
 * and publishes the latest values. Call only from the main thread.
 */
class SensorHub(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow(Readings())
    val readings = state.asStateFlow()

    private val location = LocationSource(context) { fix ->
        state.update { it.copy(location = fix) }
    }
    private val compass = CompassSource(context, { state.value.location }) { heading, tilt ->
        state.update { it.copy(heading = heading, tilt = tilt) }
    }
    private val motion = MotionSource(context) { motion -> state.update { it.copy(motion = motion) } }
    private val surroundings = SurroundingsSource(
        context,
        onLight = { lux -> state.update { it.copy(light = lux) } },
        onProximity = { proximity -> state.update { it.copy(proximity = proximity) } },
        onMagnetic = { field -> state.update { it.copy(magnetic = field) } },
    )
    private val device = DeviceSource(context)
    private val bluetooth = BluetoothSource(context)
    private val wifi = WifiSource(context)
    private val cellular = CellularSource(context)

    private val sound = SoundSource(context) { reading -> state.update { it.copy(sound = reading) } }

    private val watch = WatchSource(context, scope) { watch -> state.update { it.copy(watch = watch) } }
    private var watchAccepted = false

    private val listeners = mutableSetOf<Any>()
    private val holders = mutableSetOf<Any>()
    private var polling: Job? = null

    fun acquire(holder: Any) {
        if (holders.add(holder) && holders.size == 1) {
            compass.start()
            motion.start()
            surroundings.start()
            if (watchAccepted) watch.start()
            wifi.start()
            startPermissionBound()
            polling = scope.launch {
                while (isActive) {
                    state.update {
                        it.copy(
                            bluetooth = bluetooth.poll().withWatchBattery(it.watch),
                            wifi = wifi.poll(),
                            cellular = cellular.poll(),
                            battery = device.battery(),
                            thermalLevel = device.thermalLevel(),
                        )
                    }
                    delay(1000)
                }
            }
        }
    }

    fun release(holder: Any) {
        if (holders.remove(holder) && holders.isEmpty()) {
            polling?.cancel()
            location.stop()
            compass.stop()
            motion.stop()
            surroundings.stop()
            watch.stop()
            bluetooth.stop()
            wifi.stop()
            cellular.stop()
        }
    }

    /**
     * The microphone runs only while something needs it, not whenever the app is open: Android shows
     * an indicator, and listening uses battery. Safe to repeat, for example after permission is given.
     */
    fun listen(listener: Any) {
        listeners.add(listener)
        if (context.has(RECORD_AUDIO)) sound.start()
    }

    fun stopListening(listener: Any) {
        if (listeners.remove(listener) && listeners.isEmpty()) sound.stop()
    }

    fun setWatchAccepted(accepted: Boolean) {
        watchAccepted = accepted
        if (accepted && holders.isNotEmpty()) watch.start() else watch.stop()
    }

    /** Starts whatever a newly granted permission has unlocked. */
    fun onPermissionsChanged() {
        if (holders.isEmpty()) return
        wifi.stop() // re-register so Android includes the network name
        wifi.start()
        startPermissionBound()
    }

    private fun startPermissionBound() {
        if (context.has(ACCESS_FINE_LOCATION)) location.start()
        if (context.has(BLUETOOTH_CONNECT)) bluetooth.start()
    }
}
