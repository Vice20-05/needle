package app.needle.player.ui.player

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import app.needle.player.playback.FOG_STRENGTH
import kotlin.math.hypot

private const val PUFFS = 18
private const val PUFF = 128

/** One soft white puff, drawn many times in different sizes and colours. */
private val puff by lazy {
    val dots = IntArray(PUFF * PUFF) {
        val far = hypot(it % PUFF - PUFF / 2f + 0.5f, it / PUFF - PUFF / 2f + 0.5f) / (PUFF / 2f)
        val near = (1 - far).coerceIn(0f, 1f)
        android.graphics.Color.argb((255 * near * near * (3 - 2 * near)).toInt(), 255, 255, 255)
    }
    Bitmap.createBitmap(dots, PUFF, PUFF, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Cold fog that rises from the ground with the song and lights up on the kick. */
@Composable
fun StreetFog(pulse: Pulse, color: Color, second: Color, dark: Boolean, strength: Float, sensitivity: Float, modifier: Modifier) {
    val power = FOG_STRENGTH * strength
    val cold = remember(color) { ColorFilter.tint(color) }
    val warm = remember(second) { ColorFilter.tint(second) }
    Canvas(modifier.height(210.dp)) {
        val fog = pulse.now
        if (fog.there < 0.004f) return@Canvas
        val unit = size.width / 330f
        for (i in 0 until PUFFS) {
            val band = (sensed(fog.bands[i * 5 % fog.bands.size], sensitivity) * power).coerceAtMost(1f)
            val lane = i % 4
            val way = (9 + i % 5 * 5) * (if (i % 2 == 0) -1 else 1)
            val x = (i * 67 + fog.drift * way).mod(510f) - 90
            val radius = 52 + 30 * band
            val up = (6 + lane * 21) * (sensed(fog.level, sensitivity) * power).coerceAtMost(1f) + 18 * band - 40 * (1 - fog.there)
            // Thinner towards the buttons, so they stay easy to read.
            val light = (0.05f + 0.24f * band + 0.20f * sensed(fog.bass, sensitivity) * power) * (1f - lane * 0.17f) * fog.there
            val scale = 2 * radius * unit / PUFF
            withTransform({
                translate((x - radius) * unit, size.height - (up + radius - 4) * unit)
                scale(scale, scale, Offset.Zero)
            }) {
                drawImage(puff, alpha = light.coerceIn(0f, 1f), colorFilter = if (i % 6 == 5) warm else cold, blendMode = if (dark) BlendMode.Plus else BlendMode.SrcOver)
            }
        }
    }
}
