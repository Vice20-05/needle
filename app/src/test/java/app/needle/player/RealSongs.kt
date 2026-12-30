package app.needle.player

import app.needle.player.playback.Fog
import app.needle.player.playback.Spectrum
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Shows how the fog would move to real songs. Give a folder of raw files (16 bit, mono, 44100 Hz):
 * NEEDLE_SONGS=/folder ./gradlew testDebugUnitTest --tests '*RealSongs*' -i
 */
class RealSongs {
    @Test fun report() {
        val folder = System.getenv("NEEDLE_SONGS")
        assumeTrue(folder != null)
        for (file in File(folder!!).listFiles()!!.filter { it.extension == "raw" }.sorted()) {
            val sound = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val spectrum = Spectrum()
            val fog = Fog()
            val seen = List(3) { mutableListOf<Float>() }
            val block = ShortArray(735) // one frame at 60 a second
            var i = 0
            while (sound.remaining() >= block.size) {
                sound.get(block)
                val ms = i++ * 1000L / 60
                spectrum.push(block, 44_100, ms)
                fog.step(spectrum.at(ms), spectrum.momentAt(ms), 1 / 60f)
                seen[0] += fog.bass; seen[1] += fog.level; seen[2] += fog.bands.average().toFloat()
            }
            // The usual swing inside two seconds is what the eye sees as movement.
            val text = listOf("bass", "level", "bands").zip(seen) { name, all ->
                val swing = all.chunked(120).map { it.max() - it.min() }.sorted()
                "$name swing %.2f, middle %.2f".format(swing[swing.size / 2], all.sorted()[all.size / 2])
            }
            println("SONG ${file.nameWithoutExtension}: ${text.joinToString("; ")}")
        }
    }
}
