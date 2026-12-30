package app.needle.player.ui.library

import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.library.Library
import app.needle.player.library.Song
import app.needle.player.ui.Icons
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.SongRow
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.themePicture
import androidx.compose.foundation.Image
import java.io.File
import app.needle.player.ui.theme.inkOn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Songs picked by holding a row. Shared by every list so the bar at the top can act on them. */
class Selection {
    var keys by mutableStateOf(emptySet<String>())
    val active get() = keys.isNotEmpty()
    fun toggle(key: String) { keys = if (key in keys) keys - key else keys + key }
    fun clear() { keys = emptySet() }
}

@Composable
fun SongList(
    songs: List<Song>,
    currentKey: String?,
    selection: Selection,
    bottom: PaddingValues,
    letterOf: ((Song) -> String)? = null,
    state: LazyListState = rememberLazyListState(),
    top: @Composable () -> Unit = {},
    headerExtra: @Composable RowScope.() -> Unit = {},
) {
    val link = LocalNeedle.current.link
    val haptic = LocalHapticFeedback.current
    val look = LocalLook.current
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, bottom) {
            item(contentType = "header") {
                Column {
                    top()
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                    ) {
                        PlayButton("Play all  ${songs.size}", Icons.play, true, look.file(look.theme.buttons.play)) { link.play(songs, 0, false) }
                        PlayButton("Shuffle", Icons.shuffle, false, look.file(look.theme.buttons.shuffle)) { link.play(songs, null, true) }
                        Box(Modifier.weight(1f))
                        headerExtra()
                    }
                }
            }
            itemsIndexed(songs, key = { _, s -> s.key }, contentType = { _, _ -> "song" }) { index, song ->
                SongRow(
                    song, song.key == currentKey, selection.active, song.key in selection.keys,
                    onClick = { if (selection.active) selection.toggle(song.key) else link.play(songs, index) },
                    onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); selection.toggle(song.key) },
                )
            }
        }
        if (songs.size > 40) FastScroll(songs.size, { state.firstVisibleItemIndex }, state::scrollToItem, letterOf?.let { of -> { i -> Library.letter(of(songs[i])) } }, bottom)
    }
}

@Composable
private fun PlayButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, strong: Boolean, image: File?, onClick: () -> Unit) {
    val c = LocalLook.current.colors
    Button(
        onClick, shape = RoundedCornerShape(LocalLook.current.corner * 1.5f), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(if (strong) c.button else c.surface, if (strong) inkOn(c.button, c) else c.text),
    ) {
        val own = themePicture(image)
        if (own == null) Icon(icon, null, Modifier.size(20.dp)) else Image(own.image, null, Modifier.size(24.dp).rotate(LocalLook.current.turn(image)))
        Text(text, Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold, maxLines = 1, style = LocalTextStyle.current.copy(shadow = null))
    }
}

/**
 * The strip on the right: drag it to fly through a list of [size] things, with the letter shown beside the finger.
 * The list has one header, so thing 0 is its item 1. [first] is the item at the top now.
 */
@Composable
internal fun FastScroll(size: Int, first: () -> Int, goTo: suspend (Int) -> Unit, letterAt: ((Int) -> Char)?, bottom: PaddingValues) {
    val c = LocalLook.current.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val many by rememberUpdatedState(size)
    val scroll by rememberUpdatedState(goTo)
    var dragging by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(0f) }
    var letter by remember { mutableStateOf(' ') }
    val name by rememberUpdatedState(letterAt)
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom)) {
        val height = constraints.maxHeight.toFloat()
        val thumb = 56.dp
        fun go(y: Float) {
            at = (y / height).coerceIn(0f, 1f)
            val index = (at * (many - 1)).roundToInt().coerceAtLeast(0)
            val now = name?.invoke(index) ?: ' '
            if (now != letter) { letter = now; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            scope.launch { scroll(if (index == 0) 0 else index + 1) }
        }
        Box(
            Modifier.align(Alignment.TopEnd).width(22.dp).fillMaxHeight().pointerInput(height) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true; go(it.y) }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false },
                ) { change, _ -> change.consume(); go(change.position.y) }
            },
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).offset {
                    val place = if (dragging) at else (first() / size.toFloat()).coerceAtMost(1f)
                    IntOffset(0, (place * (height - thumb.toPx())).roundToInt())
                }.padding(end = 4.dp).size(if (dragging) 6.dp else 4.dp, thumb).clip(CircleShape)
                    .background(if (dragging) c.accent else c.dim.copy(alpha = 0.5f)),
            )
        }
        if (dragging && letter != ' ') Box(
            Modifier.align(Alignment.TopEnd).offset {
                IntOffset(-44.dp.roundToPx(), (at * (height - 64.dp.toPx())).roundToInt())
            }.size(64.dp).clip(RoundedCornerShape(32.dp, 32.dp, 8.dp, 32.dp)).background(c.accent),
            Alignment.Center,
        ) { Text(letter.toString(), color = c.onAccent, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold) }
    }
}
