package com.teletran01.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.teletran01.app.sensors.Axes
import com.teletran01.app.sensors.AxisHistory
import com.teletran01.app.sensors.BatteryReading
import com.teletran01.app.sensors.BluetoothReading
import com.teletran01.app.sensors.HeadingReading
import com.teletran01.app.sensors.LocationReading
import com.teletran01.app.sensors.MotionSensor
import com.teletran01.app.sensors.NetworkReading
import com.teletran01.app.sensors.ProximityReading
import com.teletran01.app.sensors.Readings
import com.teletran01.app.sensors.SoundReading
import com.teletran01.app.sensors.Tilt
import com.teletran01.app.sensors.WatchReading
import com.teletran01.app.sensors.WatchStatus
import com.teletran01.app.shared.WatchMessage
import com.teletran01.app.ui.WatchScreen
import com.teletran01.app.ui.DeviceScreen
import com.teletran01.app.ui.MotionScreen
import com.teletran01.app.ui.SurroundingsScreen
import com.teletran01.app.ui.Tab
import com.teletran01.app.ui.TeletranUi
import com.teletran01.app.ui.Access
import com.teletran01.app.ui.AudioScreen
import com.teletran01.app.ui.CartoTiles
import com.teletran01.app.ui.LocationScreen
import com.teletran01.app.ui.MapState
import com.teletran01.app.ui.RecordScreen
import com.teletran01.app.ui.SignalsScreen
import java.io.File
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.MapTileIndex
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Runs each screen at the S23 Ultra's size and saves a picture in build/screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w384dp-h690dp-450dpi")
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val readings = Readings(
        location = LocationReading(42.3601, -71.0589, 43.5, true, 0),
        heading = HeadingReading(37f, true),
        bluetooth = listOf(
            BluetoothReading("AA", "Headphones", 80, -61),
            BluetoothReading("BB", "Watch", 55, null),
        ),
        tilt = Tilt(12.4f, -6.2f),
        motion = MotionSensor.entries.associateWith { sensor ->
            val size = if (sensor == MotionSensor.GYROSCOPE) 60f else 3f
            val rest = if (sensor.ordinal % 2 == 0) 9.8f else 0f
            AxisHistory(List(100) { Axes(size * sin(it / 6f), size * sin(it / 9f + 1), rest) })
        },
        light = 320f,
        proximity = ProximityReading(5f, near = false),
        magnetic = Axes(21f, -32f, 28f),
        battery = BatteryReading(80, "On battery", 31.2f, 4.05f, -420),
        thermalLevel = 0,
        wifi = NetworkReading("Home", -48, 0, true),
        cellular = NetworkReading("Carrier (5G)", -95, 0, false),
    )

    private fun show(name: String, content: @Composable () -> Unit) {
        compose.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { content() } }
        save(name)
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File("build/screens/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun location() {
        show("location") { LocationScreen(readings, Access(true) {}, MapState(), "test-key") {} }
        compose.onNodeWithText("Longitude: -71.058900°").assertIsDisplayed()
        compose.onNodeWithText("Pitch: 12°").assertIsDisplayed()
        compose.onNodeWithText("Roll: -6°").assertIsDisplayed()
        compose.onNodeWithText("Altitude: 44 m (143 ft)").assertIsDisplayed()
    }

    @Test fun locationDenied() {
        show("location_denied") { LocationScreen(Readings(), Access(false) {}, MapState(), "") {} }
        compose.onNodeWithText("Allow location access").assertIsDisplayed()
    }

    @Test fun mapKeyIsAskedForAndSaved() {
        val app = RuntimeEnvironment.getApplication() as TeletranApp
        show("map_key") {
            LocationScreen(readings, Access(true) {}, MapState(), app.mapKey, app::saveMapKey)
        }
        compose.onNodeWithText("Enter map key").performClick()
        save("map_key_form")
        compose.onNodeWithContentDescription("CARTO map key").performTextReplacement(" abc 1&2 ")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Map key").assertIsDisplayed()
        assertEquals("abc 1&2", app.getSharedPreferences("settings", 0).getString("map_key", null))
        assertEquals(
            "https://basemaps.cartocdn.com/rastertiles/voyager/3/1/2@2x.png?key=abc%201%262",
            CartoTiles(app.mapKey).getTileURLString(MapTileIndex.getTileIndex(3, 1, 2)),
        )
    }

    @Test fun signals() {
        show("signals") { SignalsScreen(readings, Access(true) {}) }
        compose.onNodeWithText("Headphones (80% / -61 dBm)").assertIsDisplayed()
        compose.onNodeWithText("Watch (55% / signal n/a)").assertIsDisplayed()
    }

    @Test fun motion() {
        show("motion") { MotionScreen(readings) }
        compose.onNodeWithText("Pitch: 12.4°").assertIsDisplayed()
        compose.onNodeWithText("Right edge raised").assertIsDisplayed()
        compose.onNodeWithText("Linear acceleration (m/s²):").performScrollTo().assertIsDisplayed()
    }

    @Test fun surroundings() {
        show("surroundings") { SurroundingsScreen(readings) }
        compose.onNodeWithText("320 lux").assertIsDisplayed()
        compose.onNodeWithText("Clear").assertIsDisplayed()
        compose.onNodeWithText("47 µT").assertIsDisplayed()
    }

    @Test fun device() {
        show("device") { DeviceScreen(readings) }
        compose.onNodeWithText("Battery: 80%").assertIsDisplayed()
        compose.onNodeWithText("Thermal status: Normal").assertIsDisplayed()
        compose.onNodeWithText("Touch: None").assertIsDisplayed()
        compose.onNodeWithTag("touch pad").performTouchInput {
            down(0, center)
            down(1, center / 2f)
        }
        compose.onNodeWithText("Touch: 2 fingers").assertIsDisplayed()
        save("device_touched")
        compose.onNodeWithTag("touch pad").performTouchInput { up(1) }
        compose.onNodeWithText("Touch: 1 finger").assertIsDisplayed()
        compose.onNodeWithTag("touch pad").performTouchInput { up(0) }
        compose.onNodeWithText("Touch: None").assertIsDisplayed()
    }

    @Test fun watch() {
        val reading = WatchReading(
            WatchStatus.CONNECTED, "Galaxy Watch6", WatchMessage(64, false, true, 72, true),
        )
        show("watch") { WatchScreen(reading, accept = true) {} }
        compose.onNodeWithText("Receiving from Galaxy Watch6").assertIsDisplayed()
        compose.onNodeWithText("Battery: 64%").assertIsDisplayed()
        compose.onNodeWithText("72 bpm").assertIsDisplayed()
    }

    @Test fun refusingWatchDataIsSavedAndHidesItFromRecording() {
        val app = RuntimeEnvironment.getApplication() as TeletranApp
        show("watch_waiting") { TeletranUi(app) }
        compose.onNode(hasText("Watch") and isSelectable()).performClick()
        compose.onNodeWithText("Accept watch data").performClick()
        compose.onNodeWithText("Off. Nothing is requested from your watch.").assertIsDisplayed()
        assertEquals(false, app.getSharedPreferences("settings", 0).getBoolean("accept_watch_data", true))
        compose.onNode(hasText("Record") and isSelectable()).performClick()
        compose.onNodeWithText("Heart rate").assertDoesNotExist()
        compose.onNodeWithText("Sound level").performScrollTo().assertIsDisplayed()
    }

    @Test fun everyTabOpens() {
        val app = RuntimeEnvironment.getApplication() as TeletranApp
        show("tabs") { TeletranUi(app) }
        for (tab in Tab.entries) {
            compose.onNode(hasText(tab.label) and isSelectable()).performClick().assertIsSelected()
        }
        save("tabs_record")
    }

    @Test fun audio() {
        val history = List(200) { 48f + 14f * kotlin.math.sin(it / 9f) + it % 5 }
        val sound = SoundReading(
            62.4f, 34f, 57f, 81f, 440f, listOf(22f, 31f, 40f, 49f, 58f, 55f, 47f, 41f, 33f, 18f),
            history, 0,
        )
        show("audio") { AudioScreen(sound, Access(true) {}) }
        compose.onNodeWithText("62 dBA").assertIsDisplayed()
        compose.onNodeWithText("Strongest tone: 440 Hz (A4)").performScrollTo().assertIsDisplayed()
    }

    @Test fun audioDenied() {
        show("audio_denied") { AudioScreen(null, Access(false) {}) }
        compose.onNodeWithText("Allow microphone access").assertIsDisplayed()
    }

    @Test fun record() {
        val app = RuntimeEnvironment.getApplication() as TeletranApp
        show("record") { RecordScreen(app) }
        compose.onNodeWithText("Export to Excel").assertIsNotEnabled()
        compose.onNodeWithText("Start recording").assertIsEnabled()
        val field = compose.onNodeWithContentDescription("Seconds between samples")
        field.performScrollTo().performTextReplacement("0")
        compose.onNodeWithText("Start recording").assertIsNotEnabled()
        field.performTextReplacement("600")
        compose.onNodeWithText("Records every 10 min").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Start recording").assertIsEnabled()
        compose.onNodeWithText("Set a time").performScrollTo().performClick()
        save("record_timed")
        compose.onNodeWithContentDescription("Minutes").performTextReplacement("0")
        compose.onNodeWithText("Start recording").assertIsNotEnabled()
    }
}
