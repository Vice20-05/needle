package app.needle.player

import app.needle.player.data.Playlist
import app.needle.player.data.UserData
import app.needle.player.data.UserStore
import app.needle.player.data.without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UserStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val store get() = UserStore(tmp.root)
    private fun file(name: String) = File(tmp.root, name)
    private val sample = UserData(
        favourites = listOf("b", "a"),
        hidden = setOf("h"),
        playlists = listOf(Playlist("1", "Edzés", listOf("c", "a", "b"))),
        measured = mapOf("a" to 61_000L),
    )

    @Test fun `a first start gives the defaults`() = assertEquals(UserData(), store.load())

    @Test fun `saving and loading keeps everything in order`() {
        store.save(sample)
        assertEquals(sample, store.load())
    }

    @Test fun `fields from a newer version are ignored`() {
        file("user.json").writeText("""{"favourites":["a"],"somethingNew":5}""")
        assertEquals(listOf("a"), store.load().favourites)
    }

    @Test fun `a damaged file falls back to the last good one and is kept`() {
        store.save(sample)
        store.save(sample.copy(favourites = listOf("z")))
        file("user.json").writeText("{\"favou")
        assertEquals(sample, store.load())
        assertEquals("{\"favou", file("user.json.bad").readText())
    }

    @Test fun `saving after damage keeps a good backup`() {
        store.save(sample)
        store.save(sample)
        file("user.json").writeText("{\"favou")
        val recovered = UserStore(tmp.root).also { it.load() }
        recovered.save(sample.copy(favourites = listOf("new")))
        file("user.json").writeText("broken again")
        assertEquals(sample, store.load())
    }

    @Test fun `both damaged gives the defaults`() {
        file("user.json").writeText("x")
        file("user.json.bak").writeText("y")
        assertEquals(UserData(), store.load())
    }

    @Test fun `deleted songs leave every list`() {
        val left = sample.without(setOf("a", "h"))
        assertEquals(listOf("b"), left.favourites)
        assertTrue(left.hidden.isEmpty() && left.measured.isEmpty())
        assertEquals(listOf("c", "b"), left.playlists.single().keys)
    }
}
