package app.needle.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.data.SongInfo
import app.needle.player.library.Song
import app.needle.player.ui.theme.LocalLook

/** Android gives songs without an album the name of their folder; that is not worth writing into the file. */
val Song.realAlbum: String? get() = album?.takeIf { it != folder.trimEnd('/').substringAfterLast('/') }

@Composable
fun EditInfo(song: Song, busy: Boolean, save: (SongInfo) -> Unit, close: () -> Unit) {
    val c = LocalLook.current.colors
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist.orEmpty()) }
    var album by remember { mutableStateOf(song.realAlbum.orEmpty()) }
    AlertDialog(
        { if (!busy) close() }, containerColor = c.surface,
        title = { Text("Edit info") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), !busy, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(artist, { artist = it }, Modifier.fillMaxWidth(), !busy, label = { Text("Artist") }, singleLine = true)
                OutlinedTextField(album, { album = it }, Modifier.fillMaxWidth(), !busy, label = { Text("Album") }, singleLine = true)
                Text("Saved in the song itself, so other players see it too. Android asks you first.", color = c.dim, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton({ save(SongInfo(title.trim(), artist.trim(), album.trim())) }, enabled = !busy && title.isNotBlank()) { Text(if (busy) "Saving..." else "Save") }
        },
        dismissButton = { TextButton(close, enabled = !busy) { Text("Cancel") } },
    )
}
