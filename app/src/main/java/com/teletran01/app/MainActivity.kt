package com.teletran01.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.teletran01.app.ui.TeletranUi

class MainActivity : ComponentActivity() {
    private val app get() = application as TeletranApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val black = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(black, black)
        setContent { TeletranUi(app) }
    }

    override fun onStart() {
        super.onStart()
        app.sensors.acquire(this)
        app.sensors.onPermissionsChanged() // may have been granted in system settings
    }

    override fun onStop() {
        app.sensors.release(this)
        super.onStop()
    }
}
