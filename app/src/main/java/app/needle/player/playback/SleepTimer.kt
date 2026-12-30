package app.needle.player.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface Sleep {
    data object Off : Sleep
    data object AfterSong : Sleep
    data class In(val leftMs: Long) : Sleep
}

class SleepTimer(
    private val scope: CoroutineScope,
    private val setVolume: (Float) -> Unit,
    private val pause: () -> Unit,
) {
    private val mutable = MutableStateFlow<Sleep>(Sleep.Off)
    val state: StateFlow<Sleep> = mutable
    private var job: Job? = null
    private var fading = false

    fun start(minutes: Int) {
        cancel()
        job = scope.launch {
            var left = minutes * 60_000L
            while (left > 0) {
                mutable.value = Sleep.In(left)
                val step = if (left > FADE_MS) minOf(1_000, left - FADE_MS) else {
                    fading = true
                    setVolume(left / FADE_MS.toFloat())
                    250
                }
                delay(step)
                left -= step
            }
            pause()
            mutable.value = Sleep.Off
            endFade()
        }
    }

    fun afterSong() { cancel(); mutable.value = Sleep.AfterSong }

    fun cancel() { job?.cancel(); job = null; endFade(); mutable.value = Sleep.Off }

    /** Call when a song has played to its end. True when the music should stop here. */
    fun songEnded(): Boolean = (mutable.value == Sleep.AfterSong).also { if (it) mutable.value = Sleep.Off }

    private fun endFade() { if (fading) { fading = false; setVolume(1f) } }

    private companion object { const val FADE_MS = 5_000L }
}
