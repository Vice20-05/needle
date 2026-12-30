package app.needle.player.data

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.scale
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** The longest side of a sticker, and of a small picture such as a button. */
const val STICKER_PX = 1000
const val SMALL_PX = 400

/**
 * Makes the background see-through: everything that looks like the edge of the picture and is connected to it.
 * Works for plain backgrounds; [amount] from 0 to 1 is how different a dot may be and still go.
 */
fun cutOut(dots: IntArray, width: Int, height: Int, amount: Float) {
    fun clear(dot: Int) = dot ushr 24 < 16
    val edge = (0 until width).flatMap { listOf(it, (height - 1) * width + it) } + (0 until height).flatMap { listOf(it * width, it * width + width - 1) }
    val solid = edge.map { dots[it] }.filterNot(::clear)
    fun usual(shift: Int) = if (solid.isEmpty()) 0 else solid.map { it ushr shift and 255 }.sorted()[solid.size / 2]
    val red = usual(16); val green = usual(8); val blue = usual(0)
    fun far(dot: Int, r: Int, g: Int, b: Int): Float {
        val x = (dot ushr 16 and 255) - r; val y = (dot ushr 8 and 255) - g; val z = (dot and 255) - b
        return sqrt((x * x + y * y + z * z).toFloat())
    }
    val most = 12 + amount.coerceIn(0f, 1f) * 170
    val gone = BooleanArray(dots.size)
    val queue = IntArray(dots.size)
    var end = 0
    fun visit(i: Int, from: Int) {
        if (gone[i]) return
        val dot = dots[i]
        val away = if (solid.isEmpty()) Float.MAX_VALUE else far(dot, red, green, blue)
        // A soft change of shade may go a bit further than a hard edge.
        val soft = away < most * 1.6f && far(dot, from ushr 16 and 255, from ushr 8 and 255, from and 255) < 10
        if (clear(dot) || away < most || soft) { gone[i] = true; queue[end++] = i }
    }
    for (i in edge) if (clear(dots[i]) || far(dots[i], red, green, blue) < most) visit(i, dots[i])
    var next = 0
    while (next < end) {
        val i = queue[next++]
        val x = i % width
        if (x > 0) visit(i - 1, dots[i])
        if (x < width - 1) visit(i + 1, dots[i])
        if (i >= width) visit(i - width, dots[i])
        if (i < dots.size - width) visit(i + width, dots[i])
    }
    // The rim gets softer, or it would look cut with blunt scissors.
    for (i in dots.indices) {
        if (gone[i]) { dots[i] = 0; continue }
        var kept = 0
        for (dy in -1..1) for (dx in -1..1) {
            val x = i % width + dx; val y = i / width + dy
            if (x !in 0 until width || y !in 0 until height || !gone[y * width + x]) kept++
        }
        if (kept < 9) dots[i] = (dots[i] and 0xFFFFFF) or ((dots[i] ushr 24) * kept / 9 shl 24)
    }
}

fun cutOut(image: Bitmap, amount: Float): Bitmap {
    val dots = IntArray(image.width * image.height)
    image.getPixels(dots, 0, image.width, 0, 0, image.width, image.height)
    cutOut(dots, image.width, image.height, amount)
    return Bitmap.createBitmap(dots, image.width, image.height, Bitmap.Config.ARGB_8888)
}

/** The part of the picture inside [part], which goes from 0 to 1 both ways. */
fun cropped(image: Bitmap, part: Rect): Bitmap {
    val left = (part.left * image.width).roundToInt().coerceIn(0, image.width - 1)
    val top = (part.top * image.height).roundToInt().coerceIn(0, image.height - 1)
    return Bitmap.createBitmap(
        image, left, top,
        (part.width * image.width).roundToInt().coerceIn(1, image.width - left), (part.height * image.height).roundToInt().coerceIn(1, image.height - top),
    )
}

/** Without the empty rim, and no larger than [longest]. Null when nothing is left. */
fun finished(image: Bitmap, longest: Int): Bitmap? {
    val dots = IntArray(image.width * image.height)
    image.getPixels(dots, 0, image.width, 0, 0, image.width, image.height)
    var left = image.width; var top = image.height; var right = -1; var bottom = -1
    for (i in dots.indices) if (dots[i] ushr 24 > 8) {
        val x = i % image.width; val y = i / image.width
        if (x < left) left = x; if (x > right) right = x
        if (y < top) top = y; if (y > bottom) bottom = y
    }
    if (right < 0) return null
    val tight = Bitmap.createBitmap(image, left, top, right - left + 1, bottom - top + 1)
    val part = longest / maxOf(tight.width, tight.height).toFloat()
    return if (part >= 1) tight else tight.scale((tight.width * part).roundToInt().coerceAtLeast(1), (tight.height * part).roundToInt().coerceAtLeast(1))
}
