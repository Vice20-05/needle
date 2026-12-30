package app.needle.player.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/** Turns decoded audio into [BANDS] bar heights, kept with their time so they match what is heard. */
class Spectrum {
    private class Frame(val atMs: Long, val bands: FloatArray, val moment: Moment)

    private val frames = ArrayDeque<Frame>()
    private val window = FloatArray(SIZE)
    private var filled = 0
    private var last = FloatArray(BANDS)
    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private val hann = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / SIZE)).toFloat() }
    private val flat = FloatArray(BANDS)

    /** Mono samples; [atMs] is the position in the song of the first one. */
    @Synchronized
    fun push(pcm: ShortArray, rate: Int, atMs: Long) {
        val hop = rate / 60
        for (i in pcm.indices) {
            window[filled++] = pcm[i] / 32768f
            if (filled == SIZE) {
                last = limited(measure(rate))
                val at = atMs + (i - SIZE / 2) * 1000L / rate
                frames += Frame(at, last, moment(at, rate))
                if (frames.size > KEEP) frames.removeFirst()
                System.arraycopy(window, hop, window, 0, SIZE - hop)
                filled = SIZE - hop
            }
        }
    }

    @Synchronized
    fun at(positionMs: Long): FloatArray {
        val frame = frames.lastOrNull { it.atMs <= positionMs } ?: return flat
        return if (positionMs - frame.atMs > 300) flat else frame.bands
    }

    /** Loudness and bass at that moment, or null when nothing was heard there. */
    @Synchronized
    fun momentAt(positionMs: Long): Moment? =
        frames.lastOrNull { it.atMs <= positionMs }?.takeIf { positionMs - it.atMs <= 300 }?.moment

    @Synchronized
    fun clear() { frames.clear(); filled = 0; last = FloatArray(BANDS) }

    /** Bars rise and fall in small steps: smooth to look at and never a flash. */
    private fun limited(target: FloatArray) =
        FloatArray(BANDS) { last[it] + (target[it] - last[it]).coerceIn(-0.08f, 0.25f) }

    private fun measure(rate: Int): FloatArray {
        for (i in 0 until SIZE) { re[i] = window[i] * hann[i]; im[i] = 0f }
        fft()
        return FloatArray(BANDS) { band ->
            val from = (edge(band) * SIZE / rate).toInt().coerceIn(1, SIZE / 2 - 1)
            val to = (edge(band + 1) * SIZE / rate).toInt().coerceIn(from, SIZE / 2 - 1)
            var top = 0f
            for (bin in from..to) top = maxOf(top, hypot(re[bin], im[bin]))
            // Treble is quieter in real music, so it gets a gentle lift.
            val db = 20 * log10(top / (SIZE / 4f) + 1e-9f) + 12f * band / BANDS
            ((db + 60) / 60).coerceIn(0f, 1f)
        }
    }

    /** Reads the window and the bass bins that [measure] just worked out. */
    private fun moment(at: Long, rate: Int): Moment {
        var all = 0f
        for (sample in window) all += sample * sample
        var low = 0f
        for (bin in (40 * SIZE / rate).coerceAtLeast(1)..130 * SIZE / rate) low += re[bin] * re[bin] + im[bin] * im[bin]
        return Moment(at, 10 * log10(all / SIZE + 1e-9f), 10 * log10(low / (SIZE / 4f) / (SIZE / 4f) + 1e-9f))
    }

    private fun edge(band: Int) = 40.0 * 400.0.pow(band.toDouble() / BANDS)

    private fun fft() {
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= SIZE) {
            val step = SIZE / len
            for (start in 0 until SIZE step len) for (k in 0 until len / 2) {
                val wr = COS[k * step]; val wi = SIN[k * step]
                val a = start + k; val b = a + len / 2
                val xr = re[b] * wr - im[b] * wi; val xi = re[b] * wi + im[b] * wr
                re[b] = re[a] - xr; im[b] = im[a] - xi
                re[a] += xr; im[a] += xi
            }
            len = len shl 1
        }
    }

    companion object {
        const val BANDS = 24
        private const val SIZE = 2048
        private const val KEEP = 1200 // 20 seconds: the player decodes well ahead
        private val COS = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
        private val SIN = FloatArray(SIZE / 2) { -sin(2 * PI * it / SIZE).toFloat() }
    }
}
