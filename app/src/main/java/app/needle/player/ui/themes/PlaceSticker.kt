package app.needle.player.ui.themes

import java.io.File
import app.needle.player.ui.theme.turned
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.Look
import app.needle.player.ui.theme.StickerSlot
import app.needle.player.ui.theme.moved
import app.needle.player.ui.theme.sticker
import app.needle.player.ui.themePicture
import kotlin.math.roundToInt

/** The theme's background with thin lines where the player's parts are: drag the sticker, pinch to resize, twist to turn. [look] is the theme without this sticker. */
@Composable
fun PlaceSticker(look: Look, start: StickerSlot, done: (StickerSlot) -> Unit, close: () -> Unit) {
    val c = LocalLook.current.colors
    var slot by remember { mutableStateOf(start) }
    val picture = themePicture(look.file(start.image))
    val status = WindowInsets.statusBars.getTop(LocalDensity.current)
    var low by remember { mutableStateOf(false) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(look.colors.background)) {
            look.Backdrop(null, player = true)
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Drag to move, pinch to resize, twist to turn" }.pointerInput(Unit) {
                detectTransformGestures { _, pan, spread, twist -> slot = moved(size.toSize(), slot, pan, spread, twist) }
            }) {
                picture?.let { sticker(it.image, slot) }
                val line = look.colors.text.copy(alpha = 0.45f)
                val thin = Stroke(1.dp.toPx())
                val side = minOf(size.width * 0.80f, size.height * 0.40f)
                val top = status + 66.dp.toPx()
                drawRoundRect(line, Offset((size.width - side) / 2, top), Size(side, side), CornerRadius(12.dp.toPx()), thin)
                val edge = 28.dp.toPx()
                drawLine(line, Offset(edge, size.height * 0.655f), Offset(size.width - edge, size.height * 0.655f), 1.dp.toPx())
                drawCircle(line, 38.dp.toPx(), Offset(size.width / 2, size.height * 0.77f), style = thin)
            }
            Column(
                // The panel can go to the top, to reach what is under it.
                Modifier.align(if (low) Alignment.TopCenter else Alignment.BottomCenter).padding(top = with(LocalDensity.current) { status.toDp() })
                    .navigationBarsPadding().padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(12.dp, 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Drag to move, pinch to resize, twist to turn", color = c.dim, fontSize = 14.sp)
                TurnRow(slot.turn) { slot = slot.copy(turn = it) }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton(close) { Text("Cancel") }
                    TextButton({ low = !low }) { Text(if (low) "Panel down" else "Panel up") }
                    TextButton({ done(slot); close() }) { Text("Done") }
                }
            }
        }
    }
}

/** Degrees to the right, from -180 to 180. */
@Composable
private fun TurnRow(turn: Float, change: (Float) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Text("Turn ${turn.roundToInt()}°", Modifier.width(84.dp), LocalLook.current.colors.text, fontSize = 14.sp)
    Slider(turn, { change(it.roundToInt().toFloat()) }, Modifier.weight(1f).semantics { contentDescription = "Turn" }, valueRange = -180f..180f)
    TextButton({ change(0f) }, enabled = turn != 0f) { Text("Straight") }
}

/** Turns the picture of a button or the seek bar's dot, large enough to see what it does. */
@Composable
fun TurnImage(look: Look, file: File?, done: (Float) -> Unit, close: () -> Unit) {
    val c = LocalLook.current.colors
    var turn by remember { mutableStateOf(look.turn(file)) }
    Dialog(close) {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(c.surface).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Twist with two fingers, or use the slider", color = c.dim, fontSize = 14.sp)
            Box(
                Modifier.padding(12.dp).size(240.dp).clip(RoundedCornerShape(12.dp)).background(look.colors.background).pointerInput(Unit) {
                    detectTransformGestures { _, _, _, twist -> turn = turned(turn, twist) }
                }, Alignment.Center,
            ) { themePicture(file)?.let { Image(it.image, "The image", Modifier.size(160.dp).rotate(turn)) } }
            TurnRow(turn) { turn = it }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                TextButton(close) { Text("Cancel") }
                TextButton({ done(turn); close() }) { Text("Done") }
            }
        }
    }
}
