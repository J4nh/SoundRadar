package io.github.j4nh.soundradar.dsp

data class Measurement(
    val hitSample: Long,
    val wallSample: Long,
    val dtSeconds: Double,
    val distanceM: Double,
) {
    val speedMs: Double get() = distanceM / dtSeconds
    val speedKmh: Double get() = speedMs * 3.6
}

sealed interface MatchEvent {
    /** A first impact (the hit) was heard; now waiting for the wall impact. */
    data class HitDetected(val onset: Onset) : MatchEvent
    data class Measured(val measurement: Measurement) : MatchEvent
    /** No plausible wall impact arrived in time; the hit was discarded. */
    data class TimedOut(val hit: Onset) : MatchEvent
}

/**
 * Pairs onsets into hit → wall measurements.
 *
 * The phone is assumed to lie halfway between the hitter and the wall, so both sounds travel
 * the same distance to the microphone and the time between them is exactly the flight time.
 *
 * After a hit, the wall impact must arrive within the window [distance / maxSpeed,
 * distance / minSpeed]. Onsets before the window (echoes, double contacts) are ignored. The first
 * onset inside the window that is at least [minRelativeStrength] × the hit's strength is taken as
 * the wall impact; with the phone at the midpoint, both impacts should be about equally loud,
 * so quieter sounds like footsteps are skipped.
 *
 * After a measurement, all onsets are ignored for [cooldownSeconds] (counted from the wall
 * impact), which limits how often speeds are measured and skips the ball's return bounces.
 */
class HitPairMatcher(
    private val sampleRate: Int,
    distanceM: Double,
    maxSpeedMs: Double = 45.0,
    minSpeedMs: Double = 3.0,
) {
    @Volatile var distanceM: Double = distanceM
    @Volatile var maxSpeedMs: Double = maxSpeedMs
    @Volatile var minSpeedMs: Double = minSpeedMs
    @Volatile var cooldownSeconds: Double = 0.0
    var minRelativeStrength = 0.25f

    private var pendingHit: Onset? = null
    private var lastWallSample: Long? = null

    val isWaitingForWall: Boolean get() = pendingHit != null

    fun isCoolingDown(currentSample: Long): Boolean {
        val wall = lastWallSample ?: return false
        return (currentSample - wall).toDouble() / sampleRate < cooldownSeconds
    }

    fun onOnset(onset: Onset): List<MatchEvent> {
        if (isCoolingDown(onset.sampleIndex)) return emptyList()
        val hit = pendingHit ?: return startWaiting(onset)

        val dt = (onset.sampleIndex - hit.sampleIndex).toDouble() / sampleRate
        val minDt = distanceM / maxSpeedMs
        val maxDt = distanceM / minSpeedMs
        return when {
            dt < minDt -> emptyList()
            dt > maxDt -> listOf(MatchEvent.TimedOut(hit)) + startWaiting(onset)
            onset.strength < minRelativeStrength * hit.strength -> emptyList()
            else -> {
                pendingHit = null
                lastWallSample = onset.sampleIndex
                listOf(MatchEvent.Measured(Measurement(hit.sampleIndex, onset.sampleIndex, dt, distanceM)))
            }
        }
    }

    /** Call regularly with the latest processed sample index so stale hits time out. */
    fun onTime(currentSample: Long): MatchEvent? {
        val hit = pendingHit ?: return null
        val maxDt = distanceM / minSpeedMs
        if ((currentSample - hit.sampleIndex).toDouble() / sampleRate <= maxDt) return null
        pendingHit = null
        return MatchEvent.TimedOut(hit)
    }

    fun reset() {
        pendingHit = null
        lastWallSample = null
    }

    private fun startWaiting(onset: Onset): List<MatchEvent> {
        pendingHit = onset
        return listOf(MatchEvent.HitDetected(onset))
    }
}
