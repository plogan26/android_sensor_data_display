package com.teletran01.app.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder.AudioSource
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.thread

private const val SAMPLE_RATE = 48_000

// Android's compatibility rules set how loud a sound reads on each kind of input. Unprocessed:
// 94 dB gives RMS 520 of 32768. Voice recognition: 90 dB gives RMS 2500. Phones vary by some dB.
private const val UNPROCESSED_FULL_SCALE_DB = 130.0
private const val VOICE_FULL_SCALE_DB = 112.4

/** Measures sound through the microphone. Audio is analyzed in memory and never stored. */
class SoundSource(private val context: Context, private val onReading: (SoundReading?) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    /** Needs RECORD_AUDIO. */
    fun start() {
        if (session == null) session = Session().also(Session::start)
    }

    fun stop() {
        session?.running = false
        session = null
        onReading(null)
    }

    private inner class Session {
        @Volatile var running = true

        fun start() {
            thread(name = "sound") {
                try {
                    listen()
                } catch (e: RuntimeException) { // thrown when the microphone cannot be opened
                    Log.w("Teletran", "Microphone unavailable", e)
                }
                main.post { if (session === this) session = null } // lets start() try again
            }
        }

        @SuppressLint("MissingPermission")
        private fun listen() {
            // Prefer input without the noise reduction and gain changes that would skew levels.
            val unprocessed = context.getSystemService(AudioManager::class.java)
                .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .build()
            val recorder = AudioRecord.Builder()
                .setAudioSource(if (unprocessed) AudioSource.UNPROCESSED else AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(format)
                .setBufferSizeInBytes(SoundAnalyzer.BLOCK * Float.SIZE_BYTES * 4)
                .build()
            try {
                recorder.startRecording()
                val analyzer = SoundAnalyzer(
                    SAMPLE_RATE, if (unprocessed) UNPROCESSED_FULL_SCALE_DB else VOICE_FULL_SCALE_DB,
                )
                val block = FloatArray(SoundAnalyzer.BLOCK)
                while (running) {
                    val count = recorder.read(block, 0, block.size, AudioRecord.READ_BLOCKING)
                    if (count < 0) break
                    if (count < block.size) continue
                    val reading = analyzer.add(block, SystemClock.elapsedRealtime())
                    if (reading != null || SoundAnalyzer.isBlocked(block)) {
                        main.post { if (session === this) onReading(reading) }
                    }
                }
            } finally {
                recorder.release()
            }
        }
    }
}
