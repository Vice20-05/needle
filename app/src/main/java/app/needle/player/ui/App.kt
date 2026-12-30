package app.needle.player.ui

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import app.needle.player.library.Library
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.needle.player.Needle
import app.needle.player.data.Playlist
import app.needle.player.data.SongInfo
import app.needle.player.data.uri
import app.needle.player.library.GroupBy
import app.needle.player.library.Song
import app.needle.player.ui.library.GroupScreen
import app.needle.player.ui.library.LibraryScreen
import app.needle.player.ui.library.PlaylistScreen
import app.needle.player.ui.library.Selection
import app.needle.player.ui.library.TABS
import app.needle.player.ui.player.MINI
import app.needle.player.ui.player.PlayerSheet
import app.needle.player.ui.player.Sheet
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.Look
import app.needle.player.ui.theme.Theme
import app.needle.player.ui.theme.ink
import app.needle.player.ui.themes.ThemeEditor
import app.needle.player.ui.themes.ThemesScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface Screen {
    data object Library : Screen
    data object Settings : Screen
    data object Themes : Screen
    data class Edit(val theme: Theme, val fresh: Boolean) : Screen
    data class Songs(val by: GroupBy, val id: String, val name: String) : Screen
    data class List(val id: String) : Screen
}

@Composable
fun App(needle: Needle, activity: Activity, sheet: Sheet) {
    val library by needle.repository.state.collectAsStateWithLifecycle()
    val own by needle.themes.collectAsStateWithLifecycle()
    val chosen = library.user.settings.theme
    val look = remember(own, chosen) { ALL.firstOrNull { it.id == chosen } ?: own.firstOrNull { it.id == chosen }?.let { Look(it, needle.themeStore.folder(it.id)) } ?: ALL.first() }
    val c = look.colors
    val light = ink(c.background) == Color.Black
    // Dark clock and battery on light themes.
    SideEffect { WindowCompat.getInsetsController(activity.window, activity.window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light } }
    val scheme = (if (light) lightColorScheme() else darkColorScheme()).copy(
        primary = c.accent, surfaceTint = c.accent, onPrimary = c.onAccent, secondary = c.second, background = c.background, surface = c.surface,
        onBackground = c.text, onSurface = c.text, onSurfaceVariant = c.dim, surfaceContainerHighest = c.surface, outline = c.dim,
        secondaryContainer = c.dim.copy(alpha = 0.3f), onSecondaryContainer = c.text,
    )
    // Buttons, tabs and windows take their lettering from here, so they need the app's font too.
    val type = remember(look) { typeIn(look.font) }
    MaterialTheme(scheme, typography = type) {
        CompositionLocalProvider(
            LocalLook provides look, LocalNeedle provides needle,
            // Not part of the text style: there it would override the dark text on bright buttons.
            LocalContentColor provides c.text,
            LocalTextStyle provides TextStyle(
                fontFamily = look.font, localeList = RUSSIAN,
                // A tight edge around the letters keeps them readable where they run over a sticker.
                shadow = if (look.theme.stickers.isEmpty()) null else Shadow(ink(c.text), blurRadius = 5f),
            ),
        ) {
            Box(Modifier.fillMaxSize().background(c.background)) {
                Allowed(activity) {
                    // The first theme on screen is the chosen one, not the default for a moment.
                    if (library.known) look.Backdrop(null)
                    Main(needle, sheet)
                }
            }
        }
    }
}

/** Fonts can hold several Cyrillic styles; this asks for the usual Russian shapes. Latin text is not affected. */
private val RUSSIAN = LocaleList("ru")

private fun typeIn(font: FontFamily) = Typography().run {
    fun TextStyle.own() = copy(fontFamily = font, localeList = RUSSIAN)
    Typography(
        displayLarge.own(), displayMedium.own(), displaySmall.own(), headlineLarge.own(), headlineMedium.own(),
        headlineSmall.own(), titleLarge.own(), titleMedium.own(), titleSmall.own(), bodyLarge.own(), bodyMedium.own(),
        bodySmall.own(), labelLarge.own(), labelMedium.own(), labelSmall.own(),
    )
}

/** Asks for the music permission, and stays clear about it when the answer was no. */
@Composable
private fun Allowed(activity: Activity, content: @Composable () -> Unit) {
    val wanted = if (Build.VERSION.SDK_INT >= 33) READ_MEDIA_AUDIO else READ_EXTERNAL_STORAGE
    fun has() = ContextCompat.checkSelfPermission(activity, wanted) == PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(has()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { allowed = has(); refused = !allowed }
    val all = if (Build.VERSION.SDK_INT >= 33) arrayOf(wanted, POST_NOTIFICATIONS) else arrayOf(wanted)
    LifecycleResumeEffect(Unit) { allowed = has(); onPauseOrDispose { } }
    if (allowed) return content()

    LocalLook.current.Backdrop(null)
    val c = LocalLook.current.colors
    Column(Modifier.fillMaxSize().padding(36.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Needle", color = c.accent, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            if (refused) "Without access to your music, there is nothing to play. Nothing ever leaves your phone."
            else "Needle plays the music on your phone. It needs your permission to see it.",
            color = c.text, fontSize = 17.sp, textAlign = TextAlign.Center,
        )
        val blocked = refused && !ActivityCompat.shouldShowRequestPermissionRationale(activity, wanted)
        Button({
            if (blocked) activity.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
            else ask.launch(all)
        }) { Text(if (blocked) "Open settings" else "Allow access", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Main(needle: Needle, sheet: Sheet) {
    val library by needle.repository.state.collectAsStateWithLifecycle()
    val now by needle.link.state.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf<Screen>(Screen.Library) }
    val pager = rememberPagerState { TABS.size }
    val places = rememberSaveableStateHolder()
    val selection = remember { Selection() }
    val snacks = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf<List<Song>?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!library.known) needle.themes.value = withContext(Dispatchers.IO) { needle.themeStore.tidy(); needle.themeStore.load() }
        needle.repository.load()
        needle.link.restore()
    }
    LaunchedEffect(Unit) {
        for (message in needle.messages) {
            snacks.currentSnackbarData?.dismiss()
            launch {
                val answer = snacks.showSnackbar(message.text, if (message.undo != null) "Undo" else null)
                if (answer == SnackbarResult.ActionPerformed) message.undo?.invoke()
            }
        }
    }

    val confirm = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        val songs = needle.deleting
        needle.deleting = emptyList()
        needle.scope.launch {
            val done = needle.deleter.finish(songs, result.resultCode == Activity.RESULT_OK)
            if (done.deleted > 0) needle.say("${count(done.deleted)} deleted from your phone" + if (done.failed > 0) ", ${done.failed} couldn't be deleted" else "")
            else if (done.failed > 0) needle.say("Couldn't delete. The file is still there.")
        }
    }
    var editing by remember { mutableStateOf<Song?>(null) }
    var saving by remember { mutableStateOf(false) }
    val allowEdit = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        val allowed = result.resultCode == Activity.RESULT_OK
        val edit = needle.editing
        needle.editing = null
        needle.scope.launch {
            val broken = withContext(Dispatchers.IO) { needle.editor.unfinished }
            if (edit != null) {
                val done = allowed && needle.saveInfo(edit.first, edit.second)
                if (!allowed) withContext(Dispatchers.IO) { needle.editor.cancel() }
                needle.say(if (done) "Saved" else if (needle.editor.unfinished == null) "Not saved. The song is unchanged." else "Saving was cut off. Open Needle again to put the song right.")
                if (done || allowed) editing = null
            } else if (broken != null && allowed) {
                val whole = withContext(Dispatchers.IO) { needle.editor.restore(broken) }
                needle.say(if (whole) "The song is fine again." else "Couldn't put the song right yet. Its backup is kept.")
            }
            saving = false
        }
    }
    fun askToEdit(uri: Uri) = allowEdit.launch(IntentSenderRequest.Builder(MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender).build())
    LaunchedEffect(Unit) {
        // The app was closed in the middle of a save: the backup goes back, once Android allows it.
        val broken = withContext(Dispatchers.IO) { needle.editor.unfinished?.takeUnless { needle.editor.forgetIfGone(it) } }
        if (broken != null && needle.editing == null && !saving) { needle.say("Saving a song was cut off. Allow the change to put it right."); askToEdit(broken) }
    }
    val actions = remember {
        object : Actions {
            override fun addToPlaylist(songs: List<Song>) { adding = songs }

            override fun editInfo(song: Song) { editing = song }

            override fun show(by: GroupBy, name: String) {
                val group = Library.groups(library.visible, by).find { it.id == Library.plain(name) }
                val page = group?.let { Screen.Songs(by, it.id, it.name) }
                when {
                    page == null -> return needle.say("Its songs are hidden from the list.")
                    // Leaving the editor like this would lose the changes.
                    stack.last() is Screen.Edit -> needle.say("Save or leave the theme first.")
                    stack.last() != page -> { selection.clear(); stack += page }
                }
                scope.launch { sheet.close() }
            }

            override fun hide(songs: List<Song>) {
                val keys = songs.map { it.key }.toSet()
                needle.link.removeKeys(keys)
                needle.repository.update { it.copy(hidden = it.hidden + keys) }
                needle.say("${count(songs.size)} hidden") { needle.repository.update { it.copy(hidden = it.hidden - keys) } }
            }

            override fun deleteFromPhone(songs: List<Song>) {
                needle.deleting = songs
                // Android shows its own window for this; nothing happens unless the user agrees there.
                val ask = MediaStore.createDeleteRequest(context.contentResolver, songs.map { it.uri })
                confirm.launch(IntentSenderRequest.Builder(ask.intentSender).build())
            }
        }
    }

    if (!library.known) return
    CompositionLocalProvider(LocalActions provides actions) {
        val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val bottom = PaddingValues(bottom = nav + if (now.song != null) MINI + 26.dp else 16.dp)
        fun back() { selection.clear(); if (stack.size > 1) stack.removeAt(stack.lastIndex) }
        BackHandler(stack.size > 1) { back() }
        AnimatedContent(
            stack.last(), Modifier.fillMaxSize().statusBarsPadding(),
            transitionSpec = {
                val deeper = targetState != Screen.Library
                (slideInHorizontally { if (deeper) it / 4 else -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { if (deeper) -it / 4 else it / 4 } + fadeOut())
            },
            label = "screen",
        ) { screen ->
            val open: (Screen) -> Unit = { selection.clear(); stack += it }
            when (screen) {
                // Keeps its place in the lists, and the search, while another page is open.
                Screen.Library -> places.SaveableStateProvider("library") { LibraryScreen(library, now.song?.key, pager, selection, bottom, open) }
                Screen.Settings -> SettingsScreen(library, bottom, ::back) { open(Screen.Themes) }
                Screen.Themes -> ThemesScreen(bottom, ::back) { theme, fresh -> open(Screen.Edit(theme, fresh)) }
                is Screen.Edit -> ThemeEditor(screen.theme, screen.fresh, bottom, ::back)
                is Screen.Songs -> GroupScreen(screen, library, now.song?.key, selection, bottom, ::back, open)
                is Screen.List -> PlaylistScreen(screen.id, library, now.song?.key, bottom, ::back)
            }
        }
        PlayerSheet(sheet, now, library)
        Box(Modifier.fillMaxSize().padding(bottom), Alignment.BottomCenter) { SnackbarHost(snacks) }
        editing?.let { song ->
            EditInfo(song, saving, save = { info ->
                saving = true
                needle.scope.launch {
                    val problem = withContext(Dispatchers.IO) { needle.editor.prepare(song.uri, info) }
                    if (problem == null) { needle.editing = song to info; askToEdit(song.uri) }
                    else { saving = false; editing = null; needle.say("$problem The song is unchanged.") }
                }
            }) { editing = null }
        }
        adding?.let { songs -> PlaylistPicker(needle, library.user.playlists, songs) { adding = null } }
    }
}

/** Writes the names into the file and shows them everywhere. The song may be playing: it goes on from the same spot. */
private suspend fun Needle.saveInfo(song: Song, info: SongInfo): Boolean {
    var done = false
    link.released(song.key) {
        done = withContext(Dispatchers.IO) { try { editor.commit(song.uri) } catch (_: Exception) { false } }
        if (done) repository.edited(song.key, info)?.let(link::changed)
    }
    return done
}

@Composable
private fun PlaylistPicker(needle: Needle, playlists: List<Playlist>, songs: List<Song>, close: () -> Unit) {
    val c = LocalLook.current.colors
    var naming by remember { mutableStateOf(playlists.isEmpty()) }
    val keys = songs.map { it.key }
    if (naming) return NameDialog("New playlist", "", { name ->
        needle.repository.update { it.copy(playlists = it.playlists + Playlist(UUID.randomUUID().toString(), name, keys)) }
        needle.say("Added to $name")
    }, close)
    AlertDialog(
        close, containerColor = c.surface, title = { Text("Add to playlist") },
        text = {
            LazyColumn {
                items(playlists, key = { it.id }) { list ->
                    Text(list.name, Modifier.fillMaxWidth().clickable {
                        needle.repository.update { user ->
                            // A song is only in a playlist once.
                            user.copy(playlists = user.playlists.map { if (it.id == list.id) it.copy(keys = it.keys + (keys - it.keys.toSet())) else it })
                        }
                        needle.say("Added to ${list.name}"); close()
                    }.padding(vertical = 14.dp), c.text, fontSize = 17.sp)
                }
            }
        },
        confirmButton = { TextButton({ naming = true }) { Text("New playlist") } },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}
