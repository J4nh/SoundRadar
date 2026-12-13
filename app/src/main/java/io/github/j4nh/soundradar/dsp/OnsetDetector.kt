package io.github.j4nh.soundradar.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** A detected sharp sound. [sampleIndex] is an absolute index in the audio stream. */
data class Onset(val sampleIndex: Long, val strength: Float)

/**
 * Streaming transient (impact) detector. Feed it high-pass-filtered audio in chunks of any size.
 *
 * The signal is cut into 1 ms frames. A frame triggers an onset when its energy is
 *  1. well above the adaptive background noise floor ([thresholdDb]),
 *  2. a sudden jump over the recent decaying envelope ([attackRatio]), which rejects slowly
 *     rising sounds and the reverberation tail of the previous impact, and
 *  3. outside the hold-off period after the previous onset, which rejects early echoes.
 * The exact onset sample is then located inside the frame, giving sub-millisecond timing.
 */
class OnsetDetector(
    private val sampleRate: Int,
    thresholdDb: Float = DEFAULT_THRESHOLD_DB,
) {
    /** How far above background noise (in dB) a frame must be to count as an impact. */
    @Volatile
    var thresholdDb: Float = thresholdDb

    /** Energy jump required over the decaying envelope of earlier frames. */
    var attackRatio = 4.0

    /** Absolute minimum RMS level (full scale = 1.0), so a silent room doesn't trigger on hiss. */
    var minRms = 0.002

    private val frameSize = sampleRate / 1000
    private val holdOffFrames = 50
    private val warmUpFrames = 100
    // Envelope peak-hold decays with a ~20 ms half-life.
    private val envelopeDecay = 0.5.pow(1.0 / 20.0)

    private val currentFrame = FloatArray(frameSize)
    private val previousFrame = FloatArray(frameSize)
    private var started = false
    private var posInFrame = 0
    private var frameStartIndex = 0L
    private var nextSampleIndex = 0L
    private var frameCount = 0L

    private var noiseFloor = -1.0
    private var envelope = 0.0
    private var envelopeTwoFramesAgo = 0.0
    private var framesSinceOnset = Int.MAX_VALUE / 2

    /** Current background energy estimate (mean square), for level display/debugging. */
    val noiseFloorEnergy: Double get() = max(noiseFloor, 0.0)

    /**
     * Processes [count] samples whose first sample has absolute index [startIndex].
     * Indices must be contiguous between calls. Returns onsets found in this chunk.
     */
    fun process(samples: FloatArray, count: Int, startIndex: Long): List<Onset> {
        if (!started) {
            started = true
            frameStartIndex = startIndex
        } else {
            require(startIndex == nextSampleIndex) {
                "Non-contiguous audio: expected $nextSampleIndex, got $startIndex"
            }
        }
        nextSampleIndex = startIndex + count

        var result: MutableList<Onset>? = null
        for (i in 0 until count) {
            currentFrame[posInFrame++] = samples[i]
            if (posInFrame == frameSize) {
                endFrame()?.let { onset ->
                    if (result == null) result = ArrayList(2)
                    result.add(onset)
                }
                currentFrame.copyInto(previousFrame)
                frameStartIndex += frameSize
                posInFrame = 0
            }
        }
        return result ?: emptyList()
    }

    fun reset() {
        started = false
        posInFrame = 0
        frameStartIndex = 0
        nextSampleIndex = 0
        frameCount = 0
        noiseFloor = -1.0
        envelope = 0.0
        envelopeTwoFramesAgo = 0.0
        framesSinceOnset = Int.MAX_VALUE / 2
        previousFrame.fill(0f)
    }

    private fun endFrame(): Onset? {
        var sum = 0.0
        for (s in currentFrame) sum += s.toDouble() * s
        val energy = sum / frameSize
        frameCount++
        framesSinceOnset++

        if (noiseFloor < 0) noiseFloor = energy

        val threshold = 10.0.pow(thresholdDb / 10.0)
        val warmingUp = frameCount <= warmUpFrames
        val triggered = !warmingUp &&
            framesSinceOnset > holdOffFrames &&
            energy > threshold * noiseFloor &&
            energy > attackRatio * envelopeTwoFramesAgo &&
            energy > minRms * minRms

        // Track background noise. Loud frames adapt it only very slowly, so a single impact
        // doesn't raise the floor, but a lasting change in background noise eventually does.
        val alpha = when {
            warmingUp -> 0.1
            triggered || framesSinceOnset <= holdOffFrames -> 0.0
            energy > threshold * noiseFloor -> 0.0002
            else -> 0.002
        }
        noiseFloor += alpha * (energy - noiseFloor)
        noiseFloor = max(noiseFloor, 1e-12)

        envelopeTwoFramesAgo = envelope
        envelope = max(energy, envelope * envelopeDecay)

        if (!triggered) return null
        framesSinceOnset = 0
        return locateOnset()
    }

    /** Finds the first sample of the impact in the previous + current frame. */
    private fun locateOnset(): Onset {
        var peak = 0f
        for (s in previousFrame) peak = max(peak, abs(s))
        for (s in currentFrame) peak = max(peak, abs(s))
        val level = max(0.3f * peak, 4f * sqrt(noiseFloor).toFloat())

        for (i in 0 until frameSize) {
            if (abs(previousFrame[i]) >= level) {
                return Onset(frameStartIndex - frameSize + i, peak)
            }
        }
        for (i in 0 until frameSize) {
            if (abs(currentFrame[i]) >= level) {
                return Onset(frameStartIndex + i, peak)
            }
        }
        return Onset(frameStartIndex, peak)
    }

    companion object {
        const val DEFAULT_THRESHOLD_DB = 15f
    }
}
