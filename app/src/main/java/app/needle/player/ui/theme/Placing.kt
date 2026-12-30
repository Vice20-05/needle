package app.needle.player.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.needle.player.ui.Picture
import kotlin.math.abs
import kotlin.math.roundToInt

const val MOST_ZOOM = 5f

/** The zoom at which the whole [image] can be seen; at 1 it just fills the [screen]. */
fun wholeZoom(image: Size, screen: Size): Float {
    val wide = screen.width / image.width
    val high = screen.height / image.height
    return minOf(wide, high) / maxOf(wide, high)
}

/** Where the picture lies. Works in parts of the free space, so it looks alike on every phone. */
fun placeOf(image: Size, screen: Size, slot: BackgroundSlot): Rect {
    val zoom = slot.zoom.coerceIn(wholeZoom(image, screen), MOST_ZOOM)
    val scale = maxOf(screen.width / image.width, screen.height / image.height) * zoom
    val size = Size(image.width * scale, image.height * scale)
    fun start(room: Float, part: Float) = room / 2 + abs(room) / 2 * part.coerceIn(-1f, 1f)
    return Rect(Offset(start(screen.width - size.width, slot.x), start(screen.height - size.height, slot.y)), size)
}

/** After two fingers at [at] moved by [pan] and spread by [spread]. The spot under the fingers stays under them. */
fun moved(image: Size, screen: Size, slot: BackgroundSlot, at: Offset, pan: Offset, spread: Float): BackgroundSlot {
    val old = placeOf(image, screen, slot)
    val zoom = (slot.zoom * spread).coerceIn(wholeZoom(image, screen), MOST_ZOOM)
    val size = placeOf(image, screen, slot.copy(zoom = zoom)).size
    val grown = size.width / old.width
    val left = at.x + pan.x - (at.x - old.left) * grown
    val top = at.y + pan.y - (at.y - old.top) * grown
    fun part(start: Float, room: Float) = if (abs(room) < 1f) 0f else ((start - room / 2) / (abs(room) / 2)).coerceIn(-1f, 1f)
    return slot.copy(zoom = zoom, x = part(left, screen.width - size.width), y = part(top, screen.height - size.height))
}

/** Draws the picture in its place. Where it doesn't reach, its own colours go on, very soft. */
fun DrawScope.picture(picture: Picture, slot: BackgroundSlot, opacity: Float = slot.opacity) {
    val place = placeOf(Size(picture.image.width.toFloat(), picture.image.height.toFloat()), size, slot)
    fun draw(image: ImageBitmap, at: Rect) = drawImage(
        image, dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
        dstSize = IntSize(at.width.roundToInt(), at.height.roundToInt()), alpha = opacity,
        // Small pictures are stretched smoothly instead of in blocks.
        filterQuality = if (at.width > image.width) FilterQuality.High else FilterQuality.Medium,
    )
    if (place.width < size.width - 1 || place.height < size.height - 1)
        draw(picture.soft, placeOf(Size(picture.soft.width.toFloat(), picture.soft.height.toFloat()), size, BackgroundSlot()))
    draw(picture.image, place)
}
