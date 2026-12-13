package io.github.j4nh.soundradar.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

const val SAMPLE_RATE = 48_000

/** Builds test audio: background noise plus impacts, echoes and footsteps at given times. */
class SyntheticSignal(seconds: Double, noiseRms: Float = 0.003f, seed: Int = 42) {
    private val random = Random(seed)
    val samples = FloatArray((seconds * SAMPLE_RATE).toInt()) { gaussian() * noiseRms }

    /** Broadband "pop": instant attack, exponential decay. Returns the start sample. */
    fun impact(atSeconds: Double, amplitude: Float = 0.5f, decayMs: Double = 15.0): Long {
        val start = (atSeconds * SAMPLE_RATE).toInt()
        val length = (decayMs * 8 * SAMPLE_RATE / 1000).toInt()
        for (i in 0 until min(length, samples.size - start)) {
            val env = exp(-i / (decayMs * SAMPLE_RATE / 1000))
            samples[start + i] += (amplitude * env * (random.nextFloat() * 2 - 1)).toFloat()
        }
        return start.toLong()
    }

    /** Attenuated delayed copy of an impact, like a reflection off a nearby surface. */
    fun echo(ofSeconds: Double, delayMs: Double, amplitude: Float) {
        impact(ofSeconds + delayMs / 1000, amplitude, decayMs = 20.0)
    }

    /** Low-frequency thump with a soft attack, like a footstep. */
    fun footstep(atSeconds: Double, amplitude: Float = 0.5f) {
        val start = (atSeconds * SAMPLE_RATE).toInt()
        val length = SAMPLE_RATE / 5
        for (i in 0 until min(length, samples.size - start)) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1 - exp(-t / 0.004)) * exp(-t / 0.04)
            samples[start + i] += (amplitude * env * sin(2 * PI * 80 * t)).toFloat()
        }
    }

    private fun gaussian(): Float {
        // Sum of uniforms is close enough to Gaussian for background noise.
        var s = 0f
        repeat(6) { s += random.nextFloat() }
        return (s - 3f) * 1.41f
    }
}

/** Runs the real filter + detector pipeline over [signal] in chunks of [chunkSize]. */
fun detectOnsets(
    signal: FloatArray,
    chunkSize: Int = 960,
    detector: OnsetDetector = OnsetDetector(SAMPLE_RATE),
): List<Onset> {
    val filter = HighPassFilter(SAMPLE_RATE)
    val buffer = FloatArray(chunkSize)
    val onsets = mutableListOf<Onset>()
    var pos = 0
    while (pos < signal.size) {
        val n = min(chunkSize, signal.size - pos)
        signal.copyInto(buffer, 0, pos, pos + n)
        filter.process(buffer, buffer, n)
        onsets += detector.process(buffer, n, pos.toLong())
        pos += n
    }
    return onsets
}
