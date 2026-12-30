package app.needle.player.library

import kotlin.random.Random
import java.text.Normalizer

enum class SortBy { TITLE, ARTIST, ADDED, LENGTH }
/** The order of artists and albums. */
enum class GroupSort { NAME, NAME_DOWN, ARTIST, MOST, SHUFFLED }
enum class GroupBy { ARTIST, ALBUM, FOLDER }
data class Group(val id: String, val name: String, val songs: List<Song>)

object Library {
    private val MARKS = Regex("\\p{Mn}+")

    /** Lower case without accents, so "arvizturo" finds "Árvíztűrő". */
    fun plain(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

    /** The letter shown while fast-scrolling. */
    fun letter(text: String): Char = plain(text).firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar() ?: '#'

    private data class Key(val group: Int, val text: String) : Comparable<Key> {
        override fun compareTo(other: Key) = compareValuesBy(this, other, Key::group, Key::text)
    }

    private fun key(text: String?): Key {
        val plain = plain(text ?: return Key(3, ""))
        return Key(when { plain.firstOrNull() in 'a'..'z' -> 0; plain.firstOrNull()?.isLetter() == true -> 1; else -> 2 }, plain)
    }

    fun visible(songs: List<Song>, minMs: Long, hidden: Set<String>): List<Song> =
        songs.filter { it.durationMs != null && it.durationMs >= minMs && it.key !in hidden }

    fun sort(songs: List<Song>, by: SortBy, descending: Boolean): List<Song> = when (by) {
        SortBy.TITLE -> songs.sortedByKey(descending) { key(it.title) }
        SortBy.ARTIST -> songs.sortedByKey(false) { key(it.title) }.sortedByKey(descending) { key(it.artist) }
        SortBy.ADDED -> songs.sortedByKey(descending) { it.addedAt }
        SortBy.LENGTH -> songs.sortedByKey(descending) { it.durationMs ?: 0 }
    }

    /** Works out each key once; accents are slow to strip inside a comparison. */
    private fun <K : Comparable<K>> List<Song>.sortedByKey(descending: Boolean, key: (Song) -> K): List<Song> {
        val keyed = map { key(it) to it }
        val order = compareBy<Pair<K, Song>> { it.first }
        return keyed.sortedWith(if (descending) order.reversed() else order).map { it.second }
    }

    /** The things whose [text] has every word of the [query]. */
    private fun <T> List<T>.having(query: String, text: (T) -> String): List<T> {
        val words = plain(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return this
        return filter { one -> plain(text(one)).let { plain -> words.all { it in plain } } }
    }

    /** Looks at title, artist and album, or at the title only. */
    fun search(songs: List<Song>, query: String, titleOnly: Boolean = false): List<Song> =
        songs.having(query) { if (titleOnly) it.title else "${it.title} ${it.artist.orEmpty()} ${it.album.orEmpty()}" }

    fun searchGroups(groups: List<Group>, query: String): List<Group> = groups.having(query) { it.name }

    /**
     * The song's album, or null when it has none. Without an album tag Android gives the folder's name instead; that is
     * easy to see in a folder where other songs do have albums.
     */
    fun albumOf(song: Song, all: List<Song>): String? {
        val album = song.album ?: return null
        val invented = plain(album) == plain(song.folder.trimEnd('/').substringAfterLast('/')) &&
            all.any { it.folder == song.folder && it.album != song.album }
        return album.takeUnless { invented }
    }

    /** [groups] come in the order of their names. The same [seed] always shuffles the same way. */
    fun sortGroups(groups: List<Group>, by: GroupSort, seed: Int): List<Group> = when (by) {
        GroupSort.NAME -> groups
        GroupSort.NAME_DOWN -> groups.asReversed()
        GroupSort.ARTIST -> groups.map { key(it.songs.first().artist) to it }.sortedBy { it.first }.map { it.second }
        GroupSort.MOST -> groups.sortedByDescending { it.songs.size }
        GroupSort.SHUFFLED -> groups.shuffled(Random(seed))
    }

    fun groups(songs: List<Song>, by: GroupBy): List<Group> = songs
        .groupBy {
            when (by) {
                GroupBy.ARTIST -> plain(it.artist ?: Titles.UNKNOWN)
                GroupBy.ALBUM -> plain(it.album ?: "Unknown album")
                GroupBy.FOLDER -> it.folder
            }
        }
        .map { (id, inside) ->
            val name = when (by) {
                GroupBy.ARTIST -> inside.first().artist ?: Titles.UNKNOWN
                GroupBy.ALBUM -> inside.first().album ?: "Unknown album"
                GroupBy.FOLDER -> id.trimEnd('/').substringAfterLast('/').ifEmpty { "Phone storage" }
            }
            Group(id, name, inside)
        }
        .map { key(it.name) to it }.sortedBy { it.first }.map { it.second }
}
