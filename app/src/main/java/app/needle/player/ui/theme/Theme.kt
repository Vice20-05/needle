package app.needle.player.ui.theme

import kotlinx.serialization.Serializable

/**
 * What is saved about a theme. Every slot can be left empty: then the [base] fills it, so half a theme still works.
 * To add a slot: a field here with an empty default, and a line in [Look] that reads it.
 */
@Serializable
data class Theme(
    val id: String,
    val name: String,
    /** The built-in theme that gives everything this one doesn't set. */
    val base: String = MidnightRock.id,
    val colors: ColorSlot = ColorSlot(),
    val background: BackgroundSlot = BackgroundSlot(),
    /** Whether the player takes its colours from the album picture. Built-in themes follow the switch in settings. */
    val matchCover: Boolean? = null,
    val visualizer: VisualizerSlot = VisualizerSlot(),
    val cover: CoverSlot = CoverSlot(),
    val stickers: List<StickerSlot> = emptyList(),
    val buttons: ButtonSlot = ButtonSlot(),
    val seek: SeekSlot = SeekSlot(),
    /** How far button pictures and the seek bar's dot are turned, by file name, in degrees to the right. */
    val turns: Map<String, Float> = emptyMap(),
) {
    /** The pictures this theme needs; anything else in its folder is left over. */
    val files get() = (listOf(background.image, background.shown, seek.dot) + buttons.images + visualizer.images + stickers.map { it.image }).filterNotNull().toSet()
}

/** Colours as 0xAARRGGBB. */
@Serializable
data class ColorSlot(val background: Int? = null, val text: Int? = null, val accent: Int? = null, val button: Int? = null)

@Serializable
enum class BackgroundStyle { SOLID, IMAGE }

/** Without a [style] it is the base's own background. */
@Serializable
data class BackgroundSlot(
    val style: BackgroundStyle? = null,
    /** The picture as it was picked. */
    val image: String? = null,
    /** The same picture, blurred; this one is on the screen. */
    val shown: String? = null,
    val opacity: Float = 1f,
    val blur: Float = 0f,
    /** 1 just fills the screen; less shows more of the picture. */
    val zoom: Float = 1f,
    /** -1 to 1: where it lies in the space it can move in. */
    val x: Float = 0f,
    val y: Float = 0f,
)

@Serializable
enum class VisualizerStyle { NONE, FOG, LINE, SKYLINE, BARS }

@Serializable
data class VisualizerSlot(
    val style: VisualizerStyle? = null,
    /** Without one it follows the player's buttons. */
    val color: Int? = null,
    val strength: Float = 1f,
    val sensitivity: Float = 1f,
    /** Bounce to the music in the skyline and on the bars, instead of the usual shapes. */
    val images: List<String> = emptyList(),
)

/** A picture on the background. [x] and [y] are its middle and [size] its width, all in parts of the screen. */
@Serializable
data class StickerSlot(
    val image: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 0.4f,
    /** Degrees to the right, from -180 to 180. */
    val turn: Float = 0f,
    val opacity: Float = 1f,
    /** In the library and on the other pages too, not only in the player. */
    val everywhere: Boolean = true,
)

/** Pictures instead of the usual signs. The touch area never changes. */
@Serializable
data class ButtonSlot(
    /** For the small buttons; the big one has its colour in [ColorSlot]. */
    val color: Int? = null,
    val play: String? = null,
    val pause: String? = null,
    val previous: String? = null,
    val next: String? = null,
    val shuffle: String? = null,
) {
    val images get() = listOf(play, pause, previous, next, shuffle)
}

@Serializable
enum class SeekStyle { PLAIN, WAVE, PULSE, COMET, MUSIC, DOUBLE, LIGHTNING, BEADS, SPARKS }

@Serializable
data class SeekSlot(
    val style: SeekStyle = SeekStyle.PLAIN,
    /** The part already played; [rest] is the part still to come. */
    val color: Int? = null,
    val rest: Int? = null,
    /** Instead of [color]. */
    val rainbow: Boolean = false,
    val dot: String? = null,
    /** The dot's picture turns slowly while music plays. */
    val spin: Boolean = false,
)

/** The big cover in the player. */
@Serializable
data class CoverSlot(
    val tint: Int? = null,
    val tintStrength: Float = 0.6f,
    val reacts: Boolean = false,
    val strength: Float = 1f,
    val sensitivity: Float = 1f,
)

val BUILT_IN = listOf(Theme(MidnightRock.id, "Midnight Rock", MidnightRock.id), Theme(Calm.id, "Calm", Calm.id))
