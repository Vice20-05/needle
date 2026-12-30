package app.needle.player.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.needle.player.ui.Picture
import app.needle.player.ui.Pictures
import app.needle.player.ui.player.Bars
import app.needle.player.ui.player.Bouncers
import app.needle.player.ui.player.MusicLine
import app.needle.player.ui.player.Pulse
import app.needle.player.ui.player.Skyline
import app.needle.player.ui.player.StreetFog
import app.needle.player.ui.themePicture
import java.io.File

class LookColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    val dim: Color,
    val accent: Color,
    val onAccent: Color,
    val second: Color,
    val third: Color,
    val button: Color = accent,
)

/** A built-in style: draws everything a [Theme] leaves empty. [LookColors] come from the theme that is using it. */
interface Base {
    val id: String
    val colors: LookColors
    val font: FontFamily

    /** How round covers and buttons are. */
    val corner: Dp
    val visualizer: VisualizerStyle

    @Composable fun Backdrop(colors: LookColors, tint: Color?)
    @Composable fun Title(colors: LookColors, modifier: Modifier)
    fun DrawScope.cover(colors: LookColors, seed: Int)
    fun DrawScope.coverFrame(seed: Int) {}
}

/** A [theme] ready to draw: its own slots where it has them, its base for the rest. */
@Immutable
class Look(val theme: Theme, private val folder: File? = null) {
    private val base: Base = if (theme.base == Calm.id) Calm else MidnightRock
    val id get() = theme.id
    val baseId get() = base.id
    val name get() = theme.name
    val colors: LookColors = colorsFrom(theme.colors, base.colors)
    val font: FontFamily get() = base.font
    val corner: Dp get() = base.corner
    val visualizer: VisualizerStyle = theme.visualizer.style ?: base.visualizer

    /** Made by the user. Built-in themes follow the switches in settings instead of their own. */
    val own get() = BUILT_IN.none { it.id == theme.id }

    /** Whether pictures of the user hop behind the lower buttons. */
    val bouncing = theme.visualizer.images.isNotEmpty() && (visualizer == VisualizerStyle.SKYLINE || visualizer == VisualizerStyle.BARS)

    /** The theme's own background picture, if it has one. */
    val picture: File? = theme.background.takeIf { it.style == BackgroundStyle.IMAGE }?.let { file(it.shown ?: it.image) }

    /** One of the theme's pictures: only a file in its own folder, whatever theme.json says. */
    fun file(name: String?): File? = name?.takeIf { folder != null && it == File(it).name }?.let { File(folder, it) }

    /** How far this button picture is turned. */
    fun turn(file: File?): Float = theme.turns[file?.name] ?: 0f

    /** The colour of the small buttons in the player. */
    val buttonTint: Color = theme.buttons.color?.let { readableOn(Color(it), colors.background) } ?: colors.text

    /** Behind every page. The [player] passes the cover's colour. */
    @Composable
    fun Backdrop(tint: Color?, player: Boolean = false) =
        // Drawn once and kept, however much moves in front of it.
        Box(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) { Layers(tint, player) }

    @Composable
    private fun Layers(tint: Color?, player: Boolean) {
        val file = picture
        when {
            file != null -> PictureBackdrop(file, colors, theme.background, player) { base.Backdrop(colors, tint) }
            theme.background.style == BackgroundStyle.SOLID -> Spacer(Modifier.fillMaxSize().background(tintedBackground(colors, tint)))
            else -> base.Backdrop(colors, tint)
        }
        Stickers(theme.stickers.filter { player || it.everywhere }, ::file)
    }

    /** The app's name at the top of the library. */
    @Composable fun Title(modifier: Modifier) = base.Title(colors, modifier)

    /** A picture for songs that have none. [seed] is the same for the same song. */
    fun DrawScope.cover(seed: Int) = with(base) { cover(colors, seed) }

    /** Drawn over the big cover while it is not a record. */
    fun DrawScope.coverFrame(seed: Int) = with(base) { coverFrame(seed) }

    /**
     * Moves with the song at the bottom of the player, behind the buttons. It must rest when not [playing] and do
     * nothing at all when not [active]. [accent] is the colour the player's buttons have now.
     */
    @Composable
    fun Visualizer(pulse: Pulse, active: Boolean, playing: Boolean, accent: Color, modifier: Modifier) {
        val slot = theme.visualizer
        val color = slot.color?.let { Color(it) }
        val main = color ?: accent
        val second = if (color == null) colors.second else lerp(color, ink(colors.background), 0.35f)
        val images = if (bouncing) slot.images.mapNotNull { themePicture(file(it))?.image } else emptyList()
        if (images.isNotEmpty()) Bouncers(pulse, images, visualizer == VisualizerStyle.BARS, main, second, slot.strength, slot.sensitivity, modifier)
        else when (visualizer) {
            VisualizerStyle.NONE -> {}
            VisualizerStyle.FOG -> StreetFog(pulse, main, second, ink(colors.background) == Color.White, slot.strength, slot.sensitivity, modifier)
            VisualizerStyle.LINE -> MusicLine(active, playing, color ?: colors.accent.copy(alpha = 0.45f), slot.strength, slot.sensitivity, modifier)
            VisualizerStyle.SKYLINE -> Skyline(pulse, main, second, colors.background, slot.strength, slot.sensitivity, modifier)
            VisualizerStyle.BARS -> Bars(pulse, main, second, slot.strength, slot.sensitivity, modifier)
        }
    }
}

/** The built-in themes. */
val ALL: List<Look> = BUILT_IN.map(::Look)

val LocalLook = staticCompositionLocalOf { ALL.first() }

@OptIn(ExperimentalTextApi::class)
internal fun family(res: Int) = FontFamily(
    listOf(400, 500, 700, 800).map {
        Font(res, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

fun contrast(a: Color, b: Color): Float {
    val (low, high) = listOf(a.luminance(), b.luminance()).sorted()
    return (high + 0.05f) / (low + 0.05f)
}

/** The theme's background, coloured by the cover as far as text allows. */
fun tintedBackground(colors: LookColors, tint: Color?): Color {
    var strength = 0.4f
    while (tint != null && strength > 0f) {
        val mixed = lerp(colors.background, tint, strength)
        if (contrast(colors.text, mixed) >= 4.5f && contrast(colors.dim, mixed) >= 4.5f) return mixed
        strength -= 0.02f
    }
    return colors.background
}

/** White on dark colours, black on light ones: whichever is easier to read. */
fun ink(back: Color): Color = if (contrast(Color.White, back) >= contrast(Color.Black, back)) Color.White else Color.Black

/** The colour itself, or the nearest one that can be read on [back]: lighter on dark, darker on light. */
fun readableOn(color: Color, back: Color): Color {
    val end = ink(back)
    var light = 0f
    while (light < 1f) {
        val mixed = lerp(color, end, light)
        if (contrast(mixed, back) >= 4.5f) return mixed
        light += 0.04f
    }
    return end
}

/** What to draw on a button of this [color]: the theme's own dark, or black or white where that is too faint. */
fun inkOn(color: Color, colors: LookColors): Color = if (contrast(colors.onAccent, color) >= 4.5f) colors.onAccent else ink(color)

/** The picked colours over the [base]'s. The rest is worked out from them, and text is moved until it can be read. */
fun colorsFrom(picked: ColorSlot, base: LookColors): LookColors {
    if (picked == ColorSlot()) return base
    val back = picked.background?.let { Color(it).copy(alpha = 1f) } ?: base.background
    val end = ink(back)
    // Panels stand out a bit towards the text's side, except on middle greys, where that would leave no room for text.
    val near = lerp(back, end, 0.08f)
    val surface = when {
        picked.background == null -> base.surface
        contrast(end, near) >= 5f -> near
        else -> lerp(back, if (end == Color.White) Color.Black else Color.White, 0.08f)
    }
    // Readable on the harder of the two is readable on both.
    val hard = if (contrast(end, surface) < contrast(end, back)) surface else back
    // A light background under a dark template needs dark text, not just a darker white.
    val usual = if (contrast(base.text, hard) >= 4.5f) base.text else lerp(end, back, 0.1f)
    val text = readableOn(picked.text?.let(::Color) ?: usual, hard)
    val accent = readableOn(picked.accent?.let(::Color) ?: base.accent, hard)
    return LookColors(
        background = back, surface = surface, text = text,
        dim = readableOn(if (picked.background == null && picked.text == null) base.dim else lerp(text, back, 0.35f), hard),
        accent = accent, onAccent = ink(accent),
        second = if (picked.accent == null) base.second else lerp(accent, text, 0.5f),
        third = if (picked.accent == null) base.third else lerp(accent, back, 0.4f),
        button = (picked.button ?: picked.accent)?.let { Color(it) } ?: base.button,
    )
}

/** How strongly the picture may show, at most [wanted], so that text over any part of it can still be read. */
fun safeOpacity(colors: LookColors, samples: List<Color>, wanted: Float): Float {
    var strength = wanted
    while (strength > 0f) {
        val fine = samples.all { dot ->
            val seen = lerp(colors.background, dot.copy(alpha = 1f), strength * dot.alpha)
            contrast(colors.text, seen) >= 4.5f && contrast(colors.dim, seen) >= 3f && contrast(colors.accent, seen) >= 3f
        }
        if (fine) return strength
        strength -= 0.04f
    }
    return 0f
}

/** The user's picture. Lists get it as faint as text needs; the player shows it freely around the cover. */
@Composable
private fun PictureBackdrop(file: File, colors: LookColors, slot: BackgroundSlot, player: Boolean, instead: @Composable () -> Unit) {
    var picture by remember(file) { mutableStateOf<Picture?>(Pictures.ready(file)) }
    var broken by remember(file) { mutableStateOf(false) }
    LaunchedEffect(file) { if (picture == null) { picture = Pictures.load(file); broken = picture == null } }
    if (broken) return instead()
    val shown = picture
    val opacity = slot.opacity
    Box(Modifier.fillMaxSize().background(colors.background)) {
        if (shown == null) return@Box
        val veil = remember(shown, colors, opacity) { if (opacity <= 0f) 0f else 1 - safeOpacity(colors, shown.samples, opacity) / opacity }
        fun layer(part: Float) = colors.background.copy(alpha = veil * part)
        Canvas(Modifier.fillMaxSize().clipToBounds()) { picture(shown, slot) }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val text = textStart(size)
                if (player) drawRect(Brush.verticalGradient(0f to layer(1f), 0.09f to layer(0.9f), 0.17f to layer(0f), text - 0.11f to layer(0f), text to layer(1f), 1f to layer(1f)))
                else drawRect(layer(1f))
            }
        )
    }
}
