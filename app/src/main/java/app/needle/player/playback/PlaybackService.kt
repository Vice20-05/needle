package app.needle.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.needle.player.MainActivity
import app.needle.player.Needle
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.launch
import java.io.IOException

/** Keeps the music going in the background and feeds the lock screen, headphones and Bluetooth. */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val needle = application as Needle
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, needle.link.player)
            .setSessionActivity(open)
            .setBitmapLoader(CoverLoader(needle))
            .build()
            .also(::addSession)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        session?.release()
        session = null
        // The player belongs to the app; this only lets go of the decoder.
        (application as Needle).link.player.stop()
        super.onDestroy()
    }

    private class CoverLoader(private val needle: Needle) : BitmapLoader {
        override fun supportsMimeType(mimeType: String) = false
        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
            SettableFuture.create<Bitmap>().apply { setException(IOException("not used")) }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = SettableFuture.create<Bitmap>().apply {
            needle.scope.launch {
                val cover = needle.covers.bitmap(uri, 512)
                if (cover != null) set(cover) else setException(IOException("no cover"))
            }
        }
    }
}
