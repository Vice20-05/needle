package app.needle.player.data

import android.graphics.Bitmap
import app.needle.player.ui.theme.BUILT_IN
import app.needle.player.ui.theme.Theme
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

/** The user's own themes: one folder each, with theme.json and its pictures. */
class ThemeStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    /** A theme that can't be read is left out; the others still load. */
    fun load(): List<Theme> = dir.listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { folder ->
        // The folder's name is the id, whatever the file says.
        try { json.decodeFromString(Theme.serializer(), File(folder, FILE).readText()).copy(id = folder.name) } catch (_: Exception) { null }
    }.sortedBy { it.name.lowercase() }

    /** Throws away folders of themes that were started but never saved. Only call this when nobody is editing. */
    fun tidy() { dir.listFiles().orEmpty().filter { it.isDirectory && !File(it, FILE).exists() }.forEach { it.deleteRecursively() } }

    /** Keeps [image] in the theme's folder and gives its file name. */
    fun addPicture(id: String, image: Bitmap): String {
        val name = "${UUID.randomUUID()}.webp"
        val file = File(folder(id).apply { mkdirs() }, name)
        val done = file.outputStream().use { image.compress(Bitmap.CompressFormat.WEBP_LOSSY, 90, it) }
        if (!done) { file.delete(); throw IOException("Picture not saved") }
        return name
    }

    /** The same theme again under a new [id]. */
    fun copy(theme: Theme, id: String, name: String): Theme {
        val to = folder(id).apply { mkdirs() }
        for (file in theme.files) File(folder(theme.id), file).takeIf { it.isFile }?.copyTo(File(to, file), overwrite = true)
        return theme.copy(id = id, name = name).also(::save)
    }

    /** Saves the theme and drops pictures it no longer uses. */
    fun save(theme: Theme) {
        val folder = folder(theme.id).apply { mkdirs() }
        val fresh = File(folder, "$FILE.new")
        FileOutputStream(fresh).use {
            it.write(json.encodeToString(Theme.serializer(), theme.copy(turns = theme.turns.filterKeys(theme.files::contains))).toByteArray())
            it.fd.sync()
        }
        check(fresh.renameTo(File(folder, FILE))) { "Could not save" }
        folder.listFiles().orEmpty().filter { it.name != FILE && it.name !in theme.files }.forEach { it.delete() }
    }

    fun delete(id: String) { folder(id).deleteRecursively() }

    fun folder(id: String): File {
        require(BUILT_IN.none { it.id == id }) { "Built-in themes stay as they are" }
        require(id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' }) { "Not a theme id" }
        return File(dir, id)
    }

    private companion object { const val FILE = "theme.json" }
}
