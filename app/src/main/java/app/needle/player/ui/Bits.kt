package app.needle.player.ui

import androidx.compose.ui.draw.rotate
import app.needle.player.library.GroupBy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.Needle
import app.needle.player.library.Song
import app.needle.player.library.Titles
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.inkOn
import app.needle.player.ui.theme.readableOn
import java.io.File

val LocalNeedle = staticCompositionLocalOf<Needle> { error("no app") }
val LocalActions = staticCompositionLocalOf<Actions> { error("no actions") }

/** Things that can be done to songs, from any screen. */
interface Actions {
    fun addToPlaylist(songs: List<Song>)
    fun hide(songs: List<Song>)
    fun deleteFromPhone(songs: List<Song>)
    fun editInfo(song: Song)
    /** Leaves the player for the page of this artist or album. */
    fun show(by: GroupBy, name: String)
}

fun time(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun count(n: Int, one: String = "song") = "$n ${if (n == 1) one else one + "s"}"

/** The song's picture, or one drawn by the theme. */
@Composable
fun Art(song: Song?, px: Int, modifier: Modifier = Modifier) {
    val covers = LocalNeedle.current.covers
    val look = LocalLook.current
    if (song == null) return Box(modifier.background(look.colors.surface))
    var image by remember(song.key, px) { mutableStateOf(covers.ready(song, px) ?: covers.ready(song, Covers.SMALL)) }
    var known by remember(song.key, px) { mutableStateOf(covers.known(song, px)) }
    LaunchedEffect(song.key, px) {
        if (!known) { covers.load(song, px)?.let { image = it }; known = true }
    }
    val shown = image
    when {
        shown != null -> Image(shown, null, modifier, contentScale = ContentScale.Crop)
        known -> Canvas(modifier.clipToBounds()) { with(look) { cover(song.key.hashCode()) } }
        else -> Box(modifier.background(look.colors.surface))
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, tint: Color = LocalLook.current.colors.text, size: Int = 24, on: Boolean = false, image: File? = null, strong: Boolean = true, onClick: () -> Unit) {
    val dot = LocalLook.current.colors.second
    Box {
        IconButton(onClick, Modifier.size(48.dp)) {
            val own = themePicture(image)
            if (own == null) Icon(icon, label, Modifier.size(size.dp), tint)
            else Image(own.image, label, Modifier.size((size * 1.2f).coerceAtMost(48f).dp).rotate(LocalLook.current.turn(image)), contentScale = ContentScale.Fit, alpha = if (strong) 1f else 0.5f)
        }
        // Colour alone is hard to tell apart on grey covers.
        if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).clip(CircleShape).background(dot))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    current: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    trailing: @Composable () -> Unit = { SongMenu(song) },
) {
    val c = LocalLook.current.colors
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent)
            .combinedClickable(onLongClickLabel = "Select", onLongClick = onLongClick, onClick = onClick)
            .semantics { if (selecting) this.selected = selected }
            .padding(start = 16.dp, top = 7.dp, bottom = 7.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(LocalLook.current.corner))) {
            Art(song, Covers.SMALL, Modifier.fillMaxSize())
            if (selected) Box(Modifier.fillMaxSize().background(c.accent.copy(alpha = 0.85f)), Alignment.Center) {
                Icon(Icons.check, null, tint = c.onAccent)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title, color = if (current) c.accent else c.text, fontSize = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
            )
            Text(
                "${song.artist ?: Titles.UNKNOWN}  ·  ${time(song.durationMs ?: 0)}", color = c.dim, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selecting) trailing()
    }
}

@Composable
fun SongMenu(song: Song, extra: (@Composable (close: () -> Unit) -> Unit)? = null) {
    val needle = LocalNeedle.current
    val actions = LocalActions.current
    val c = LocalLook.current.colors
    var open by remember { mutableStateOf(false) }
    Box {
        IconBtn(Icons.more, "More for ${song.title}", c.dim) { open = true }
        DropdownMenu(open, { open = false }, containerColor = c.surface) {
            @Composable fun entry(text: String, act: () -> Unit) =
                DropdownMenuItem({ Text(text, color = c.text) }, { open = false; act() })
            entry("Play next") { needle.link.playNext(listOf(song)); needle.say("Plays next") }
            entry("Add to queue") { needle.link.addToQueue(listOf(song)); needle.say("Added to the queue") }
            entry("Add to playlist") { actions.addToPlaylist(listOf(song)) }
            val loved = song.key in needle.repository.state.value.user.favourites
            entry(if (loved) "Remove from favourites" else "Add to favourites") { needle.toggleFavourite(song) }
            entry("Edit info") { actions.editInfo(song) }
            extra?.invoke { open = false }
            entry("Hide from list") { actions.hide(listOf(song)) }
            DropdownMenuItem(
                { Column { Text("Delete from phone", color = danger()); Text("Deletes the file. Can't be undone.", color = c.dim, fontSize = 12.sp) } },
                { open = false; actions.deleteFromPhone(listOf(song)) },
            )
        }
    }
}

@Composable
fun danger(): Color = readableOn(Color(0xFFFF7A85), LocalLook.current.colors.surface)

fun Needle.toggleFavourite(song: Song) = repository.update {
    it.copy(favourites = if (song.key in it.favourites) it.favourites - song.key else it.favourites + song.key)
}

@Composable
fun NameDialog(title: String, start: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    val c = LocalLook.current.colors
    var name by remember { mutableStateOf(start) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onClose, containerColor = c.surface,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, Modifier.focusRequester(focus), singleLine = true, label = { Text("Name") }) },
        confirmButton = { TextButton({ onDone(name.trim()); onClose() }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

@Composable
fun Empty(title: String, text: String) {
    val c = LocalLook.current.colors
    Column(Modifier.fillMaxWidth().padding(40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Text(title, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(text, color = c.dim, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun RoundBtn(icon: ImageVector, label: String, size: Int, color: Color, image: File? = null, onClick: () -> Unit) {
    val c = LocalLook.current.colors
    val own = themePicture(image)
    IconButton(onClick, Modifier.size(size.dp).clip(CircleShape).background(if (own == null) color else Color.Transparent)) {
        // A round picture fills the button; its corners are cut off like the button's.
        if (own != null) Image(own.image, label, Modifier.fillMaxSize().rotate(LocalLook.current.turn(image)), contentScale = ContentScale.Fit)
        else Icon(icon, label, Modifier.size((size * 0.55f).dp), inkOn(color, c))
    }
}
