package app.needle.player.ui.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.needle.player.ui.Pictures
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.LookColors
import app.needle.player.ui.theme.moved
import app.needle.player.ui.theme.picture
import app.needle.player.ui.theme.wholeZoom
import java.io.File

/** The picture as large as the screen: drag to move it, pinch to zoom. */
@Composable
fun PositionImage(file: File, start: BackgroundSlot, colors: LookColors, done: (BackgroundSlot) -> Unit, close: () -> Unit) {
    val c = LocalLook.current.colors
    var slot by remember { mutableStateOf(start) }
    var shown by remember(file) { mutableStateOf(Pictures.ready(file)) }
    var screen by remember { mutableStateOf(Size.Zero) }
    LaunchedEffect(file) { if (shown == null) { shown = Pictures.load(file); if (shown == null) close() } }
    val picture = shown
    val image = picture?.image?.let { Size(it.width.toFloat(), it.height.toFloat()) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(colors.background)) {
            if (picture != null && image != null) Canvas(
                Modifier.fillMaxSize().clipToBounds().onSizeChanged { screen = it.toSize() }.semantics { contentDescription = "Drag to move, pinch to zoom" }.pointerInput(image) {
                    detectTransformGestures { at, pan, spread, _ -> slot = moved(image, size.toSize(), slot, at, pan, spread) }
                },
            ) { picture(picture, slot) }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)).background(c.surface).padding(12.dp, 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Drag to move, pinch to zoom", color = c.dim, fontSize = 14.sp)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton({ slot = slot.copy(zoom = 1f, x = 0f, y = 0f) }) { Text("Fill screen") }
                    TextButton({ if (image != null && screen != Size.Zero) slot = slot.copy(zoom = wholeZoom(image, screen), x = 0f, y = 0f) }) { Text("Whole image") }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton(close) { Text("Cancel") }
                    TextButton({ done(slot); close() }) { Text("Done") }
                }
            }
        }
    }
}
