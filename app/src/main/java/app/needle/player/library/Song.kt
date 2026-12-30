package app.needle.player.library

/** One audio file. [key] is the path and file name: Android can hand out a new [id] for the same file. */
data class Song(
    val id: Long,
    val key: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val folder: String,
    val durationMs: Long?,
    val addedAt: Long,
    val mime: String,
)
