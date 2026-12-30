package app.needle.player.data

import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/** Saves [UserData] so that a crash or a full phone never costs more than the last change. */
class UserStore(private val dir: File) {
    private val main = File(dir, "user.json")
    private val backup = File(dir, "user.json.bak")
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun load(): UserData {
        read(main)?.let { return it }
        if (main.exists()) main.copyTo(File(dir, "user.json.bad"), overwrite = true)
        return read(backup) ?: UserData()
    }

    fun save(data: UserData) {
        val fresh = File(dir, "user.json.new")
        FileOutputStream(fresh).use {
            it.write(json.encodeToString(UserData.serializer(), data).toByteArray())
            it.fd.sync()
        }
        // A damaged file must not replace the good backup.
        if (read(main) != null) main.renameTo(backup)
        check(fresh.renameTo(main)) { "Could not save" }
    }

    private fun read(file: File): UserData? =
        try { json.decodeFromString(UserData.serializer(), file.readText()) } catch (_: Exception) { null }
}
