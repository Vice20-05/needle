package app.needle.player

import app.needle.player.playback.Spectrum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpectrumTest {
    private val rate = 44_100
    private fun tone(hz: Int, ms: Int, level: Double = 0.8) =
        ShortArray(rate * ms / 1000) { (sin(2 * PI * hz * it / rate) * level * 32767).toInt().toShort() }
    private fun FloatArray.peak() = indices.maxBy { this[it] }

    @Test fun `nothing played gives a flat line`() = assertTrue(Spectrum().at(0).all { it == 0f })

    @Test fun `silence gives a flat line`() {
        val s = Spectrum(); s.push(ShortArray(rate), rate, 0)
        assertTrue(s.at(500).all { it == 0f })
    }

    @Test fun `bass is left and treble is right`() {
        val low = Spectrum().apply { push(tone(100, 1000), rate, 0) }.at(800)
        val high = Spectrum().apply { push(tone(8000, 1000), rate, 0) }.at(800)
        assertEquals(Spectrum.BANDS, low.size)
        assertTrue("${low.peak()} ${high.peak()}", low.peak() < 8 && high.peak() > 16)
        assertTrue((low + high).all { it in 0f..1f })
    }

    @Test fun `shows the moment that is heard and not the newest audio`() {
        val s = Spectrum(); s.push(tone(100, 1000), rate, 0); s.push(tone(8000, 1000), rate, 1000)
        assertTrue(s.at(800).peak() < 8)
        assertTrue(s.at(1900).peak() > 16)
    }

    @Test fun `clearing forgets old audio`() {
        val s = Spectrum(); s.push(tone(100, 1000), rate, 0); s.clear()
        assertTrue(s.at(500).all { it == 0f })
    }

    @Test fun `bars never jump`() {
        val s = Spectrum()
        repeat(10) { s.push(if (it % 2 == 0) tone(100, 100, 1.0) else ShortArray(rate / 10), rate, it * 100L) }
        val frames = (0L..1000L step 16).map { s.at(it) }
        val jump = frames.zipWithNext().maxOf { (a, b) -> a.indices.maxOf { abs(a[it] - b[it]) } }
        assertTrue("jump $jump", jump <= 0.35f)
    }
}
