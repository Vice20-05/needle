package app.needle.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.scale
import androidx.palette.graphics.Palette
import app.needle.player.ui.theme.ColorSlot
import kotlin.math.roundToInt

/** The longest side of a background: sharp on a big phone, and never a 50 megapixel photo in memory. */
const val BACKGROUND_PX = 2400

/** Opens a picked picture the right way up and no larger than [longest]. Null when it can't be read. */
fun readImage(context: Context, uri: Uri, longest: Int): Bitmap? = try {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val part = longest / maxOf(info.size.width, info.size.height).toFloat()
        if (part < 1) decoder.setTargetSize((info.size.width * part).roundToInt().coerceAtLeast(1), (info.size.height * part).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
} catch (e: Exception) {
    Log.w("Needle", "Picture not read", e); null
} catch (e: OutOfMemoryError) {
    Log.w("Needle", "Picture too big", e); null
}

/** Blurred once and then kept, so the phone never blurs while scrolling. [amount] is 0 to 1. */
fun blurred(image: Bitmap, amount: Float): Bitmap {
    if (amount <= 0f) return image
    // A blurred picture has no small details, so a small copy is enough.
    val part = 1 / (1 + amount * 14)
    val small = image.scale((image.width * part).roundToInt().coerceAtLeast(2), (image.height * part).roundToInt().coerceAtLeast(2))
    val dots = IntArray(small.width * small.height)
    small.getPixels(dots, 0, small.width, 0, 0, small.width, small.height)
    repeat(3) { boxBlur(dots, small.width, small.height, 3) }
    return Bitmap.createBitmap(dots, small.width, small.height, Bitmap.Config.ARGB_8888)
}

/** Every dot becomes the average of its neighbours up to [radius] away, first along the rows, then the columns. */
fun boxBlur(dots: IntArray, width: Int, height: Int, radius: Int) {
    fun pass(lines: Int, length: Int, step: Int, next: Int) {
        val line = IntArray(length)
        val sums = IntArray(4)
        val count = radius * 2 + 1
        for (l in 0 until lines) {
            val start = l * next
            for (i in 0 until length) line[i] = dots[start + i * step]
            fun change(at: Int, sign: Int) {
                val dot = line[at.coerceIn(0, length - 1)]
                for (part in 0..3) sums[part] += sign * (dot ushr (part * 8) and 255)
            }
            sums.fill(0)
            for (i in -radius..radius) change(i, 1)
            for (i in 0 until length) {
                var mixed = 0
                for (part in 0..3) mixed = mixed or (sums[part] / count shl (part * 8))
                dots[start + i * step] = mixed
                change(i + radius + 1, 1); change(i - radius, -1)
            }
        }
    }
    pass(height, width, 1, width)
    pass(width, height, width, 1)
}

/** A first set of colours out of a picture: a dark background and the brightest colour as accent. */
fun mainColors(image: Bitmap): ColorSlot {
    val palette = Palette.from(image).generate()
    val dark = (palette.darkMutedSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch)?.rgb ?: return ColorSlot()
    val bright = (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.lightMutedSwatch ?: palette.dominantSwatch)!!.rgb
    // Bright pictures may have no dark colour at all; the background is made darker then.
    val back = ColorUtils.blendARGB(dark, 0xFF000000.toInt(), if (ColorUtils.calculateLuminance(dark) > 0.05) 0.6f else 0.2f)
    return ColorSlot(back, ColorUtils.blendARGB(bright, 0xFFFFFFFF.toInt(), 0.88f), bright, bright)
}
