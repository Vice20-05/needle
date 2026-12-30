package app.needle.player.ui.player

import app.needle.player.ui.theme.SeekStyle
import app.needle.player.ui.LocalActions
import app.needle.player.library.Library
import app.needle.player.library.GroupBy
import androidx.compose.foundation.layout.widthIn
import android.provider.Settings.Global
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import app.needle.player.data.LibraryState
import app.needle.player.library.Titles
import app.needle.player.playback.AudioTap
import app.needle.player.playback.NowPlaying
import app.needle.player.playback.Repeat
import app.needle.player.playback.Sleep
import app.needle.player.ui.Covers
import app.needle.player.ui.IconBtn
import app.needle.player.ui.Icons
import app.needle.player.ui.LocalNeedle
import app.needle.player.ui.RoundBtn
import app.needle.player.ui.SongMenu
import app.needle.player.ui.theme.LocalLook
import app.needle.player.ui.theme.VisualizerStyle
import app.needle.player.ui.theme.readableOn
import app.needle.player.ui.theme.tintedBackground
import app.needle.player.ui.toggleFavourite
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

val MINI = 66.dp
internal val STRIP = 64.dp

/** How far the player is open: 0 is the small bar, 1 fills the screen. */
class Sheet {
    val at = Animatable(0f)
    suspend fun open() { at.animateTo(1f, spring(0.9f, 320f)) }
    suspend fun close() { at.animateTo(0f, spring(1f, 380f)) }
}

@Composable
fun PlayerSheet(sheet: Sheet, now: NowPlaying, library: LibraryState) {
    val song = now.song ?: return
    val needle = LocalNeedle.current
    val link = needle.link
    val look = LocalLook.current
    val c = look.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val still = LocalContext.current.contentResolver.let { Global.getFloat(it, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val awake = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val showing by remember { derivedStateOf { sheet.at.value > 0.01f } }
    val opened by remember { derivedStateOf { sheet.at.targetValue > 0.5f } }
    var queueOpen by remember { mutableStateOf(false) }
    var sleepOpen by remember { mutableStateOf(false) }

    val actions = LocalActions.current
    val album = remember(song, library.visible) { Library.albumOf(song, library.visible) }
    val settings = library.user.settings
    val match = look.theme.matchCover ?: settings.matchCover
    val tint by produceState<Color?>(null, song.key, match) {
        value = if (match) needle.covers.tint(song) else null
    }
    val smoothTint by animateColorAsState(tint ?: c.accent, tween(900), label = "tint")
    val accent = tint?.let { readableOn(smoothTint, tintedBackground(c, smoothTint)) } ?: c.accent

    val visualizer = look.visualizer != VisualizerStyle.NONE && (look.own || settings.musicLine)
    val coverSlot = look.theme.cover
    val buttons = look.theme.buttons
    val quiet = if (buttons.color == null) c.dim else look.buttonTint.copy(alpha = 0.7f)
    val musicBar = look.theme.seek.style == SeekStyle.MUSIC
    val reacting = (visualizer || coverSlot.reacts || musicBar) && opened && awake && !still
    // The thin line has its own slow movement.
    val pulse = rememberPulse(reacting && (coverSlot.reacts || musicBar || look.visualizer != VisualizerStyle.LINE), now.playing, song.key)
    DisposableEffect(reacting) { AudioTap.watching = reacting; onDispose { AudioTap.watching = false } }

    BackHandler(opened) { scope.launch { sheet.close() } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val nav = WindowInsets.navigationBars.getBottom(density)
        val status = WindowInsets.statusBars.getTop(density)
        val mini = with(density) { MINI.roundToPx() }
        val margin = with(density) { 10.dp.roundToPx() }
        val travel = (h - mini - nav - margin).toFloat()
        val pull = rememberDraggableState { dy -> scope.launch { sheet.at.snapTo((sheet.at.value - dy / travel).coerceIn(0f, 1f)) } }
        val grip = Modifier.draggable(pull, Orientation.Vertical, onDragStopped = { speed ->
            scope.launch { if (speed < -900 || (speed < 900 && sheet.at.value > 0.5f)) sheet.open() else sheet.close() }
        })

        Box(
            Modifier.layout { measurable, _ ->
                val f = sheet.at.value
                val side = lerp(margin, 0, f)
                val placed = measurable.measure(Constraints.fixed(w - 2 * side, lerp(mini, h, f)))
                layout(w, h) { placed.place(side, lerp(travel, 0f, f).roundToInt()) }
            }.graphicsLayer {
                val f = sheet.at.value
                shape = RoundedCornerShape(CornerSize(look.corner.toPx() * 1.6f * (1 - f).coerceAtLeast(0f)))
                // Nothing to cut off once it fills the screen.
                clip = f < 1f
            }.background(c.surface)
                .then(grip)
                .clickable(remember { MutableInteractionSource() }, null, enabled = !opened, onClickLabel = "Open the player") { scope.launch { sheet.open() } },
        ) {
            if (showing) Box(Modifier.fillMaxSize().graphicsLayer { alpha = (sheet.at.value * 2f).coerceAtMost(1f) }) {
                look.Backdrop(if (tint != null) smoothTint else null, player = true)
                if (visualizer) look.Visualizer(pulse, reacting, now.playing, accent, Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer())
            }

            if (!opened || sheet.at.value < 0.3f) Row(
                Modifier.fillMaxWidth().height(MINI).graphicsLayer { alpha = (1 - sheet.at.value * 5).coerceIn(0f, 1f) }.padding(start = 68.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist ?: Titles.UNKNOWN, color = c.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconBtn(Icons.previous, "Previous", look.buttonTint, image = look.file(buttons.previous)) { link.previous() }
                IconBtn(if (now.playing) Icons.pause else Icons.play, if (now.playing) "Pause" else "Play", c.accent, 32, image = look.file(if (now.playing) buttons.pause else buttons.play)) { link.toggle() }
                IconBtn(Icons.next, "Next", look.buttonTint, image = look.file(buttons.next)) { link.next() }
            }

            val topFull = status + with(density) { 66.dp.toPx() }
            // On short screens, and with large text, the cover makes room for the buttons.
            val free = with(density) { h - topFull - nav - (26 + 8 + 190).dp.toPx() - 78.sp.toPx() }
            val sideFull = with(density) { minOf(w * 0.80f, h * 0.40f, free - 24.dp.toPx()).coerceAtLeast(110.dp.toPx()) }
            val strip = with(density) { (free - sideFull).toDp().coerceIn(8.dp, STRIP) }

            if (showing) Column(
                Modifier.fillMaxSize().graphicsLayer { alpha = ((sheet.at.value - 0.45f) * 2).coerceIn(0f, 1f) }
                    .padding(top = with(density) { status.toDp() }, bottom = with(density) { nav.toDp() } + 8.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.down, "Close the player", size = 32) { scope.launch { sheet.close() } }
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Text(
                            "TRACK ${"%03d".format(now.index + 1)}  /  ${now.queue.size}",
                            Modifier.border(1.dp, c.dim.copy(alpha = 0.45f), RoundedCornerShape(look.corner / 2)).padding(10.dp, 3.dp),
                            c.dim, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        )
                    }
                    SongMenu(song)
                }
                Spacer(Modifier.height(with(density) { (topFull - status + sideFull).toDp() } - 56.dp + 26.dp))
                Column(Modifier.weight(1f).padding(horizontal = 28.dp), Arrangement.SpaceEvenly) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(song.title, Modifier.basicMarquee(iterations = 1).graphicsLayer(), c.text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            Row {
                                val artist = song.artist ?: Titles.UNKNOWN
                                // Both fit on the line: a long artist leaves room for the album.
                                NameLink(artist, "Show songs by $artist", accent, if (album != null) Modifier.widthIn(max = 190.dp) else Modifier) { actions.show(GroupBy.ARTIST, artist) }
                                if (album != null) {
                                    Text("  ·  ", color = c.dim, fontSize = 17.sp)
                                    NameLink(album, "Show the album $album", c.dim, Modifier.weight(1f, fill = false)) { actions.show(GroupBy.ALBUM, album) }
                                }
                            }
                        }
                        val loved = song.key in library.user.favourites
                        Heart(loved, accent) { needle.toggleFavourite(song) }
                    }
                    SeekBar(link, song.key, now.playing, accent, opened && awake && !still, pulse)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        IconBtn(Icons.shuffle, if (now.shuffle) "Shuffle is on" else "Shuffle is off", if (now.shuffle) accent else quiet, on = now.shuffle, image = look.file(buttons.shuffle), strong = now.shuffle) { link.setShuffle(!now.shuffle) }
                        IconBtn(Icons.previous, "Previous", look.buttonTint, 38, image = look.file(buttons.previous)) { link.previous() }
                        RoundBtn(if (now.playing) Icons.pause else Icons.play, if (now.playing) "Pause" else "Play", 76, if (tint != null) accent else c.button, look.file(if (now.playing) buttons.pause else buttons.play)) { link.toggle() }
                        IconBtn(Icons.next, "Next", look.buttonTint, 38, image = look.file(buttons.next)) { link.next() }
                        val repeat = when (now.repeat) { Repeat.OFF -> "Repeat is off"; Repeat.ALL -> "Repeating everything"; Repeat.ONE -> "Repeating this song" }
                        IconBtn(if (now.repeat == Repeat.ONE) Icons.repeatOne else Icons.repeat, repeat, if (now.repeat == Repeat.OFF) quiet else accent, on = now.repeat != Repeat.OFF) { link.cycleRepeat() }
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        // Own pictures may hop behind these two.
                        val plate = if (visualizer && look.bouncing) Modifier.background(c.background.copy(alpha = 0.7f), CircleShape) else Modifier
                        val sleep by link.sleep.state.collectAsStateWithLifecycle()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(plate) { IconBtn(Icons.moon, "Sleep timer", if (sleep == Sleep.Off) c.text else accent) { sleepOpen = true } }
                            when (val s = sleep) {
                                is Sleep.In -> Text(app.needle.player.ui.time(s.leftMs), color = accent, fontSize = 14.sp)
                                Sleep.AfterSong -> Text("After this song", color = accent, fontSize = 14.sp)
                                Sleep.Off -> {}
                            }
                        }
                        Box(plate) { IconBtn(Icons.queue, "Queue") { queueOpen = true } }
                    }
                }
                // Free space under the buttons for the theme's visualizer.
                Spacer(Modifier.height(strip))
            }

            // One cover for both sizes: it travels from the small bar to the middle of the screen.
            val page = remember { Animatable(now.index.toFloat()) }
            LaunchedEffect(now.index, song.key) {
                if (abs(page.value - now.index) in 0.001f..1.2f && showing) page.animateTo(now.index.toFloat(), spring(0.9f, 300f))
                else page.snapTo(now.index.toFloat())
            }
            val step = w * 0.92f
            val swipe = rememberDraggableState { dx -> scope.launch { page.snapTo((page.value - dx / step).coerceIn(-0.25f, now.queue.size - 0.75f)) } }
            val middle by remember { derivedStateOf { page.value.roundToInt() } }
            fun beat() = if (coverSlot.reacts) sensed(pulse.now.bass, coverSlot.sensitivity) * coverSlot.strength * ((sheet.at.value - 0.8f) * 5).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.layout { measurable, _ ->
                    val f = sheet.at.value
                    val small = 48.dp.toPx()
                    val size = lerp(small, sideFull, f)
                    val pad = 9.dp.toPx()
                    val placed = measurable.measure(Constraints.fixed(size.roundToInt(), size.roundToInt()))
                    val width = w - 2 * lerp(margin.toFloat(), 0f, f)
                    layout(placed.width, placed.height) {
                        placed.place(lerp(pad, (width - sideFull) / 2, f).roundToInt(), lerp(pad, topFull, f).roundToInt())
                    }
                }.drawBehind {
                    // Light that bursts out from behind the cover on the kick.
                    val beat = beat()
                    if (beat > 0.01f) {
                        val far = size.width * (0.62f + 0.22f * beat.coerceAtMost(1.5f))
                        val glow = accent.copy(alpha = (0.75f * beat).coerceAtMost(0.9f))
                        drawCircle(Brush.radialGradient(0f to glow, 0.6f to glow, 1f to Color.Transparent, center = center, radius = far), far)
                    }
                }.draggable(swipe, Orientation.Horizontal, enabled = opened, onDragStopped = { speed ->
                    val aim = when { speed < -700 -> now.index + 1; speed > 700 -> now.index - 1; else -> page.value.roundToInt() }
                        .coerceIn(now.index - 1, now.index + 1).coerceIn(0, now.queue.lastIndex)
                    scope.launch {
                        page.animateTo(aim.toFloat(), spring(0.9f, 380f), -speed / step)
                        if (aim != now.index) link.skipTo(aim)
                    }
                }).clickable(remember { MutableInteractionSource() }, null, enabled = opened, onClickLabel = if (settings.vinyl) "Show the cover" else "Show as a record") {
                    needle.repository.update { it.copy(settings = it.settings.copy(vinyl = !it.settings.vinyl)) }
                },
            ) {
                for (i in middle - 1..middle + 1) {
                    val one = now.queue.getOrNull(i) ?: continue
                    if (i != now.index && !showing) continue
                    key(i, one.key) {
                        Disc(
                            one, if (showing) Covers.BIG else Covers.SMALL, settings.vinyl, now.playing && i == now.index, showing && awake && !still,
                            frame = { ((sheet.at.value - 0.5f) * 2).coerceIn(0f, 1f) },
                            corner = { with(density) { look.corner.toPx() * lerp(0.8f, 1.6f, sheet.at.value) } },
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                val away = i - page.value
                                translationX = away * step
                                val shrink = (1f - 0.12f * abs(away).coerceAtMost(1f)) * (if (i == now.index) 1f + 0.07f * beat().coerceAtMost(2f) else 1f)
                                scaleX = shrink; scaleY = shrink
                                alpha = if (i == now.index) 1f else ((sheet.at.value - 0.8f) * 5).coerceIn(0f, 1f)
                            },
                        )
                    }
                }
            }
        }
    }
    if (queueOpen) QueueSheet(now) { queueOpen = false }
    if (sleepOpen) SleepSheet { sleepOpen = false }
}

/** A name that opens its page. */
@Composable
private fun NameLink(name: String, does: String, color: Color, modifier: Modifier, open: () -> Unit) =
    Text(name, modifier.clickable(onClickLabel = does, onClick = open), color, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Heart(on: Boolean, accent: Color, onClick: () -> Unit) {
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        IconBtn(if (on) Icons.heart else Icons.heartEmpty, if (on) "Remove from favourites" else "Add to favourites", if (on) accent else LocalLook.current.colors.text, 28) {
            onClick()
            if (!on) scope.launch { pop.animateTo(1.35f, tween(110)); pop.animateTo(1f, spring(0.4f, 500f)) }
        }
    }
}
