package com.teletran01.app

import com.teletran01.app.sensors.SoundAnalyzer
import com.teletran01.app.sensors.SoundReading
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundAnalyzerTest {
    private val rate = 48_000

    /** Plays [seconds] of a signal, given as a function of time, and returns the last reading. */
    private fun play(
        analyzer: SoundAnalyzer = SoundAnalyzer(rate, 130.0), seconds: Double = 2.0,
        signal: (Double) -> Double,
    ): SoundReading? {
        var last: SoundReading? = null
        repeat((seconds * rate / SoundAnalyzer.BLOCK).toInt()) { b ->
            val block = FloatArray(SoundAnalyzer.BLOCK) {
                signal((b * SoundAnalyzer.BLOCK + it) / rate.toDouble()).toFloat()
            }
            analyzer.add(block, 0)?.let { last = it }
        }
        return last
    }

    /** RMS [rms] at [hz]. */
    private fun tone(hz: Double, rms: Double): (Double) -> Double =
        { t -> rms * Math.sqrt(2.0) * sin(2 * PI * hz * t) }

    @Test fun referenceToneReadsItsLevel() {
        // The level Android's rules define for unprocessed microphones: 94 dB at 1 kHz is RMS 520.
        val reading = play(signal = tone(1000.0, 520 / 32768.0))!!
        assertEquals(94f, reading.level, 0.2f)
        assertEquals(1000f, reading.toneHz!!, 2f)
        assertEquals(5, reading.bands.indices.maxBy { reading.bands[it] })
    }

    @Test fun weightingMatchesTheStandard() {
        // IEC 61672: -19.1 dB at 100 Hz, +1.0 dB at 4 kHz, -2.5 dB at 10 kHz.
        for ((hz, db) in listOf(100.0 to -19.1f, 4000.0 to 1.0f, 10_000.0 to -2.5f)) {
            assertEquals("$hz Hz", 90f + db, play(signal = tone(hz, 0.01))!!.level, 0.3f)
        }
    }

    @Test fun tenTimesThePowerIsTenDecibels() {
        val quiet = play(signal = tone(440.0, 0.001))!!
        val loud = play(signal = tone(440.0, 0.001 * Math.sqrt(10.0)))!!
        assertEquals(10f, loud.level - quiet.level, 0.05f)
        assertEquals(440f, loud.toneHz!!, 2f)
    }

    @Test fun noiseHasNoTone() {
        val random = Random(1)
        assertNull(play { random.nextDouble(-0.1, 0.1) }!!.toneHz)
    }

    @Test fun tracksLowAndHighAndForgetsOldHistory() {
        val analyzer = SoundAnalyzer(rate, 130.0)
        play(analyzer, 3.0, tone(1000.0, 0.001)) // 70 dB
        val reading = play(analyzer, 70.0, tone(1000.0, 0.01))!! // 90 dB
        assertEquals(70f, reading.quietest, 0.2f)
        assertEquals(90f, reading.loudest, 0.2f)
        assertTrue(reading.average in 89f..90f)
        assertEquals(SoundAnalyzer.HISTORY_SIZE, reading.history.size)
        assertEquals(90f, reading.history.first(), 0.2f)
    }

    @Test fun blockedMicrophoneGivesNoReading() = assertNull(play { 0.0 })
}
