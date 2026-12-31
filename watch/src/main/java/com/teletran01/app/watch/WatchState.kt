package com.teletran01.app.watch

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import com.google.android.gms.wearable.Wearable
import com.teletran01.app.shared.WatchLink
import com.teletran01.app.shared.WatchMessage
import kotlinx.coroutines.flow.MutableStateFlow

data class HeartState(
    val measuring: Boolean = false,
    val beatsPerMinute: Int? = null,
    val onWrist: Boolean? = null,
)

/** What the watch app knows, shared by its screen and services. */
object WatchState {
    val heart = MutableStateFlow(HeartState())

    private var phone: String? = null
    private var requestedMs = 0L

    @Synchronized
    fun phoneAsked(nodeId: String) {
        phone = nodeId
        requestedMs = SystemClock.elapsedRealtime()
    }

    /** Sends the current readings if the phone asked recently. */
    @Synchronized
    fun sendToPhone(context: Context) {
        val node = phone ?: return
        if (SystemClock.elapsedRealtime() - requestedMs > WatchLink.REQUEST_LASTS_MS) return
        Wearable.getMessageClient(context)
            .sendMessage(node, WatchLink.READING, message(context).encode())
    }

    fun message(context: Context): WatchMessage {
        // Android keeps the latest battery broadcast, so this returns it without registering.
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val full = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val now = heart.value
        return WatchMessage(
            batteryPercent = if (level >= 0 && full > 0) level * 100 / full else null,
            charging = battery?.let { it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0 },
            measuring = now.measuring,
            heartRate = now.beatsPerMinute,
            onWrist = now.onWrist,
        )
    }
}
