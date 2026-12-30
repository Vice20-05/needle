package app.needle.player.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.playback.NowPlaying
import app.needle.player.playback.Sleep
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.count
import app.needle.player.ui.library.ReorderList
import app.needle.player.ui.theme.LocalLook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(now: NowPlaying, close: () -> Unit) {
    val c = LocalLook.current.colors
    val link = LocalNeedle.current.link
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface) {
        Column(Modifier.fillMaxHeight(0.9f)) {
            Text("Queue", Modifier.padding(horizontal = 20.dp), c.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text("${count((now.queue.size - now.index - 1).coerceAtLeast(0))} to come", Modifier.padding(20.dp, 2.dp, 20.dp, 10.dp), c.dim, fontSize = 14.sp)
            ReorderList(
                now.queue, now.index, link::moveInQueue, link::removeAt, link::skipTo, PaddingValues(bottom = 24.dp),
                rememberLazyListState((now.index - 1).coerceAtLeast(0)),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(close: () -> Unit) {
    val c = LocalLook.current.colors
    val needle = LocalNeedle.current
    ModalBottomSheet(close, containerColor = c.surface) {
        @Composable fun line(text: String, act: () -> Unit) =
            Text(text, Modifier.fillMaxWidth().clickable { act(); close() }.padding(24.dp, 15.dp), c.text, fontSize = 17.sp)
        Text("Stop the music", Modifier.padding(24.dp, 0.dp, 24.dp, 8.dp), c.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        for (minutes in listOf(10, 20, 30, 45, 60, 90)) line("In $minutes minutes") {
            needle.link.sleepIn(minutes); needle.say("The music fades out in $minutes minutes")
        }
        line("After this song") { needle.link.sleepAfterSong(); needle.say("Stops after this song") }
        if (needle.link.sleep.state.value != Sleep.Off) line("Turn the timer off") { needle.link.sleepIn(null) }
    }
}
