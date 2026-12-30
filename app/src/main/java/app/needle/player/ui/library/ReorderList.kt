package app.needle.player.ui.library

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.needle.player.library.Song
import app.needle.player.ui.IconBtn
import app.needle.player.ui.Icons
import app.needle.player.ui.SongRow
import app.needle.player.ui.theme.LocalLook

/** Songs in an order that can be changed by dragging the handle; used by the queue and playlists. */
@Composable
fun ReorderList(
    songs: List<Song>,
    currentIndex: Int,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClick: (Int) -> Unit,
    bottom: PaddingValues,
    state: LazyListState = rememberLazyListState(),
) {
    val c = LocalLook.current.colors
    var held by remember { mutableIntStateOf(-1) }
    var shift by remember { mutableFloatStateOf(0f) }
    val move by rememberUpdatedState(onMove)

    fun drag(by: Float) {
        shift += by
        val items = state.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.index == held } ?: return
        val middle = me.offset + me.size / 2 + shift
        val over = items.firstOrNull { it.index != held && middle.toInt() in it.offset..(it.offset + it.size) } ?: return
        move(held, over.index)
        shift += me.offset - over.offset
        held = over.index
    }

    LazyColumn(Modifier.fillMaxSize(), state, bottom) {
        itemsIndexed(songs) { index, song ->
            val place by rememberUpdatedState(index)
            Box(
                Modifier.zIndex(if (index == held) 1f else 0f).graphicsLayer {
                    if (index == held) { translationY = shift; scaleX = 1.02f; scaleY = 1.02f; alpha = 0.92f }
                },
            ) {
                SongRow(song, index == currentIndex, selecting = false, selected = false, onClick = { onClick(index) }, onLongClick = null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Icons.close, "Remove ${song.title}", c.dim, 20) { onRemove(index) }
                        Box(
                            Modifier.size(48.dp).pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { held = place; shift = 0f },
                                    onDragEnd = { held = -1 }, onDragCancel = { held = -1 },
                                ) { change, amount -> change.consume(); drag(amount.y) }
                            }.semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { if (place > 0) move(place, place - 1); true },
                                    CustomAccessibilityAction("Move down") { if (place < songs.lastIndex) move(place, place + 1); true },
                                )
                            },
                            Alignment.Center,
                        ) { Icon(Icons.handle, "Drag to move", tint = c.dim) }
                    }
                }
            }
        }
    }
}
