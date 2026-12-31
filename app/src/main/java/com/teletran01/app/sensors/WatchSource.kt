package com.teletran01.app.sensors

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.teletran01.app.shared.WatchLink
import com.teletran01.app.shared.WatchMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class WatchStatus { OFF, SEARCHING, NO_WATCH, NO_WATCH_APP, WAITING, CONNECTED, UNAVAILABLE }

data class WatchReading(
    val status: WatchStatus = WatchStatus.OFF,
    val name: String? = null,
    val data: WatchMessage = WatchMessage(),
    /** SystemClock.elapsedRealtime() when [data] arrived. */
    val elapsedMs: Long = 0,
)

/** Receives readings from the companion app on a Wear OS watch, through Google Play services. */
class WatchSource(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onReading: (WatchReading) -> Unit,
) : MessageClient.OnMessageReceivedListener {
    private var job: Job? = null
    private var reading = WatchReading()

    fun start() {
        if (job != null) return
        publish(WatchReading(WatchStatus.SEARCHING))
        job = scope.launch {
            try {
                Wearable.getMessageClient(context).addListener(this@WatchSource).await()
            } catch (e: ApiException) {
                Log.w("Teletran", "Watch messages unavailable", e)
            }
            while (isActive) {
                try {
                    request()
                } catch (e: ApiException) {
                    // Sent when the phone has no Wear OS support, or when the watch just left.
                    Log.w("Teletran", "Watch request failed", e)
                    publish(WatchReading(WatchStatus.UNAVAILABLE))
                }
                delay(WatchLink.REQUEST_EVERY_MS)
            }
        }
    }

    fun stop() {
        if (job == null) return
        job?.cancel()
        job = null
        Wearable.getMessageClient(context).removeListener(this)
        publish(WatchReading(WatchStatus.OFF))
    }

    private suspend fun request() {
        val watch = Wearable.getCapabilityClient(context)
            .getCapability(WatchLink.CAPABILITY, CapabilityClient.FILTER_REACHABLE).await()
            .nodes.maxByOrNull { it.isNearby }
        if (watch == null) {
            val other = Wearable.getNodeClient(context).connectedNodes.await().firstOrNull()
            publish(
                if (other == null) WatchReading(WatchStatus.NO_WATCH)
                else WatchReading(WatchStatus.NO_WATCH_APP, other.displayName),
            )
            return
        }
        val fresh = SystemClock.elapsedRealtime() - reading.elapsedMs < WatchLink.REQUEST_LASTS_MS
        publish(
            if (reading.status == WatchStatus.CONNECTED && fresh) reading.copy(name = watch.displayName)
            else WatchReading(WatchStatus.WAITING, watch.displayName),
        )
        Wearable.getMessageClient(context).sendMessage(watch.id, WatchLink.REQUEST, null).await()
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (job == null || event.path != WatchLink.READING) return
        publish(
            reading.copy(
                status = WatchStatus.CONNECTED, data = WatchMessage.decode(event.data),
                elapsedMs = SystemClock.elapsedRealtime(),
            ),
        )
    }

    private fun publish(new: WatchReading) {
        reading = new
        onReading(new)
    }
}

/** Wear OS watches do not report their battery over Bluetooth, so fill it in from the watch app. */
fun List<BluetoothReading>.withWatchBattery(watch: WatchReading): List<BluetoothReading> {
    val name = watch.name?.ifBlank { null } ?: return this
    return map {
        // One name may have a suffix the other lacks, such as "Galaxy Watch6 (AB12)".
        val same = it.name.startsWith(name, ignoreCase = true) ||
            name.startsWith(it.name, ignoreCase = true)
        if (same && it.batteryPercent == null) {
            it.copy(batteryPercent = watch.data.batteryPercent)
        } else {
            it
        }
    }
}
