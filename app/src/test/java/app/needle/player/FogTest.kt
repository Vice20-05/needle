package app.needle.player

import app.needle.player.playback.Fog
import app.needle.player.playback.Moment
import app.needle.player.playback.Spectrum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class FogTest {
    /** Plays a beat, two hits a second, around [loud] decibels, and returns what the fog did at every frame. */
    private fun play(fog: Fog, seconds: Int, loud: Float, swing: Float, fps: Int = 60): List<FloatArray> =
        (0 until seconds * fps).map { i ->
            val beat = sin(2 * Math.PI * 2 * i / fps).toFloat()
            val height = ((loud + 60) / 60 + beat * swing / 60).coerceIn(0f, 1f)
            fog.step(FloatArray(Spectrum.BANDS) { height }, Moment(i * 1000L / fps, loud + beat * swing, loud + beat * swing), 1f / fps)
            floatArrayOf(fog.bass, fog.level, fog.bands[5])
        }

    private fun List<FloatArray>.reach(what: Int) = maxOf { it[what] } - minOf { it[what] }

    @Test fun `a wall of loud metal still moves the fog`() {
        val end = play(Fog(), 30, loud = -9f, swing = 3f).takeLast(300)
        assertTrue("bass ${end.reach(0)}", end.reach(0) > 0.4f)
        assertTrue("bands ${end.reach(2)}", end.reach(2) > 0.4f)
    }

    @Test fun `a quiet song moves it as much as a loud one`() {
        val quiet = play(Fog(), 30, loud = -32f, swing = 3f).takeLast(300)
        val loud = play(Fog(), 30, loud = -9f, swing = 3f).takeLast(300)
        assertEquals(loud.reach(0), quiet.reach(0), 0.1f)
    }

    @Test fun `loud parts lift the fog higher than quiet parts`() {
        val fog = Fog()
        val chorus = play(fog, 15, loud = -9f, swing = 1f).takeLast(120).map { it[1] }.average()
        val verse = play(fog, 12, loud = -19f, swing = 1f).takeLast(120).map { it[1] }.average()
        assertTrue("$verse $chorus", chorus > 0.8 && verse < chorus - 0.4)
    }

    @Test fun `a fast kick still goes dark in between`() {
        val fog = Fog()
        val end = (0 until 20 * 60).map { i ->
            val hit = i % 22 < 9 // 160 beats a minute
            fog.step(FloatArray(Spectrum.BANDS) { 0.7f }, Moment(i * 16L, -9f, if (hit) -8f else -24f), 1 / 60f)
            floatArrayOf(fog.bass)
        }.takeLast(300)
        assertTrue("${end.reach(0)}", end.reach(0) > 0.55f)
    }

    @Test fun `silence is not lit`() {
        val fog = Fog()
        repeat(600) { fog.step(FloatArray(Spectrum.BANDS), Moment(it * 16L, -90f, -90f), 1 / 60f) }
        assertTrue(fog.level < 0.01f && fog.bass < 0.01f && fog.bands.all { it < 0.01f })
    }

    @Test fun `it swells and never flashes`() {
        val all = play(Fog(), 20, loud = -20f, swing = 18f)
        assertTrue(all.zipWithNext().all { (a, b) -> a.indices.all { abs(a[it] - b[it]) <= 0.3f } })
        assertTrue(all.all { now -> now.all { it in 0f..1f } })
    }

    @Test fun `it looks the same at 60 and 120 frames a second`() {
        val slow = play(Fog(), 20, -12f, 4f, 60).takeLast(300)
        val fast = play(Fog(), 20, -12f, 4f, 120).takeLast(600)
        assertEquals(slow.reach(0), fast.reach(0), 0.08f)
    }

    @Test fun `pausing lets it sink away slowly and completely`() {
        val fog = Fog()
        play(fog, 10, -12f, 6f)
        assertEquals(1f, fog.there, 0.01f)
        repeat(60) { fog.step(null, null, 1 / 60f) }
        assertTrue("after a second ${fog.there}", fog.there in 0.15f..0.6f && !fog.resting)
        repeat(60 * 5) { fog.step(null, null, 1 / 60f) }
        assertTrue(fog.resting && fog.there < 0.01f)
        assertTrue(fog.bass < 0.01f && fog.level < 0.01f && fog.bands.all { it < 0.01f })
    }

    @Test fun `a new song is judged on its own`() {
        val fog = Fog()
        play(fog, 20, -6f, 3f)
        fog.reset()
        val soft = play(fog, 6, -35f, 3f).takeLast(180)
        assertTrue("${soft.reach(0)}", soft.reach(0) > 0.4f)
    }

    @Test fun `the sound is measured in decibels with bass apart`() {
        fun tone(hz: Int, size: Double) = ShortArray(44_100) { (sin(2 * Math.PI * hz * it / 44_100) * size * 32_767).toInt().toShort() }
        fun last(sound: ShortArray) = Spectrum().apply { push(sound, 44_100, 0) }.momentAt(900)!!
        val bass = last(tone(60, 0.5)); val high = last(tone(3_000, 0.5)); val soft = last(tone(3_000, 0.05))
        assertEquals(-9f, bass.loudDb, 1f)
        assertEquals(20f, high.loudDb - soft.loudDb, 1f)
        assertTrue(bass.bassDb > high.bassDb + 25)
    }
}
