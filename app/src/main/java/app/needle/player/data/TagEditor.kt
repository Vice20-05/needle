package app.needle.player.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import com.kyant.taglib.Metadata
import com.kyant.taglib.TagLib
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Empty means: take it out of the file. */
data class SongInfo(val title: String, val artist: String, val album: String)

/** Writes title, artist and album into the song's own tags. Slow: never call it on the screen's thread. */
class TagEditor(private val context: Context) {
    private val files = SafeReplace(File(context.noBackupFilesDir, "edit"))

    /** A song whose save was cut off, for example by an empty battery. */
    val unfinished: Uri? get() = files.unfinished?.let(Uri::parse)

    /** Changes and checks a copy. Gives what to tell the user when that is not possible; the song itself is never touched here. */
    fun prepare(uri: Uri, info: SongInfo): String? {
        val place = place(uri)
        try {
            val size = context.contentResolver.openFileDescriptor(uri, "r")!!.use { it.statSize }
            if (context.noBackupFilesDir.usableSpace < size * 3 + 20_000_000) return "Not enough free space to edit safely."
            files.begin(place)
            val before = tags(files.original)
            val wanted = mapOf("TITLE" to info.title, "ARTIST" to info.artist, "ALBUM" to info.album).mapValues { it.value.trim() }
            if (before != null) {
                val map = HashMap(before.propertyMap)
                for ((name, value) in wanted) if (value.isEmpty()) map.remove(name) else map[name] = arrayOf(value)
                if (TagLib.savePropertyMap(open(files.changed), map) && isGood(before, wanted)) return null
            }
        } catch (e: Exception) {
            Log.w("Needle", "Not edited", e)
            if (files.unfinished == null) files.clear()
            return "Couldn't read this song."
        }
        files.clear()
        return "This kind of file can't be edited safely."
    }

    /** Puts the prepared copy in place. Needs Android's permission for [uri]. */
    fun commit(uri: Uri): Boolean = files.commit(place(uri)).also { if (it) tellAndroid(uri) }

    /** Gives a song whole again after a save that was cut off. */
    fun restore(uri: Uri): Boolean = files.restore(place(uri)).also { if (it) tellAndroid(uri) }

    fun cancel() { if (files.unfinished == null) files.clear() }

    /** The song was deleted meanwhile, so there is nothing left to put right. */
    fun forgetIfGone(uri: Uri): Boolean {
        val there = context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { it.count > 0 } ?: true
        if (!there) files.clear()
        return !there
    }

    /** The copy must hold the very same sound, pictures and other tags, and the new names. */
    private fun isGood(before: Metadata, wanted: Map<String, String>): Boolean {
        val after = tags(files.changed) ?: return false
        fun rest(data: Metadata) = data.propertyMap.filterKeys { it !in wanted }.mapValues { it.value.toList() }
        return wanted.all { (name, value) -> after.propertyMap[name]?.toList().orEmpty() == listOf(value).filter { it.isNotEmpty() } } &&
            rest(before) == rest(after) && before.pictures.contentEquals(after.pictures) &&
            sound(files.original).contentEquals(sound(files.changed)) && isSeen(files.changed, wanted)
    }

    /** Whether Android reads the new names too. If not, the next rescan would bring the old ones back. */
    private fun isSeen(file: File, wanted: Map<String, String>): Boolean {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            fun has(key: Int, name: String) = reader.extractMetadata(key).orEmpty().trim() == wanted.getValue(name)
            has(MediaMetadataRetriever.METADATA_KEY_TITLE, "TITLE") && has(MediaMetadataRetriever.METADATA_KEY_ARTIST, "ARTIST")
        } finally {
            reader.release()
        }
    }

    private fun tags(file: File): Metadata? = TagLib.getMetadata(open(file), true)

    /** TagLib closes what it is given. */
    private fun open(file: File) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_WRITE).detachFd()

    /** A fingerprint of the sound as Android's player reads it, without any tags. */
    private fun sound(file: File): ByteArray {
        val reader = MediaExtractor()
        try {
            reader.setDataSource(file.path)
            val track = (0 until reader.trackCount).firstOrNull { reader.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
                ?: throw IOException("No sound")
            reader.selectTrack(track)
            val digest = MessageDigest.getInstance("SHA-256")
            val block = ByteBuffer.allocate(1 shl 20)
            var parts = 0
            while (true) {
                block.clear()
                val size = reader.readSampleData(block, 0)
                if (size < 0) break
                block.position(0).limit(size)
                digest.update(block)
                parts++
                reader.advance()
            }
            if (parts == 0) throw IOException("No sound")
            return digest.digest()
        } finally {
            reader.release()
        }
    }

    private fun place(uri: Uri) = object : Place {
        override val address = uri.toString()
        override fun read(): InputStream = context.contentResolver.openInputStream(uri) ?: throw IOException("Not there")
        override fun write(from: File) {
            (context.contentResolver.openFileDescriptor(uri, "rw") ?: throw IOException("Not there")).use { to ->
                val out = FileOutputStream(to.fileDescriptor).channel
                FileInputStream(from).use { it.channel.transferTo(0, from.length(), out.position(0)).let { n -> if (n != from.length()) throw IOException("Cut short") } }
                out.truncate(from.length())
                out.force(true)
            }
        }
    }

    /** So other players and the next rescan see the new names. */
    private fun tellAndroid(uri: Uri) {
        val path = context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return
        MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
    }
}
