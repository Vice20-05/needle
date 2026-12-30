package app.needle.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.needle.player.data.cutOut
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.ButtonSlot
import app.needle.player.ui.theme.SeekSlot
import app.needle.player.ui.theme.StickerSlot
import app.needle.player.ui.theme.Theme
import app.needle.player.ui.theme.VisualizerSlot
import app.needle.player.ui.theme.moved
import app.needle.player.ui.theme.stickerRect
import app.needle.player.ui.themes.reframed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTest {
    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFCC2020.toInt()
    private fun alpha(dot: Int) = dot ushr 24

    /** White, with a red square that has a white hole. */
    private fun square() = IntArray(400) { val x = it % 20; val y = it / 20; if (x in 5..14 && y in 5..14 && !(x in 9..10 && y in 9..10)) red else white }

    @Test fun `the background goes, the inside stays`() {
        val dots = square().also { cutOut(it, 20, 20, 0.3f) }
        assertEquals(0, dots[0])
        assertEquals(0, dots[4 * 20 + 10])
        assertEquals(red, dots[7 * 20 + 7])
        assertEquals("the hole isn't connected to the edge", white, dots[9 * 20 + 9])
        assertTrue("soft rim", alpha(dots[5 * 20 + 10]) in 1..254)
    }

    @Test fun `a slightly uneven background goes too`() {
        val dots = square().mapIndexed { i, d -> if (d == white) (0xFF shl 24) or (0x010101 * (225 + i % 20)) else d }.toIntArray()
        cutOut(dots, 20, 20, 0.3f)
        assertTrue((0 until 20).all { dots[it] == 0 })
        assertEquals(red, dots[7 * 20 + 7])
    }

    @Test fun `odd pictures don't break it`() {
        IntArray(1) { red }.also { cutOut(it, 1, 1, 0f) }
        IntArray(30) { 0 }.also { cutOut(it, 30, 1, 1f); assertTrue(it.all { d -> d == 0 }) }
        val clear = square().map { if (it == white) 0 else it }.toIntArray().also { cutOut(it, 20, 20, 0f) }
        assertEquals(red, clear[7 * 20 + 7])
    }

    @Test fun `a sticker lies around its middle and stays reachable`() {
        val screen = Size(1000f, 2000f)
        val at = stickerRect(Size(200f, 100f), screen, StickerSlot("a", 0.5f, 0.25f, 0.4f))
        assertEquals(300f, at.left, 0.1f); assertEquals(400f, at.top, 0.1f); assertEquals(400f, at.width, 0.1f); assertEquals(200f, at.height, 0.1f)
        val far = moved(screen, StickerSlot("a"), Offset(9999f, -9999f), 100f)
        assertEquals(1f, far.x, 0f); assertEquals(0f, far.y, 0f); assertEquals(1.6f, far.size, 0f)
        assertTrue(moved(screen, StickerSlot("a"), Offset.Zero, 0f).size > 0f)
    }

    @Test fun `the crop stays inside the picture and never turns inside out`() {
        val all = Rect(0f, 0f, 1f, 1f)
        val small = reframed(reframed(all, 0, Offset(0.5f, 0.25f)), 3, Offset(-0.1f, -0.1f))
        assertEquals(Rect(0.5f, 0.25f, 0.9f, 0.9f), small)
        assertEquals(1f, reframed(small, null, Offset(9f, 9f)).right, 0.001f)
        assertEquals(0.4f, reframed(small, null, Offset(9f, 9f)).width, 0.001f)
        for (corner in 0..3) for (far in listOf(-9f, 9f)) reframed(small, corner, Offset(far, far)).let { assertTrue(it.width >= 0.049f && it.height >= 0.049f && it.left >= 0 && it.bottom <= 1) }
    }

    @Test fun `a sticker turns with the fingers and starts over after a full round`() {
        val screen = Size(1000f, 2000f)
        val turned = moved(screen, StickerSlot("a"), Offset.Zero, 1f, 30f)
        assertEquals(30f, turned.turn, 0.01f)
        assertEquals(-170f, moved(screen, StickerSlot("a", turn = 170f), Offset.Zero, 1f, 20f).turn, 0.01f)
        assertEquals(StickerSlot("a"), moved(screen, StickerSlot("a"), Offset.Zero, 1f))
    }

    @Test fun `every picture of a theme is kept`() {
        val theme = Theme(
            "x", "X", background = BackgroundSlot(image = "1", shown = "2"), seek = SeekSlot(dot = "3"), buttons = ButtonSlot(null, "4", "5", "6", "7", "8"),
            visualizer = VisualizerSlot(images = listOf("9", "10")), stickers = listOf(StickerSlot("11"), StickerSlot("12")),
        )
        assertEquals((1..12).map { "$it" }.toSet(), theme.files)
    }
}
