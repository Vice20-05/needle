package app.needle.player.data

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

/** The song's place on the phone. It can only be overwritten, not swapped, because it belongs to Android. */
interface Place {
    /** Written down, to find the place again after a crash. */
    val address: String
    fun read(): InputStream
    fun write(from: File)
}

/**
 * Overwrites a file without ever being able to lose it: a checked backup is kept until the new file has been read back.
 * If the app dies in between, [unfinished] says so at the next start and [restore] puts things right.
 */
class SafeReplace(private val dir: File) {
    val original = File(dir, "original")
    val changed = File(dir, "changed")
    /** Only there while the place may be half written. */
    private val note = File(dir, "saving")

    val unfinished: String? get() = if (note.exists()) note.readText() else null

    /** Makes two copies: one to keep and one to change. */
    fun begin(place: Place) {
        check(unfinished == null) { "The last save has to be finished first" }
        clear()
        dir.mkdirs()
        FileOutputStream(original).use { out -> place.read().use { it.copyTo(out) }; out.fd.sync() }
        check(sum(original.inputStream()).contentEquals(sum(place.read()))) { "The copy is not the same" }
        original.copyTo(changed, overwrite = true)
    }

    /** Puts [changed] in place. False means it didn't work; the original is back then, unless [unfinished] is set. */
    fun commit(place: Place): Boolean {
        val same = try { isIn(place, original) } catch (_: Exception) { false }
        if (!same) { clear(); return false }
        val fresh = File(dir, "saving.new")
        FileOutputStream(fresh).use { it.write(place.address.toByteArray()); it.fd.sync() }
        check(fresh.renameTo(note)) { "Could not save" }
        val good = try { place.write(changed); isIn(place, changed) } catch (_: Exception) { false }
        if (good) clear() else restore(place)
        return good
    }

    /** After a failure: true when the place holds a whole song again. Otherwise the backup is kept for another try. */
    fun restore(place: Place): Boolean = try {
        val whole = isIn(place, original) || isIn(place, changed) || run { place.write(original); isIn(place, original) }
        if (whole) clear()
        whole
    } catch (_: Exception) { false }

    fun clear() { note.delete(); original.delete(); changed.delete() }

    private fun isIn(place: Place, file: File) = sum(place.read()).contentEquals(sum(file.inputStream()))

    private fun sum(stream: InputStream): ByteArray = stream.use {
        val digest = MessageDigest.getInstance("SHA-256")
        val block = ByteArray(1 shl 16)
        while (true) { val n = it.read(block); if (n < 0) break; digest.update(block, 0, n) }
        digest.digest()
    }
}
