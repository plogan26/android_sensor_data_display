package com.teletran01.app.watch

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.teletran01.app.shared.WatchLink
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-320dpi")
class WatchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app = RuntimeEnvironment.getApplication()

    @Test fun screenFitsTheSmallestWatch() {
        compose.setContent { WatchScreen(80, HeartState(true, 72, true), refused = false) {} }
        compose.onNodeWithText("72 bpm").assertIsDisplayed()
        compose.onNodeWithText("Stop").assertIsDisplayed()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(bitmap)) }
        val file = File("build/screens/watch.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun reportsBattery() {
        @Suppress("DEPRECATION")
        app.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 64)
                .putExtra(BatteryManager.EXTRA_SCALE, 100).putExtra(BatteryManager.EXTRA_PLUGGED, 0),
        )
        val message = WatchState.message(app)
        assertEquals(64, message.batteryPercent)
        assertEquals(false, message.charging)
    }

    @Test fun sensorRestsWhenThePhoneStopsAskingAndWakesAgain() {
        val sensors = shadowOf(app.getSystemService(SensorManager::class.java))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_HEART_RATE))
        val controller = Robolectric.buildService(HeartRateService::class.java)
        val service = controller.create().startCommand(0, 1).get()
        assertTrue(WatchState.heart.value.measuring)
        assertTrue(sensors.hasListener(service))

        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS)
        service.keepMeasuring() // a request before the time is up
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS)
        assertTrue(sensors.hasListener(service))

        ShadowLooper.idleMainLooper(WatchLink.REQUEST_LASTS_MS, TimeUnit.MILLISECONDS)
        assertFalse(sensors.hasListener(service))
        assertNotNull(HeartRateService.running)
        service.keepMeasuring()
        assertTrue(sensors.hasListener(service))

        controller.destroy()
        assertFalse(sensors.hasListener(service))
        assertFalse(WatchState.heart.value.measuring)
    }
}
