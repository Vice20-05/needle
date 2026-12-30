package app.needle.player.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import app.needle.player.playback.AudioTap
import app.needle.player.playback.Fog
import kotlin.math.pow

/** The song's movement for everything in the player that reacts. Read it only while drawing. */
class Pulse {
    private val fog = Fog()
    private var frame by mutableIntStateOf(0)

    /** Reading this redraws with every step. */
    val now: Fog get() { frame; return fog }

    internal val resting get() = fog.resting
    internal fun reset() = fog.reset()
    internal fun step(playing: Boolean, seconds: Float) {
        fog.step(if (playing) AudioTap.bands() else null, if (playing) AudioTap.moment() else null, seconds)
        frame++
    }
}

/**
 * Calls [draw] with the seconds since the last time, at most 60 times a second also on a 120 Hz screen. Everything
 * that moves skips the same frames, so the screen really rests in between.
 */
suspend fun eachFrame(going: () -> Boolean, draw: (seconds: Float) -> Unit) {
    var last = withFrameNanos { it }
    while (going()) withFrameNanos { now ->
        if (!isDue(now, last)) return@withFrameNanos
        val seconds = ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        draw(seconds)
    }
}

/** Whether [now] is in another 60th of a second than [last]. A little late or early still counts on a 60 Hz screen. */
internal fun isDue(now: Long, last: Long) = now - last > 13_000_000 || now / 16_666_667 != last / 16_666_667

/** Rests, and costs nothing, when not [active] or when the music is paused. */
@Composable
fun rememberPulse(active: Boolean, playing: Boolean, songKey: String): Pulse {
    val pulse = remember { Pulse() }
    LaunchedEffect(songKey) { pulse.reset() }
    LaunchedEffect(active, playing) {
        eachFrame({ active && (playing || !pulse.resting) }) { pulse.step(playing, it) }
    }
    return pulse
}

/** A level from 0 to 1 as a theme wants to feel it: above 1, quiet sounds count more; below, only strong ones do. */
fun sensed(level: Float, sensitivity: Float): Float =
    if (sensitivity == 1f) level else level.coerceIn(0f, 1f).pow(1 / sensitivity.coerceAtLeast(0.2f))
