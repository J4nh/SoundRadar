package io.github.j4nh.soundradar.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Second-order (biquad) high-pass filter, RBJ cookbook formulas.
 *
 * Ball impacts are broadband "pops", while footsteps, wind and handling noise carry most
 * of their energy at low frequencies. Cutting below ~1.5 kHz makes the impacts stand out.
 */
class HighPassFilter(sampleRate: Int, cutoffHz: Double = 1500.0, q: Double = 0.7071) {
    private val b0: Double
    private val b1: Double
    private val b2: Double
    private val a1: Double
    private val a2: Double

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    init {
        val w0 = 2.0 * PI * cutoffHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = (1.0 + cosW0) / 2.0 / a0
        b1 = -(1.0 + cosW0) / a0
        b2 = (1.0 + cosW0) / 2.0 / a0
        a1 = -2.0 * cosW0 / a0
        a2 = (1.0 - alpha) / a0
    }

    /** Filters [count] samples of [input] into [output] (may be the same array). */
    fun process(input: FloatArray, output: FloatArray, count: Int = input.size) {
        for (i in 0 until count) {
            val x = input[i].toDouble()
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            output[i] = y.toFloat()
        }
    }

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }
}
