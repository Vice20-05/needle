package app.needle.player.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.Needle
import app.needle.player.data.LibraryState
import app.needle.player.data.Settings
import app.needle.player.ui.library.TopBar
import app.needle.player.ui.theme.LocalLook
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

fun Needle.rescan() {
    scope.launch {
        val r = repository.rescan()
        say(
            when {
                r.failed -> "The scan didn't work. Your list is unchanged."
                r.added == 0 && r.removed == 0 -> "Nothing new. ${count(r.ignoredShort, "short sound")} ignored."
                else -> listOfNotNull(
                    "${r.added} added".takeIf { r.added > 0 }, "${r.removed} gone".takeIf { r.removed > 0 },
                    "${count(r.ignoredShort, "short sound")} ignored",
                ).joinToString(", ")
            }
        )
    }
}

@Composable
fun SettingsScreen(library: LibraryState, bottom: PaddingValues, back: () -> Unit, themes: () -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val context = LocalContext.current
    val settings = library.user.settings
    fun set(change: (Settings) -> Settings) = needle.repository.update { it.copy(settings = change(it.settings)) }
    val followsSettings = !LocalLook.current.own
    val hidden = library.all.filter { it.key in library.user.hidden }

    var unfolded by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", back)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
            item { Heading("Look") }
            item {
                Row(Modifier.fillMaxWidth().clickable(onClick = themes).padding(20.dp, 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Words("Theme", "Pick, make or change a theme", Modifier.weight(1f))
                    Text(LocalLook.current.name, color = c.accent, fontSize = 14.sp)
                    More()
                }
            }
            // Themes of your own have these switches in their editor.
            if (followsSettings) item { Choice("Match the cover", "The player takes its colours from the album picture.", settings.matchCover) { on -> set { it.copy(matchCover = on) } } }
            if (followsSettings) item { Choice("Visualizer", "Moves with the song at the bottom of the player.", settings.musicLine) { on -> set { it.copy(musicLine = on) } } }
            item { Heading("Your songs") }
            item {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !library.scanning) { needle.rescan() }.padding(20.dp, 14.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
                ) {
                    Words("Rescan", if (library.scanning) "Looking for music..." else "${count(library.visible.size)} in your list", Modifier.weight(1f))
                    if (library.scanning) CircularProgressIndicator(Modifier.size(24.dp), c.accent, 3.dp) else Icon(Icons.refresh, null, tint = c.accent)
                }
            }
            item {
                var seconds by remember(settings.minSeconds) { mutableFloatStateOf(settings.minSeconds.toFloat()) }
                Column(Modifier.padding(20.dp, 10.dp)) {
                    val now = seconds.roundToInt()
                    Words("Ignore short sounds", if (now == 0) "Off: everything is shown" else "Anything under ${if (now % 60 == 0) count(now / 60, "minute") else "$now seconds"} stays out", Modifier)
                    Slider(seconds, { seconds = it }, valueRange = 0f..180f, steps = 11, onValueChangeFinished = { set { it.copy(minSeconds = seconds.roundToInt()) } })
                }
            }
            item { Choice("Tidy titles", "Hides \"(Official Video)\", underscores and endings like 256k. Your files keep their names.", settings.tidyTitles) { on -> set { it.copy(tidyTitles = on) } } }
            item {
                Row(Modifier.fillMaxWidth().clickable(enabled = hidden.isNotEmpty()) { unfolded = !unfolded }.padding(20.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Words("Hidden songs", if (hidden.isEmpty()) "Songs you hide show up here" else if (unfolded) "Tap to close" else "Tap to see them", Modifier.weight(1f))
                    Text("${hidden.size}", color = c.accent, fontSize = 14.sp)
                }
            }
            if (unfolded) items(hidden, key = { it.key }) { song ->
                Row(Modifier.fillMaxWidth().padding(20.dp, 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Words(song.title, song.artist ?: song.folder.trimEnd('/'), Modifier.weight(1f))
                    TextButton({ needle.repository.update { it.copy(hidden = it.hidden - song.key) } }) { Text("Show again", color = c.accent) }
                }
            }
            item { Heading("Playing") }
            item {
                val open = Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                Row(Modifier.fillMaxWidth().clickable { context.startActivity(open) }.padding(20.dp, 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Words("Music stops with the screen off?", "Some phones do this to save battery. Open Battery here and allow Needle to run in the background.", Modifier.weight(1f))
                    More()
                }
            }
        }
    }
}

@Composable
internal fun Heading(text: String) =
    Text(text, Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp), LocalLook.current.colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)

/** The small arrow that says: this opens a page. */
@Composable
internal fun More() = Icon(Icons.back, null, Modifier.size(18.dp).rotate(180f), LocalLook.current.colors.dim)

@Composable
internal fun Words(title: String, detail: String, modifier: Modifier) = Column(modifier) {
    val c = LocalLook.current.colors
    Text(title, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Text(detail, color = c.dim, fontSize = 13.sp)
}

@Composable
internal fun Choice(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(20.dp, 12.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Words(title, detail, Modifier.weight(1f))
    Switch(on, null)
}
