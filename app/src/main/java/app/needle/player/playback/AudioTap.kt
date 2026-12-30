package app.needle.player.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Listens to the app's own decoded audio on its way to the speaker, for the visualizer. */
class AudioTap(sink: AudioSink) : ForwardingAudioSink(sink) {
    private var rate = 0
    private var channels = 0
    private var readable = false
    private var seen = C.TIME_UNSET

    override fun configure(config: AudioSink.AudioSinkConfig) {
        val inputFormat = config.format
        readable = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW && inputFormat.pcmEncoding == C.ENCODING_PCM_16BIT
        rate = inputFormat.sampleRate
        channels = inputFormat.channelCount
        super.configure(config)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // The same buffer is offered again until the sink has taken all of it.
        if (watching && readable && channels > 0 && presentationTimeUs != seen) {
            seen = presentationTimeUs
            val samples = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
            val mono = ShortArray(samples.remaining() / channels)
            for (i in mono.indices) {
                var sum = 0
                for (c in 0 until channels) sum += samples.get(i * channels + c)
                mono[i] = (sum / channels).toShort()
            }
            spectrum.push(mono, rate, presentationTimeUs / 1000)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = super.getCurrentPositionUs(sourceEnded)
        if (position != AudioSink.CURRENT_POSITION_NOT_SET) heard = Heard(position / 1000, SystemClock.elapsedRealtime())
        return position
    }

    override fun flush() { forget(); super.flush() }
    override fun reset() { forget(); super.reset() }

    private fun forget() { seen = C.TIME_UNSET; heard = null; spectrum.clear() }

    private class Heard(val positionMs: Long, val atMs: Long)

    companion object {
        private val spectrum = Spectrum()
        @Volatile private var heard: Heard? = null

        /** Only true while the visualizer is on screen, so nothing is worked out for nobody. */
        @Volatile var watching = false
            set(value) { if (value != field) { field = value; spectrum.clear() } }

        /** Where in the stream the speaker is right now, or null when nothing plays. */
        private fun nowMs(): Long? = heard?.let { it.positionMs + SystemClock.elapsedRealtime() - it.atMs }

        fun moment(): Moment? = spectrum.momentAt(nowMs() ?: -1)

        /** The bars for the sound coming out of the speaker right now. */
        fun bands(): FloatArray = spectrum.at(nowMs() ?: -1)
    }
}
