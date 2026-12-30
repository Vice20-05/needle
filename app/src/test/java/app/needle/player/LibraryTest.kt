package app.needle.player

import app.needle.player.library.GroupBy
import app.needle.player.library.GroupSort
import app.needle.player.library.Library
import app.needle.player.library.SortBy
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryTest {
    @Test fun `one minute is the edge`() {
        val songs = listOf(song("a", durationMs = 59_999), song("b", durationMs = 60_000))
        assertEquals(listOf("b"), Library.visible(songs, 60_000, emptySet()).map { it.title })
    }

    @Test fun `hidden songs stay out`() =
        assertEquals(listOf("b"), Library.visible(listOf(song("a"), song("b")), 60_000, setOf("Music/a.mp3")).map { it.title })

    @Test fun `unknown length waits until measured`() =
        assertEquals(emptyList<Any>(), Library.visible(listOf(song("a", durationMs = null)), 60_000, emptySet()))

    @Test fun `search ignores accents`() =
        assertEquals(1, Library.search(listOf(song("Árvíztűrő"), song("x")), "arvizturo").size)

    @Test fun `search ignores case in Cyrillic`() =
        assertEquals(1, Library.search(listOf(song("догги"), song("x")), "ДОГГИ").size)

    @Test fun `search matches words across title artist and album`() {
        val songs = listOf(song("Straighthate", "Sepultura", album = "Roots"), song("Escape", "Overgrown"))
        assertEquals(listOf("Straighthate"), Library.search(songs, "roots sepul").map { it.title })
    }

    @Test fun `empty search returns everything`() =
        assertEquals(2, Library.search(listOf(song("a"), song("b")), "  ").size)

    @Test fun `title order is Latin then Cyrillic then symbols`() {
        val songs = listOf(song("#1"), song("догги"), song("zebra"), song("Álom"), song("beta"))
        assertEquals(
            listOf("Álom", "beta", "zebra", "догги", "#1"),
            Library.sort(songs, SortBy.TITLE, false).map { it.title },
        )
    }

    @Test fun `equal titles keep their order`() {
        val songs = listOf(song("same", id = 1), song("same", id = 2), song("same", id = 3))
        assertEquals(listOf(1L, 2L, 3L), Library.sort(songs, SortBy.TITLE, false).map { it.id })
    }

    @Test fun `newest first`() {
        val songs = listOf(song("old", addedAt = 1), song("new", addedAt = 9))
        assertEquals(listOf("new", "old"), Library.sort(songs, SortBy.ADDED, true).map { it.title })
    }

    @Test fun `artists that differ only in case are one group`() {
        val songs = listOf(song("a", "Sepultura"), song("b", "SEPULTURA"), song("c", "Joost"))
        assertEquals(
            listOf("Joost" to 1, "Sepultura" to 2),
            Library.groups(songs, GroupBy.ARTIST).map { it.name to it.songs.size },
        )
    }

    @Test fun `folders use their last name and stay apart`() {
        val songs = listOf(song("a", folder = "Music/all/"), song("b", folder = "Download/all/"))
        assertEquals(listOf("all", "all"), Library.groups(songs, GroupBy.FOLDER).map { it.name })
    }

    @Test fun `search finds songs by only the artist or only the album`() {
        val songs = listOf(song("Straighthate", "Sepultura", album = "Roots"), song("Escape", "Overgrown", album = "Night"))
        assertEquals(listOf("Straighthate"), Library.search(songs, "sepultura").map { it.title })
        assertEquals(listOf("Escape"), Library.search(songs, "night").map { it.title })
    }

    @Test fun `a folder's name is not an album, unless the whole folder is one`() {
        val mixed = listOf(song("a", album = "Download", folder = "Download/"), song("b", album = "Roots", folder = "Download/"))
        assertEquals(listOf(null, "Roots"), mixed.map { Library.albumOf(it, mixed) })
        val album = listOf(song("a", album = "Roots", folder = "Music/Roots/"), song("b", album = "Roots", folder = "Music/Roots/"))
        assertEquals("Roots", Library.albumOf(album[0], album))
        assertEquals(null, Library.albumOf(song("c", album = null), album))
    }

    @Test fun `artists and albums can be put in another order`() {
        val songs = listOf(song("1", "Bo", album = "Zed"), song("2", "Bo", album = "Zed"), song("3", "Al", album = "Mid"), song("4", "Cy", album = "Ann"))
        fun names(by: GroupBy, sort: GroupSort, seed: Int = 1) = Library.sortGroups(Library.groups(songs, by), sort, seed).map { it.name }
        assertEquals(listOf("Al", "Bo", "Cy"), names(GroupBy.ARTIST, GroupSort.NAME))
        assertEquals(listOf("Cy", "Bo", "Al"), names(GroupBy.ARTIST, GroupSort.NAME_DOWN))
        assertEquals(listOf("Bo", "Al", "Cy"), names(GroupBy.ARTIST, GroupSort.MOST))
        assertEquals(listOf("Mid", "Zed", "Ann"), names(GroupBy.ALBUM, GroupSort.ARTIST))
        assertEquals(names(GroupBy.ARTIST, GroupSort.SHUFFLED), names(GroupBy.ARTIST, GroupSort.SHUFFLED))
        assertEquals(setOf("Al", "Bo", "Cy"), names(GroupBy.ARTIST, GroupSort.SHUFFLED, 7).toSet())
    }

    @Test fun `search can look for only titles, artists or albums`() {
        val songs = listOf(song("Rose", "Sun", album = "Sky"), song("Sky", "Moon", album = "Sea"), song("Sea", "Skylar", album = "Sun"))
        assertEquals(3, Library.search(songs, "sky").size)
        assertEquals(listOf("Sky"), Library.search(songs, "sky", titleOnly = true).map { it.title })
        assertEquals(listOf("Skylar"), Library.searchGroups(Library.groups(songs, GroupBy.ARTIST), "sky").map { it.name })
        assertEquals(listOf("Sky"), Library.searchGroups(Library.groups(songs, GroupBy.ALBUM), "sky").map { it.name })
    }
}
