package app.needle.player.playback

import app.needle.player.library.Library
import app.needle.player.library.Song
import kotlin.random.Random

object Shuffle {
    /** How many songs should pass before an artist comes back, when the list allows it. */
    private const val GAP = 3

    /**
     * Playing order as positions in [songs]: each once, artists spread out, and songs from [recent]
     * (last played keys, newest last) kept for the second half.
     */
    fun order(songs: List<Song>, first: Int?, recent: List<String>, random: Random): List<Int> {
        // A song without an artist counts as its own artist.
        val artist = songs.mapIndexed { i, s -> s.artist?.let { Library.plain(it) } ?: "\u0000$i" }
        val left = artist.groupingBy { it }.eachCount().toMutableMap()
        val heard = recent.withIndex().associate { (i, key) -> key to i }
        val (old, fresh) = songs.indices.filter { it != first }.partition { songs[it].key in heard }

        // The first half draws from fresh songs, topped up with those heard longest ago.
        val half = songs.size / 2
        val oldest = old.sortedBy { heard.getValue(songs[it].key) }
        val topUp = (half - fresh.size).coerceIn(0, oldest.size)
        val pool = (fresh + oldest.take(topUp)).toMutableList()
        val later = oldest.drop(topUp).toMutableList()

        val out = ArrayList<Int>(songs.size)
        fun place(song: Int) {
            out += song
            left.compute(artist[song]) { _, n -> (n!! - 1).takeIf { it > 0 } }
        }
        first?.let(::place)
        var top = left.values.maxOrNull() ?: 0

        while (out.size < songs.size) {
            if (later.isNotEmpty() && (out.size >= half || pool.isEmpty())) { pool += later; later.clear() }
            val slots = songs.size - out.size
            val last = out.lastOrNull()?.let { artist[it] }
            // An artist with this many songs left has to go now, or it would later follow itself.
            // Counts only go down, so the full look is needed only when the old top is over the limit.
            if (top > slots / 2) top = left.values.max()
            val must = if (top > slots / 2) left.entries.firstOrNull { it.value > slots / 2 && it.key != last }?.key else null
            var at = if (must != null) pool.indices.filter { artist[pool[it]] == must }.randomOrNull(random) ?: -1 else -1
            if (at < 0) {
                val near = out.takeLast(GAP).map { artist[it] }
                at = (1..12).asSequence().map { random.nextInt(pool.size) }.firstOrNull { artist[pool[it]] !in near } ?: -1
            }
            if (at < 0) at = pool.indices.filter { artist[pool[it]] != last }.randomOrNull(random) ?: random.nextInt(pool.size)
            val song = pool[at]
            pool[at] = pool.last(); pool.removeAt(pool.lastIndex)
            place(song)
        }
        return out
    }
}
