package app.needle.player

import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.Audio.Media
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.needle.player.data.SongInfo
import app.needle.player.data.TagEditor
import com.kyant.taglib.Metadata
import com.kyant.taglib.TagLib
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Edits copies of real files on a real Android. Put them in the test app's own folder first:
 * adb push songs /sdcard/Android/media/app.needle.player.debug/songs
 */
@RunWith(AndroidJUnit4::class)
class TagEditorTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val editor = TagEditor(context)
    private val made = mutableListOf<Uri>()
    private val info = SongInfo("Árvíztűrő догги", "Teszt Előadó", "")

    /** A song of the test app itself in Android's list, so no question is asked. */
    private fun add(file: File, mime: String): Uri {
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, "needle-dummy-${file.name}"); put(Media.MIME_TYPE, mime); put(Media.RELATIVE_PATH, "Music/NeedleTest/")
        }
        val uri = resolver.insert(Media.EXTERNAL_CONTENT_URI, values)!!
        made += uri
        resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        return uri
    }

    private fun bytes(uri: Uri) = resolver.openInputStream(uri)!!.use { it.readBytes() }
    /** Through a copy without an ending: some songs are not what their name says, and TagLib would believe the name. */
    private fun tags(uri: Uri): Metadata? {
        val copy = File(context.cacheDir, "copy").apply { writeBytes(bytes(uri)) }
        return TagLib.getMetadata(ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY).detachFd(), true)
    }
    private fun mime(file: File) = when (file.extension) { "mp3" -> "audio/mpeg"; "m4a" -> "audio/mp4"; "wav" -> "audio/x-wav"; "flac" -> "audio/flac"; else -> "audio/ogg" }

    @After fun clean() { made.forEach { resolver.delete(it, null, null) }; editor.cancel() }

    @Test fun editsEverySong() {
        val songs = File(context.externalMediaDirs.first(), "songs").listFiles().orEmpty().filter { it.isFile }.sorted()
        assumeTrue("no songs pushed", songs.isNotEmpty())
        val report = mutableListOf<String>()
        for (file in songs) {
            val uri = add(file, mime(file))
            val before = tags(uri)
            val old = bytes(uri)
            val problem = editor.prepare(uri, info)
            assertTrue("${file.name}: preparing must not touch the song", old.contentEquals(bytes(uri)))
            if (problem != null) { report += "REFUSED ${file.name}: $problem"; continue }
            assertTrue(file.name, editor.commit(uri))
            val after = tags(uri)!!
            assertEquals("${file.name}: ${after.propertyMap.mapValues { it.value.toList() }}", listOf(info.title), after.propertyMap["TITLE"]?.toList())
            assertEquals(listOf(info.artist), after.propertyMap["ARTIST"]?.toList())
            assertEquals(null, after.propertyMap["ALBUM"])
            assertTrue("${file.name}: pictures", before!!.pictures.contentEquals(after.pictures))
            report += "ok ${file.name}, ${after.pictures.size} pictures, ${old.size} -> ${bytes(uri).size} bytes"
        }
        File(context.externalMediaDirs.first(), "report.txt").writeText(report.joinToString("\n"))
        assertTrue(report.joinToString("\n"), report.none { it.startsWith("REFUSED") && "broken" !in it })
        assertTrue("the broken file must be refused", report.none { it.startsWith("ok broken") })
    }

    @Test fun doesNotLeaveFilesOpen() {
        val song = File(context.externalMediaDirs.first(), "songs").listFiles().orEmpty().firstOrNull { it.extension == "mp3" && "broken" !in it.name }
        assumeTrue(song != null)
        val uri = add(song!!, "audio/mpeg")
        fun open() = File("/proc/self/fd").list()!!.size
        editor.prepare(uri, info); editor.cancel()
        val before = open()
        repeat(10) { editor.prepare(uri, info); editor.cancel() }
        assertTrue("$before -> ${open()}", open() <= before + 3)
    }

    @Test fun restoresAHalfWrittenSong() {
        val song = File(context.externalMediaDirs.first(), "songs").listFiles().orEmpty().firstOrNull { it.extension == "opus" }
        assumeTrue(song != null)
        val uri = add(song!!, "audio/ogg")
        val old = bytes(uri)
        assertEquals(null, editor.prepare(uri, info))
        // As if the phone died in the middle of writing.
        File(context.noBackupFilesDir, "edit/saving").writeText(uri.toString())
        resolver.openFileDescriptor(uri, "rwt")!!.use { ParcelFileDescriptor.AutoCloseOutputStream(it.dup()).use { out -> out.write(old, 0, old.size / 2) } }
        val later = TagEditor(context)
        assertEquals(uri, later.unfinished)
        assertTrue(later.restore(uri))
        assertTrue(old.contentEquals(bytes(uri)))
        assertEquals(null, TagEditor(context).unfinished)
        assertNotNull(tags(uri))
    }
}
