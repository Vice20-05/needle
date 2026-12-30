package app.needle.player.data

import app.needle.player.library.GroupSort
import app.needle.player.library.SortBy
import kotlinx.serialization.Serializable

@Serializable
data class Playlist(val id: String, val name: String, val keys: List<String> = emptyList())

@Serializable
data class Settings(
    val minSeconds: Int = 60,
    val tidyTitles: Boolean = true,
    val theme: String = "midnight-rock",
    val matchCover: Boolean = true,
    val vinyl: Boolean = false,
    val musicLine: Boolean = true,
    val sortBy: SortBy = SortBy.TITLE,
    val sortDescending: Boolean = false,
    val artistSort: GroupSort = GroupSort.NAME,
    val albumSort: GroupSort = GroupSort.NAME,
    /** Changes with every new shuffle of artists or albums, so the order stays until then. */
    val groupSeed: Int = 0,
    /** Albums as rows, like songs, instead of large covers. */
    val albumRows: Boolean = false,
)

/** Everything the user chose. Songs are stored by [app.needle.player.library.Song.key]. */
@Serializable
data class UserData(
    val version: Int = 1,
    val favourites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val playlists: List<Playlist> = emptyList(),
    val measured: Map<String, Long> = emptyMap(),
    /** Last played songs, newest last; shuffle plays these later. */
    val recent: List<String> = emptyList(),
    val settings: Settings = Settings(),
)

fun UserData.without(keys: Set<String>): UserData = copy(
    favourites = favourites - keys,
    hidden = hidden - keys,
    playlists = playlists.map { it.copy(keys = it.keys - keys) },
    measured = measured - keys,
    recent = recent - keys,
)
