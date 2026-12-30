package app.needle.player.ui.player

import kotlin.math.roundToInt
import app.needle.player.ui.theme.SeekSlot
import app.needle.player.ui.theme.LookColors
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import app.needle.player.ui.theme.SeekStyle
import app.needle.player.ui.theme.area
import app.needle.player.ui.theme.fitted
import app.needle.player.ui.theme.ink
import app.needle.player.ui.theme.readableOn
import app.needle.player.ui.themePicture
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.playback.PlayerLink
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.time
import kotlinx.coroutines.delay

@Composable
fun SeekBar(link: PlayerLink, songKey: String?, playing: Boolean, buttons: Color, awake: Boolean, pulse: Pulse, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val c = look.colors
    val slot = look.theme.seek
    val accent = slot.color?.let { readableOn(Color(it), c.background) } ?: buttons
    val dot = themePicture(look.file(slot.dot))
    // Seconds of moving so far; it stands still, and draws nothing new, while paused or out of sight.
    var clock by remember { mutableFloatStateOf(0f) }
    val moving = slot.moves && playing && awake
    LaunchedEffect(moving) {
        if (moving) eachFrame({ true }) { clock = (clock + it) % 600f }
    }
    val lively by animateFloatAsState(if (moving) 1f else 0f, tween(500), label = "lively")
    var position by remember(songKey) { mutableLongStateOf(link.positionMs()) }
    var length by remember(songKey) { mutableLongStateOf(link.durationMs()) }
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(songKey, playing) {
        while (true) { position = link.positionMs(); length = link.durationMs(); delay(if (playing) 200 else 1_000) }
    }
    val grown by animateFloatAsState(if (held != null) 1f else 0f, label = "seek")
    fun part() = held ?: if (length > 0) (position / length.toFloat()).coerceIn(0f, 1f) else 0f
    fun go(to: Float) { position = (to * length).toLong(); link.seekTo(position) }

    val path = remember { Path() }
    Column(modifier) {
        Canvas(
            // A layer of its own: when the bar moves, only the bar is drawn again.
            Modifier.fillMaxWidth().height(44.dp).graphicsLayer().pointerInput(songKey) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = (down.position.x / size.width).coerceIn(0f, 1f)
                    horizontalDrag(down.id) { it.consume(); held = (it.position.x / size.width).coerceIn(0f, 1f) }
                    held?.let(::go)
                    held = null
                }
            }.semantics {
                contentDescription = "Position in the song"
                stateDescription = "${time(position)} of ${time(length)}"
                progressBarRangeInfo = ProgressBarRangeInfo(part(), 0f..1f)
                setProgress { go(it.coerceIn(0f, 1f)); true }
            },
        ) {
            val bands = if (slot.style == SeekStyle.MUSIC) pulse.now.bands else null
            seekLine(slot, c, accent, part(), clock, lively, grown, dot?.image, look.turn(look.file(slot.dot)), path) { bands!![it % bands.size] }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(time((part() * length).toLong()), Modifier.weight(1f), c.dim, fontSize = 13.sp)
            Text(time(length), color = c.dim, fontSize = 13.sp)
        }
    }
}

/** Whether anything on the bar moves by itself. The music style moves with the visualizer's sound instead. */
val SeekSlot.moves get() = rainbow || (spin && dot != null) || (style != SeekStyle.PLAIN && style != SeekStyle.MUSIC)

private val RAINBOW = (0..6).map { Color.hsv(it * 60f % 360, 0.7f, 1f) }

/** Seems random, but is always the same for the same [n]. */
private fun chance(n: Int): Float {
    var h = n * 374761393
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
}

/**
 * The bar as the theme wants it, played up to [part]. [clock] is seconds of moving, [lively] goes to 0 when it calms
 * down, [grown] to 1 while a finger holds it, and [level] gives the sound's strength from bass to treble.
 */
fun DrawScope.seekLine(
    slot: SeekSlot, c: LookColors, accent: Color, part: Float, clock: Float, lively: Float, grown: Float,
    dot: ImageBitmap?, turn: Float, path: Path, level: (Int) -> Float,
) {
    val y = size.height / 2
    val x = size.width * part
    val thick = (4 + 4 * grown).dp.toPx()
    // The rainbow flows to the right and starts over after 20 seconds.
    val flow = clock / 20f % 1f * size.width
    val paint = if (slot.rainbow) Brush.horizontalGradient(RAINBOW, flow, flow + size.width, TileMode.Repeated) else SolidColor(accent)
    val main = if (slot.rainbow) Color.hsv(((part - clock / 20f).mod(1f)) * 360, 0.7f, 1f) else accent
    fun line(to: Float = x, wide: Float = thick) = drawLine(paint, Offset(0f, y), Offset(to, y), wide, StrokeCap.Round)
    /** A line from the start to the dot, [off] from the middle; calm at both ends, so it meets them. */
    fun curve(step: Float, long: Float, alpha: Float = 1f, wide: Float = thick, off: (Float) -> Float) {
        path.rewind()
        path.moveTo(0f, y)
        var at = step
        while (at < x) {
            path.lineTo(at, y + off(at) * (minOf(at, x - at) / long).coerceAtMost(1f))
            at += step
        }
        path.lineTo(x, y)
        drawPath(path, paint, alpha, Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    drawLine(slot.rest?.let { Color(it) } ?: c.text.copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), thick, StrokeCap.Round)
    val long = 26.dp.toPx()
    fun wave(at: Float, high: Float) = sin((at / long - clock * 0.8f) * 2 * PI.toFloat()) * high * lively
    when (slot.style) {
        SeekStyle.WAVE -> if (lively > 0f) curve(3.dp.toPx(), long) { wave(it, 4.dp.toPx()) } else line()
        SeekStyle.DOUBLE -> if (lively > 0f) {
            curve(3.dp.toPx(), long, 0.5f, thick * 0.8f) { -wave(it, 7.dp.toPx()) }
            curve(3.dp.toPx(), long, 1f, thick * 0.8f) { wave(it, 7.dp.toPx()) }
        } else line()
        SeekStyle.LIGHTNING -> if (lively > 0f) {
            val step = 9.dp.toPx()
            val flash = (clock * 12).toInt()
            // Up and down in turns, each time a different height.
            val jump: (Float) -> Float = {
                val i = (it / step).roundToInt()
                (if ((i + flash) % 2 == 0) 1 else -1) * (0.15f + 0.85f * chance(i + flash * 131)) * 12.dp.toPx() * lively
            }
            curve(step, long, 0.25f, thick * 2.6f, jump)
            curve(step, long, 1f, thick * 0.7f, jump)
        } else line()
        SeekStyle.MUSIC -> {
            line(wide = thick * 0.5f)
            val step = 7.dp.toPx()
            var i = 0
            while ((i + 0.5f) * step < x) {
                val at = (i + 0.5f) * step
                val high = 2.dp.toPx() + level(i) * 15.dp.toPx()
                drawLine(paint, Offset(at, y - high), Offset(at, y + high), 3.dp.toPx() + thick * 0.2f * grown, StrokeCap.Round)
                i++
            }
        }
        SeekStyle.BEADS -> {
            val step = 12.dp.toPx()
            var at = step / 2
            while (at < x) {
                // A swell that runs through the beads.
                val swell = sin((at / 80.dp.toPx() - clock * 0.6f) * 2 * PI.toFloat()).coerceAtLeast(0f) * lively
                drawCircle(paint, thick * 0.8f + 3.dp.toPx() * swell, Offset(at, y))
                at += step
            }
        }
        else -> line()
    }
    if (slot.style == SeekStyle.COMET && lively > 0f) {
        // A light that runs from the start to the dot, every two seconds.
        val head = x * (clock / 2f % 1f)
        val tail = (head - 90.dp.toPx()).coerceAtLeast(0f)
        val light = lerp(main, ink(c.background), 0.75f)
        if (head - tail > 1f) drawLine(Brush.horizontalGradient(listOf(Color.Transparent, light.copy(alpha = lively)), tail, head), Offset(tail, y), Offset(head, y), thick * 1.3f, StrokeCap.Round)
    }
    if (slot.style == SeekStyle.PULSE && lively > 0f) {
        val beat = clock / 1.6f % 1f
        drawCircle(main.copy(alpha = 0.45f * (1 - beat) * lively), (7 + 14 * beat).dp.toPx(), Offset(x, y))
    }
    if (slot.style == SeekStyle.SPARKS && lively > 0f) for (i in 0 until SPARKS) {
        // Each spark flies back from the dot, slows down and fades; then it starts again somewhere else.
        val age = clock * 0.8f + i / SPARKS.toFloat()
        val life = age % 1f
        val seed = i + age.toInt() * SPARKS
        val far = (1 - (1 - life) * (1 - life)) * (30 + 70 * chance(seed)).dp.toPx()
        val up = (chance(seed + 7919) - 0.5f) * 44.dp.toPx() * (0.3f + 0.7f * life)
        if (x - far > 0) drawCircle(paint, (3.6f * (1 - life * 0.6f)).dp.toPx(), Offset(x - far, y + up), alpha = (1 - life * life) * lively)
    }
    drawCircle(main.copy(alpha = 0.25f * grown), 20.dp.toPx() * grown, Offset(x, y))
    if (dot == null) drawCircle(main, (7 + 3 * grown).dp.toPx(), Offset(x, y))
    else {
        val scale = (30 + 8 * grown).dp.toPx() / maxOf(dot.width, dot.height)
        val area = dot.area() * scale
        // One slow round takes eight seconds.
        rotate(turn + if (slot.spin) clock * 45 % 360 else 0f, Offset(x, y)) {
            fitted(dot, Rect(Offset(x - area.width / 2, y - area.height / 2), area))
        }
    }
}

private const val SPARKS = 20
