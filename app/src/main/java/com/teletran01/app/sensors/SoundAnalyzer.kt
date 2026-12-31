package com.teletran01.app.sensors

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Centers of the octave bands, in Hz. */
val OCTAVE_BANDS = listOf(31.5, 63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)

/** All levels are A-weighted: adjusted for how strongly people hear each frequency. */
data class SoundReading(
    /** Average over the last second. */
    val level: Float,
    /** Since listening began. */
    val quietest: Float,
    val average: Float,
    val loudest: Float,
    /** The strongest clear tone, or null when the sound is a mix with no single pitch. */
    val toneHz: Float?,
    /** One level per entry in [OCTAVE_BANDS]. */
    val bands: List<Float>,
    /** The last minute of levels, oldest first. */
    val history: List<Float>,
    /** SystemClock.elapsedRealtime() when measured. */
    val elapsedMs: Long,
)

/**
 * Turns microphone samples into sound levels. Keeps numbers only, never audio.
 *
 * [fullScaleDb] is the sound level that a full-scale signal (RMS 1.0) stands for on this microphone.
 */
class SoundAnalyzer(private val sampleRate: Int, private val fullScaleDb: Double) {
    private val window = DoubleArray(BLOCK) { 0.5 - 0.5 * cos(2 * PI * it / BLOCK) }
    private val weights = DoubleArray(BLOCK / 2) { aWeight(it * binHz()) }
    private val re = DoubleArray(BLOCK)
    private val im = DoubleArray(BLOCK)

    private val lastSecond = ArrayDeque<Double>()
    private val spectrum = DoubleArray(BLOCK / 2)
    private var blocks = 0
    private val history = ArrayDeque<Float>()
    private var quietest = Float.MAX_VALUE
    private var loudest = -Float.MAX_VALUE
    private var totalPower = 0.0
    private var totalBlocks = 0L

    /** [samples] holds [BLOCK] values from -1 to 1. Returns a reading every few blocks. */
    fun add(samples: FloatArray, nowMs: Long): SoundReading? {
        if (isBlocked(samples)) {
            lastSecond.clear()
            spectrum.fill(0.0)
            blocks = 0
            return null
        }
        for (i in 0 until BLOCK) {
            re[i] = samples[i] * window[i]
            im[i] = 0.0
        }
        fft(re, im)
        var power = 0.0
        for (k in 1 until BLOCK / 2) {
            // One-sided spectrum, corrected for the energy the Hann window removes (mean 3/8).
            val p = (re[k] * re[k] + im[k] * im[k]) * 2 / (BLOCK.toDouble() * BLOCK * 0.375) * weights[k]
            spectrum[k] += p / BLOCKS_PER_READING
            power += p
        }
        lastSecond.addLast(power)
        if (lastSecond.size > BLOCKS_PER_READING * READINGS_PER_SECOND) lastSecond.removeFirst()
        totalPower += power
        totalBlocks++
        blocks++
        if (blocks < BLOCKS_PER_READING) return null
        blocks = 0

        val level = db(lastSecond.average())
        quietest = minOf(quietest, level)
        loudest = maxOf(loudest, level)
        history.addLast(level)
        if (history.size > HISTORY_SIZE) history.removeFirst()
        val reading = SoundReading(
            level, quietest, db(totalPower / totalBlocks), loudest,
            tone(), OCTAVE_BANDS.map(::band), history.toList(), nowMs,
        )
        spectrum.fill(0.0)
        return reading
    }

    private fun binHz() = sampleRate.toDouble() / BLOCK

    private fun db(power: Double) = (10 * log10(power.coerceAtLeast(1e-15)) + fullScaleDb).toFloat()

    private fun band(center: Double): Float {
        val half = sqrt(2.0)
        val power = spectrum.indices.sumOf { k ->
            if (k * binHz() >= center / half && k * binHz() < center * half) spectrum[k] else 0.0
        }
        return db(power)
    }

    private fun tone(): Float? {
        val peak = (2 until spectrum.size - 2).maxBy { spectrum[it] }
        // A pure tone lands in about three bins, so a clear one holds much of the energy there.
        val share = (peak - 1..peak + 1).sumOf { spectrum[it] } / spectrum.sum()
        if (share < 0.3) return null
        // Fit a curve through the top three bins to read between them.
        val (a, b, c) = (peak - 1..peak + 1).map { log10(spectrum[it].coerceAtLeast(1e-30)) }
        val shift = if (a - 2 * b + c == 0.0) 0.0 else 0.5 * (a - c) / (a - 2 * b + c)
        return ((peak + shift) * binHz()).toFloat()
    }

    companion object {
        /** Android feeds pure zeros while a call or the privacy switch has the microphone. */
        fun isBlocked(samples: FloatArray) = samples.all { it == 0f }

        const val BLOCK = 4096 // 85 ms at 48 kHz
        const val BLOCKS_PER_READING = 3
        const val READINGS_PER_SECOND = 4
        const val HISTORY_SIZE = 60 * READINGS_PER_SECOND
    }
}

/** The standard A-weighting curve (IEC 61672) as a power ratio, 1.0 at 1 kHz. */
private fun aWeight(hz: Double): Double {
    val f = hz * hz
    val gain = 12194.0.pow(2) * f * f /
        ((f + 20.6 * 20.6) * sqrt((f + 107.7 * 107.7) * (f + 737.9 * 737.9)) * (f + 12194.0.pow(2)))
    return (gain * 1.2589).pow(2)
}

/** In-place radix-2 FFT. The length must be a power of two. */
private fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j or bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var size = 2
    while (size <= n) {
        val half = size / 2
        for (k in 0 until half) {
            val wr = cos(-2 * PI * k / size)
            val wi = sin(-2 * PI * k / size)
            for (a in k until n step size) {
                val b = a + half
                val tr = re[b] * wr - im[b] * wi
                val ti = re[b] * wi + im[b] * wr
                re[b] = re[a] - tr
                im[b] = im[a] - ti
                re[a] += tr
                im[a] += ti
            }
        }
        size *= 2
    }
}
