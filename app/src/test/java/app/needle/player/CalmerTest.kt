package app.needle.player

import app.needle.player.playback.Calmer
import app.needle.player.playback.Spectrum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CalmerTest {
    private val quiet = FloatArray(Spectrum.BANDS)
    private val loud = FloatArray(Spectrum.BANDS) { 1f }
    private val flat = FloatArray(Calmer.POINTS)

    @Test fun `never moves more than two percent in one frame`() {
        var now = flat
        repeat(600) { frame ->
            val next = Calmer.step(now, if (frame / 7 % 2 == 0) loud else quiet, 1 / 60f)
            assertTrue(next.indices.all { abs(next[it] - now[it]) <= 0.0201f })
            now = next
        }
    }

    @Test fun `follows music that stays loud`() {
        var now = flat
        repeat(240) { now = Calmer.step(now, loud, 1 / 60f) }
        assertTrue(now.all { it > 0.8f && it <= 1f })
    }

    @Test fun `moves the same at 60 and 120 frames a second`() {
        var slow = flat; var fast = flat
        repeat(30) { slow = Calmer.step(slow, loud, 1 / 60f) }
        repeat(60) { fast = Calmer.step(fast, loud, 1 / 120f) }
        assertTrue(slow[4] < 0.9f)
        assertEquals(slow[4], fast[4], 0.02f)
    }

    @Test fun `a long pause between frames does not make it jump`() =
        assertTrue(Calmer.step(flat, loud, 3f).all { it <= 0.13f })

    @Test fun `stays flat in silence`() = assertTrue(Calmer.step(flat, quiet, 1 / 60f).all { it == 0f })
}
