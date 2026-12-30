package app.needle.player.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.needle.player.ui.themePicture
import java.io.File
import kotlin.math.roundToInt

const val MOST_STICKERS = 8

fun ImageBitmap.area() = Size(width.toFloat(), height.toFloat())

/** Where the sticker lies on the [screen]. */
fun stickerRect(image: Size, screen: Size, slot: StickerSlot): Rect {
    val wide = slot.size * screen.width
    val high = wide * image.height / image.width
    return Rect(Offset(slot.x * screen.width - wide / 2, slot.y * screen.height - high / 2), Size(wide, high))
}

/** After the fingers moved by [pan], spread by [spread] and turned by [twist] degrees. Its middle always stays on the screen. */
fun moved(screen: Size, slot: StickerSlot, pan: Offset, spread: Float, twist: Float = 0f) = slot.copy(
    x = (slot.x + pan.x / screen.width).coerceIn(0f, 1f), y = (slot.y + pan.y / screen.height).coerceIn(0f, 1f),
    size = (slot.size * spread).coerceIn(0.06f, 1.6f), turn = turned(slot.turn, twist),
)

/** Turned by [twist] more degrees, kept between -180 and 180. */
fun turned(turn: Float, twist: Float) = (turn + twist + 180f).mod(360f) - 180f

fun DrawScope.fitted(image: ImageBitmap, at: Rect, alpha: Float = 1f) = drawImage(
    image, dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
    dstSize = IntSize(at.width.roundToInt().coerceAtLeast(1), at.height.roundToInt().coerceAtLeast(1)), alpha = alpha, filterQuality = FilterQuality.Medium,
)

/** Where the title begins in the player, as a part of the height: higher up on short screens. */
fun textStart(screen: Size) = if (screen.height < screen.width * 1.95f) 0.43f else 0.53f

/** Draws the sticker in its place, turned around its middle. */
fun DrawScope.sticker(image: ImageBitmap, slot: StickerSlot) {
    val at = stickerRect(image.area(), size, slot)
    rotate(slot.turn, at.center) { fitted(image, at, slot.opacity) }
}

/** Stickers lie on the background, behind everything else, exactly as strong as the user set them. Text gets a shadow instead. */
@Composable
internal fun Stickers(stickers: List<StickerSlot>, file: (String?) -> File?) {
    for (sticker in stickers) key(sticker.image) {
        val picture = themePicture(file(sticker.image))
        if (picture != null) Canvas(Modifier.fillMaxSize()) { sticker(picture.image, sticker) }
    }
}
