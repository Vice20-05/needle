package app.needle.player

import android.app.Application
import app.needle.player.data.Deleter
import app.needle.player.data.Repository
import app.needle.player.data.Scanner
import app.needle.player.data.ThemeStore
import app.needle.player.data.SongInfo
import app.needle.player.data.TagEditor
import app.needle.player.data.UserStore
import app.needle.player.library.Song
import app.needle.player.playback.PlayerLink
import app.needle.player.ui.Covers
import app.needle.player.ui.theme.Theme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** A short note at the bottom of the screen, with an optional way back. */
class Message(val text: String, val undo: (() -> Unit)? = null)

class Needle : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val messages = Channel<Message>(Channel.BUFFERED)
    /** Songs waiting for the answer in Android's delete window. */
    var deleting: List<Song> = emptyList()
    /** The song and names waiting for the answer in Android's "allow changes?" window. */
    var editing: Pair<Song, SongInfo>? = null
    val editor by lazy { TagEditor(this) }
    private val source by lazy { Scanner(this) }
    val repository by lazy { Repository(source, UserStore(filesDir), scope) }
    // Kept out of Google's backup: big pictures there would push out favourites and playlists.
    val themeStore by lazy { ThemeStore(File(noBackupFilesDir, "themes")) }
    /** The user's own themes. The built-in ones are in [app.needle.player.ui.theme.ALL]. */
    val themes = MutableStateFlow<List<Theme>>(emptyList())
    val covers by lazy { Covers(this) }
    val link by lazy { PlayerLink(this, repository, scope) { say(it) } }
    val deleter by lazy { Deleter(source, repository, link::removeKeys) }

    fun say(text: String, undo: (() -> Unit)? = null) { messages.trySend(Message(text, undo)) }
}
