package app.needle.player

import app.needle.player.data.DeleteResult
import app.needle.player.data.Deleter
import app.needle.player.data.Playlist
import app.needle.player.data.Repository
import app.needle.player.data.UserStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DeleterTest {
    @get:Rule val tmp = TemporaryFolder()
    private val a = song("a"); private val b = song("b"); private val c = song("c")
    private val source = FakeSource(listOf(a, b, c))
    private val queueRemovals = mutableListOf<Set<String>>()

    private suspend fun TestScope.ready() = Repository(source, UserStore(tmp.root), this, StandardTestDispatcher(testScheduler)).also { repo ->
        repo.load()
        repo.update { it.copy(favourites = listOf(a.key, b.key), playlists = listOf(Playlist("1", "x", listOf(a.key, c.key)))) }
    }

    @Test fun `cancelling changes nothing`() = runTest {
        val repo = ready(); val before = repo.state.value
        assertEquals(DeleteResult(0, 0), Deleter(source, repo, queueRemovals::add).finish(listOf(a), false))
        assertEquals(before, repo.state.value)
        assertEquals(emptyList<Any>(), queueRemovals)
    }

    @Test fun `a deleted song leaves everywhere`() = runTest {
        val repo = ready(); source.songs = listOf(b, c)
        assertEquals(DeleteResult(1, 0), Deleter(source, repo, queueRemovals::add).finish(listOf(a), true))
        val state = repo.state.value
        assertEquals(listOf("b", "c"), state.visible.map { it.title })
        assertEquals(listOf(b.key), state.user.favourites)
        assertEquals(listOf(c.key), state.user.playlists.single().keys)
        assertEquals(listOf(setOf(a.key)), queueRemovals)
    }

    @Test fun `a file that is still there stays in the app`() = runTest {
        val repo = ready(); source.songs = listOf(c)
        assertEquals(DeleteResult(2, 1), Deleter(source, repo, queueRemovals::add).finish(listOf(a, b, c), true))
        assertEquals(listOf("c"), repo.state.value.visible.map { it.title })
        assertEquals(listOf(setOf(a.key, b.key)), queueRemovals)
    }

    @Test fun `when the check itself fails nothing is dropped`() = runTest {
        val repo = ready(); source.broken = true
        assertEquals(DeleteResult(0, 2), Deleter(source, repo, queueRemovals::add).finish(listOf(a, b), true))
        assertEquals(3, repo.state.value.visible.size)
    }
}
