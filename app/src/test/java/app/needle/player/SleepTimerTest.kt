package app.needle.player

import app.needle.player.playback.Sleep
import app.needle.player.playback.SleepTimer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    private val volumes = mutableListOf<Float>()
    private var pauses = 0
    private fun TestScope.timer() = SleepTimer(this, { volumes += it }, { pauses++ })

    @Test fun `stops at the chosen time`() = runTest {
        val timer = timer(); timer.start(10)
        advanceTimeBy(599_000); runCurrent(); assertEquals(0, pauses)
        advanceTimeBy(1_500); runCurrent(); assertEquals(1, pauses)
        assertEquals(Sleep.Off, timer.state.value)
    }

    @Test fun `fades only over the last five seconds then restores the volume`() = runTest {
        timer().start(1)
        advanceTimeBy(54_000); runCurrent(); assertTrue(volumes.all { it == 1f })
        advanceTimeBy(4_000); runCurrent()
        assertTrue(volumes.last() in 0.1f..0.6f)
        advanceTimeBy(3_000); runCurrent()
        assertEquals(1f, volumes.last())
        assertTrue(volumes.dropLast(1).zipWithNext().all { (a, b) -> b <= a })
    }

    @Test fun `cancelling during the fade restores the volume`() = runTest {
        val timer = timer(); timer.start(1)
        advanceTimeBy(58_000); runCurrent(); timer.cancel()
        assertEquals(1f, volumes.last())
        advanceTimeBy(60_000); runCurrent()
        assertEquals(0, pauses)
    }

    @Test fun `a new time replaces the old one`() = runTest {
        val timer = timer(); timer.start(1); advanceTimeBy(30_000); timer.start(5)
        advanceTimeBy(60_000); runCurrent()
        assertEquals(0, pauses)
        timer.cancel()
    }

    @Test fun `after this song stops once`() = runTest {
        val timer = timer(); timer.afterSong()
        assertEquals(Sleep.AfterSong, timer.state.value)
        assertTrue(timer.songEnded())
        assertFalse(timer.songEnded())
    }
}
