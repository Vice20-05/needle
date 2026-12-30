package app.needle.player

import app.needle.player.library.Shown
import app.needle.player.library.Titles
import org.junit.Assert.assertEquals
import org.junit.Test

class TitlesTest {
    private fun shown(title: String, artist: String?, tidy: Boolean = true) =
        Titles.display(song(title, artist), tidy)

    @Test fun `drops video text and a repeated artist`() =
        assertEquals(Shown("Blind", "Overgrown"), shown("Overgrown - Blind (Official Music Video)", "Overgrown"))

    @Test fun `reads a missing artist from the title`() =
        assertEquals(Shown("Straighthate", "Sepultura"), shown("Sepultura - Straighthate", null))

    @Test fun `treats Android's unknown marker as missing`() =
        assertEquals(Shown("Straighthate", "Sepultura"), shown("Sepultura - Straighthate", "<unknown>"))

    @Test fun `keeps brackets that mean something`() =
        assertEquals(Shown("Escape (Live)", "Overgrown"), shown("Escape (Live)", "Overgrown"))

    @Test fun `drops square brackets and lyric text`() =
        assertEquals(Shown("Escape", "Overgrown"), shown("Escape [Lyric Video] (Official Audio) [HD]", "Overgrown"))

    @Test fun `never tidies a title away`() =
        assertEquals(Shown("(Official Video)", "Unknown artist"), shown("(Official Video)", null))

    @Test fun `keeps a dash that belongs to the title when the artist is known`() =
        assertEquals(Shown("Part One - Fire", "Overgrown"), shown("Part One - Fire", "Overgrown"))

    @Test fun `keeps Cyrillic`() =
        assertEquals(Shown("догги", "dj trippie flameboy"), shown("догги", "dj trippie flameboy"))

    @Test fun `tidy off returns the original title`() =
        assertEquals(
            Shown("Overgrown - Blind (Official Music Video)", "Overgrown"),
            shown("Overgrown - Blind (Official Music Video)", "Overgrown", tidy = false),
        )

    private val artists = setOf("playboi carti", "future", "lil uzi vert")
    private fun file(name: String, artist: String? = null, title: String = name.substringBeforeLast('.')) =
        Titles.display(song(title, artist).copy(key = "Music/$name"), true, artists).let { "${it.artist} | ${it.title}" }

    @Test fun `cleans titles that are only the file name`() {
        assertEquals("Unknown artist | Hood Politics", file("Hood Politics_256k.mp3"))
        assertEquals("playboi Carti | Guap (Unreleased)", file("playboi Carti _-_ Guap (Unreleased)(MP3_320K).mp3", title = "playboi Carti _-_ Guap (Unreleased)"))
        assertEquals("Future | Worst Day", file("Future - Worst Day (Official Video)_256k.mp3"))
        assertEquals("Unknown artist | she left", file("she left.mp3_256k.mp3", title = "she left.mp3"))
        assertEquals("Unknown artist | some song", file("some__song  (128 kbps).mp3".replace("__", "_")))
        assertEquals("Unknown artist | some song", file("some_song 320kbps.mp3"))
    }

    @Test fun `keeps numbers that belong to the title`() {
        for (name in listOf("100 Racks", "1988 (Super Slowed)", "4 Raws", "Top 100k", "24k", "256k", "808", "Mr. 320", "7 nightz"))
            assertEquals("Unknown artist | $name", file("$name.mp3"))
    }

    @Test fun `leaves old Japanese names alone`() {
        for (name in listOf("見てみな - プレイボーイカルティ_256k", "プレイボーイカルティ-ヘッドショット_256k")) assertEquals("Unknown artist | $name", file("$name.mp3"))
        assertEquals("なとり | Overdose", file("なとり - Overdose.mp3"))
    }

    @Test fun `keeps hidden words`() = assertEquals("Future | I'M DAT N____", file("Future - I'M DAT N____ (Official Music Video)_256k.mp3"))

    @Test fun `swaps only when the artist is surely on the right`() {
        assertEquals("Playboi Carti | UR THE MOON", file("UR THE MOON - Playboi Carti_256k.mp3"))
        assertEquals("Playboi Carti | Homicide (ft. Lil 1 DTE)", file("Homicide - Playboi Carti (ft. Lil 1 DTE)_256k.mp3"))
        assertEquals("Lil Uzi Vert & Playboi Carti | Future", file("Lil Uzi Vert & Playboi Carti - Future.mp3"))
        assertEquals("Nobody | Something", file("Nobody - Something.mp3"))
        // One song by an "Umbrella" does not make it the artist here.
        val songs = listOf(song("Rain", "Umbrella")) + List(3) { song("$it", "Future") }
        assertEquals(setOf("future"), Titles.artists(songs))
    }

    @Test fun `splits a tight dash only after a known artist`() {
        assertEquals("Playboi Carti | Givenchy", file("Playboi Carti- Givenchy.mp3"))
        assertEquals("Unknown artist | Bling-Bang", file("Bling-Bang.mp3"))
    }

    @Test fun `keeps underscores that mean something`() {
        assertEquals("Unknown artist | LEAKS 16_29 Throw", file("LEAKS_16_29 Throw_256k.mp3"))
        assertEquals("Unknown artist | MIX @OPIUM_00PIUM", file("MIX @OPIUM_00PIUM_256k (1).mp3"))
    }

    @Test fun `real tags are not cleaned like file names`() {
        assertEquals("Someone | snake_case_256k", file("Someone - x.mp3", "Someone", "snake_case_256k"))
        assertEquals("wush | 2 (Slowed)", file("wush_2 (Slowed).m4a", "wush", "2 (Slowed)"))
    }

    /** NEEDLE_LIST=/file ./gradlew testDebugUnitTest --tests '*TitlesTest*' : one song a line, key, title and artist between tabs. */
    @Test fun `report on a real library`() {
        val list = System.getenv("NEEDLE_LIST")
        org.junit.Assume.assumeTrue(list != null)
        val songs = java.io.File(list!!).readLines().map { it.split('\t') }.map { (key, title, artist) -> song(title, artist.ifEmpty { null }).copy(key = key) }
        val known = Titles.artists(songs)
        java.io.File("$list.out").writeText(songs.joinToString("\n") { s ->
            val new = Titles.display(s, true, known)
            listOf(s.key, s.title, s.artist.orEmpty(), new.title, new.artist).joinToString("\t")
        })
    }
}
