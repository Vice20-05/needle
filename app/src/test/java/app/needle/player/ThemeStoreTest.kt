package app.needle.player

import app.needle.player.ui.theme.SeekStyle
import app.needle.player.ui.theme.SeekSlot
import app.needle.player.ui.theme.ButtonSlot
import app.needle.player.data.ThemeStore
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.BUILT_IN
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.BackgroundStyle
import app.needle.player.ui.theme.Calm
import app.needle.player.ui.theme.Look
import app.needle.player.ui.theme.MidnightRock
import app.needle.player.ui.theme.Theme
import app.needle.player.ui.theme.VisualizerSlot
import app.needle.player.ui.theme.VisualizerStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemeStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val store get() = ThemeStore(File(tmp.root, "themes"))
    private val mine = Theme("abc", "Mine", "calm", visualizer = VisualizerSlot(VisualizerStyle.FOG))
    private fun write(id: String, text: String) = File(tmp.root, "themes/$id").run { mkdirs(); File(this, "theme.json").writeText(text) }

    @Test fun `no themes yet is not an error`() = assertEquals(emptyList<Theme>(), store.load())

    @Test fun `saving and loading keeps a theme`() {
        store.save(mine)
        store.save(mine.copy(name = "Renamed"))
        assertEquals(listOf(mine.copy(name = "Renamed")), store.load())
    }

    @Test fun `a broken theme is left out and the others still load`() {
        store.save(mine)
        write("broken", "{\"name\":")
        File(tmp.root, "themes/empty").mkdirs()
        assertEquals(listOf(mine), store.load())
    }

    @Test fun `missing and unknown parts fall back to the base`() {
        write("new", """{"id":"other","name":"New","base":"calm","visualizer":{"style":"FROM_THE_FUTURE"},"extra":1}""")
        val look = Look(store.load().single())
        assertEquals("new", look.id)
        assertEquals(Calm.visualizer, look.visualizer)
        assertEquals(Calm.colors, look.colors)
    }

    @Test fun `an unknown base still gives a working look`() =
        assertEquals(MidnightRock.colors, Look(Theme("x", "X", "gone")).colors)

    @Test fun `a theme can swap one slot and keep the rest`() {
        assertEquals(VisualizerStyle.FOG, Look(mine).visualizer)
        assertEquals(Calm.colors, Look(mine).colors)
    }

    @Test fun `deleting removes the whole folder`() {
        store.save(mine)
        store.delete(mine.id)
        assertFalse(File(tmp.root, "themes/abc").exists())
    }

    @Test fun `built-in themes can't be saved over or deleted`() = BUILT_IN.forEach {
        assertThrows(IllegalArgumentException::class.java) { store.save(it) }
        assertThrows(IllegalArgumentException::class.java) { store.delete(it.id) }
    }

    @Test fun `the built-in themes look as before`() {
        assertEquals(listOf("midnight-rock" to "Midnight Rock", "calm" to "Calm"), ALL.map { it.id to it.name })
        assertEquals(listOf(VisualizerStyle.FOG, VisualizerStyle.LINE), ALL.map { it.visualizer })
        assertTrue(ALL[0].colors === MidnightRock.colors && ALL[1].colors === Calm.colors)
        assertEquals(listOf(MidnightRock.corner, Calm.corner), ALL.map { it.corner })
    }

    @Test fun `saving keeps the used pictures and drops the rest`() {
        store.save(mine)
        for (name in listOf("used.webp", "old.webp")) File(tmp.root, "themes/abc/$name").writeText("x")
        store.save(mine.copy(background = BackgroundSlot(BackgroundStyle.IMAGE, "used.webp")))
        assertEquals(setOf("theme.json", "used.webp"), File(tmp.root, "themes/abc").list()!!.toSet())
    }

    @Test fun `a copy has its own pictures`() {
        val old = mine.copy(background = BackgroundSlot(BackgroundStyle.IMAGE, "a.webp"))
        store.save(old)
        File(tmp.root, "themes/abc/a.webp").writeText("x")
        val new = store.copy(old, "def", "Second")
        store.delete("abc")
        assertEquals(listOf(new), store.load())
        assertTrue(File(tmp.root, "themes/def/a.webp").exists())
    }

    @Test fun `tidying only removes themes that were never saved`() {
        store.save(mine)
        write("broken", "{")
        File(tmp.root, "themes/started").mkdirs()
        store.tidy()
        assertEquals(setOf("abc", "broken"), File(tmp.root, "themes").list()!!.toSet())
    }

    @Test fun `a picture outside the theme's folder is never used`() {
        fun picture(name: String) = Look(mine.copy(background = BackgroundSlot(BackgroundStyle.IMAGE, name)), tmp.root).picture
        assertEquals(File(tmp.root, "a.webp"), picture("a.webp"))
        assertEquals(null, picture("../user.json"))
        assertEquals(null, picture("/etc/hosts"))
    }

    @Test fun `turned pictures are kept, and forgotten with the picture`() {
        val theme = mine.copy(buttons = ButtonSlot(play = "a.webp"), turns = mapOf("a.webp" to 30f, "gone.webp" to 10f))
        store.save(theme)
        val back = store.load().single()
        assertEquals(mapOf("a.webp" to 30f), back.turns)
        assertEquals(30f, Look(back, tmp.root).run { turn(file("a.webp")) }, 0f)
        assertEquals(0f, Look(back, tmp.root).run { turn(file("b.webp")) + turn(null) }, 0f)
    }

    @Test fun `seek bars from before look the same`() {
        write("old", """{"id":"old","name":"Old","seek":{"style":"WAVE","color":-65536}}""")
        assertEquals(SeekSlot(SeekStyle.WAVE, -65536), store.load().single().seek)
    }
}
