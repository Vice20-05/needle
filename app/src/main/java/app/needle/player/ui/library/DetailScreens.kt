package app.needle.player.ui.library

import app.needle.player.ui.count
import app.needle.player.ui.Covers
import app.needle.player.ui.Art
import app.needle.player.library.Group
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.data.LibraryState
import app.needle.player.library.GroupBy
import app.needle.player.library.Library
import app.needle.player.library.SortBy
import app.needle.player.ui.Empty
import app.needle.player.ui.IconBtn
import app.needle.player.ui.Icons
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.NameDialog
import app.needle.player.ui.Screen
import app.needle.player.ui.theme.LocalLook

@Composable
fun TopBar(title: String, back: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.back, "Back", onClick = back)
        Text(
            title, Modifier.weight(1f).padding(start = 4.dp), LocalLook.current.colors.text, fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** One artist, album or folder. */
@Composable
fun GroupScreen(screen: Screen.Songs, library: LibraryState, currentKey: String?, selection: Selection, bottom: PaddingValues, back: () -> Unit, open: (Screen) -> Unit) {
    BackHandler(selection.active) { selection.clear() }
    val found by worked(library.visible, screen) {
        val songs = Library.groups(library.visible, screen.by).firstOrNull { it.id == screen.id }?.songs.orEmpty()
        val albums = if (screen.by != GroupBy.ARTIST) emptyList() else Library.groups(songs.filter { Library.albumOf(it, library.visible) != null }, GroupBy.ALBUM)
        (if (screen.by == GroupBy.ALBUM) songs else Library.sort(songs, SortBy.TITLE, false)) to albums
    }
    val (songs, albums) = found ?: return
    // The last song was deleted or hidden: nothing left to show here.
    LaunchedEffect(songs.isEmpty()) { if (songs.isEmpty()) back() }
    Column(Modifier.fillMaxSize()) {
        if (selection.active) SelectionBar(selection, library) else TopBar(screen.name, back)
        SongList(songs, currentKey, selection, bottom, if (screen.by == GroupBy.ALBUM) null else { s -> s.title }, top = { if (albums.isNotEmpty()) Albums(albums, open) })
    }
}

/** The artist's albums, side by side. */
@Composable
private fun Albums(albums: List<Group>, open: (Screen) -> Unit) = LazyRow(contentPadding = PaddingValues(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    items(albums, key = { it.id }) { album ->
        val shape = RoundedCornerShape(LocalLook.current.corner)
        Column(Modifier.width(116.dp).clip(shape).clickable { open(Screen.Songs(GroupBy.ALBUM, album.id, album.name)) }) {
            Art(album.songs.first(), Covers.SMALL * 2, Modifier.fillMaxWidth().aspectRatio(1f).clip(shape))
            Names(album.name, count(album.songs.size), Modifier.padding(4.dp, 6.dp))
        }
    }
}

@Composable
fun PlaylistScreen(id: String, library: LibraryState, currentKey: String?, bottom: PaddingValues, back: () -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val list = library.user.playlists.firstOrNull { it.id == id }
    LaunchedEffect(list == null) { if (list == null) back() }
    if (list == null) return
    val byKey = remember(library.visible) { library.visible.associateBy { it.key } }
    val songs = list.keys.mapNotNull { byKey[it] }
    var menu by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }

    fun change(edit: (List<String>) -> List<String>) = needle.repository.update { user ->
        user.copy(playlists = user.playlists.map { if (it.id == id) it.copy(keys = edit(it.keys)) else it })
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(list.name, back) {
            if (songs.isNotEmpty()) {
                IconBtn(Icons.play, "Play", c.accent) { needle.link.play(songs, 0, false) }
                IconBtn(Icons.shuffle, "Shuffle", c.accent) { needle.link.play(songs, null, true) }
            }
            Box {
                IconBtn(Icons.more, "Playlist options") { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
                    DropdownMenuItem({ Text("Rename", color = c.text) }, { menu = false; naming = true })
                    DropdownMenuItem({ Text("Remove playlist", color = c.text) }, { menu = false; removing = true })
                }
            }
        }
        if (songs.isEmpty()) Empty("Nothing here yet", "Hold a song in the list, then tap +.")
        else ReorderList(
            songs, songs.indexOfFirst { it.key == currentKey },
            onMove = { from, to ->
                // Places are counted among the songs on the phone; missing ones keep their spot.
                val a = songs[from].key; val b = songs[to].key
                change { keys -> keys.toMutableList().apply { val at = indexOf(b); remove(a); add(at.coerceAtMost(size), a) } }
            },
            onRemove = { at -> change { it - songs[at].key } },
            onClick = { needle.link.play(songs, it) },
            bottom = bottom,
        )
    }
    if (naming) NameDialog("Rename playlist", list.name, { name ->
        needle.repository.update { user -> user.copy(playlists = user.playlists.map { if (it.id == id) it.copy(name = name) else it }) }
    }) { naming = false }
    if (removing) AlertDialog(
        { removing = false }, containerColor = c.surface,
        title = { Text("Remove ${list.name}?") }, text = { Text("Only the playlist goes away. The songs stay on your phone.") },
        confirmButton = {
            TextButton({ removing = false; needle.repository.update { u -> u.copy(playlists = u.playlists.filter { it.id != id }) } }) { Text("Remove") }
        },
        dismissButton = { TextButton({ removing = false }) { Text("Cancel") } },
    )
}
