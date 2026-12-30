package app.needle.player.ui.themes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.ui.IconBtn
import app.needle.player.ui.Icons
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.Pictures
import app.needle.player.ui.library.TopBar
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.Look
import app.needle.player.ui.theme.Theme
import app.needle.player.ui.theme.VisualizerSlot
import app.needle.player.ui.theme.VisualizerStyle
import app.needle.player.ui.theme.picture
import kotlinx.coroutines.launch

@Composable
fun ThemesScreen(bottom: PaddingValues, back: () -> Unit, edit: (Theme, fresh: Boolean) -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val scope = rememberCoroutineScope()
    val own by needle.themes.collectAsState()
    val looks = remember(own) { ALL + own.map { Look(it, needle.themeStore.folder(it.id)) } }
    var creating by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Theme?>(null) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val theme = needle.themeFrom(uri)
            busy = false
            if (theme != null) edit(theme, true) else needle.say("That image can't be opened.")
        }
    }
    /** Starts from [theme]; its own pictures come along when it is saved as a copy. */
    fun template(theme: Theme) {
        val settings = needle.repository.state.value.user.settings
        val visualizer = VisualizerSlot(if (settings.musicLine) null else VisualizerStyle.NONE)
        edit(Theme(newId(), "My ${theme.name}", theme.base, matchCover = settings.matchCover, visualizer = visualizer), true)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Themes", back) { IconBtn(Icons.add, "Create new theme", c.accent, 28) { if (!busy) creating = true } }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottom.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(looks, key = { it.id }) { look ->
                val mine = look.theme in own
                ThemeCard(
                    look, onUse = { needle.useTheme(look.id) },
                    onEdit = if (mine) ({ edit(look.theme, false) }) else null,
                    onCopy = {
                        if (mine) scope.launch { needle.say(if (needle.copyTheme(look.theme, "${look.name} copy")) "Copied" else "Couldn't copy this theme.") }
                        else template(look.theme)
                    },
                    onDelete = if (mine) ({ removing = look.theme }) else null,
                )
            }
            item {
                val shape = RoundedCornerShape(LocalLook.current.corner * 1.5f)
                Column(
                    Modifier.fillMaxWidth().clip(shape).border(2.dp, c.dim.copy(alpha = 0.5f), shape).clickable(enabled = !busy) { creating = true }.padding(12.dp, 34.dp),
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                ) {
                    androidx.compose.material3.Icon(Icons.add, null, tint = c.accent)
                    Text(if (busy) "Opening..." else "Create new theme", color = c.text, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (creating) AlertDialog(
        { creating = false }, containerColor = c.surface, title = { Text("Create new theme") },
        text = {
            Column {
                @Composable fun choice(title: String, detail: String, act: () -> Unit) =
                    Column(Modifier.fillMaxWidth().clickable { creating = false; act() }.padding(vertical = 12.dp)) {
                        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(detail, color = c.dim, fontSize = 13.sp)
                    }
                choice("From an image", "Its main colours become the theme. You can change them all.") { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                for (look in ALL) choice("From ${look.name}", "A copy that you can change.") { template(look.theme) }
            }
        },
        confirmButton = { TextButton({ creating = false }) { Text("Cancel") } },
    )
    removing?.let { theme ->
        AlertDialog(
            { removing = null }, containerColor = c.surface, title = { Text("Delete ${theme.name}?") },
            text = { Text("The theme and its copy of the images go away. Your gallery stays as it is.") },
            confirmButton = { TextButton({ removing = null; needle.scope.launch { needle.deleteTheme(theme) } }) { Text("Delete") } },
            dismissButton = { TextButton({ removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ThemeCard(look: Look, onUse: () -> Unit, onEdit: (() -> Unit)?, onCopy: () -> Unit, onDelete: (() -> Unit)?) {
    val now = LocalLook.current
    val c = now.colors
    val chosen = look.id == now.id
    val shape = RoundedCornerShape(now.corner * 1.5f)
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(shape).border(2.dp, if (chosen) c.accent else c.surface, shape)
            .selectable(chosen, role = Role.RadioButton, onClick = onUse),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clipToBounds()) {
            val file = look.picture
            var picture by remember(file) { mutableStateOf(file?.let(Pictures::ready)) }
            LaunchedEffect(file) { if (file != null && picture == null) picture = Pictures.load(file) }
            Canvas(Modifier.fillMaxSize()) { drawRect(look.colors.background); if (file == null && look.theme.background.style == null) with(look) { cover(4) } }
            picture?.let { Canvas(Modifier.fillMaxSize()) { picture(it, look.theme.background) } }
            Canvas(Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth(0.5f).aspectRatio(5f)) {
                val r = size.height * 0.4f
                listOf(look.colors.text, look.colors.accent, look.colors.button).forEachIndexed { i, color ->
                    drawCircle(look.colors.background, r * 1.2f, center.copy(x = r * (1.3f + i * 2.6f)))
                    drawCircle(color, r, center.copy(x = r * (1.3f + i * 2.6f)))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(look.name, Modifier.weight(1f).padding(start = 14.dp), if (chosen) c.accent else c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box {
                IconBtn(Icons.more, "Options for ${look.name}", c.dim) { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
                    @Composable fun entry(text: String, act: () -> Unit) = DropdownMenuItem({ Text(text, color = c.text) }, { menu = false; act() })
                    onEdit?.let { entry("Edit", it) }
                    entry(if (onEdit == null) "Copy and change" else "Duplicate", onCopy)
                    onDelete?.let { entry("Delete", it) }
                }
            }
        }
    }
}
