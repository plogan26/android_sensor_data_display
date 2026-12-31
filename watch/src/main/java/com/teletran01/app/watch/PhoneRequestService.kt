package com.teletran01.app.watch

import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.teletran01.app.shared.WatchLink

/** Answers the phone. Android starts this when a request arrives, even if the app is closed. */
class PhoneRequestService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WatchLink.REQUEST) return
        WatchState.phoneAsked(event.sourceNodeId)
        WatchState.sendToPhone(this)
        Handler(Looper.getMainLooper()).post { HeartRateService.running?.keepMeasuring() }
    }
}
