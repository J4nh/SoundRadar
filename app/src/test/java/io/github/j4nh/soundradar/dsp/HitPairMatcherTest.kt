package io.github.j4nh.soundradar.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HitPairMatcherTest {

    private fun runPipeline(signal: SyntheticSignal, distanceM: Double): List<MatchEvent> {
        val matcher = HitPairMatcher(SAMPLE_RATE, distanceM)
        val events = mutableListOf<MatchEvent>()
        for (onset in detectOnsets(signal.samples)) events += matcher.onOnset(onset)
        matcher.onTime(signal.samples.size.toLong())?.let { events += it }
        return events
    }

    private fun List<MatchEvent>.measurements() =
        filterIsInstance<MatchEvent.Measured>().map { it.measurement }

    @Test
    fun hitAndWallGiveCorrectSpeed() {
        val s = SyntheticSignal(1.5)
        s.impact(0.3)
        s.impact(0.7) // 400 ms later

        val m = runPipeline(s, distanceM = 8.0).measurements().single()

        assertEquals(20.0, m.speedMs, 0.2) // ±1 %
        assertEquals(72.0, m.speedKmh, 0.72)
    }

    @Test
    fun soundBeforeWindowIsIgnored() {
        // 8 m at max 45 m/s → wall cannot arrive before 178 ms.
        val s = SyntheticSignal(1.5)
        s.impact(0.3)
        s.impact(0.4, amplitude = 0.4f) // 100 ms: too fast, e.g. double contact
        s.impact(0.7)

        val m = runPipeline(s, distanceM = 8.0).measurements().single()

        assertEquals(0.4, m.dtSeconds, 0.001)
    }

    @Test
    fun quietSoundInWindowIsSkippedForLouderWallHit() {
        val s = SyntheticSignal(1.5)
        s.impact(0.3, amplitude = 0.5f)
        s.impact(0.5, amplitude = 0.05f) // faint click, e.g. a shoe squeak
        s.impact(0.7, amplitude = 0.5f)

        val m = runPipeline(s, distanceM = 8.0).measurements().single()

        assertEquals(0.4, m.dtSeconds, 0.001)
    }

    @Test
    fun footstepInWindowDoesNotMatter() {
        val s = SyntheticSignal(1.5)
        s.impact(0.3)
        s.footstep(0.45, amplitude = 0.5f)
        s.impact(0.7)

        val m = runPipeline(s, distanceM = 8.0).measurements().single()

        assertEquals(0.4, m.dtSeconds, 0.001)
    }

    @Test
    fun missingWallHitTimesOut() {
        val s = SyntheticSignal(4.0)
        s.impact(0.3)

        val events = runPipeline(s, distanceM = 8.0) // window ends at 8 / 3 = 2.67 s

        assertTrue(events.first() is MatchEvent.HitDetected)
        assertTrue(events.last() is MatchEvent.TimedOut)
        assertTrue(events.measurements().isEmpty())
    }

    @Test
    fun rallyGivesMeasurementPerHit() {
        val s = SyntheticSignal(4.0)
        s.impact(0.3); s.impact(0.7) // 20 m/s
        s.impact(1.5); s.impact(1.82) // 25 m/s
        s.impact(2.6); s.impact(3.1) // 16 m/s

        val speeds = runPipeline(s, distanceM = 8.0).measurements().map { it.speedMs }

        assertEquals(3, speeds.size)
        assertEquals(20.0, speeds[0], 0.2)
        assertEquals(25.0, speeds[1], 0.25)
        assertEquals(16.0, speeds[2], 0.16)
    }

    @Test
    fun cooldownIgnoresSoundsAfterMeasurement() {
        val matcher = HitPairMatcher(SAMPLE_RATE, distanceM = 8.0).apply { cooldownSeconds = 2.0 }
        fun at(s: Double) = Onset((s * SAMPLE_RATE).toLong(), 0.5f)

        assertEquals(1, (matcher.onOnset(at(0.3)) + matcher.onOnset(at(0.7))).measurements().size)
        // Return bounce and next hit within 2 s of the wall impact are ignored...
        assertTrue(matcher.onOnset(at(1.2)).isEmpty())
        assertTrue(matcher.onOnset(at(1.6)).isEmpty())
        assertTrue(matcher.isCoolingDown((2.6 * SAMPLE_RATE).toLong()))
        // ...after it, measuring resumes.
        matcher.onOnset(at(2.8))
        val m = matcher.onOnset(at(3.2)).measurements().single()
        assertEquals(0.4, m.dtSeconds, 0.001)
    }

    @Test
    fun lateSoundAfterTimeoutStartsNewHit() {
        val matcher = HitPairMatcher(SAMPLE_RATE, distanceM = 6.0) // window 133 ms .. 2 s
        matcher.onOnset(Onset(0, 0.5f))

        val events = matcher.onOnset(Onset(3L * SAMPLE_RATE, 0.5f))

        assertTrue(events[0] is MatchEvent.TimedOut)
        assertTrue(events[1] is MatchEvent.HitDetected)
        assertTrue(matcher.isWaitingForWall)
    }
}
