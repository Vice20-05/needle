package app.needle.player.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import app.needle.player.data.boxBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A theme's picture, with a few of its colours to know whether text can be read on it; [soft] is the whole of it, strongly blurred. */
class Picture(val image: ImageBitmap, val samples: List<Color>, val soft: ImageBitmap)

/** The picture in [file] once it is loaded; null until then, and when it is broken. */
@Composable
fun themePicture(file: File?): Picture? {
    var picture by remember(file) { mutableStateOf(file?.let(Pictures::ready)) }
    LaunchedEffect(file) { if (file != null && picture == null) picture = Pictures.load(file) }
    return picture
}

/** The pictures of themes. They never change: a new picture gets a new file. */
object Pictures {
    private const val GRID = 16
    /** At most 72 MB: about three large backgrounds, or many small pictures. */
    private val cache = object : LruCache<String, Picture>(72 * 1024) {
        override fun sizeOf(key: String, value: Picture) = value.image.width * value.image.height / 256 + 1
    }

    fun ready(file: File): Picture? = cache[file.path]

    /** A few dozen dots across and strongly blurred: only the colours are left. */
    private fun softOf(bitmap: Bitmap): ImageBitmap {
        val small = bitmap.scale(48, (48f * bitmap.height / bitmap.width).toInt().coerceIn(8, 200))
        val dots = IntArray(small.width * small.height)
        small.getPixels(dots, 0, small.width, 0, 0, small.width, small.height)
        repeat(3) { boxBlur(dots, small.width, small.height, 6) }
        return Bitmap.createBitmap(dots, small.width, small.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    suspend fun load(file: File): Picture? = ready(file) ?: withContext(Dispatchers.IO) {
        try {
            val bitmap = BitmapFactory.decodeFile(file.path) ?: return@withContext null
            val dots = IntArray(GRID * GRID)
            val small = bitmap.scale(GRID, GRID)
            small.getPixels(dots, 0, GRID, 0, 0, GRID, GRID)
            Picture(bitmap.asImageBitmap(), dots.map { Color(it) }, softOf(bitmap)).also { cache.put(file.path, it) }
        } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
    }
}
