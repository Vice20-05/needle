package app.needle.player.playback

import kotlin.math.exp

// ---- Things to tweak ------------------------------------------------------------------------------

/** How strongly the fog reacts. 1 is normal, 1.5 is a lot, 0.5 is calm. */
const val FOG_STRENGTH = 1.0f

/** Seconds the fog takes to light up on a kick, and to fade after it. */
const val KICK_UP = 0.05f
const val KICK_DOWN = 0.13f

/** Seconds the fog takes to rise when the song gets louder, and to sink when it gets quieter. */
const val RISE = 0.15f
const val SINK = 0.6f

/** How slowly it sinks away after pausing. */
const val SINK_AWAY = 0.9f

// ---------------------------------------------------------------------------------------------------

/** One instant of the song: overall loudness and bass, in decibels. */
class Moment(val atMs: Long, val loudDb: Float, val bassDb: Float)

/**
 * How the fog lies right now, all from 0 to 1. Every part of the sound is stretched between its own quiet and loud
 * of the last seconds, so a wall of metal moves the fog as much as a soft song does.
 */
class Fog {
    /** Bass to treble: each puff of fog follows one of them. */
    val bands = FloatArray(Spectrum.BANDS)

    /** How loud this part of the song is: the height of the fog. */
    var level = 0f
        private set

    /** The kick: the light inside the fog. */
    var bass = 0f
        private set

    /** Seconds of drifting so far. The fog moves a bit faster in loud parts. */
    var drift = 0f
        private set

    private val bandRange = Array(Spectrum.BANDS) { Range() }
    private val levelRange = Range(least = 0.24f, forget = 0.006f) // 12 dB, and it remembers the chorus
    private val bassRange = Range()

    /** Whether there is fog at all: 1 while music plays, 0 once it has sunk away. */
    var there = 0f
        private set

    val resting get() = there < 0.004f && level < 0.004f && bass < 0.004f && bands.all { it < 0.004f }

    /** Forget what was loud: a new song is judged on its own. */
    fun reset() { bandRange.forEach { it.clear() }; levelRange.clear(); bassRange.clear() }

    /** Moves on by [seconds]. Without sound the fog sinks. */
    fun step(sound: FloatArray?, moment: Moment?, seconds: Float) {
        val dt = seconds.coerceIn(0f, 0.05f)
        for (i in bands.indices) bands[i] = ease(bands[i], sound?.let { bandRange[i].place(it[i], dt) } ?: 0f, dt, 0.05f, if (sound != null) 0.2f else SINK_AWAY)
        val kick = moment?.let { bassRange.place(((it.bassDb + 60) / 60).coerceIn(0f, 1f), dt) } ?: 0f
        bass = ease(bass, kick * kick, dt, KICK_UP, if (sound != null) KICK_DOWN else SINK_AWAY)
        level = ease(level, moment?.let { levelRange.place(((it.loudDb + 50) / 50).coerceIn(0f, 1f), dt) } ?: 0f, dt, RISE, if (sound != null) SINK else SINK_AWAY)
        there = ease(there, if (sound != null) 1f else 0f, dt, 0.4f, SINK_AWAY)
        drift += dt * (0.7f + level)
    }

    private fun ease(now: Float, to: Float, dt: Float, up: Float, down: Float) =
        now + (to - now) * (1 - exp(-dt / if (to > now) up else down))

    /** The quietest and loudest of the last seconds. */
    private class Range(private val least: Float = 0.12f, private val forget: Float = 0.035f) {
        private var low = Float.NaN
        private var high = Float.NaN

        fun clear() { low = Float.NaN; high = Float.NaN }

        fun place(value: Float, dt: Float): Float {
            if (low.isNaN()) { low = value; high = value }
            high = maxOf(value, high - dt * forget)
            low = minOf(value, low + dt * 0.10f)
            // Measured down from the loudest, so a steadily loud song counts as loud. Near silence counts as nothing.
            val near = (1 - (high - value) / (high - low).coerceIn(least, least * 2.5f)).coerceIn(0f, 1f)
            return near * (value / 0.1f).coerceAtMost(1f)
        }
    }
}
