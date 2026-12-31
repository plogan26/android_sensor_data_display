package com.teletran01.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.teletran01.app.recording.RecordingStore
import com.teletran01.app.sensors.SensorHub
import org.osmdroid.config.Configuration

class TeletranApp : Application() {
    val sensors by lazy { SensorHub(this) }
    val recordings by lazy { RecordingStore(filesDir.resolve("recording")) }

    private val settings by lazy { getSharedPreferences("settings", MODE_PRIVATE) }

    /** CARTO key for map tiles. Entered in the app so that it is never in the source or the APK. */
    var mapKey by mutableStateOf("")
        private set

    fun saveMapKey(key: String) {
        mapKey = key.trim()
        settings.edit().putString("map_key", mapKey).apply()
    }

    override fun onCreate() {
        super.onCreate()
        mapKey = settings.getString("map_key", "").orEmpty()
        // Tile servers reject requests that do not identify the app.
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = cacheDir.resolve("osmdroid")
        Configuration.getInstance().osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
    }
}
