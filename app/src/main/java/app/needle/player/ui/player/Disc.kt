package app.needle.player.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size
import app.needle.player.library.Song
import app.needle.player.ui.Art
import app.needle.player.ui.theme.LocalLook

/** The cover. As a record it turns round, spins up with the music and coasts to a stop. */
@Composable
fun Disc(song: Song?, px: Int, record: Boolean, playing: Boolean, spin: Boolean, frame: () -> Float, corner: () -> Float, modifier: Modifier = Modifier) {
    val round by animateFloatAsState(if (record) 1f else 0f, spring(0.75f, 260f), label = "round")
    val arm by animateFloatAsState(if (record && playing) 1f else 0f, tween(700), label = "arm")
    var angle by remember { mutableFloatStateOf(0f) }
    val look = LocalLook.current
    val c = look.colors

    LaunchedEffect(record, playing, spin) {
        if (!record || !spin) return@LaunchedEffect
        var speed = if (playing) 0f else FULL
        eachFrame({ playing || speed > 0.5f }) { dt ->
            speed += ((if (playing) FULL else 0f) - speed) * (dt * 2.2f)
            angle = (angle + speed * dt) % 360f
        }
    }

    Box(modifier) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                // Only while it changes shape. A full record turns inside, or its edge and shadow would be worked out anew every frame.
                if (round < 0.999f) rotationZ = angle * round
                shadowElevation = 18.dp.toPx()
                val square = corner()
                shape = RoundedCornerShape(CornerSize(square + (size.minDimension / 2 - square) * round.coerceIn(0f, 1f)))
                clip = true
            },
        ) {
            // Drawn once and then only turned.
            Box(Modifier.fillMaxSize().graphicsLayer { if (round >= 0.999f) rotationZ = angle; compositingStrategy = CompositingStrategy.Offscreen }) {
            Art(song, px, Modifier.fillMaxSize())
            look.theme.cover.let { cover ->
                // Keeps the picture's light and dark and swaps its colours.
                if (cover.tint != null) Canvas(Modifier.fillMaxSize()) { drawRect(Color(cover.tint), alpha = cover.tintStrength, blendMode = BlendMode.Color) }
            }
            if (song != null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = frame() * (1f - round).coerceIn(0f, 1f) }) {
                with(look) { coverFrame(song.key.hashCode()) }
            }
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = round.coerceIn(0f, 1f) }) {
                val r = size.minDimension / 2
                val unit = size.minDimension / DRAWN_AT
                for (i in 0 until 13) drawCircle(Color.Black.copy(alpha = if (i % 4 == 0) 0.34f else 0.16f), r * (0.36f + i * 0.049f), style = Stroke(1.2f * unit))
                drawCircle(Color.Black.copy(alpha = 0.55f), r, style = Stroke(r * 0.05f))
                drawCircle(Color.Black.copy(alpha = 0.5f), r * 0.3f, style = Stroke(2 * unit))
                drawCircle(c.background, r * 0.055f)
                drawCircle(Color.White.copy(alpha = 0.35f), r * 0.055f, style = Stroke(unit))
            }
            }
        }
        // Light on the vinyl stays where it is while the record turns.
        if (round > 0.01f) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = round.coerceIn(0f, 1f); compositingStrategy = CompositingStrategy.Offscreen }) {
            val r = size.minDimension / 2
            val shine = Color.White.copy(alpha = 0.13f)
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent, 0.10f to shine, 0.2f to Color.Transparent, 0.5f to Color.Transparent,
                    0.60f to shine, 0.7f to Color.Transparent, 1f to Color.Transparent,
                ), r,
            )
        }
        if (round > 0.01f) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = round.coerceIn(0f, 1f) }) {
            val unit = size.minDimension / DRAWN_AT
            val pivot = Offset(size.width * 0.99f, size.height * 0.02f)
            rotate(-26f + 26f * arm, pivot) {
                val elbow = Offset(size.width * 0.93f, size.height * 0.52f)
                val tip = Offset(size.width * 0.79f, size.height * 0.68f)
                for ((color, width) in listOf(Color.Black.copy(alpha = 0.35f) to 9 * unit, Color(0xFFDDE2EA) to 5 * unit)) {
                    drawLine(color, pivot, elbow, width, StrokeCap.Round)
                    drawLine(color, elbow, tip, width, StrokeCap.Round)
                }
                drawLine(c.accent, Offset(tip.x + size.width * 0.03f, tip.y - size.height * 0.035f), tip, 12 * unit, StrokeCap.Round)
            }
            drawCircle(Color(0xFF2A2D36), 17 * unit, pivot)
            drawCircle(Color(0xFFDDE2EA), 8 * unit, pivot)
        }
    }
}

/** The record is drawn for a cover this wide; everything on it shrinks along in the small bar. */
private const val DRAWN_AT = 320f
private const val FULL = 110f // degrees a second: a calm turn
