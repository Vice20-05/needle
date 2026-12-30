package app.needle.player.playback

import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import app.needle.player.data.Repository
import app.needle.player.data.uri
import app.needle.player.library.Song
import app.needle.player.library.Titles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.random.Random

enum class Repeat { OFF, ALL, ONE }

data class NowPlaying(
    /** In the order it will play: shuffle really reorders this list. */
    val queue: List<Song> = emptyList(),
    val index: Int = 0,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
) {
    val song: Song? get() = queue.getOrNull(index)
}

@Serializable
private data class Saved(
    val queue: List<String> = emptyList(),
    val plain: List<String> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
)

/** The one place that controls playback. Main thread only. */
class PlayerLink(
    private val context: Context,
    private val repository: Repository,
    private val scope: CoroutineScope,
    private val say: (String) -> Unit,
) {
    private val mutable = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = mutable

    /** The list before shuffling, to go back to. */
    private var plain: List<Song> = emptyList()
    private var failures = 0
    private var heardMs = 0
    private val file = File(context.filesDir, "queue.json")
    private val fileLock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    val player: ExoPlayer = ExoPlayer.Builder(context, object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
            super.buildAudioSink(context, enableFloatOutput, enableAudioOutputPlaybackParams)?.let(::AudioTap)
    })
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        // Works in larger steps with rests in between, instead of every 10 ms: less battery.
        .experimentalSetDynamicSchedulingEnabled(true)
        .build()

    val sleep = SleepTimer(scope, { player.volume = it }, { player.pause() })

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) failures = 0
                publish(); save()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                heardMs = 0
                val wrapped = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                    player.currentMediaItemIndex == 0 && mutable.value.index == player.mediaItemCount - 1
                publish()
                if (wrapped && mutable.value.shuffle && mutable.value.queue.size > 2) reorder(shuffled = true)
                save()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                publish()
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    sleep.songEnded()
                    player.pauseAtEndOfMediaItems = false
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val name = mutable.value.song?.title ?: "This song"
                failures++
                if (failures < 5 && player.hasNextMediaItem()) {
                    say("Couldn't play $name, skipped it")
                    player.seekToNextMediaItem(); player.prepare(); player.play()
                } else {
                    say(if (failures > 1) "Several songs can't be played. Try a rescan." else "Couldn't play $name")
                    player.pause()
                }
            }
        })
        scope.launch {
            var seconds = 0
            while (true) {
                delay(1_000)
                if (!player.isPlaying) continue
                heardMs += 1_000
                if (heardMs == 10_000) remember(mutable.value.song)
                if (++seconds % 15 == 0) save()
            }
        }
    }

    private fun remember(song: Song?) {
        song ?: return
        repository.update { it.copy(recent = (it.recent - song.key + song.key).takeLast(300)) }
    }

    private fun publish() {
        mutable.value = mutable.value.copy(
            index = player.currentMediaItemIndex,
            // Stays "playing" through short buffering, so buttons and the record don't twitch.
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE,
        )
    }

    private fun item(song: Song) = MediaItem.Builder().setUri(song.uri).setMediaId(song.key).setMediaMetadata(
        MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist ?: Titles.UNKNOWN)
            .setAlbumTitle(song.album).setArtworkUri(song.uri).build()
    ).build()

    fun positionMs(): Long = player.currentPosition.coerceAtLeast(0)
    fun durationMs(): Long = player.duration.takeIf { it > 0 } ?: mutable.value.song?.durationMs ?: 0

    /** [startAt] null lets shuffle choose; [shuffle] null keeps the current choice. */
    fun play(songs: List<Song>, startAt: Int? = null, shuffle: Boolean? = null) {
        if (songs.isEmpty()) return
        val mix = shuffle ?: mutable.value.shuffle
        plain = songs
        val queue = if (mix) mixed(songs, startAt) else songs
        val start = if (mix) 0 else startAt ?: 0
        failures = 0
        mutable.value = mutable.value.copy(queue = queue, index = start, shuffle = mix)
        player.setMediaItems(queue.map(::item), start, 0)
        resume()
    }

    private fun mixed(songs: List<Song>, first: Int?) =
        Shuffle.order(songs, first, repository.state.value.user.recent, Random.Default).map { songs[it] }

    private fun resume() {
        context.startService(Intent(context, PlaybackService::class.java))
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0)
        player.play()
    }

    fun toggle() { if (mutable.value.playing) player.pause() else if (player.mediaItemCount > 0) resume() }
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun next() { if (player.hasNextMediaItem()) player.seekToNextMediaItem() }

    /** Starts the song again when it is a few seconds in, otherwise goes back one. */
    fun previous() { if (positionMs() > 3_000 || !player.hasPreviousMediaItem()) player.seekTo(0) else player.seekToPreviousMediaItem() }

    fun skipTo(index: Int) { if (index in 0 until player.mediaItemCount) player.seekTo(index, 0) }

    fun setShuffle(on: Boolean) {
        if (on == mutable.value.shuffle) return
        mutable.value = mutable.value.copy(shuffle = on)
        reorder(on)
        save()
    }

    /** Changes the order around the current song without interrupting it. */
    private fun reorder(shuffled: Boolean) {
        val now = mutable.value
        val current = now.song ?: return
        val order = if (shuffled) mixed(now.queue, now.index) else {
            // Songs added while shuffling are not in the plain list; they go at the end.
            val extra = now.queue - plain.toSet()
            plain.filter { it in now.queue.toSet() } + extra
        }
        if (shuffled && plain.isEmpty()) plain = now.queue
        val at = order.indexOf(current)
        if (now.index + 1 < player.mediaItemCount) player.removeMediaItems(now.index + 1, player.mediaItemCount)
        if (now.index > 0) player.removeMediaItems(0, now.index)
        player.addMediaItems(0, order.take(at).map(::item))
        player.addMediaItems(order.drop(at + 1).map(::item))
        mutable.value = mutable.value.copy(queue = order, index = at)
    }

    fun cycleRepeat() {
        val next = Repeat.entries[(mutable.value.repeat.ordinal + 1) % Repeat.entries.size]
        setRepeat(next); save()
    }

    private fun setRepeat(repeat: Repeat) {
        mutable.value = mutable.value.copy(repeat = repeat)
        player.repeatMode = when (repeat) {
            Repeat.OFF -> Player.REPEAT_MODE_OFF
            Repeat.ALL -> Player.REPEAT_MODE_ALL
            Repeat.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    fun playNext(songs: List<Song>) = insert(songs, mutable.value.index + 1)
    fun addToQueue(songs: List<Song>) = insert(songs, mutable.value.queue.size)

    private fun insert(songs: List<Song>, at: Int) {
        val now = mutable.value
        if (now.queue.isEmpty()) return play(songs, 0, false)
        mutable.value = now.copy(queue = now.queue.take(at) + songs + now.queue.drop(at))
        player.addMediaItems(at, songs.map(::item))
        save()
    }

    fun moveInQueue(from: Int, to: Int) {
        val queue = mutable.value.queue.toMutableList()
        if (from !in queue.indices || to !in queue.indices || from == to) return
        queue.add(to, queue.removeAt(from))
        mutable.value = mutable.value.copy(queue = queue)
        player.moveMediaItem(from, to)
        publish(); save()
    }

    fun removeAt(index: Int) {
        val now = mutable.value
        if (index !in now.queue.indices) return
        mutable.value = now.copy(queue = now.queue.filterIndexed { i, _ -> i != index })
        player.removeMediaItem(index)
        publish(); save()
    }

    /** Takes deleted or hidden songs out; if one is playing, the next one starts. */
    fun removeKeys(keys: Set<String>) {
        plain = plain.filter { it.key !in keys }
        for (i in mutable.value.queue.indices.reversed()) if (mutable.value.queue[i].key in keys) removeAt(i)
    }

    /** Shows new names for a song in the queue, on the lock screen and in the notification. */
    fun changed(song: Song) {
        plain = plain.map { if (it.key == song.key) song else it }
        val queue = mutable.value.queue.map { if (it.key == song.key) song else it }
        mutable.value = mutable.value.copy(queue = queue)
        for (i in queue.indices) if (queue[i].key == song.key) player.replaceMediaItem(i, item(song))
    }

    /** Lets go of the song's file while [work] writes to it, then goes on from the same spot. */
    suspend fun released(key: String, work: suspend () -> Unit) {
        val now = mutable.value
        // The player also reads a bit of the next song in advance.
        val open = listOf(player.currentMediaItemIndex, player.nextMediaItemIndex).any { now.queue.getOrNull(it)?.key == key }
        if (!open || player.playbackState == Player.STATE_IDLE) return work()
        val index = player.currentMediaItemIndex
        val position = positionMs()
        player.stop()
        try { work() } finally {
            player.seekTo(index, position)
            player.prepare()
        }
    }

    fun sleepIn(minutes: Int?) {
        player.pauseAtEndOfMediaItems = false
        if (minutes == null) sleep.cancel() else sleep.start(minutes)
    }

    fun sleepAfterSong() { sleep.afterSong(); player.pauseAtEndOfMediaItems = true }

    private fun save() {
        val now = mutable.value
        if (now.queue.isEmpty()) return
        val saved = Saved(now.queue.map { it.key }, plain.map { it.key }, now.index, positionMs(), now.shuffle, now.repeat)
        scope.launch(Dispatchers.IO) {
            fileLock.withLock {
                runCatching {
                    val fresh = File(file.path + ".new")
                    fresh.writeText(json.encodeToString(Saved.serializer(), saved))
                    fresh.renameTo(file)
                }
            }
        }
    }

    /** Puts back what was playing last time, paused. */
    suspend fun restore() {
        if (mutable.value.queue.isNotEmpty()) return
        val saved = withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString(Saved.serializer(), file.readText()) }.getOrNull()
        } ?: return
        val songs = repository.state.value.visible.associateBy { it.key }
        val queue = saved.queue.mapNotNull { songs[it] }
        if (queue.isEmpty() || mutable.value.queue.isNotEmpty()) return
        plain = saved.plain.mapNotNull { songs[it] }
        val current = saved.queue.getOrNull(saved.index)
        val index = saved.queue.take(saved.index).count { it in songs }.coerceAtMost(queue.lastIndex)
        mutable.value = NowPlaying(queue, index, false, saved.shuffle, saved.repeat)
        setRepeat(saved.repeat)
        player.setMediaItems(queue.map(::item), index, if (current in songs) saved.positionMs else 0)
    }
}
