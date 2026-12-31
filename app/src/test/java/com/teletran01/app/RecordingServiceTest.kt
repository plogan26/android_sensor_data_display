package com.teletran01.app

import android.content.Intent
import com.teletran01.app.recording.RecordableSensor
import com.teletran01.app.recording.RecordingService
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecordingServiceTest {
    private val app = RuntimeEnvironment.getApplication() as TeletranApp

    private fun start(intervalMs: Long, durationMs: Long?): ServiceController<RecordingService> {
        RecordingService.start(app, setOf(RecordableSensor.HEADING), intervalMs, durationMs)
        val intent: Intent = shadowOf(app).nextStartedService
        return Robolectric.buildService(RecordingService::class.java, intent)
            .create().startCommand(0, 1)
    }

    /** Moves the phone's clock on, giving the background file writes real time to finish. */
    private fun pass(seconds: Int) = repeat(seconds) {
        ShadowLooper.idleMainLooper()
        Thread.sleep(3)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        Thread.sleep(3)
        ShadowLooper.idleMainLooper()
    }

    private fun samples() = app.recordings.status.value.samples

    @Test fun recordsEveryTenMinutes() {
        val service = start(intervalMs = 600_000, durationMs = null)
        pass(590)
        assertEquals(1, samples())
        pass(20)
        assertEquals(2, samples())
        pass(600)
        assertEquals(3, samples())
        service.destroy()
        assertTrue(app.recordings.status.value.hasData)
    }

    @Test fun stopsOnTimeWhenDurationIsShorterThanInterval() {
        val service = start(intervalMs = 600_000, durationMs = 5_000)
        pass(3)
        assertEquals(false, shadowOf(service.get()).isStoppedBySelf)
        pass(4)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        assertEquals(1, samples())
        service.destroy()
    }
}
