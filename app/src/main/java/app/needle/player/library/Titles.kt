package app.needle.player.library

data class Shown(val title: String, val artist: String)

object Titles {
    const val UNKNOWN = "Unknown artist"

    private const val WORD =
        "(?:official|music|video|audio|lyrics?|visuali[sz]er|hd|hq|4k|mv|m/v|full|with|clip|videoclip)"
    /** Only brackets made of these words alone, so "(Live)" and "(Acoustic Video Session)" stay. */
    private val NOISE = Regex("""\s*[(\[]\s*$WORD(?:\s+$WORD)*\s*[)\]]""", RegexOption.IGNORE_CASE)
    private val DASH = Regex("""\s+[-–—]\s+""")

    private val EXTENSION = Regex("""\.(?:mp3|m4a|aac|flac|wav|ogg|opus|wma|webm|mp4)$""", RegexOption.IGNORE_CASE)
    /** "_256k", "320kbps", "(128 kbps)", "(MP3_320K)". A bare "k" only counts for usual bitrates, so "Top 100k" stays. */
    private val BITRATE = Regex(
        """(?:[\s_-]?[(\[]\s*(?:mp3[\s_]*)?\d{2,3}\s*k(?:bps|b/s|bit/s)?\s*[)\]]|[\s_-]\d{2,3}\s*(?:kbps|kb/s|kbit/s)|[\s_](?:128|160|192|256|320)k(?:\s*\(\d\))?)$""",
        RegexOption.IGNORE_CASE,
    )
    private val JAPANESE = Regex("""[\u3040-\u30FF]""")
    private val JAPANESE_ONLY = Regex("""^[^\p{IsLatin}]*[\u3040-\u30FF][^\p{IsLatin}]*$""")
    private val SPACES = Regex("""\s+""")
    /** A guest named after the artist: "Playboi Carti (ft. Someone)". */
    private val EXTRA = Regex("""\s*(?:[(\[]|\b(?:ft|feat|prod)\b).*$""", RegexOption.IGNORE_CASE)
    private val TOGETHER = Regex("""\s*(?:,|&|\+|\bx\b|\b(?:ft|feat)\b\.?)\s*""", RegexOption.IGNORE_CASE)

    fun display(song: Song, tidy: Boolean, artists: Set<String> = emptySet()): Shown =
        tidied(song, tidy, artists).let { Shown(it.title, it.artist ?: UNKNOWN) }

    /** Artists that several files name themselves, to tell "Artist - Title" from "Title - Artist". */
    fun artists(songs: List<Song>): Set<String> =
        songs.mapNotNull { it.artist.known()?.let(Library::plain) }.groupingBy { it }.eachCount().filter { it.value >= 3 }.keys

    /** The song as it should be shown, sorted and grouped. The file itself is never touched. */
    fun tidied(song: Song, tidy: Boolean, artists: Set<String> = emptySet()): Song {
        val artist = song.artist.known()
        if (!tidy) return song.copy(artist = artist)
        // Android shows the file name when a file has no title of its own. Only then is it cleaned.
        val fromFile = fromFileName(song.key.substringAfterLast('/').replace(EXTENSION, ""))
        val named = if (fromFileName(song.title) == fromFile) fromFile else song.title
        val title = named.replace(NOISE, "").trim().ifEmpty { named }
        var parts = title.split(DASH, limit = 2).map { it.trim() }
        // "Artist- Title" is only split when the artist is a known one.
        if (parts.size < 2 && artist == null) title.split('-', limit = 2).map { it.trim() }.let { if (Library.plain(it[0]) in artists) parts = it }
        if (artist == null && parts.size < 2 && title.contains(JAPANESE_ONLY)) return song.copy(artist = null)
        if (parts.size < 2 || parts.any { it.isEmpty() }) return song.copy(title = title, artist = artist)
        val (left, right) = parts
        // Old songs with Japanese names are often the wrong way round, so they stay exactly as they are.
        if (artist == null && right.contains(JAPANESE)) return song.copy(artist = null)
        return when {
            artist == null -> {
                val name = right.replace(EXTRA, "")
                val swapped = Library.plain(name) in artists && left.split(TOGETHER).none { Library.plain(it) in artists }
                if (swapped) song.copy(title = left + right.removePrefix(name), artist = name) else song.copy(title = right, artist = left)
            }
            left.equals(artist, ignoreCase = true) -> song.copy(title = right, artist = artist)
            else -> song.copy(title = title, artist = artist)
        }
    }

    /** A file name made readable. Whatever could be part of the real title stays. */
    private fun fromFileName(name: String): String {
        var text = name.trim()
        while (true) {
            val less = text.replace(EXTENSION, "").replace(BITRATE, "").trimEnd()
            // A name that is nothing but a number or "mp3" is all there is, so it stays.
            if (less == text || less.none { it.isLetterOrDigit() }) break
            text = less
        }
        val spaced = StringBuilder()
        var i = 0
        while (i < text.length) {
            if (text[i] != '_') { spaced.append(text[i++]); continue }
            var end = i
            while (end < text.length && text[end] == '_') end++
            // Several in a row right after a letter hide a word, like "N____". Between numbers or in an @name it means something too.
            val hidden = end - i >= 2 && i > 0 && text[i - 1].isLetter()
            val number = i > 0 && end < text.length && text[i - 1].isDigit() && text[end].isDigit()
            val name = end < text.length && text[end].isLetterOrDigit() && spaced.substring(spaced.lastIndexOf(" ") + 1).startsWith("@")
            spaced.append(if (hidden || number || name) text.substring(i, end) else " ")
            i = end
        }
        return spaced.replace(SPACES, " ").trim().ifEmpty { name }
    }

    private fun String?.known() = this?.takeIf { it.isNotBlank() && it != "<unknown>" }
}
