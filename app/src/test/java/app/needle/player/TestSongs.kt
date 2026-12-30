package app.needle.player

import app.needle.player.library.Song

fun song(
    title: String,
    artist: String? = "Someone",
    durationMs: Long? = 180_000,
    id: Long = title.hashCode().toLong(),
    key: String = "Music/$title.mp3",
    album: String? = "Album",
    folder: String = "Music/",
    addedAt: Long = 0,
) = Song(id, key, title, artist, album, folder, durationMs, addedAt, "audio/mpeg")
