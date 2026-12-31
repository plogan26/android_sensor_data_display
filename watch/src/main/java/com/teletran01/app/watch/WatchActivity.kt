package com.teletran01.app.watch

import android.Manifest.permission.BODY_SENSORS
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Gray = Color(0xFF9A9A9A)
private val Bright = Color(0xFFEDEDED)
private val Red = Color(0xFFFF3B30)
private val Light = FontFamily(Font(DeviceFontFamilyName("sans-serif-light"), FontWeight.Normal))
private val Small =
    TextStyle(fontFamily = Light, fontSize = 14.sp, color = Gray, textAlign = TextAlign.Center)

class WatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WatchApp() }
    }
}

private fun Context.has(permission: String) = checkSelfPermission(permission) == PERMISSION_GRANTED

@Composable
fun WatchApp() {
    val context = LocalContext.current
    val heart by WatchState.heart.collectAsStateWithLifecycle()
    val battery = remember(heart) { WatchState.message(context).batteryPercent }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        refused = !context.has(BODY_SENSORS)
        if (!refused) HeartRateService.start(context)
    }
    WatchScreen(battery, heart, refused) {
        when {
            heart.measuring -> HeartRateService.stop(context)
            context.has(BODY_SENSORS) -> HeartRateService.start(context)
            else -> ask.launch(arrayOf(BODY_SENSORS, POST_NOTIFICATIONS))
        }
    }
}

@Composable
fun WatchScreen(battery: Int?, heart: HeartState, refused: Boolean, onButton: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 24.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = Small, maxLines = 1)
        Text("Battery: ${battery?.let { "$it%" } ?: "–"}", style = Small)
        Text(
            heart.beatsPerMinute?.let { "$it bpm" } ?: "– bpm",
            style = Small.copy(fontSize = 34.sp, color = Bright),
        )
        val note = when {
            refused -> "Allow sensors in the watch's settings"
            !heart.measuring -> "Heart rate is off"
            heart.onWrist == false -> "Put the watch on"
            heart.beatsPerMinute == null -> "Measuring…"
            else -> "Sharing with your phone"
        }
        Text(note, style = Small)
        Box(
            Modifier.padding(top = 6.dp).heightIn(min = 44.dp).background(Color(0xFF262626))
                .border(2.dp, Color(0xFF8C8C8C)).clickable(role = Role.Button, onClick = onButton)
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (heart.measuring) "Stop" else "Start",
                style = Small.copy(fontSize = 18.sp, color = if (heart.measuring) Red else Bright),
            )
        }
    }
}
