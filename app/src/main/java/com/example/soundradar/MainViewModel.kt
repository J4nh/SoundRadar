package com.example.soundradar

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.soundradar.audio.AudioCapture
import com.example.soundradar.audio.SampleRingBuffer
import com.example.soundradar.audio.WavWriter
import com.example.soundradar.dsp.HighPassFilter
import com.example.soundradar.dsp.HitPairMatcher
import com.example.soundradar.dsp.MatchEvent
import com.example.soundradar.dsp.Measurement
import com.example.soundradar.dsp.OnsetDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

enum class Status { Idle, Listening, WaitingForWall, CoolingDown }

/** Min/max envelope of a short audio clip with the detected hit and wall impact marked. */
class Waveform(val min: FloatArray, val max: FloatArray, val hitFraction: Float, val wallFraction: Float)

data class UiState(
    val status: Status = Status.Idle,
    val distanceText: String = "6.0",
    val distanceValid: Boolean = true,
    val thresholdDb: Float = OnsetDetector.DEFAULT_THRESHOLD_DB,
    val maxSpeedKmh: Float = 160f,
    val cooldownSeconds: Float = 1f,
    val levelDb: Float = -90f,
    val audioSource: String = "-",
    val last: Measurement? = null,
    val history: List<Measurement> = emptyList(),
    val waveform: Waveform? = null,
    val message: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val capture = AudioCapture(application)
    private val sampleRate = capture.sampleRate
    private val ring = SampleRingBuffer(sampleRate * 10)
    private val detector = OnsetDetector(sampleRate)
    private val matcher = HitPairMatcher(sampleRate, distanceM = 6.0)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var listenJob: Job? = null

    // Settings survive app restarts so a session can't silently run with the default distance.
    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    init {
        val defaults = UiState()
        setDistance(prefs.getString(KEY_DISTANCE, null) ?: defaults.distanceText)
        setThreshold(prefs.getFloat(KEY_THRESHOLD, defaults.thresholdDb))
        setMaxSpeed(prefs.getFloat(KEY_MAX_SPEED, defaults.maxSpeedKmh))
        setCooldown(prefs.getFloat(KEY_COOLDOWN, defaults.cooldownSeconds))
    }

    fun setDistance(text: String) {
        val value = text.replace(',', '.').toDoubleOrNull()
        val valid = value != null && value in 0.5..100.0
        if (valid) {
            matcher.distanceM = value
            prefs.edit { putString(KEY_DISTANCE, text) }
        }
        _state.update { it.copy(distanceText = text, distanceValid = valid) }
    }

    fun setThreshold(db: Float) {
        detector.thresholdDb = db
        prefs.edit { putFloat(KEY_THRESHOLD, db) }
        _state.update { it.copy(thresholdDb = db) }
    }

    fun setMaxSpeed(kmh: Float) {
        matcher.maxSpeedMs = kmh / 3.6
        prefs.edit { putFloat(KEY_MAX_SPEED, kmh) }
        _state.update { it.copy(maxSpeedKmh = kmh) }
    }

    fun setCooldown(seconds: Float) {
        matcher.cooldownSeconds = seconds.toDouble()
        prefs.edit { putFloat(KEY_COOLDOWN, seconds) }
        _state.update { it.copy(cooldownSeconds = seconds) }
    }

    fun clearHistory() {
        _state.update { it.copy(history = emptyList(), last = null, waveform = null) }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    fun toggleListening() {
        if (listenJob != null) stop() else start()
    }

    fun stop() {
        listenJob?.cancel()
        listenJob = null
        _state.update { it.copy(status = Status.Idle, levelDb = -90f) }
    }

    private fun start() {
        val filter = HighPassFilter(sampleRate)
        val filtered = FloatArray(sampleRate)
        detector.reset()
        matcher.reset()
        ring.clear()
        var pendingWaveform: Measurement? = null
        var chunksSinceLevel = 0

        _state.update { it.copy(status = Status.Listening, message = null) }
        listenJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                capture.run { samples, count, startIndex ->
                    ring.write(samples, count)
                    filter.process(samples, filtered, count)

                    val events = ArrayList<MatchEvent>()
                    for (onset in detector.process(filtered, count, startIndex)) {
                        events += matcher.onOnset(onset)
                    }
                    matcher.onTime(startIndex + count)?.let { events += it }
                    for (event in events) {
                        if (event is MatchEvent.Measured) pendingWaveform = event.measurement
                        handle(event)
                    }
                    if (_state.value.status == Status.CoolingDown && !matcher.isCoolingDown(startIndex + count)) {
                        _state.update { it.copy(status = Status.Listening) }
                    }

                    // Draw the waveform once a little audio after the wall impact has arrived.
                    pendingWaveform?.let { m ->
                        if (ring.endIndex >= m.wallSample + sampleRate / 5) {
                            val waveform = buildWaveform(m)
                            _state.update { it.copy(waveform = waveform) }
                            pendingWaveform = null
                        }
                    }

                    if (++chunksSinceLevel >= 3) {
                        chunksSinceLevel = 0
                        var peak = 0f
                        for (i in 0 until count) peak = max(peak, abs(samples[i]))
                        val db = if (peak > 0) 20 * log10(peak) else -90f
                        _state.update { it.copy(levelDb = db, audioSource = capture.sourceName) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                listenJob = null
                _state.update {
                    it.copy(status = Status.Idle, message = "Microphone error: ${e.message}")
                }
            }
        }
    }

    private fun handle(event: MatchEvent) {
        when (event) {
            is MatchEvent.HitDetected -> _state.update { it.copy(status = Status.WaitingForWall) }
            is MatchEvent.TimedOut -> _state.update {
                // A newer hit may already be pending (onOnset can emit TimedOut + HitDetected).
                it.copy(status = if (matcher.isWaitingForWall) Status.WaitingForWall else Status.Listening)
            }
            is MatchEvent.Measured -> _state.update {
                it.copy(
                    status = if (matcher.cooldownSeconds > 0) Status.CoolingDown else Status.Listening,
                    last = event.measurement,
                    history = (listOf(event.measurement) + it.history).take(20),
                )
            }
        }
    }

    private fun buildWaveform(m: Measurement): Waveform {
        val margin = sampleRate / 10L
        val from = m.hitSample - margin
        val clip = ring.read(from, m.wallSample + margin)
        val columns = 300
        val mins = FloatArray(columns)
        val maxs = FloatArray(columns)
        if (clip.isNotEmpty()) {
            for (c in 0 until columns) {
                val a = (c.toLong() * clip.size / columns).toInt()
                val b = max(a + 1, ((c + 1L) * clip.size / columns).toInt())
                var lo = 0f
                var hi = 0f
                for (i in a until min(b, clip.size)) {
                    lo = min(lo, clip[i]); hi = max(hi, clip[i])
                }
                mins[c] = lo; maxs[c] = hi
            }
        }
        // The clip may be clamped at the start if the hit is older than the buffer.
        val clipStart = m.wallSample + margin - clip.size
        val size = max(clip.size, 1).toFloat()
        return Waveform(
            mins, maxs,
            hitFraction = (m.hitSample - clipStart) / size,
            wallFraction = (m.wallSample - clipStart) / size,
        )
    }

    /** Saves the last 10 seconds of raw audio as a WAV file for offline analysis. */
    fun saveClip() {
        viewModelScope.launch {
            val message = withContext(Dispatchers.IO) {
                val end = ring.endIndex
                val samples = ring.read(end - sampleRate * 10L, end)
                if (samples.isEmpty()) return@withContext "Nothing recorded yet"
                val dir = getApplication<Application>().getExternalFilesDir(null)
                    ?: return@withContext "Storage not available"
                val name = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val file = File(dir, "soundradar_$name.wav")
                WavWriter.write(file, samples, sampleRate)
                "Saved ${file.name}"
            }
            _state.update { it.copy(message = message) }
        }
    }

    private companion object {
        const val KEY_DISTANCE = "distance"
        const val KEY_THRESHOLD = "thresholdDb"
        const val KEY_MAX_SPEED = "maxSpeedKmh"
        const val KEY_COOLDOWN = "cooldownSeconds"
    }
}
