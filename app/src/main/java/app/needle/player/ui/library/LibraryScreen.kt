package app.needle.player.ui.library

import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import kotlin.random.Random
import app.needle.player.library.GroupSort
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.data.LibraryState
import app.needle.player.data.Playlist
import app.needle.player.library.Group
import app.needle.player.library.GroupBy
import app.needle.player.library.Library
import app.needle.player.library.Song
import app.needle.player.library.SortBy
import app.needle.player.ui.Art
import app.needle.player.ui.Covers
import app.needle.player.ui.Empty
import app.needle.player.ui.IconBtn
import app.needle.player.ui.Icons
import app.needle.player.ui.LocalActions
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.NameDialog
import app.needle.player.ui.Screen
import app.needle.player.ui.count
import app.needle.player.ui.theme.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

val TABS = listOf("Songs", "Artists", "Albums", "Folders", "Favourites", "Playlists")

/** What the search looks for. */
private enum class Find(val title: String, val group: GroupBy? = null) {
    ALL("All"), SONGS("Songs"), ARTISTS("Artists", GroupBy.ARTIST), ALBUMS("Albums", GroupBy.ALBUM)
}

@Composable
private fun NothingFound(kind: Find) = Empty(
    "Nothing found",
    when (kind) {
        Find.ALL -> "Try part of the title, the artist or the album."
        Find.SONGS -> "Only titles are searched now. Try All for artists and albums too."
        Find.ARTISTS -> "Try part of the artist's name."
        Find.ALBUMS -> "Try part of the album's name."
    },
)

/** Works something out away from the screen thread; null until the first answer. */
@Composable
fun <T> worked(vararg keys: Any?, work: () -> T): State<T?> =
    produceState<T?>(null, *keys) { value = withContext(Dispatchers.Default) { work() } }

@Composable
fun LibraryScreen(library: LibraryState, currentKey: String?, pager: PagerState, selection: Selection, bottom: PaddingValues, open: (Screen) -> Unit) {
    val c = LocalLook.current.colors
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf(Find.ALL) }
    BackHandler(query != null) { query = null }
    BackHandler(selection.active) { selection.clear() }

    Column(Modifier.fillMaxSize()) {
        when {
            selection.active -> SelectionBar(selection, library)
            query != null -> SearchBar(query!!, { query = it }) { query = null }
            else -> Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                LocalLook.current.Title(Modifier)
                Box(Modifier.weight(1f))
                IconBtn(Icons.search, "Search", LocalLook.current.buttonTint) { query = "" }
                IconBtn(Icons.settings, "Settings", LocalLook.current.buttonTint) { open(Screen.Settings) }
            }
        }
        val asked = query
        if (asked != null) {
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                for (one in Find.entries) FilterChip(
                    kind == one, { kind = one }, { Text(one.title) },
                    colors = FilterChipDefaults.filterChipColors(labelColor = c.text, selectedContainerColor = c.accent, selectedLabelColor = c.onAccent),
                )
            }
            val group = kind.group
            if (group == null) {
                val found by worked(library.visible, asked, kind) { Library.search(library.visible, asked, titleOnly = kind == Find.SONGS) }
                val songs = found ?: return@Column
                if (songs.isEmpty()) NothingFound(kind) else SongList(songs, currentKey, selection, bottom)
            } else {
                val found by worked(library.visible, asked, group) { Library.searchGroups(Library.groups(library.visible, group), asked) }
                val groups = found ?: return@Column
                if (groups.isEmpty()) NothingFound(kind)
                else LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                    items(groups, key = { it.id }) { one -> GroupRow(one, group) { open(Screen.Songs(group, one.id, one.name)) } }
                }
            }
            return@Column
        }
        SecondaryScrollableTabRow(pager.currentPage, containerColor = Color.Transparent, contentColor = c.accent, edgePadding = 8.dp, divider = {}) {
            TABS.forEachIndexed { i, name ->
                Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, unselectedContentColor = c.dim) {
                    Text(name, Modifier.padding(horizontal = 4.dp, vertical = 14.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (library.loaded && library.visible.isEmpty()) {
            return@Column Empty("No music yet", "Put songs on your phone, then use Rescan in settings.")
        }
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { it }) { page ->
            when (page) {
                0 -> AllSongs(library, currentKey, selection, bottom)
                1 -> Groups(library, GroupBy.ARTIST, bottom, open)
                2 -> Groups(library, GroupBy.ALBUM, bottom, open)
                3 -> Groups(library, GroupBy.FOLDER, bottom, open)
                4 -> {
                    val byKey = remember(library.visible) { library.visible.associateBy { it.key } }
                    val loved = library.user.favourites.asReversed().mapNotNull { byKey[it] }
                    if (loved.isEmpty()) Empty("No favourites yet", "Tap the heart while a song plays.") else SongList(loved, currentKey, selection, bottom)
                }
                else -> Playlists(library, bottom, open)
            }
        }
    }
}

@Composable
private fun AllSongs(library: LibraryState, currentKey: String?, selection: Selection, bottom: PaddingValues) {
    val settings = library.user.settings
    val sorted by worked(library.visible, settings.sortBy, settings.sortDescending) {
        Library.sort(library.visible, settings.sortBy, settings.sortDescending)
    }
    val state = rememberLazyListState()
    ToTop("${settings.sortBy} ${settings.sortDescending}") { state.scrollToItem(0) }
    val letters: ((Song) -> String)? = when (settings.sortBy) {
        SortBy.TITLE -> { s -> s.title }
        SortBy.ARTIST -> { s -> s.artist.orEmpty() }
        else -> null
    }
    sorted?.let { SongList(it, currentKey, selection, bottom, letters, state) {
        val needle = LocalNeedle.current
        SortMenu(SONG_SORTS, settings.sortBy to settings.sortDescending) { (by, down) ->
            needle.repository.update { it.copy(settings = it.settings.copy(sortBy = by, sortDescending = down)) }
        }
    } }
}

private val SONG_SORTS = listOf(
    "Title, A to Z" to (SortBy.TITLE to false), "Title, Z to A" to (SortBy.TITLE to true), "Artist" to (SortBy.ARTIST to false),
    "Newest first" to (SortBy.ADDED to true), "Oldest first" to (SortBy.ADDED to false),
    "Longest first" to (SortBy.LENGTH to true), "Shortest first" to (SortBy.LENGTH to false),
)
private val ARTIST_SORTS = listOf(
    "A to Z" to GroupSort.NAME, "Z to A" to GroupSort.NAME_DOWN, "Most songs first" to GroupSort.MOST, "Shuffled" to GroupSort.SHUFFLED,
)
private val ALBUM_SORTS = listOf(
    "A to Z" to GroupSort.NAME, "Z to A" to GroupSort.NAME_DOWN, "Artist" to GroupSort.ARTIST,
    "Most songs first" to GroupSort.MOST, "Shuffled" to GroupSort.SHUFFLED,
)

@Composable
private fun <T> SortMenu(choices: List<Pair<String, T>>, chosen: T, choose: (T) -> Unit) {
    val c = LocalLook.current.colors
    var open by remember { mutableStateOf(false) }
    Box {
        IconBtn(Icons.sort, "Sort", c.dim) { open = true }
        DropdownMenu(open, { open = false }, containerColor = c.surface) {
            for ((name, one) in choices) DropdownMenuItem({ Text(name, color = if (one == chosen) c.accent else c.text) }, { open = false; choose(one) })
        }
    }
}

@Composable
private fun Groups(library: LibraryState, by: GroupBy, bottom: PaddingValues, open: (Screen) -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val settings = library.user.settings
    val sort = when (by) { GroupBy.ARTIST -> settings.artistSort; GroupBy.ALBUM -> settings.albumSort; GroupBy.FOLDER -> GroupSort.NAME }
    val found by worked(library.visible, by, sort, settings.groupSeed) { Library.sortGroups(Library.groups(library.visible, by), sort, settings.groupSeed) }
    val groups = found ?: return
    val letterAt: ((Int) -> Char)? = when (sort) {
        GroupSort.NAME, GroupSort.NAME_DOWN -> { i -> Library.letter(groups[i].name) }
        GroupSort.ARTIST -> { i -> Library.letter(groups[i].songs.first().artist.orEmpty()) }
        else -> null
    }
    val header = @Composable {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(count(groups.size, if (by == GroupBy.ARTIST) "artist" else "album"), Modifier.weight(1f), c.dim, fontSize = 14.sp)
            if (by == GroupBy.ALBUM) IconBtn(if (settings.albumRows) Icons.grid else Icons.rows, if (settings.albumRows) "Show large covers" else "Show as a list", c.dim) {
                needle.repository.update { it.copy(settings = it.settings.copy(albumRows = !it.settings.albumRows)) }
            }
            SortMenu(if (by == GroupBy.ARTIST) ARTIST_SORTS else ALBUM_SORTS, sort) { new ->
                needle.repository.update { user ->
                    val old = if (new == GroupSort.SHUFFLED) user.settings.copy(groupSeed = Random.nextInt()) else user.settings
                    user.copy(settings = if (by == GroupBy.ARTIST) old.copy(artistSort = new) else old.copy(albumSort = new))
                }
            }
        }
    }
    if (by == GroupBy.ALBUM && !settings.albumRows) {
        val state = rememberLazyGridState()
        ToTop("$sort ${settings.groupSeed}") { state.scrollToItem(0) }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), state,
                contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, bottom.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { header() }
                items(groups, key = { it.id }) { group ->
                    Column(Modifier.clip(RoundedCornerShape(LocalLook.current.corner)).clickable { open(Screen.Songs(by, group.id, group.name)) }) {
                        Art(group.songs.first(), Covers.SMALL * 2, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(LocalLook.current.corner)))
                        Names(group.name, group.about, Modifier.padding(4.dp, 8.dp))
                    }
                }
            }
            if (groups.size > 40) FastScroll(groups.size, { state.firstVisibleItemIndex }, state::scrollToItem, letterAt, bottom)
        }
    } else {
        val state = rememberLazyListState()
        ToTop("$sort ${settings.groupSeed}") { state.scrollToItem(0) }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state, contentPadding = bottom) {
                item { if (by != GroupBy.FOLDER) header() }
                items(groups, key = { it.id }) { group -> GroupRow(group, by) { open(Screen.Songs(by, group.id, group.name)) } }
            }
            if (groups.size > 40) FastScroll(groups.size, { state.firstVisibleItemIndex }, state::scrollToItem, letterAt, bottom)
        }
    }
}

/** Back to the start when the order changes, but not when the page is opened again. */
@Composable
private fun ToTop(order: String, scroll: suspend () -> Unit) {
    var before by rememberSaveable { mutableStateOf(order) }
    LaunchedEffect(order) { if (before != order) { before = order; scroll() } }
}

/** An album in a few words: whose it is and how long. */
private val Group.about get() = "${songs.first().artist ?: ""}  ·  ${songs.size}".trim(' ', '·')

@Composable
private fun GroupRow(group: Group, by: GroupBy, onClick: () -> Unit) {
    val detail = when (by) {
        GroupBy.FOLDER -> "${count(group.songs.size)}  ·  ${group.id.trimEnd('/')}"
        GroupBy.ALBUM -> group.about
        GroupBy.ARTIST -> count(group.songs.size)
    }
    ListRow(group.songs.first(), group.name, detail, if (by == GroupBy.ARTIST) CircleShape else RoundedCornerShape(LocalLook.current.corner), onClick)
}

@Composable
private fun ListRow(cover: Song?, name: String, detail: String, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp, 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Art(cover, Covers.SMALL, Modifier.size(56.dp).clip(shape))
        Names(name, detail, Modifier.weight(1f))
    }
}

@Composable
internal fun Names(name: String, detail: String, modifier: Modifier) {
    val c = LocalLook.current.colors
    Column(modifier) {
        Text(name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, color = c.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Playlists(library: LibraryState, bottom: PaddingValues, open: (Screen) -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    var naming by remember { mutableStateOf(false) }
    val byKey = remember(library.visible) { library.visible.associateBy { it.key } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
        item {
            Row(
                Modifier.fillMaxWidth().clickable { naming = true }.padding(16.dp, 14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Icon(Icons.add, null, tint = c.accent)
                Text("New playlist", color = c.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
        items(library.user.playlists, key = { it.id }) { list ->
            val songs = list.keys.mapNotNull { byKey[it] }
            ListRow(songs.firstOrNull(), list.name, count(songs.size), RoundedCornerShape(LocalLook.current.corner)) { open(Screen.List(list.id)) }
        }
    }
    if (naming) NameDialog("New playlist", "", { name ->
        needle.repository.update { it.copy(playlists = it.playlists + Playlist(UUID.randomUUID().toString(), name)) }
    }) { naming = false }
}

@Composable
private fun SearchBar(query: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val c = LocalLook.current.colors
    val focus = remember { FocusRequester() }
    // Not when coming back to an earlier search: the keyboard would cover what was found.
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    TextField(
        query, onChange, Modifier.fillMaxWidth().padding(12.dp, 8.dp).focusRequester(focus), singleLine = true,
        placeholder = { Text("Title, artist or album", color = c.dim) }, shape = RoundedCornerShape(LocalLook.current.corner * 2),
        leadingIcon = { IconBtn(Icons.back, "Close search", c.dim, onClick = onClose) },
        trailingIcon = { if (query.isNotEmpty()) IconBtn(Icons.close, "Clear", c.dim) { onChange("") } },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.surface, unfocusedContainerColor = c.surface, cursorColor = c.accent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
fun SelectionBar(selection: Selection, library: LibraryState) {
    val needle = LocalNeedle.current
    val actions = LocalActions.current
    val c = LocalLook.current.colors
    var open by remember { mutableStateOf(false) }
    val songs = library.visible.filter { it.key in selection.keys }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.close, "Stop selecting") { selection.clear() }
        Text("${songs.size} selected", Modifier.weight(1f), c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        IconBtn(Icons.add, "Add to playlist") { actions.addToPlaylist(songs); selection.clear() }
        Box {
            IconBtn(Icons.more, "More for the selection") { open = true }
            DropdownMenu(open, { open = false }, containerColor = c.surface) {
                @Composable fun entry(text: String, color: Color = c.text, act: () -> Unit) =
                    DropdownMenuItem({ Text(text, color = color) }, { open = false; act(); selection.clear() })
                DropdownMenuItem({ Text("Select everything", color = c.text) }, { open = false; selection.keys = library.visible.map { it.key }.toSet() })
                entry("Play next") { needle.link.playNext(songs); needle.say("${count(songs.size)} play next") }
                entry("Add to queue") { needle.link.addToQueue(songs); needle.say("${count(songs.size)} added to the queue") }
                entry("Hide from list") { actions.hide(songs) }
                entry("Delete ${count(songs.size)} from phone", app.needle.player.ui.danger()) { actions.deleteFromPhone(songs) }
            }
        }
    }
}
