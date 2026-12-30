package app.needle.player

import app.needle.player.data.Place
import app.needle.player.data.SafeReplace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SafeReplaceTest {
    @get:Rule val tmp = TemporaryFolder()
    private val song by lazy { tmp.newFile("song").apply { writeText("the old song") } }
    private val dir by lazy { File(tmp.root, "edit") }
    private var failures = 0
    private val place = object : Place {
        override val address = "here"
        override fun read() = song.inputStream()
        override fun write(from: File) {
            if (failures-- > 0) { song.writeText("ha"); throw IOException("cut off") }
            song.writeBytes(from.readBytes())
        }
    }
    private fun begun() = SafeReplace(dir).apply { begin(place); changed.writeText("the new, longer song") }
    private fun leftovers() = dir.list()!!.toList()

    @Test fun `a good save leaves nothing behind`() {
        assertTrue(begun().commit(place))
        assertEquals("the new, longer song", song.readText())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun `a failed write puts the original back`() {
        failures = 1
        assertFalse(begun().commit(place))
        assertEquals("the old song", song.readText())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun `when even that fails, the backup waits for the next start`() {
        failures = 2
        assertFalse(begun().commit(place))
        val later = SafeReplace(dir)
        assertEquals("here", later.unfinished)
        assertTrue(later.restore(place))
        assertEquals("the old song", song.readText())
        assertNull(later.unfinished)
    }

    @Test fun `a new edit can't throw away a waiting backup`() {
        failures = 2
        begun().commit(place)
        assertTrue(runCatching { SafeReplace(dir).begin(place) }.isFailure)
        assertNotNull(SafeReplace(dir).unfinished)
        assertEquals("the old song", SafeReplace(dir).original.readText())
    }

    @Test fun `a save cut off after the last byte counts as saved`() {
        begun()
        File(dir, "saving").writeText("here")
        song.writeText("the new, longer song")
        assertTrue(SafeReplace(dir).restore(place))
        assertEquals("the new, longer song", song.readText())
    }

    @Test fun `a song that changed meanwhile is left alone`() {
        val edit = begun()
        song.writeText("someone else's version")
        assertFalse(edit.commit(place))
        assertEquals("someone else's version", song.readText())
    }
}
