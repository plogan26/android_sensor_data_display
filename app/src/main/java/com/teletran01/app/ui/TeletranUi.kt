package com.teletran01.app.ui

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.RECORD_AUDIO
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teletran01.app.TeletranApp
import com.teletran01.app.sensors.has

enum class Tab(val label: String) {
    LOCATION("Location"), MOTION("Motion"), SURROUNDINGS("Surroundings"), SIGNALS("Signals"),
    AUDIO("Audio"), WATCH("Watch"), DEVICE("Device"), RECORD("Record"),
}

@Composable
fun TeletranUi(app: TeletranApp) {
    var tab by rememberSaveable { mutableStateOf(Tab.LOCATION) }
    val tabStates = rememberSaveableStateHolder()
    val mapState = remember { MapState() }
    val readings by app.sensors.readings.collectAsStateWithLifecycle()

    MaterialTheme(colorScheme = darkColorScheme(primary = ValueColor, surface = Selected)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                tabStates.SaveableStateProvider(tab) {
                    when (tab) {
                        Tab.LOCATION -> {
                            val access = rememberAccess(
                                app, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION,
                            )
                            LocationScreen(readings, access, mapState, app.mapKey, app::saveMapKey)
                        }
                        Tab.MOTION -> MotionScreen(readings)
                        Tab.SURROUNDINGS -> SurroundingsScreen(readings)
                        Tab.WATCH ->
                            WatchScreen(readings.watch, app.acceptWatchData, app::saveAcceptWatchData)
                        Tab.DEVICE -> DeviceScreen(readings)
                        Tab.SIGNALS -> SignalsScreen(readings, rememberAccess(app, BLUETOOTH_CONNECT))
                        Tab.AUDIO -> {
                            val access = rememberAccess(app, RECORD_AUDIO)
                            LifecycleStartEffect(access.granted) {
                                app.sensors.listen(Tab.AUDIO)
                                onStopOrDispose { app.sensors.stopListening(Tab.AUDIO) }
                            }
                            AudioScreen(readings.sound, access)
                        }
                        Tab.RECORD -> RecordScreen(app)
                    }
                }
            }
            TabBar(tab) { tab = it }
        }
    }
}

/** Two rows, so that every tab stays visible and its name readable. */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    Tab.entries.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().height(44.dp)) {
            row.forEach { tab ->
                Box(
                    Modifier
                        .weight(if (tab == Tab.SURROUNDINGS) 1.4f else 1f) // the longest name
                        .fillMaxSize()
                        .background(if (tab == current) Selected else Color.Black)
                        .border(2.dp, Line)
                        .selectable(tab == current, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    val color = if (tab == current) ValueColor else LabelColor
                    Text(tab.label, style = BodyStyle.copy(color = color), maxLines = 1)
                }
            }
        }
    }
}

class Access(val granted: Boolean, val request: () -> Unit)

/** Asks for permissions the first time a screen needs them, and again when the user taps. */
@Composable
private fun rememberAccess(app: TeletranApp, vararg permissions: String): Access {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(context.has(permissions[0])) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        granted = context.has(permissions[0])
        app.sensors.onPermissionsChanged()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = context.has(permissions[0]) }
    LaunchedEffect(Unit) {
        if (!granted && !asked) {
            asked = true
            launcher.launch(arrayOf(*permissions))
        }
    }
    return Access(granted) {
        // After a firm "no" Android ignores further requests, so go to the app's settings page.
        if (activity?.shouldShowRequestPermissionRationale(permissions[0]) == true) {
            launcher.launch(arrayOf(*permissions))
        } else {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }
    }
}
