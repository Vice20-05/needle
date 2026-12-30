package app.needle.player.ui.themes

import android.graphics.Bitmap
import android.net.Uri
import app.needle.player.Needle
import app.needle.player.data.BACKGROUND_PX
import app.needle.player.data.blurred
import app.needle.player.data.mainColors
import app.needle.player.data.readImage
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.BackgroundStyle
import app.needle.player.ui.theme.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

fun newId() = UUID.randomUUID().toString()

fun Needle.useTheme(id: String) = repository.update { it.copy(settings = it.settings.copy(theme = id)) }

private suspend fun Needle.reload() { themes.value = withContext(Dispatchers.IO) { themeStore.load() } }

/** Copies the picked picture into the theme's folder. Null when it can't be read. */
suspend fun Needle.importPicture(id: String, uri: Uri): String? = withContext(Dispatchers.IO) {
    try { readImage(this@importPicture, uri, BACKGROUND_PX)?.let { themeStore.addPicture(id, it) } } catch (_: Exception) { null }
}

/** Keeps a finished picture in the theme's folder. Null when that fails. */
suspend fun Needle.keepPicture(id: String, image: Bitmap): String? =
    withContext(Dispatchers.IO) { try { themeStore.addPicture(id, image) } catch (_: Exception) { null } }

/** A new theme around a picture: its background and its main colours. */
suspend fun Needle.themeFrom(uri: Uri): Theme? = withContext(Dispatchers.IO) {
    try {
        val image = readImage(this@themeFrom, uri, BACKGROUND_PX) ?: return@withContext null
        val id = newId()
        val file = themeStore.addPicture(id, image)
        Theme(id, "My theme", "calm", mainColors(image), BackgroundSlot(BackgroundStyle.IMAGE, file, file), matchCover = false)
    } catch (_: Exception) { null }
}

/** Saves the theme and puts it on. The blurred picture is made here, once. */
suspend fun Needle.saveTheme(theme: Theme, before: Theme): Boolean {
    val done = withContext(Dispatchers.IO) {
        try {
            val back = theme.background
            val old = before.background
            val shown = when {
                back.image == null -> null
                back.blur <= 0f -> back.image
                back.image == old.image && back.blur == old.blur && old.shown != null -> old.shown
                else -> readImage(this@saveTheme, Uri.fromFile(File(themeStore.folder(theme.id), back.image)), BACKGROUND_PX)
                    ?.let { themeStore.addPicture(theme.id, blurred(it, back.blur)) } ?: back.image
            }
            themeStore.save(theme.copy(background = back.copy(shown = shown)))
            true
        } catch (_: Exception) { false } catch (_: OutOfMemoryError) { false }
    }
    if (done) { reload(); useTheme(theme.id) }
    return done
}

suspend fun Needle.copyTheme(theme: Theme, name: String): Boolean =
    withContext(Dispatchers.IO) { try { themeStore.copy(theme, newId(), name); true } catch (_: Exception) { false } }.also { reload() }

suspend fun Needle.deleteTheme(theme: Theme) {
    if (repository.state.value.user.settings.theme == theme.id) useTheme(theme.base)
    withContext(Dispatchers.IO) { themeStore.delete(theme.id) }
    reload()
}
