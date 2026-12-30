package app.needle.player

import app.needle.player.playback.Shuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleTest {
    private fun library(vararg counts: Int) = counts.flatMapIndexed { artist, n -> List(n) { song("s$artist-$it", "Artist $artist") } }

    @Test fun `every song plays exactly once`() {
        val songs = library(40, 7, 3, 1)
        assertEquals(songs.indices.toList(), Shuffle.order(songs, null, emptyList(), Random(1)).sorted())
    }

    @Test fun `the chosen song comes first`() =
        assertEquals(5, Shuffle.order(library(4, 4), 5, emptyList(), Random(1)).first())

    @Test fun `an artist never follows itself while there is a choice`() {
        val songs = library(20, 12, 8, 4)
        repeat(200) { seed ->
            val artists = Shuffle.order(songs, seed % songs.size, emptyList(), Random(seed)).map { songs[it].artist }
            assertTrue("seed $seed: $artists", artists.zipWithNext().none { (a, b) -> a == b })
        }
    }

    @Test fun `recent songs wait for the second half`() {
        val songs = library(10, 10, 10, 10)
        val recent = songs.filterIndexed { i, _ -> i % 4 == 0 }.map { it.key }
        repeat(100) { seed ->
            val firstHalf = Shuffle.order(songs, null, recent, Random(seed)).take(20).map { songs[it].key }
            assertTrue(firstHalf.none { it in recent })
        }
    }

    @Test fun `each shuffle is different`() {
        val songs = library(20, 20)
        assertNotEquals(Shuffle.order(songs, null, emptyList(), Random(1)), Shuffle.order(songs, null, emptyList(), Random(2)))
    }

    @Test fun `small and one-artist lists work`() {
        assertEquals(emptyList<Int>(), Shuffle.order(emptyList(), null, emptyList(), Random(1)))
        assertEquals(listOf(0), Shuffle.order(library(1), 0, listOf("Music/s0-0.mp3"), Random(1)))
        assertEquals(6, Shuffle.order(library(6), 2, emptyList(), Random(1)).toSet().size)
    }

    @Test fun `songs without an artist are not treated as one artist`() {
        val songs = List(30) { song("n$it", null) }
        assertEquals(30, Shuffle.order(songs, null, emptyList(), Random(1)).toSet().size)
    }

    @Test(timeout = 2_000) fun `a big library is quick`() {
        val songs = List(5_000) { song("b$it", "Artist ${it % 300}") }
        val start = System.nanoTime()
        Shuffle.order(songs, null, songs.take(300).map { it.key }, Random(1))
        assertTrue((System.nanoTime() - start) / 1_000_000 < 200)
    }
}
