package io.github.j4nh.soundradar.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OnsetDetectorTest {
    private val toleranceSamples = SAMPLE_RATE / 5000 // 0.2 ms

    @Test
    fun singleImpactDetectedWithSubMillisecondAccuracy() {
        val s = SyntheticSignal(1.0)
        val start = s.impact(0.5)

        val onsets = detectOnsets(s.samples)

        assertEquals(1, onsets.size)
        assertTrue("off by ${onsets[0].sampleIndex - start}", abs(onsets[0].sampleIndex - start) <= toleranceSamples)
    }

    @Test
    fun quietBackgroundProducesNoOnsets() {
        assertEquals(emptyList<Onset>(), detectOnsets(SyntheticSignal(3.0).samples))
    }

    @Test
    fun earlyEchoesDoNotCreateExtraOnsets() {
        val s = SyntheticSignal(1.0)
        s.impact(0.3)
        s.echo(0.3, delayMs = 12.0, amplitude = 0.25f)
        s.echo(0.3, delayMs = 35.0, amplitude = 0.15f)

        assertEquals(1, detectOnsets(s.samples).size)
    }

    @Test
    fun footstepIsNotDetected() {
        val s = SyntheticSignal(1.0)
        s.footstep(0.4, amplitude = 0.3f)

        assertEquals(emptyList<Onset>(), detectOnsets(s.samples))
    }

    @Test
    fun impactSpanningChunkBoundaryIsDetectedOnce() {
        val s = SyntheticSignal(1.0)
        // Chunk size 960: put the impact just before the boundary at sample 480_00 / 960 = 50.
        val start = s.impact(48_000.0 * 0.5 / SAMPLE_RATE - 10.0 / SAMPLE_RATE)

        for (chunk in listOf(960, 100, 1, 4096)) {
            val onsets = detectOnsets(s.samples, chunkSize = chunk)
            assertEquals("chunk $chunk", 1, onsets.size)
            assertTrue("chunk $chunk", abs(onsets[0].sampleIndex - start) <= toleranceSamples)
        }
    }

    @Test
    fun twoImpactsBothDetected() {
        val s = SyntheticSignal(1.5)
        val a = s.impact(0.3)
        val b = s.impact(0.75, amplitude = 0.3f)

        val onsets = detectOnsets(s.samples)

        assertEquals(2, onsets.size)
        assertTrue(abs(onsets[0].sampleIndex - a) <= toleranceSamples)
        assertTrue(abs(onsets[1].sampleIndex - b) <= toleranceSamples)
    }

    @Test
    fun impactInReverberantTailStillDetected() {
        val s = SyntheticSignal(1.5)
        s.impact(0.3, decayMs = 150.0) // long room reverb
        val b = s.impact(0.5, amplitude = 0.5f)

        val onsets = detectOnsets(s.samples)

        assertEquals(2, onsets.size)
        assertTrue(abs(onsets[1].sampleIndex - b) <= toleranceSamples)
    }
}
