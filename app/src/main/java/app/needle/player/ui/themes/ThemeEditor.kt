package app.needle.player.ui.themes

import kotlin.math.sin
import app.needle.player.ui.theme.readableOn
import app.needle.player.ui.player.seekLine
import app.needle.player.ui.player.eachFrame
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import app.needle.player.data.SMALL_PX
import app.needle.player.data.STICKER_PX
import app.needle.player.ui.theme.ButtonSlot
import app.needle.player.ui.theme.MOST_STICKERS
import app.needle.player.ui.theme.SeekStyle
import app.needle.player.ui.theme.StickerSlot
import app.needle.player.ui.themePicture
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.needle.player.ui.Choice
import app.needle.player.ui.Heading
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.More
import app.needle.player.ui.Words
import app.needle.player.ui.library.TopBar
import app.needle.player.ui.theme.ALL
import app.needle.player.ui.theme.BackgroundSlot
import app.needle.player.ui.theme.BackgroundStyle
import app.needle.player.ui.theme.ColorSlot
import app.needle.player.ui.theme.CoverSlot
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.Look
import app.needle.player.ui.theme.Theme
import app.needle.player.ui.theme.VisualizerSlot
import app.needle.player.ui.theme.VisualizerStyle
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** One colour of the theme: how to read it, change it, and what is really shown. */
private class Part(
    val name: String, val detail: String, val get: (Theme) -> Int?, val set: (Theme, Int?) -> Theme,
    val none: String = "Use the template's colour", val shown: (Look) -> Color,
)

private fun part(name: String, detail: String, get: (ColorSlot) -> Int?, set: (ColorSlot, Int?) -> ColorSlot, shown: (Look) -> Color) =
    Part(name, detail, { get(it.colors) }, { theme, v -> theme.copy(colors = set(theme.colors, v)) }, shown = shown)

private val VISUALIZER = Part("Visualizer", "", { it.visualizer.color }, { t, v -> t.copy(visualizer = t.visualizer.copy(color = v)) }, "Follow the player's buttons") { it.colors.accent }
private val TINT = Part("Tint", "", { it.cover.tint }, { t, v -> t.copy(cover = t.cover.copy(tint = v)) }, "No tint") { it.colors.accent }

private val STYLES = listOf(
    VisualizerStyle.NONE to "Off", VisualizerStyle.FOG to "Street fog", VisualizerStyle.LINE to "Thin line",
    VisualizerStyle.SKYLINE to "Skyline", VisualizerStyle.BARS to "Bars",
)

private val PARTS = listOf(
    part("Background", "Behind everything", { it.background }, { s, v -> s.copy(background = v) }, { it.colors.background }),
    part("Text", "Titles and names", { it.text }, { s, v -> s.copy(text = v) }, { it.colors.text }),
    part("Accent", "The current song, headings, seek bar", { it.accent }, { s, v -> s.copy(accent = v) }, { it.colors.accent }),
)

private val PLAY = part("Play button", "Also Play all in the library", { it.button }, { s, v -> s.copy(button = v) }, { it.colors.button })
private val ICONS = Part("Small buttons", "", { it.buttons.color }, { t, v -> t.copy(buttons = t.buttons.copy(color = v)) }, "Same as the text") { it.buttonTint }
private val REST = Part("Still to come", "", { it.seek.rest }, { t, v -> t.copy(seek = t.seek.copy(rest = v)) }, "Faint, like before") { it.colors.dim }
private val SEEK = Part("Seek bar", "", { it.seek.color }, { t, v -> t.copy(seek = t.seek.copy(color = v)) }, "Same as the accent") { it.colors.accent }

private val SEEK_STYLES = listOf(
    SeekStyle.PLAIN to "Plain", SeekStyle.WAVE to "Wave", SeekStyle.PULSE to "Pulsing dot", SeekStyle.COMET to "Running light",
    SeekStyle.MUSIC to "Dances to the music", SeekStyle.DOUBLE to "Double wave", SeekStyle.LIGHTNING to "Lightning",
    SeekStyle.BEADS to "Beads", SeekStyle.SPARKS to "Sparks",
)

/** A place in the theme for a picture of one's own. */
private class Place(val title: String, val px: Int, val get: (Theme) -> String?, val put: (Theme, String?) -> Theme)

private fun button(title: String, get: (ButtonSlot) -> String?, put: (ButtonSlot, String?) -> ButtonSlot) =
    Place(title, SMALL_PX, { get(it.buttons) }, { theme, v -> theme.copy(buttons = put(theme.buttons, v)) })

private val BUTTONS = listOf(
    button("Play", { it.play }, { b, v -> b.copy(play = v) }), button("Pause", { it.pause }, { b, v -> b.copy(pause = v) }),
    button("Previous", { it.previous }, { b, v -> b.copy(previous = v) }), button("Next", { it.next }, { b, v -> b.copy(next = v) }),
    button("Shuffle", { it.shuffle }, { b, v -> b.copy(shuffle = v) }),
)
private val DOT = Place("Dot", SMALL_PX, { it.seek.dot }, { t, v -> t.copy(seek = t.seek.copy(dot = v)) })
private val STICKER = Place("New sticker", STICKER_PX, { null }, { t, v -> if (v == null) t else t.copy(stickers = t.stickers + StickerSlot(v)) })
private val BOUNCER = Place("Image for the visualizer", SMALL_PX, { null }, { t, v -> if (v == null) t else t.copy(visualizer = t.visualizer.copy(images = t.visualizer.images + v)) })
private const val MOST_BOUNCERS = 6

/** The pages of the editor. */
private enum class Page(val title: String) {
    COLOURS("Colours"), BACKGROUND("Background"), STICKERS("Stickers"), COVER("Album cover"),
    VISUALIZER("Visualizer"), BUTTONS("Buttons"), SEEK("Seek bar")
}

/** How the part of [theme] on this page is set now, in a few words. */
private fun Page.now(theme: Theme, look: Look, base: String): String = when (this) {
    Page.COLOURS -> if (theme.matchCover == true) "The player follows the cover" else if (theme.colors == ColorSlot()) "Like $base" else "Your own"
    Page.BACKGROUND -> when (theme.background.style) {
        null -> "Like $base"
        BackgroundStyle.SOLID -> "One colour"
        BackgroundStyle.IMAGE -> "Your own image" + if (theme.background.blur > 0) ", blurred" else ""
    }
    Page.STICKERS -> when (val n = theme.stickers.size) { 0 -> "None"; 1 -> "1 sticker"; else -> "$n stickers" }
    Page.COVER -> listOfNotNull("tinted".takeIf { theme.cover.tint != null }, "reacts to the music".takeIf { theme.cover.reacts })
        .joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Normal" }
    Page.VISUALIZER -> STYLES.first { it.first == look.visualizer }.second + if (look.bouncing) ", with your images" else ""
    Page.BUTTONS -> when (val n = theme.buttons.images.count { it != null }) {
        0 -> if (theme.buttons.color == null && theme.colors.button == null) "Like $base" else "Your own colours"
        1 -> "1 own image"
        else -> "$n own images"
    }
    Page.SEEK -> SEEK_STYLES.first { it.first == theme.seek.style }.second + (if (theme.seek.rainbow) ", rainbow" else "") + if (theme.seek.dot != null) ", with your dot" else ""
}

@Composable
fun ThemeEditor(start: Theme, fresh: Boolean, bottom: PaddingValues, back: () -> Unit) {
    val needle = LocalNeedle.current
    val c = LocalLook.current.colors
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(start) }
    var picking by remember { mutableStateOf<Part?>(null) }
    var placing by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val look = remember(draft) { Look(draft, needle.themeStore.folder(start.id)) }
    var place by remember { mutableStateOf<Place?>(null) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    var sticker by remember { mutableStateOf<String?>(null) }
    var turning by remember { mutableStateOf<String?>(null) }
    val base = ALL.first { it.id == look.baseId }
    fun background(change: (BackgroundSlot) -> BackgroundSlot) { draft = draft.copy(background = change(draft.background)) }
    fun visualizer(change: (VisualizerSlot) -> VisualizerSlot) { draft = draft.copy(visualizer = change(draft.visualizer)) }
    fun cover(change: (CoverSlot) -> CoverSlot) { draft = draft.copy(cover = change(draft.cover)) }
    fun leave() {
        // A theme that was never saved leaves nothing behind.
        if (fresh) needle.themeStore.delete(start.id)
        back()
    }
    fun ask() { if (busy) return; if (fresh || draft != start) leaving = true else leave() }
    var page by remember { mutableStateOf<Page?>(null) }
    fun up() { if (page != null) page = null else ask() }
    BackHandler { up() }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val file = needle.importPicture(start.id, uri)
            busy = false
            if (file != null) background { it.copy(style = BackgroundStyle.IMAGE, image = file, shown = file, zoom = 1f, x = 0f, y = 0f) } else needle.say("That image can't be opened.")
        }
    }
    val pickSmall = rememberLauncherForActivityResult(PickVisualMedia()) { picked = it }
    fun fill(where: Place) { if (!busy) { place = where; pickSmall.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } }
    fun change(which: StickerSlot, to: StickerSlot?) { draft = draft.copy(stickers = draft.stickers.mapNotNull { if (it.image == which.image) to else it }) }
    fun pickImage() { if (!busy) pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(page?.title ?: if (fresh) "New theme" else "Edit theme", ::up) {
            TextButton({
                scope.launch {
                    busy = true
                    val done = needle.saveTheme(draft.copy(name = draft.name.trim()), start)
                    busy = false
                    if (done) { needle.say("${draft.name.trim()} is on"); back() } else needle.say("Couldn't save the theme.")
                }
            }, enabled = !busy && draft.name.isNotBlank()) { Text(if (busy) "Wait..." else "Save") }
        }
        // Every page starts at its top.
        key(page) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = bottom) {
                when (page) {
                    null -> {
                        item { OutlinedTextField(draft.name, { draft = draft.copy(name = it.take(40)) }, Modifier.fillMaxWidth().padding(20.dp, 10.dp), label = { Text("Name") }, singleLine = true) }
                        for (one in Page.entries) item { PageRow(one.title, one.now(draft, look, base.name)) { page = one } }
                    }
                    Page.COLOURS -> {
                        item { Choice("Match the cover", "The player takes its colours from the album picture instead of yours.", draft.matchCover == true) { on -> draft = draft.copy(matchCover = on) } }
                        for (part in PARTS) item {
                            val raw = part.get(draft)?.let(::Color)
                            val shown = part.shown(look)
                            ColorRow(part.name, if (raw != null && raw != shown) "Shown a bit different, so it can be read" else part.detail, shown) { picking = part }
                        }
                    }
                    Page.BACKGROUND -> {
                        item {
                            val style = draft.background.style
                            Column {
                                Option("Like ${base.name}", style == null) { background { it.copy(style = null) } }
                                Option("One colour", style == BackgroundStyle.SOLID) { background { it.copy(style = BackgroundStyle.SOLID) } }
                                Option("My own image", style == BackgroundStyle.IMAGE) { if (draft.background.image == null) pickImage() else background { it.copy(style = BackgroundStyle.IMAGE) } }
                            }
                        }
                        if (draft.background.style == BackgroundStyle.IMAGE) {
                            item {
                                Row(Modifier.padding(horizontal = 12.dp)) {
                                    TextButton({ placing = true }, enabled = !busy) { Text("Position image") }
                                    TextButton(::pickImage, enabled = !busy) { Text("Pick another image") }
                                }
                            }
                            item { Percent("Opacity", "Around text it may be fainter, so you can read it", draft.background.opacity) { v -> background { it.copy(opacity = v) } } }
                            item { Percent("Blur", "How soft the image is", draft.background.blur) { v -> background { it.copy(blur = v) } } }
                        }
                    }
                    Page.STICKERS -> {
                        if (draft.stickers.isEmpty()) item { Text("Pictures on the background, wherever you want them.", Modifier.padding(20.dp, 8.dp), c.dim) }
                        for ((i, one) in draft.stickers.withIndex()) item(key = one.image) {
                            Column {
                                Row(Modifier.padding(20.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                    Thumb(look.file(one.image))
                                    Text("Sticker ${i + 1}", Modifier.weight(1f), c.text)
                                    TextButton({ sticker = one.image }) { Text("Place") }
                                    TextButton({ change(one, null) }) { Text("Remove") }
                                }
                                Percent("Opacity", "100% is fully visible", one.opacity) { v -> change(one, one.copy(opacity = v)) }
                                Choice("Also in the library", "Off: only in the player", one.everywhere) { on -> change(one, one.copy(everywhere = on)) }
                            }
                        }
                        if (draft.stickers.size < MOST_STICKERS) item { TextButton({ fill(STICKER) }, Modifier.padding(horizontal = 12.dp), enabled = !busy) { Text("Add a sticker") } }
                    }
                    Page.COVER -> {
                        item { ColorRow("Tint", if (draft.cover.tint == null) "Off: covers keep their colours" else "Covers in one colour", draft.cover.tint?.let(::Color)) { picking = TINT } }
                        if (draft.cover.tint != null) item { Percent("Tint strength", "How much of the cover's own colours goes away", draft.cover.tintStrength) { v -> cover { it.copy(tintStrength = v) } } }
                        item { Choice("Reacts to the music", "It pumps with the bass, with light bursting out behind it.", draft.cover.reacts) { on -> cover { it.copy(reacts = on) } } }
                        if (draft.cover.reacts) {
                            item { Percent("How strong", "How big it moves", draft.cover.strength, 2f) { v -> cover { it.copy(strength = v) } } }
                            item { Percent("How sensitive", "How easily quiet bass moves it", draft.cover.sensitivity, 2f) { v -> cover { it.copy(sensitivity = v) } } }
                        }
                    }
                    Page.VISUALIZER -> {
                        item {
                            Column {
                                for ((style, name) in STYLES) Option(name, look.visualizer == style) { visualizer { it.copy(style = style) } }
                            }
                        }
                        if (look.visualizer != VisualizerStyle.NONE) {
                            item { ColorRow("Colour", if (draft.visualizer.color == null) "Follows the player's buttons" else "Your own", draft.visualizer.color?.let(::Color)) { picking = VISUALIZER } }
                            item { Percent("How strong", "How big it moves", draft.visualizer.strength, 2f) { v -> visualizer { it.copy(strength = v) } } }
                            item { Percent("How sensitive", "How easily quiet sounds move it", draft.visualizer.sensitivity, 2f) { v -> visualizer { it.copy(sensitivity = v) } } }
                        }
                        if (look.visualizer == VisualizerStyle.SKYLINE || look.visualizer == VisualizerStyle.BARS) item {
                            Column {
                                Words("Your own images", if (look.visualizer == VisualizerStyle.BARS) "They ride on top of the bars" else "They hop to the music instead of the city", Modifier.padding(20.dp, 8.dp))
                                for (name in draft.visualizer.images) Row(Modifier.padding(20.dp, 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                    Thumb(look.file(name))
                                    Box(Modifier.weight(1f))
                                    TextButton({ visualizer { it.copy(images = it.images - name) } }) { Text("Remove") }
                                }
                                if (draft.visualizer.images.size < MOST_BOUNCERS) TextButton({ fill(BOUNCER) }, Modifier.padding(horizontal = 12.dp), enabled = !busy) { Text("Add an image") }
                            }
                        }
                    }
                    Page.BUTTONS -> {
                        item { ColorRow(PLAY.name, PLAY.detail, look.colors.button) { picking = PLAY } }
                        item { ColorRow("Small buttons", "Previous, next, shuffle and repeat", look.buttonTint) { picking = ICONS } }
                        item { Heading("Images instead of the usual signs") }
                        for (one in BUTTONS) item { ImageRow(one.title, look.file(one.get(draft)), look, { fill(one) }, { turning = one.get(draft) }) { draft = one.put(draft, null) } }
                    }
                    Page.SEEK -> {
                        item { SeekPreview(look) }
                        item { Column { for ((style, name) in SEEK_STYLES) Option(name, draft.seek.style == style) { draft = draft.copy(seek = draft.seek.copy(style = style)) } } }
                        item { Choice("Rainbow", "All colours, slowly flowing while music plays", draft.seek.rainbow) { on -> draft = draft.copy(seek = draft.seek.copy(rainbow = on)) } }
                        if (!draft.seek.rainbow) item { ColorRow("Colour", if (draft.seek.color == null) "Follows the player's buttons" else "Your own", draft.seek.color?.let(::Color)) { picking = SEEK } }
                        item { ColorRow("Part still to come", if (draft.seek.rest == null) "Faint" else "Your own", draft.seek.rest?.let(::Color)) { picking = REST } }
                        item { ImageRow(DOT.title, look.file(draft.seek.dot), look, { fill(DOT) }, { turning = draft.seek.dot }) { draft = DOT.put(draft, null) } }
                        if (draft.seek.dot != null) item { Choice("Spin the dot", "It turns slowly while music plays", draft.seek.spin) { on -> draft = draft.copy(seek = draft.seek.copy(spin = on)) } }
                    }
                }
            }
        }
    }
    picking?.let { part ->
        ColorPicker(part.name, part.get(draft)?.let(::Color) ?: part.shown(look), part.none, { draft = part.set(draft, it) }) { picking = null }
    }
    val image = draft.background.image
    if (placing && image != null) PositionImage(File(needle.themeStore.folder(start.id), image), draft.background, look.colors, { placed ->
        background { it.copy(zoom = placed.zoom, x = placed.x, y = placed.y) }
    }) { placing = false }
    val from = picked
    val where = place
    if (from != null && where != null) MakeImage(from, where.title, where.px, { made ->
        val file = needle.keepPicture(start.id, made)
        if (file == null) needle.say("The image couldn't be saved.")
        else { draft = where.put(draft, file); if (where === STICKER) sticker = file }
    }) { picked = null; place = null }
    val moving = draft.stickers.find { it.image == sticker }
    if (moving != null) PlaceSticker(
        remember(moving) { Look(draft.copy(stickers = draft.stickers - moving), needle.themeStore.folder(start.id)) }, moving, { change(moving, it) },
    ) { sticker = null }
    turning?.let { name -> TurnImage(look, look.file(name), { draft = draft.copy(turns = draft.turns + (name to it)) }) { turning = null } }
    if (leaving) AlertDialog(
        { leaving = false }, containerColor = c.surface, title = { Text("Leave without saving?") },
        text = { Text(if (fresh) "The new theme will be gone." else "Your changes will be gone.") },
        confirmButton = { TextButton({ leaving = false; leave() }) { Text("Leave") } },
        dismissButton = { TextButton({ leaving = false }) { Text("Keep editing") } },
    )
}

@Composable
private fun Option(text: String, on: Boolean, choose: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = choose).padding(20.dp, 10.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    RadioButton(on, null)
    Text(text, color = LocalLook.current.colors.text)
}

/** One part of the theme and how it is set now; opens its page. */
@Composable
private fun PageRow(title: String, now: String, open: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = open).padding(20.dp, 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(title, Modifier.weight(1f), LocalLook.current.colors.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    Text(now, color = LocalLook.current.colors.accent, fontSize = 14.sp)
    More()
}

/** A small look at a picture. */
@Composable
private fun Thumb(file: File?, turn: Float = 0f) = Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, LocalLook.current.colors.dim, RoundedCornerShape(8.dp)), Alignment.Center) {
    themePicture(file)?.let { Image(it.image, null, Modifier.size(38.dp).rotate(turn), contentScale = ContentScale.Fit) }
}

@Composable
private fun ImageRow(name: String, file: File?, look: Look, pick: () -> Unit, turn: () -> Unit, clear: () -> Unit) = Column(Modifier.padding(20.dp, 4.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), LocalLook.current.colors.text)
        if (file != null) Thumb(file, look.turn(file))
        TextButton(pick) { Text(if (file == null) "Use an image" else "Change") }
    }
    if (file != null) Row(Modifier.fillMaxWidth(), Arrangement.End) {
        TextButton(turn) { Text("Rotate") }
        TextButton(clear) { Text("Remove") }
    }
}

/** The bar as if a song were playing, to see a style before saving. */
@Composable
private fun SeekPreview(look: Look) {
    val slot = look.theme.seek
    val c = look.colors
    val dot = themePicture(look.file(slot.dot))
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { eachFrame({ true }) { clock = (clock + it) % 600f } }
    val path = remember { Path() }
    Canvas(
        Modifier.fillMaxWidth().padding(20.dp, 10.dp).clip(RoundedCornerShape(12.dp)).background(c.background)
            .border(1.dp, c.dim.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).padding(24.dp, 14.dp).height(44.dp).graphicsLayer(),
    ) {
        seekLine(slot, c, slot.color?.let { readableOn(Color(it), c.background) } ?: c.accent, 0.62f, clock, 1f, 0f, dot?.image, look.turn(look.file(slot.dot)), path) { i ->
            (0.5f + 0.5f * sin(clock * (3 + i % 5) + i * 1.7f)) * 0.8f
        }
    }
}

@Composable
private fun ColorRow(name: String, detail: String, color: Color?, pick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = pick).padding(20.dp, 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Words(name, detail, Modifier.weight(1f))
    Box(Modifier.size(40.dp).clip(CircleShape).background(color ?: Color.Transparent).border(1.dp, LocalLook.current.colors.dim, CircleShape))
}

@Composable
private fun Percent(title: String, detail: String, value: Float, most: Float = 1f, change: (Float) -> Unit) = Column(Modifier.padding(20.dp, 8.dp)) {
    Words("$title  ${(value * 100).roundToInt()}%", detail, Modifier)
    Slider(value, { change((it * 100).roundToInt() / 100f) }, valueRange = 0f..most)
}
