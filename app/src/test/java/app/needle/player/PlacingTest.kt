package app.needle.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.moved
import app.needle.player.ui.theme.placeOf
import app.needle.player.ui.theme.wholeZoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacingTest {
    private val screen = Size(1000f, 2000f)
    private val wide = Size(2000f, 1000f)
    private fun same(a: Rect, b: Rect) = listOf(a.left - b.left, a.top - b.top, a.right - b.right, a.bottom - b.bottom).forEach { assertEquals("$a $b", 0f, it, 0.6f) }

    @Test fun `without changes it fills the screen from the middle`() = same(Rect(-1500f, 0f, 2500f, 2000f), placeOf(wide, screen, BackgroundSlot()))

    @Test fun `the whole picture fits`() = same(Rect(0f, 750f, 1000f, 1250f), placeOf(wide, screen, BackgroundSlot(zoom = wholeZoom(wide, screen))))

    @Test fun `it can't be zoomed out further or pushed off the screen`() {
        same(Rect(0f, 0f, 1000f, 500f), placeOf(wide, screen, BackgroundSlot(zoom = 0.001f, y = -5f)))
        val pushed = moved(wide, screen, BackgroundSlot(), Offset.Zero, Offset(9000f, 9000f), 1f)
        same(Rect(0f, 0f, 4000f, 2000f), placeOf(wide, screen, pushed))
    }

    @Test fun `it follows the finger`() {
        val start = BackgroundSlot(zoom = 2f)
        val before = placeOf(wide, screen, start)
        same(before.translate(Offset(30f, -40f)), placeOf(wide, screen, moved(wide, screen, start, Offset(500f, 500f), Offset(30f, -40f), 1f)))
    }

    @Test fun `zooming keeps the spot under the fingers`() {
        val at = Offset(300f, 700f)
        val start = BackgroundSlot(zoom = 1.5f)
        val a = placeOf(wide, screen, start)
        val b = placeOf(wide, screen, moved(wide, screen, start, at, Offset.Zero, 1.4f))
        assertEquals((at.x - a.left) / a.width, (at.x - b.left) / b.width, 0.002f)
        assertEquals((at.y - a.top) / a.height, (at.y - b.top) / b.height, 0.002f)
    }

    @Test fun `any size of screen works`() = listOf(Size(1f, 1f), Size(1080f, 66f), Size(3000f, 1000f)).forEach {
        val place = placeOf(wide, it, BackgroundSlot(zoom = 0.5f, x = 0.3f, y = 1f))
        assertTrue(place.width > 0 && !place.left.isNaN())
    }
}
