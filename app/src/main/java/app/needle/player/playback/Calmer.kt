package app.needle.player.playback

import kotlin.math.exp

/** The music as [POINTS] slow levels, bass to treble, that drift after the sound and never jump. */
object Calmer {
    const val POINTS = 9

    /** Moves [now] a little towards [bands]; [seconds] is the time since the last step. */
    fun step(now: FloatArray, bands: FloatArray, seconds: Float): FloatArray {
        val time = seconds.coerceIn(0f, 0.1f)
        val part = 1 - exp(-PULL * time)
        val most = SPEED * time
        return FloatArray(POINTS) { i ->
            val middle = i * (bands.size - 1) / (POINTS - 1)
            var sum = 0f
            var n = 0
            for (b in maxOf(0, middle - 1)..minOf(bands.lastIndex, middle + 1)) { sum += bands[b]; n++ }
            now[i] + ((sum / n - now[i]) * part).coerceIn(-most, most)
        }
    }

    private const val PULL = 2.2f
    private const val SPEED = 1.2f // of the full height, per second
}
