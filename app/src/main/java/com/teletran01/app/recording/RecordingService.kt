package com.teletran01.app.recording

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.RECORD_AUDIO
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.teletran01.app.MainActivity
import com.teletran01.app.R
import com.teletran01.app.TeletranApp
import com.teletran01.app.sensors.has
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val CHANNEL = "recording"
private const val NOTIFICATION_ID = 1
private const val ACTION_STOP = "stop"
private const val EXTRA_SENSORS = "sensors"
private const val EXTRA_DURATION = "duration"
private const val EXTRA_INTERVAL = "interval"

/**
 * The first sample time after [nowMs]. Samples fall at fixed multiples of the interval so that
 * small delays do not add up, and any that were missed are skipped.
 */
fun nextSampleMs(startMs: Long, intervalMs: Long, nowMs: Long): Long =
    startMs + ((nowMs - startMs) / intervalMs + 1) * intervalMs

/** Samples the chosen sensors at the chosen interval, including while the screen is off. */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as TeletranApp
    private var sensors = emptySet<RecordableSensor>()
    private var wakeLock: PowerManager.WakeLock? = null
    private var recording = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopSelf()
        } else if (!recording) {
            recording = true
            sensors = intent.getStringArrayExtra(EXTRA_SENSORS).orEmpty()
                .map(RecordableSensor::valueOf).toSet()
            begin(
                durationMs = intent.getLongExtra(EXTRA_DURATION, 0).takeIf { it > 0 },
                intervalMs = intent.getLongExtra(EXTRA_INTERVAL, 0).coerceAtLeast(1000),
            )
        }
        return START_NOT_STICKY
    }

    private fun begin(durationMs: Long?, intervalMs: Long) {
        startForeground(NOTIFICATION_ID, notification(), serviceType())
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:recording")
            .apply { acquire() } // held until the user or the timer stops the recording
        app.sensors.acquire(this)
        if (usesMicrophone()) app.sensors.listen(this)
        scope.launch {
            try {
                record(durationMs, intervalMs)
            } catch (e: IOException) {
                app.recordings.finish(sensors, "Recording stopped: ${e.message}")
            }
            stopSelf()
        }
    }

    private suspend fun record(durationMs: Long?, intervalMs: Long) {
        if (usesMicrophone()) {
            // The microphone takes a moment to start. Without this the first row would be blank.
            withTimeoutOrNull(3000) { app.sensors.readings.first { it.sound != null } }
        }
        val start = SystemClock.elapsedRealtime()
        withContext(Dispatchers.IO) { app.recordings.begin(start, durationMs) }
        var due = start
        while (durationMs == null || due - start < durationMs) {
            delay(due - SystemClock.elapsedRealtime())
            val readings = app.sensors.readings.value
            val rows = sensors.sorted().flatMap { it.rows(readings, SystemClock.elapsedRealtime()) }
            val time = System.currentTimeMillis()
            withContext(Dispatchers.IO) { app.recordings.append(time, rows) }
            due = nextSampleMs(start, intervalMs, SystemClock.elapsedRealtime())
        }
        // The duration may end before the next sample is due.
        delay(start + durationMs - SystemClock.elapsedRealtime())
    }

    override fun onDestroy() {
        scope.cancel()
        app.recordings.finish(sensors)
        app.sensors.stopListening(this)
        app.sensors.release(this)
        wakeLock?.release()
        super.onDestroy()
    }

    @Suppress("DEPRECATION") // TYPE_NONE is only discouraged from API 34, where it is not used
    private fun serviceType(): Int {
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE
        if (has(ACCESS_FINE_LOCATION)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        if (usesMicrophone()) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (type == ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE && Build.VERSION.SDK_INT >= 34) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        return type
    }

    private fun usesMicrophone() = RecordableSensor.SOUND in sensors && has(RECORD_AUDIO)

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW),
        )
        val icon = Icon.createWithResource(this, R.drawable.ic_record)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(icon)
            .setContentTitle("Recording sensors")
            .setUsesChronometer(true)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(icon, "Stop", stop).build())
            .build()
    }

    companion object {
        /** A null [durationMs] records until stopped. */
        fun start(
            context: Context,
            sensors: Set<RecordableSensor>,
            intervalMs: Long,
            durationMs: Long?,
        ) {
            context.startForegroundService(
                Intent(context, RecordingService::class.java)
                    .putExtra(EXTRA_SENSORS, sensors.map { it.name }.toTypedArray())
                    .putExtra(EXTRA_INTERVAL, intervalMs)
                    .putExtra(EXTRA_DURATION, durationMs ?: 0L),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RecordingService::class.java))
        }
    }
}
