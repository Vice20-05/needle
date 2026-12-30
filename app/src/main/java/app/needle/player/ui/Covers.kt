package app.needle.player.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.palette.graphics.Palette
import app.needle.player.data.uri
import app.needle.player.library.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Album pictures. Keeps at most 32 MB, so scrolling the whole library never piles up. */
class Covers(private val context: Context) {
    private class Kept(val image: ImageBitmap?, val kb: Int)

    private val cache = object : LruCache<String, Kept>(32 * 1024) {
        override fun sizeOf(key: String, value: Kept) = value.kb
    }
    private val tints = LruCache<String, Color>(400)
    private val reading = Dispatchers.IO.limitedParallelism(4)

    /** The picture if it is already in memory, for drawing without a blink. */
    fun ready(song: Song, px: Int): ImageBitmap? = cache["${song.key}@$px"]?.image

    /** True once we know the answer, also when the answer is "no picture". */
    fun known(song: Song, px: Int): Boolean = cache["${song.key}@$px"] != null

    suspend fun load(song: Song, px: Int): ImageBitmap? {
        val key = "${song.key}@$px"
        cache[key]?.let { return it.image }
        val bitmap = bitmap(song.uri, px)
        val image = bitmap?.asImageBitmap()
        cache.put(key, Kept(image, bitmap?.let { it.allocationByteCount / 1024 } ?: 1))
        return image
    }

    suspend fun tint(song: Song): Color? {
        tints[song.key]?.let { return it.takeIf { c -> c != Color.Unspecified } }
        val bitmap = bitmap(song.uri, SMALL)
        val color = bitmap?.let {
            withContext(Dispatchers.Default) {
                val readable = if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
                val palette = Palette.from(readable).generate()
                (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch)?.rgb?.let(::Color)
            }
        }
        tints.put(song.key, color ?: Color.Unspecified)
        return color
    }

    suspend fun bitmap(uri: Uri, px: Int): Bitmap? = withContext(reading) {
        // Android's small pictures are quick; the big one comes from the file itself, which is sharper.
        if (px > SMALL) embedded(uri, px)?.let { return@withContext it }
        try { context.contentResolver.loadThumbnail(uri, Size(px, px), null) } catch (_: Exception) { null }
    }

    private fun embedded(uri: Uri, px: Int): Bitmap? {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(context, uri)
            val bytes = reader.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (minOf(bounds.outWidth, bounds.outHeight) / (inSampleSize * 2) >= px) inSampleSize *= 2
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (_: Exception) {
            null
        } finally {
            reader.release()
        }
    }

    companion object {
        const val SMALL = 192
        const val BIG = 900
    }
}
