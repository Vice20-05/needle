package app.needle.player

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.core.util.Consumer
import app.needle.player.ui.App
import app.needle.player.ui.player.Sheet
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val sheet = Sheet()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            // Tapping the notification opens the big player.
            val scope = rememberCoroutineScope()
            DisposableEffect(Unit) {
                val look = Consumer<Intent> { if (it.getBooleanExtra(OPEN_PLAYER, false)) scope.launch { sheet.open() } }
                look.accept(intent)
                addOnNewIntentListener(look)
                onDispose { removeOnNewIntentListener(look) }
            }
            App(application as Needle, this, sheet)
        }
    }

    companion object { const val OPEN_PLAYER = "open-player" }
}
