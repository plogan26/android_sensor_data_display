package com.teletran01.app.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.teletran01.app.shared.WatchLink
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.update

private const val CHANNEL = "heart"

/**
 * Measures heart rate from when the user taps Start until they tap Stop. Android allows this only
 * if it is started from the screen, so the phone cannot turn it on by itself.
 *
 * To save the watch's battery the sensor rests whenever the phone stops asking, and wakes again
 * with the next request.
 */
class HeartRateService : Service(), SensorEventListener {
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val main = Handler(Looper.getMainLooper())
    private val rest = Runnable { stopSensors() }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:heart")
            .apply { setReferenceCounted(false) }
    }
    private var sensing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        running = this
        WatchState.heart.value = HeartState(measuring = true)
        keepMeasuring()
        return START_NOT_STICKY
    }

    /** Measures for one more request period. */
    fun keepMeasuring() {
        // The lock outlasts the timer, so that the watch cannot sleep before the sensors stop.
        wakeLock.acquire(WatchLink.REQUEST_LASTS_MS + 5_000)
        main.removeCallbacks(rest)
        main.postDelayed(rest, WatchLink.REQUEST_LASTS_MS)
        if (sensing) return
        sensing = true
        listOf(Sensor.TYPE_HEART_RATE, Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)
            .mapNotNull(sensors::getDefaultSensor)
            .forEach { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    private fun stopSensors() {
        sensing = false
        sensors.unregisterListener(this)
        main.removeCallbacks(rest)
        WatchState.heart.update { it.copy(beatsPerMinute = null) }
        wakeLock.release()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val value = event.values[0]
        if (event.sensor.type == Sensor.TYPE_HEART_RATE) {
            // Watches disagree on what counts as unreliable, so reject only "no contact with skin".
            val good = value > 0 && event.accuracy != SensorManager.SENSOR_STATUS_NO_CONTACT
            WatchState.heart.update { it.copy(beatsPerMinute = if (good) value.roundToInt() else null) }
        } else {
            WatchState.heart.update { it.copy(onWrist = value != 0f) }
        }
        WatchState.sendToPhone(this)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        running = null
        stopSensors()
        WatchState.heart.value = HeartState()
        WatchState.sendToPhone(this) // so the phone shows that it stopped
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Heart rate", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, WatchActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_heart)
            .setContentTitle("Sharing heart rate with your phone")
            .setOngoing(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        /** Used on the main thread only. */
        var running: HeartRateService? = null
            private set

        fun start(context: Context) {
            context.startForegroundService(Intent(context, HeartRateService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, HeartRateService::class.java))
        }
    }
}
