package com.teletran01.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.teletran01.app.recording.RecordingStore
import com.teletran01.app.sensors.SensorHub
import org.osmdroid.config.Configuration

class TeletranApp : Application() {
    val sensors by lazy { SensorHub(this).also { it.setWatchAccepted(acceptWatchData) } }
    val recordings by lazy { RecordingStore(filesDir.resolve("recording")) }

    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    /** CARTO key for map tiles. Entered in the app so that it is never in the source or the APK. */
    var mapKey by mutableStateOf("")
        private set

    fun saveMapKey(key: String) {
        mapKey = key.trim()
        settings.edit().putString("map_key", mapKey).apply()
    }

    /** Off means the watch is never asked for anything. The build sets the starting value. */
    var acceptWatchData by mutableStateOf(BuildConfig.ACCEPT_WATCH_DATA)
        private set

    fun saveAcceptWatchData(accept: Boolean) {
        acceptWatchData = accept
        settings.edit().putBoolean("accept_watch_data", accept).apply()
        sensors.setWatchAccepted(accept)
    }

    override fun onCreate() {
        super.onCreate()
        mapKey = settings.getString("map_key", "").orEmpty()
        acceptWatchData =
            settings.getBoolean("accept_watch_data", BuildConfig.ACCEPT_WATCH_DATA)
        // Tile servers reject requests that do not identify the app.
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = cacheDir.resolve("osmdroid")
        Configuration.getInstance().osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
    }
}
