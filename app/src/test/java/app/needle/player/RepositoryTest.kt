package app.needle.player

import app.needle.player.data.Playlist
import app.needle.player.data.Repository
import app.needle.player.data.SongSource
import app.needle.player.data.UserStore
import app.needle.player.library.Song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class FakeSource(var songs: List<Song> = emptyList()) : SongSource {
    val lengths = mutableMapOf<String, Long?>()
    val measuredKeys = mutableListOf<String>()
    var refreshed: Set<String>? = null
    var broken = false
    override suspend fun refreshIndex(folders: Set<String>) { refreshed = folders }
    override suspend fun read(): List<Song> = if (broken) throw IOException("no") else songs
    override suspend fun measure(song: Song): Long? { measuredKeys += song.key; return lengths[song.key] }
}

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val source = FakeSource(listOf(song("a"), song("b")))
    private fun TestScope.repo() = Repository(source, UserStore(tmp.root), this, StandardTestDispatcher(testScheduler))
    private fun Repository.titles() = state.value.visible.map { it.title }

    @Test fun `a rescan says what changed`() = runTest {
        val repo = repo(); repo.load()
        source.songs = listOf(song("b"), song("c"), song("d"), song("ping", durationMs = 3_000))
        val result = repo.rescan()
        assertEquals(listOf(2, 1, 1), listOf(result.added, result.removed, result.ignoredShort))
        assertEquals(setOf("Music/"), source.refreshed)
        assertFalse(state(repo).scanning)
    }

    @Test fun `hidden songs stay hidden after a rescan`() = runTest {
        val repo = repo(); repo.load()
        repo.update { it.copy(hidden = setOf("Music/a.mp3")) }
        repo.rescan()
        assertEquals(listOf("b"), repo.titles())
    }

    @Test fun `an unknown length is measured once and remembered`() = runTest {
        source.songs = listOf(song("long", durationMs = null), song("short", durationMs = null))
        source.lengths["Music/long.mp3"] = 90_000; source.lengths["Music/short.mp3"] = 5_000
        val repo = repo(); repo.load(); repo.load(); advanceUntilIdle()
        assertEquals(listOf("long"), repo.titles())
        assertEquals(90_000L, state(repo).visible.single().durationMs)
        repo().load()
        assertEquals(2, source.measuredKeys.size)
    }

    @Test fun `a file that can't be measured is skipped and tried again on a rescan`() = runTest {
        source.songs = listOf(song("odd", durationMs = null), song("a"))
        val repo = repo(); repo.load(); repo.load()
        assertEquals(listOf("a"), repo.titles())
        assertEquals(1, source.measuredKeys.size)
        source.lengths["Music/odd.mp3"] = 100_000
        repo.rescan()
        assertEquals(setOf("odd", "a"), repo.titles().toSet())
    }

    @Test fun `a missing song keeps its place in favourites and playlists`() = runTest {
        val repo = repo(); repo.load()
        repo.update { it.copy(favourites = listOf("Music/a.mp3"), playlists = listOf(Playlist("1", "x", listOf("Music/a.mp3")))) }
        source.songs = listOf(song("b")); repo.rescan()
        assertEquals(listOf("Music/a.mp3"), state(repo).user.favourites)
        assertEquals(listOf("Music/a.mp3"), state(repo).user.playlists.single().keys)
    }

    @Test fun `a failed scan keeps the old list`() = runTest {
        val repo = repo(); repo.load()
        source.broken = true
        assertTrue(repo.rescan().failed)
        assertEquals(listOf("a", "b"), repo.titles())
        assertFalse(state(repo).scanning)
    }

    @Test fun `choices are saved and come back`() = runTest {
        val repo = repo(); repo.load()
        repo.update { it.copy(favourites = listOf("Music/b.mp3")) }
        advanceUntilIdle()
        val again = repo(); again.load()
        assertEquals(listOf("Music/b.mp3"), state(again).user.favourites)
    }

    @Test fun `a new minimum length applies at once`() = runTest {
        source.songs = listOf(song("a", durationMs = 90_000), song("b", durationMs = 200_000))
        val repo = repo(); repo.load()
        repo.update { it.copy(settings = it.settings.copy(minSeconds = 120)) }
        assertEquals(listOf("b"), repo.titles())
    }

    @Test fun `forgotten songs leave the list and the saved data`() = runTest {
        val repo = repo(); repo.load()
        repo.update { it.copy(favourites = listOf("Music/a.mp3")) }
        repo.forget(setOf("Music/a.mp3"))
        assertEquals(listOf("b"), repo.titles())
        assertTrue(state(repo).user.favourites.isEmpty())
    }

    @Test fun `tidied names are what the list holds`() = runTest {
        source.songs = listOf(song("Sepultura - Straighthate (Official Video)", null))
        val repo = repo(); repo.load()
        assertEquals("Straighthate" to "Sepultura", state(repo).visible.single().let { it.title to it.artist })
        repo.update { it.copy(settings = it.settings.copy(tidyTitles = false)) }
        assertEquals("Sepultura - Straighthate (Official Video)", state(repo).visible.single().title)
    }

    private fun state(repo: Repository) = repo.state.value

    @Test fun `the same song on the phone and on a card are two songs`() {
        assertEquals("Music/a.mp3", app.needle.player.data.songKey("external_primary", "Music/", "a.mp3"))
        assertEquals("Music/a.mp3", app.needle.player.data.songKey(null, "Music/", "a.mp3"))
        assertEquals("1a2b-3c4d:Music/a.mp3", app.needle.player.data.songKey("1a2b-3c4d", "Music/", "a.mp3"))
    }
}
