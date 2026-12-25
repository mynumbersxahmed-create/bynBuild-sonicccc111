package com.liquid.music

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerState(
    val current: Song? = null,
    val playing: Boolean = false,
    val position: Long = 0L,
    val queue: List<Song> = emptyList(),
    val index: Int = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val loopA: Long? = null,
    val loopB: Long? = null,
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    val store = (app as App).store
    val songs = MutableStateFlow<List<Song>>(emptyList())
    val player = MutableStateFlow(PlayerState())
    private var byId = emptyMap<Long, Song>()
    private var controller: MediaController? = null
    private var restored = false
    private var countedId = -1L

    private val future = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java))
    ).buildAsync()

    init {
        future.addListener({
            controller = runCatching { future.get() }.getOrNull()
            controller?.addListener(object : Player.Listener {
                override fun onEvents(p: Player, events: Player.Events) = sync()
            })
            restore()
            sync()
        }, ContextCompat.getMainExecutor(app))

        viewModelScope.launch {
            var ticks = 0
            while (true) {
                delay(400)
                val c = controller ?: continue
                val s = player.value
                if (s.loopA != null && s.loopB != null && c.currentPosition >= s.loopB) c.seekTo(s.loopA)
                if (c.isPlaying) {
                    player.update { it.copy(position = c.currentPosition) }
                    val song = s.current
                    // تُحسب مرة استماع بعد 20 ثانية
                    if (song != null && song.id != countedId && c.currentPosition > 20_000) {
                        countedId = song.id
                        store.updateLibrary { l ->
                            l.copy(
                                plays = l.plays + (song.id to (l.plays[song.id] ?: 0) + 1),
                                recent = (listOf(song.id) + (l.recent - song.id)).take(50),
                            )
                        }
                    }
                    if (++ticks % 10 == 0) saveSession()
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                scanSongs(getApplication(), store.settings.value.minSeconds)
            }
            byId = list.associateBy { it.id }
            songs.value = list
            restore()
            sync()
        }
    }

    private fun item(song: Song) = MediaItem.Builder()
        .setMediaId(song.id.toString())
        .setUri(song.uri)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(song.uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist)
                .setAlbumTitle(song.album).setArtworkUri(song.art).build()
        ).build()

    private fun restore() {
        val c = controller ?: return
        if (restored || byId.isEmpty()) return
        restored = true
        if (c.mediaItemCount > 0) return
        val (ids, index, position) = store.session()
        val list = ids.mapNotNull { byId[it] }
        if (list.isEmpty()) return
        c.setMediaItems(list.map(::item), index.coerceIn(0, list.lastIndex), position)
        c.prepare()
    }

    private fun sync() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).mapNotNull { byId[c.getMediaItemAt(it).mediaId.toLongOrNull()] }
        val current = byId[c.currentMediaItem?.mediaId?.toLongOrNull()]
        player.update {
            val same = it.current?.id == current?.id
            it.copy(
                current = current, playing = c.isPlaying, position = c.currentPosition,
                queue = queue, index = c.currentMediaItemIndex, shuffle = c.shuffleModeEnabled,
                repeat = c.repeatMode, speed = c.playbackParameters.speed, pitch = c.playbackParameters.pitch,
                loopA = if (same) it.loopA else null, loopB = if (same) it.loopB else null,
            )
        }
    }

    private fun saveSession() {
        val c = controller ?: return
        val ids = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).mediaId.toLongOrNull() }
        store.saveSession(ids, c.currentMediaItemIndex, c.currentPosition)
    }

    fun play(list: List<Song>, start: Int = 0, shuffle: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(list.map(::item), if (shuffle) list.indices.random() else start, 0L)
        c.prepare()
        c.play()
        saveSession()
    }

    fun toggle() {
        controller?.let {
            if (it.isPlaying) { it.pause(); saveSession() } else { it.prepare(); it.play() }
        }
    }

    fun next() { controller?.seekToNext() }
    fun previous() { controller?.seekToPrevious() }
    fun seek(ms: Long) {
        controller?.seekTo(ms)
        player.update { it.copy(position = ms) }
    }
    fun skip(index: Int) { controller?.run { seekToDefaultPosition(index); play() } }
    fun remove(index: Int) { controller?.removeMediaItem(index) }
    fun playNext(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) play(listOf(song))
        else c.addMediaItem(c.currentMediaItemIndex + 1, item(song))
    }
    fun shuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun repeat() { controller?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun tune(speed: Float, pitch: Float) { controller?.playbackParameters = PlaybackParameters(speed, pitch) }

    /** تكرار مقطع: ضغطة تحدد البداية، الثانية النهاية، الثالثة تلغي. */
    fun loopAB() = player.update {
        when {
            it.loopA == null -> it.copy(loopA = it.position)
            it.loopB == null && it.position > it.loopA + 1000 -> it.copy(loopB = it.position)
            else -> it.copy(loopA = null, loopB = null)
        }
    }

    fun favorite(id: Long) = store.updateLibrary {
        it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id)
    }

    fun addToPlaylist(name: String, id: Long) = store.updateLibrary {
        it.copy(playlists = it.playlists + (name to (it.playlists[name].orEmpty() - id + id)))
    }

    fun deletePlaylist(name: String) = store.updateLibrary { it.copy(playlists = it.playlists - name) }

    override fun onCleared() {
        saveSession()
        MediaController.releaseFuture(future)
    }
}
