package io.github.j4nh.soundradar.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Reads mono 16-bit microphone audio and hands it out as floats in [-1, 1].
 *
 * Prefers the UNPROCESSED source: the default sources apply automatic gain control and noise
 * suppression, which flatten exactly the sharp transients we are trying to time.
 */
class AudioCapture(private val context: Context) {
    val sampleRate = 48_000

    /** Name of the audio source actually in use, for display. */
    var sourceName: String = "-"
        private set

    /**
     * Records until the calling coroutine is cancelled. [onChunk] receives the samples, the number
     * of valid samples and the absolute index of the first sample since recording started.
     */
    @SuppressLint("MissingPermission") // Caller checks RECORD_AUDIO before starting.
    suspend fun run(onChunk: (samples: FloatArray, count: Int, startIndex: Long) -> Unit) {
        val unprocessed = context.getSystemService(AudioManager::class.java)
            .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val source = if (unprocessed) {
            MediaRecorder.AudioSource.UNPROCESSED
        } else {
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        }
        sourceName = if (unprocessed) "Unprocessed" else "Voice recognition"

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        check(minBuffer > 0) { "Audio recording at $sampleRate Hz is not supported" }
        val record = AudioRecord(
            source, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer * 4, sampleRate / 2 * 2),
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) { "Microphone could not be opened" }

        val chunk = sampleRate / 50 // 20 ms
        val shorts = ShortArray(chunk)
        val floats = FloatArray(chunk)
        var index = 0L
        try {
            record.startRecording()
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = record.read(shorts, 0, chunk)
                if (n < 0) error("Microphone read failed ($n)")
                for (i in 0 until n) floats[i] = shorts[i] / 32768f
                onChunk(floats, n, index)
                index += n
            }
        } finally {
            record.stop()
            record.release()
        }
    }
}
