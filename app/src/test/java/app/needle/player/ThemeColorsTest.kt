package app.needle.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import app.needle.player.data.boxBlur
import app.needle.player.ui.theme.Calm
import app.needle.player.ui.theme.ColorSlot
import app.needle.player.ui.theme.MidnightRock
import app.needle.player.ui.theme.colorsFrom
import app.needle.player.ui.theme.contrast
import app.needle.player.ui.theme.inkOn
import app.needle.player.ui.theme.readableOn
import app.needle.player.ui.theme.safeOpacity
import app.needle.player.ui.theme.tintedBackground
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    private val some = listOf(Color.White, Color.Black, Color.Red, Color.Yellow, Color.Blue, Color(0xFF7F7F7F), Color(0xFFF3E9D8))
    private val ints = some.map { it.toArgb() } + null

    @Test fun `any picked colours can be read`() {
        for (base in listOf(MidnightRock.colors, Calm.colors)) for (b in ints) for (t in ints) for (a in ints) for (k in ints) {
            val c = colorsFrom(ColorSlot(b, t, a, k), base)
            for (back in listOf(c.background, c.surface)) for (front in listOf(c.text, c.dim, c.accent))
                assertTrue("$b $t $a: ${contrast(front, back)}", contrast(front, back) >= 4.49f)
            assertTrue(contrast(c.onAccent, c.accent) >= 4.5f)
            assertTrue(contrast(inkOn(c.button, c), c.button) >= 4.5f)
        }
    }

    @Test fun `cover colours can be read on light themes too`() = some.forEach { tint ->
        val c = colorsFrom(ColorSlot(background = Color(0xFFF3E9D8).toArgb()), Calm.colors)
        val back = tintedBackground(c, tint)
        assertTrue(contrast(c.text, back) >= 4.49f)
        assertTrue(contrast(readableOn(tint, back), back) >= 4.5f)
    }

    @Test fun `good colours stay as picked`() {
        val c = colorsFrom(ColorSlot(0xFF101010.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFAA00.toInt(), 0xFF3355FF.toInt()), Calm.colors)
        assertEquals(listOf(Color(0xFF101010), Color.White, Color(0xFFFFAA00), Color(0xFF3355FF)), listOf(c.background, c.text, c.accent, c.button))
    }

    @Test fun `text can be read over any picture`() {
        for (base in listOf(MidnightRock.colors, colorsFrom(ColorSlot(background = Color.White.toArgb()), Calm.colors))) {
            val safe = safeOpacity(base, some, 1f)
            assertTrue(safe > 0.05f && safe < 1f)
            for (dot in some) assertTrue(contrast(base.text, lerp(base.background, dot, safe)) >= 4.5f)
        }
        assertEquals("a dark picture may show fully", 1f, safeOpacity(MidnightRock.colors, listOf(Color.Black), 1f))
    }

    @Test fun `blur spreads a dot and leaves plain colour alone`() {
        val plain = IntArray(40 * 20) { 0xFF336699.toInt() }
        boxBlur(plain, 40, 20, 3)
        assertArrayEquals(IntArray(40 * 20) { 0xFF336699.toInt() }, plain)
        val dot = IntArray(9 * 9) { 0xFF000000.toInt() }
        dot[4 * 9 + 4] = 0xFFFFFFFF.toInt()
        boxBlur(dot, 9, 9, 1)
        assertEquals(dot[4 * 9 + 4], dot[3 * 9 + 5])
        assertTrue(dot[4 * 9 + 4] and 255 in 20..30)
        assertEquals(0xFF000000.toInt(), dot[0])
    }
}
