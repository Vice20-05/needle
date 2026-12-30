package app.needle.player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.needle.player.playback.AudioTap
import app.needle.player.playback.Calmer
import app.needle.player.playback.Spectrum

/** The music as slow heights. Read them only while drawing. Rests, and costs nothing, when paused or off screen. */
@Composable
private fun rememberMusic(active: Boolean, playing: Boolean): () -> FloatArray {
    var line by remember { mutableStateOf(FloatArray(Calmer.POINTS)) }
    LaunchedEffect(active, playing) {
        val silence = FloatArray(Spectrum.BANDS)
        eachFrame({ active && (playing || line.any { it > 0.004f }) }) { line = Calmer.step(line, if (playing) AudioTap.bands() else silence, it) }
    }
    return remember { { line } }
}

/** One thin line in the free space under the buttons. */
@Composable
fun MusicLine(active: Boolean, playing: Boolean, color: Color, strength: Float, sensitivity: Float, modifier: Modifier) {
    val music = rememberMusic(active, playing)
    val path = remember { Path() }
    Canvas(modifier.navigationBarsPadding().padding(bottom = 8.dp).height(STRIP)) {
        val line = music()
        val step = size.width / (line.size - 1)
        fun y(i: Int) = size.height * (0.62f - 0.5f * sensed(line[i], sensitivity) * strength)
        path.rewind()
        path.moveTo(0f, y(0))
        for (i in 1 until line.size) path.cubicTo((i - 0.5f) * step, y(i - 1), (i - 0.5f) * step, y(i), i * step, y(i))
        drawPath(path, color, style = Stroke(1.5.dp.toPx()))
    }
}
