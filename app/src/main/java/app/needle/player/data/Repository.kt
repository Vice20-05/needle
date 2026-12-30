package app.needle.player.data

import android.util.Log
import app.needle.player.library.Library
import app.needle.player.library.Song
import app.needle.player.library.Titles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where songs come from. The real one is [Scanner]; tests use a fake. */
interface SongSource {
    /** Asks Android to look at these folders again, so files it has not noticed yet turn up. */
    suspend fun refreshIndex(folders: Set<String>)
    suspend fun read(): List<Song>
    /** Length in ms, or null when the file can't be read. */
    suspend fun measure(song: Song): Long?
}

data class LibraryState(
    val all: List<Song> = emptyList(),
    val visible: List<Song> = emptyList(),
    val user: UserData = UserData(),
    val loaded: Boolean = false,
    val scanning: Boolean = false,
    /** Whether the saved choices, such as the theme, have been read. */
    val known: Boolean = false,
)

data class ScanResult(val added: Int, val removed: Int, val ignoredShort: Int, val failed: Boolean = false)

class Repository(
    private val source: SongSource,
    private val store: UserStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutable = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = mutable
    private val scanLock = Mutex()
    private val saveLock = Mutex()

    /** Quick read of what Android already knows; used when the app opens. */
    suspend fun load(): ScanResult = scan(deep = false)

    suspend fun rescan(): ScanResult = scan(deep = true)

    private suspend fun scan(deep: Boolean): ScanResult = scanLock.withLock {
        if (!mutable.value.loaded) {
            val saved = withContext(io) { store.load() }
            mutable.update { it.copy(user = saved, known = true) }
        }
        mutable.update { it.copy(scanning = true) }
        try {
            if (deep) source.refreshIndex(mutable.value.all.map { it.folder }.toSet())
            // Two songs with one key would crash the lists.
            val songs = source.read().distinctBy { it.key }
            val found = measureMissing(songs, retry = deep)
            val before = mutable.value
            if (found.isNotEmpty()) update { it.copy(measured = it.measured + found) }
            mutable.update { shown(it.copy(all = withLengths(songs, it.user), loaded = true)) }
            val min = mutable.value.user.settings.minSeconds * 1000L
            fun keys(list: List<Song>) = list.filter { (it.durationMs ?: 0) >= min }.map { it.key }.toSet()
            val old = keys(before.all); val new = keys(mutable.value.all)
            ScanResult((new - old).size, (old - new).size, mutable.value.all.count { (it.durationMs ?: min) < min })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutable.update { it.copy(loaded = true) }
            ScanResult(0, 0, 0, failed = true)
        } finally {
            mutable.update { it.copy(scanning = false) }
        }
    }

    /** 0 marks a file that could not be read, so it is not tried again at every start. */
    private suspend fun measureMissing(songs: List<Song>, retry: Boolean): Map<String, Long> {
        val known = mutable.value.user.measured
        return songs.filter { it.durationMs == null && (known[it.key] == null || (retry && known[it.key] == 0L)) }
            .associate { it.key to (source.measure(it) ?: 0L) }
    }

    private fun withLengths(songs: List<Song>, user: UserData) = songs.map { song ->
        if (song.durationMs != null) song else song.copy(durationMs = user.measured[song.key]?.takeIf { it > 0 })
    }

    private fun shown(state: LibraryState): LibraryState {
        val settings = state.user.settings
        val visible = Library.visible(state.all, settings.minSeconds * 1000L, state.user.hidden)
        val artists = Titles.artists(state.all)
        return state.copy(visible = visible.map { Titles.tidied(it, settings.tidyTitles, artists) })
    }

    fun update(change: (UserData) -> UserData) {
        mutable.update { old ->
            val user = change(old.user)
            val same = user.hidden == old.user.hidden && user.settings.minSeconds == old.user.settings.minSeconds &&
                user.settings.tidyTitles == old.user.settings.tidyTitles
            old.copy(user = user).let { if (same) it else shown(it) }
        }
        save()
    }

    /** Shows a song's new names at once, without a rescan. Gives the song as the lists show it now. */
    fun edited(key: String, info: SongInfo): Song? {
        mutable.update { old ->
            shown(old.copy(all = old.all.map {
                // Without an album Android goes on showing the folder's name, if it did before.
                if (it.key == key) it.copy(title = info.title, artist = info.artist.ifEmpty { null }, album = info.album.ifEmpty { it.folder.trimEnd('/').substringAfterLast('/') }) else it
            }))
        }
        return mutable.value.visible.firstOrNull { it.key == key }
    }

    /** Drops songs whose files are gone for good. */
    fun forget(keys: Set<String>) {
        mutable.update { shown(it.copy(all = it.all.filter { song -> song.key !in keys }, user = it.user.without(keys))) }
        save()
    }

    private fun save() {
        scope.launch {
            saveLock.withLock {
                // A full phone must not crash the app; the next change tries again.
                withContext(io) { try { store.save(mutable.value.user) } catch (e: Exception) { Log.w("Needle", "Not saved", e) } }
            }
        }
    }
}
