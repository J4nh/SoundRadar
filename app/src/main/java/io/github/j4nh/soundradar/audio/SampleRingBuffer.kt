package io.github.j4nh.soundradar.audio

/** Keeps the most recent [capacity] samples, addressed by absolute sample index. Thread-safe. */
class SampleRingBuffer(private val capacity: Int) {
    private val data = FloatArray(capacity)
    private var written = 0L

    @Synchronized
    fun write(samples: FloatArray, count: Int) {
        for (i in 0 until count) {
            data[((written + i) % capacity).toInt()] = samples[i]
        }
        written += count
    }

    /** Absolute index one past the newest sample. */
    @get:Synchronized
    val endIndex: Long get() = written

    /** Copies samples [from, to), clamped to what is still in the buffer. */
    @Synchronized
    fun read(from: Long, to: Long): FloatArray {
        val start = maxOf(from, written - capacity, 0L)
        val end = minOf(to, written)
        if (end <= start) return FloatArray(0)
        return FloatArray((end - start).toInt()) { data[((start + it) % capacity).toInt()] }
    }

    @Synchronized
    fun clear() {
        written = 0
    }
}
