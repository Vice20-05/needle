package app.needle.player.ui.themes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.needle.player.ui.theme.LocalLook

/** Gives where the finger is, 0 to 1 both ways. */
private fun Modifier.finger(at: (Float, Float) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        fun tell(p: Offset) = at((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
        val down = awaitFirstDown()
        down.consume(); tell(down.position)
        drag(down.id) { it.consume(); tell(it.position) }
    }
}

/** A colour from "3FA9F5" or "#3fa9f5", or null. */
fun hexColor(text: String): Int? = text.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { it or (0xFF shl 24) }

@Composable
fun ColorPicker(name: String, start: Color, none: String, choose: (Int?) -> Unit, close: () -> Unit) {
    val c = LocalLook.current.colors
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var strong by remember { mutableFloatStateOf(first[1]) }
    var bright by remember { mutableFloatStateOf(first[2]) }
    fun hex() = "%06X".format(Color.hsv(hue, strong, bright).toArgb() and 0xFFFFFF)
    var text by remember { mutableStateOf("%06X".format(start.toArgb() and 0xFFFFFF)) }
    AlertDialog(
        close, containerColor = c.surface, title = { Text(name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Canvas(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(8.dp)).semantics { contentDescription = "Shade" }
                        .finger { x, y -> strong = x; bright = 1 - y; text = hex() },
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(strong * size.width, (1 - bright) * size.height)
                    drawCircle(Color.Black, 11.dp.toPx(), at, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, 10.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
                Canvas(
                    Modifier.fillMaxWidth().height(36.dp).clip(CircleShape).semantics { contentDescription = "Colour" }
                        .finger { x, _ -> hue = x * 359.9f; text = hex() },
                ) {
                    drawRect(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f % 360, 1f, 1f) }))
                    val at = Offset(hue / 360 * size.width, center.y)
                    drawCircle(Color.Black, 13.dp.toPx(), at, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White, 12.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color.hsv(hue, strong, bright)))
                    OutlinedTextField(text, { new ->
                        text = new
                        hexColor(new)?.let { android.graphics.Color.colorToHSV(it, first); hue = first[0]; strong = first[1]; bright = first[2] }
                    }, singleLine = true, label = { Text("Code") }, isError = hexColor(text) == null)
                }
                TextButton({ choose(null); close() }) { Text(none) }
            }
        },
        confirmButton = { TextButton({ choose(hexColor(text)); close() }, enabled = hexColor(text) != null) { Text("OK") } },
        dismissButton = { TextButton(close) { Text("Cancel") } },
    )
}
