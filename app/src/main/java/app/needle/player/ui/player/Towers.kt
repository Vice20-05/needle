package app.needle.player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.needle.player.ui.theme.fitted
import kotlin.math.abs
import kotlin.random.Random

/** One building, in parts of the canvas. [windows] are rows of windows from the ground up, each with its own brightness. */
private class Tower(val left: Float, val width: Float, val height: Float, val far: Boolean, val windows: List<List<Float>>)

private const val ROWS = 13

private fun city(): List<Tower> {
    val random = Random(2077)
    fun row(far: Boolean, low: Float, high: Float, narrow: Float, wide: Float): List<Tower> {
        val towers = mutableListOf<Tower>()
        var left = -0.03f
        while (left < 1f) {
            val width = narrow + random.nextFloat() * (wide - narrow)
            val columns = if (width > 0.105f) 4 else 3
            // Some windows stay dark, and no two are equally bright.
            val windows = if (far) emptyList() else List(ROWS) { List(columns) { if (random.nextFloat() < 0.3f) 0f else 0.55f + random.nextFloat() * 0.45f } }
            towers += Tower(left, width, low + random.nextFloat() * (high - low), far, windows)
            left += width + if (far) 0f else 0.008f
        }
        return towers
    }
    return row(true, 0.42f, 0.78f, 0.07f, 0.14f) + row(false, 0.26f, 0.62f, 0.08f, 0.14f)
}

/** The top of a floor in whole dots, so strips of the picture fit together exactly. */
private fun floorTop(row: Int, tower: Tower, size: Size): Int {
    val high = tower.height * size.height
    val cell = tower.width * size.width / (tower.windows[0].size * 2 + 1)
    return (size.height - (row + 1) * (high - cell) / ROWS).toInt()
}

/** All windows, lit and white, drawn once: hundreds of them one by one in every frame cost a lot of battery. */
private fun windows(city: List<Tower>, size: Size): ImageBitmap {
    val image = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val canvas = Canvas(image)
    val paint = Paint()
    for (tower in city) tower.windows.forEachIndexed { row, windows ->
        val cell = tower.width * size.width / (windows.size * 2 + 1)
        val top = floorTop(row, tower, size).toFloat()
        val high = (tower.height * size.height - cell) / ROWS * 0.55f
        windows.forEachIndexed { column, bright ->
            if (bright > 0f) {
                paint.color = Color.White.copy(alpha = bright)
                val left = tower.left * size.width + cell * (1 + column * 2)
                canvas.drawRect(left, top, left + cell, top + high, paint)
            }
        }
    }
    return image
}

/** A city that stands still at night. The song climbs up through its windows, bass on the left, and the bass glows behind it. */
@Composable
fun Skyline(pulse: Pulse, color: Color, second: Color, back: Color, strength: Float, sensitivity: Float, modifier: Modifier) {
    val city = remember { city() }
    val lights = remember(color, second) { city.map { lerp(color, second, (it.left + it.width / 2).coerceIn(0f, 1f)) } }
    val filters = remember(lights) { lights.map { ColorFilter.tint(it) } }
    // Kept until the size changes; the colours are added while drawing.
    val kept = remember(city) { arrayOfNulls<ImageBitmap>(1) }
    // Its own layer, so the edges can be faded out.
    Canvas(modifier.height(230.dp).graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val lit = kept[0]?.takeIf { it.width == size.width.toInt() && it.height == size.height.toInt() } ?: windows(city, size).also { kept[0] = it }
        val now = pulse.now
        val bands = now.bands
        val glow = (0.10f * now.there + sensed(now.bass, sensitivity) * 0.60f * strength).coerceAtMost(0.8f)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to lerp(color, second, 0.5f).copy(alpha = glow)))
        city.forEachIndexed { index, tower ->
            val left = tower.left * size.width
            val wide = tower.width * size.width
            val high = tower.height * size.height
            drawRect(lerp(back, lights[index], if (tower.far) 0.10f else 0.05f).copy(alpha = if (tower.far) 0.55f else 0.92f), Offset(left, size.height - high), Size(wide, high))
            if (tower.far) return@forEachIndexed
            // Neighbours share some of their sound, so the light runs through the city like a wave.
            val middle = (tower.left + tower.width / 2).coerceIn(0f, 1f) * (bands.size - 1)
            var sum = 0f
            var weights = 0f
            for (i in bands.indices) {
                val weight = 1f - abs(i - middle) / 3f
                if (weight > 0f) { sum += sensed(bands[i], sensitivity) * weight; weights += weight }
            }
            // Steeper than the sound itself, so quiet and loud are far apart.
            val level = sum / weights
            val climbed = level * (0.45f + level) * 1.1f * strength
            val from = left.toInt().coerceIn(0, lit.width)
            val to = (left + wide).toInt().coerceIn(from, lit.width)
            /** Shows the floors from [low] up to, but without, [end] this bright. */
            fun floors(low: Int, end: Int, on: Float) {
                val top = floorTop(end - 1, tower, size).coerceIn(0, lit.height)
                val bottom = (if (low == 0) lit.height else floorTop(low - 1, tower, size)).coerceIn(top, lit.height)
                if (low >= end || to == from || bottom == top) return
                val at = IntOffset(from, top)
                val part = IntSize(to - from, bottom - top)
                drawImage(lit, at, part, at, part, 0.08f + 0.92f * on, colorFilter = filters[index], filterQuality = FilterQuality.None)
            }
            // A floor fades on as the sound passes it, instead of snapping. Floors that look the same are drawn together.
            var low = 0
            var before = -1f
            for (row in 0..ROWS) {
                val part = if (row == ROWS) -1f else ((climbed - row / ROWS.toFloat()) / 0.28f).coerceIn(0f, 1f)
                if (part != before) {
                    if (row > 0) floors(low, row, before * before * (3 - 2 * before))
                    low = row
                    before = part
                }
            }
        }
        val solid = Color.Black
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.14f to solid, 0.86f to solid, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(0f to solid, 0.75f to solid, 1f to solid.copy(alpha = 0.35f)), blendMode = BlendMode.DstIn)
    }
}

/** The user's own pictures, hopping to the song side by side, or riding on top of [bars]. */
@Composable
fun Bouncers(pulse: Pulse, images: List<ImageBitmap>, bars: Boolean, color: Color, second: Color, strength: Float, sensitivity: Float, modifier: Modifier) {
    Canvas(modifier.height(240.dp)) {
        val bands = pulse.now.bands
        val count = if (bars) 8 else 6
        val cell = size.width / count
        val each = bands.size / count
        for (i in 0 until count) {
            var sum = 0f
            for (b in i * each until (i + 1) * each) sum += sensed(bands[b], sensitivity)
            val level = sum / each
            val image = images[i % images.size]
            // As wide as its place, unless it is very tall. It stretches a little on the way up.
            val scale = minOf(cell * 0.96f / image.width, size.height * 0.5f / image.height)
            val wide = image.width * scale
            val high = image.height * scale * (1 + 0.08f * level)
            val floor = size.height - (level * 0.5f * strength * size.height).coerceAtMost(size.height - high)
            if (bars) {
                val light = lerp(color, second, i / (count - 1f))
                drawRoundRect(Brush.verticalGradient(listOf(light.copy(alpha = 0.7f), light.copy(alpha = 0.3f)), floor, size.height + 1), Offset(cell * (i + 0.2f), floor - high * 0.1f), Size(cell * 0.6f, size.height - floor + high * 0.1f), CornerRadius(cell * 0.1f))
            }
            fitted(image, Rect(Offset(cell * (i + 0.5f) - wide / 2, floor - high), Size(wide, high)))
        }
    }
}

/** Plain round bars from the bottom of the screen. */
@Composable
fun Bars(pulse: Pulse, color: Color, second: Color, strength: Float, sensitivity: Float, modifier: Modifier) {
    Canvas(modifier.height(200.dp)) {
        val now = pulse.now
        val step = size.width / now.bands.size
        val wide = step * 0.62f
        now.bands.forEachIndexed { i, band ->
            val level = sensed(band, sensitivity)
            val h = (level * 0.62f * strength * size.height + 5.dp.toPx() * now.there).coerceAtMost(size.height)
            if (h < 1f) return@forEachIndexed
            val light = lerp(color, second, i / (now.bands.size - 1f))
            val top = size.height - h
            drawRoundRect(
                Brush.verticalGradient(listOf(light.copy(alpha = 0.35f + level * 0.35f), light.copy(alpha = 0.75f)), top, size.height),
                Offset(i * step + (step - wide) / 2, top), Size(wide, h + wide), CornerRadius(wide / 2),
            )
        }
    }
}
