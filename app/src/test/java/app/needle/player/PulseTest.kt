package app.needle.player

import app.needle.player.ui.player.sensed
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.CoverSlot
import app.needle.player.ui.theme.VisualizerSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseTest {
    @Test fun `normal sensitivity changes nothing`() = listOf(0f, 0.3f, 1f).forEach { assertEquals(it, sensed(it, 1f), 0f) }

    @Test fun `more sensitivity lifts quiet sounds, less hides them`() {
        assertTrue(sensed(0.2f, 2f) > 0.4f)
        assertTrue(sensed(0.2f, 0.5f) < 0.05f)
        for (s in listOf(0f, 0.5f, 2f)) { assertEquals(0f, sensed(0f, s), 0f); assertEquals(1f, sensed(1f, s), 0f) }
    }

    @Test fun `built-in themes keep their normal visualizer and a still cover`() = ALL.forEach {
        assertEquals(VisualizerSlot(), it.theme.visualizer)
        assertEquals(CoverSlot(), it.theme.cover)
    }

    @Test fun `everything moves 60 times a second on any screen`() {
        for ((hz, wanted) in listOf(60 to 60, 90 to 60, 120 to 60)) {
            var last = 5_000L; var drawn = 0
            for (i in 1..hz) { val now = 5_000L + i * 1_000_000_000L / hz; if (app.needle.player.ui.player.isDue(now, last)) { drawn++; last = now } }
            assertTrue("$hz Hz: $drawn", drawn in wanted - 2..wanted + 2)
        }
    }
}
