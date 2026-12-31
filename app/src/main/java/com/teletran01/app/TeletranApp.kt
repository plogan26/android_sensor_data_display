package com.teletran01.app

import android.app.Application
import com.teletran01.app.recording.RecordingStore
import com.teletran01.app.sensors.SensorHub
import org.osmdroid.config.Configuration

class TeletranApp : Application() {
    val sensors by lazy { SensorHub(this) }
    val recordings by lazy { RecordingStore(filesDir.resolve("recording")) }

    override fun onCreate() {
        super.onCreate()
        // Tile servers reject requests that do not identify the app.
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = cacheDir.resolve("osmdroid")
        Configuration.getInstance().osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
    }
}
