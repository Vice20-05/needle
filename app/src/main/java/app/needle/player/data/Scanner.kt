package app.needle.player.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore.Audio.Media
import android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
import app.needle.player.library.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

val Song.uri: Uri get() = ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, id)

/** Path and name. The same file may also be on a memory card, so there the card's name goes in front. */
fun songKey(volume: String?, folder: String, file: String) =
    if (volume == null || volume == VOLUME_EXTERNAL_PRIMARY) folder + file else "$volume:$folder$file"

class Scanner(private val context: Context) : SongSource {

    override suspend fun refreshIndex(folders: Set<String>) {
        val root = Environment.getExternalStorageDirectory()
        val wanted = (folders + "Music/" + "Download/").map { it.substringBefore('/') }.toSet()
        // The same folders on a memory card, if there is one.
        val cards = context.getSystemService(StorageManager::class.java).storageVolumes.filter { !it.isPrimary }.mapNotNull { it.directory }
        val paths = (wanted.map { File(root, it) } + cards.flatMap { card -> wanted.map { File(card, it) } }.filter { it.exists() })
            .map { it.path }.toTypedArray()
        // A folder that never answers must not leave the button spinning.
        withTimeoutOrNull(60_000) {
            suspendCancellableCoroutine { done ->
                val left = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(context, paths, null) { _, _ ->
                    if (left.decrementAndGet() == 0 && done.isActive) done.resume(Unit)
                }
            }
        }
    }

    override suspend fun read(): List<Song> = withContext(Dispatchers.IO) {
        val columns = arrayOf(
            Media._ID, Media.RELATIVE_PATH, Media.DISPLAY_NAME, Media.TITLE, Media.ARTIST,
            Media.ALBUM, Media.DURATION, Media.DATE_ADDED, Media.MIME_TYPE, Media.VOLUME_NAME,
        )
        val cursor = context.contentResolver.query(Media.EXTERNAL_CONTENT_URI, columns, "${Media.IS_MUSIC} != 0", null, null)
            ?: throw IOException("Android's music list is not available")
        cursor.use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    val folder = c.getString(1).orEmpty()
                    val file = c.getString(2).orEmpty()
                    add(
                        Song(
                            id = c.getLong(0),
                            key = songKey(c.getString(9), folder, file),
                            title = c.getString(3) ?: file.substringBeforeLast('.'),
                            artist = c.getString(4).known(),
                            album = c.getString(5).known(),
                            folder = folder,
                            durationMs = if (c.isNull(6)) null else c.getLong(6).takeIf { it > 0 },
                            addedAt = c.getLong(7),
                            mime = c.getString(8).orEmpty(),
                        )
                    )
                }
            }
        }
    }

    override suspend fun measure(song: Song): Long? = withContext(Dispatchers.IO) {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(context, song.uri)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        } catch (_: Exception) {
            null // unreadable or not audio
        } finally {
            reader.release()
        }
    }

    private fun String?.known() = this?.takeIf { it.isNotBlank() && it != "<unknown>" }
}
