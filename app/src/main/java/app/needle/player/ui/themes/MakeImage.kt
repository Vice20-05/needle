package app.needle.player.ui.themes

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.needle.player.data.cropped
import app.needle.player.data.cutOut
import app.needle.player.data.finished
import app.needle.player.data.readImage
import app.needle.player.ui.Choice
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.fitted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SMALLEST = 0.05f

/** The crop after a finger moved by [by] (in parts of the picture). [corner] is 0..3 from the top left on, or null for all of it. */
fun reframed(crop: Rect, corner: Int?, by: Offset): Rect {
    if (corner == null) return crop.translate(Offset(by.x.coerceIn(-crop.left, 1 - crop.right), by.y.coerceIn(-crop.top, 1 - crop.bottom)))
    val left = corner == 0 || corner == 2
    val top = corner < 2
    return Rect(
        if (left) (crop.left + by.x).coerceIn(0f, crop.right - SMALLEST) else crop.left,
        if (top) (crop.top + by.y).coerceIn(0f, crop.bottom - SMALLEST) else crop.top,
        if (left) crop.right else (crop.right + by.x).coerceIn(crop.left + SMALLEST, 1f),
        if (top) crop.bottom else (crop.bottom + by.y).coerceIn(crop.top + SMALLEST, 1f),
    )
}

/** Crops a picked picture and can take its background away. */
@Composable
fun MakeImage(uri: Uri, title: String, longest: Int, done: suspend (Bitmap) -> Unit, close: () -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var crop by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    var dragging by remember { mutableStateOf(false) }
    var cut by remember { mutableStateOf(false) }
    var amount by remember { mutableFloatStateOf(0.25f) }
    var used by remember { mutableFloatStateOf(0.25f) }
    var without by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(uri) {
        source = withContext(Dispatchers.IO) { readImage(needle, uri, 1400)?.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) } }
        if (source == null) { needle.say("That image can't be opened."); close() }
    }
    LaunchedEffect(source, cut, used, dragging) {
        without = null
        val image = source
        if (cut && !dragging && image != null) without = withContext(Dispatchers.Default) { cutOut(cropped(image, crop), used) }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().padding(vertical = 8.dp)) {
            Text(title, Modifier.padding(20.dp, 8.dp), c.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Drag the corners to crop, or the middle to move", Modifier.padding(horizontal = 20.dp), c.dim, fontSize = 14.sp)
            val image = source
            if (image == null) Text("Opening...", Modifier.weight(1f).padding(20.dp), c.dim)
            else {
                val whole = remember(image) { image.asImageBitmap() }
                val result = remember(without) { without?.asImageBitmap() }
                fun frame(room: Size): Rect {
                    val scale = minOf(room.width / image.width, room.height / image.height)
                    val size = Size(image.width * scale, image.height * scale)
                    return Rect(Offset((room.width - size.width) / 2, (room.height - size.height) / 2), size)
                }
                fun inside(at: Rect) = Rect(at.left + crop.left * at.width, at.top + crop.top * at.height, at.left + crop.right * at.width, at.top + crop.bottom * at.height)
                Canvas(
                    Modifier.weight(1f).fillMaxWidth().padding(28.dp, 20.dp).semantics { contentDescription = "Drag the corners to crop" }.pointerInput(image) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val at = frame(size.toSize())
                            val now = inside(at)
                            val near = listOf(now.topLeft, now.topRight, now.bottomLeft, now.bottomRight).map { (it - down.position).getDistance() }
                            val corner = near.indices.minBy { near[it] }.takeIf { near[it] < 44.dp.toPx() }
                            if (corner == null && !now.contains(down.position)) return@awaitEachGesture
                            down.consume()
                            var last = down.position
                            dragging = true
                            drag(down.id) {
                                val by = it.position - last
                                last = it.position
                                it.consume()
                                crop = reframed(crop, corner, Offset(by.x / at.width, by.y / at.height))
                            }
                            dragging = false
                        }
                    },
                ) {
                    val at = frame(size)
                    val now = inside(at)
                    fitted(whole, at, 0.3f)
                    if (result == null) clipRect(now.left, now.top, now.right, now.bottom) { fitted(whole, at) }
                    else {
                        // The usual squares, to see what is see-through.
                        clipRect(now.left, now.top, now.right, now.bottom) {
                            drawRect(Color(0xFF9A9A9A), now.topLeft, now.size)
                            val cell = 10.dp.toPx()
                            for (y in 0..(now.height / cell).toInt()) for (x in 0..(now.width / cell).toInt()) if ((x + y) % 2 == 0)
                                drawRect(Color(0xFF666666), Offset(now.left + x * cell, now.top + y * cell), Size(cell, cell))
                        }
                        fitted(result, now)
                    }
                    drawRect(c.accent, now.topLeft, now.size, style = Stroke(2.dp.toPx()))
                    for (dot in listOf(now.topLeft, now.topRight, now.bottomLeft, now.bottomRight)) { drawCircle(c.background, 10.dp.toPx(), dot); drawCircle(c.accent, 8.dp.toPx(), dot) }
                }
            }
            Choice("Cut out the background", "Works best when the background is plain.", cut) { cut = it }
            if (cut) Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp), androidx.compose.ui.Alignment.CenterVertically) {
                Text("Less", color = c.dim, fontSize = 14.sp)
                Slider(amount, { amount = it }, Modifier.weight(1f).semantics { contentDescription = "How much goes away" }, onValueChangeFinished = { used = amount })
                Text("More", color = c.dim, fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceBetween) {
                TextButton(close, enabled = !busy) { Text("Cancel") }
                TextButton({
                    val from = image ?: return@TextButton
                    scope.launch {
                        busy = true
                        val made = withContext(Dispatchers.Default) { cropped(from, crop).let { if (cut) cutOut(it, amount) else it }.let { finished(it, longest) } }
                        if (made == null) needle.say("Nothing is left of the image. Move the slider towards Less.") else { done(made); close() }
                        busy = false
                    }
                }, enabled = image != null && !busy) { Text(if (busy) "Wait..." else "Done") }
            }
        }
    }
}
