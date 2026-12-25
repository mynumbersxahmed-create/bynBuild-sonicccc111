package com.liquid.music

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** مؤقت النوم: endAt بتوقيت elapsedRealtime، أو الإيقاف بعد نهاية الأغنية. */
data class Sleep(val endAt: Long = 0L, val endOfTrack: Boolean = false)

object SleepTimer {
    val state = MutableStateFlow(Sleep())
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var equalizer: Equalizer? = null
    private var bass: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private val scope: CoroutineScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        val store = (application as App).store
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val audioSession = (getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        player.audioSessionId = audioSession
        // بعض الأجهزة لا تدعم المؤثرات، لذلك كل واحد داخل runCatching
        equalizer = runCatching { Equalizer(0, audioSession) }.getOrNull()
        bass = runCatching { BassBoost(0, audioSession) }.getOrNull()
        virtualizer = runCatching { Virtualizer(0, audioSession) }.getOrNull()

        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    player.pauseAtEndOfMediaItems = false
                    SleepTimer.state.value = Sleep()
                }
            }
        })

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { it.buildUpon().setUri(it.requestMetadata.mediaUri).build() }.toMutableList()
                )
            })
            .build()

        scope.launch(Dispatchers.Main) {
            store.settings.collectLatest { s ->
                player.skipSilenceEnabled = s.skipSilence
                applyEffects(s)
            }
        }
        scope.launch {
            SleepTimer.state.collectLatest { sleep ->
                player.pauseAtEndOfMediaItems = sleep.endOfTrack
                player.volume = 1f
                if (sleep.endAt > 0L) {
                    // خفض تدريجي للصوت في آخر 15 ثانية
                    while (SystemClock.elapsedRealtime() < sleep.endAt) {
                        val left = sleep.endAt - SystemClock.elapsedRealtime()
                        player.volume = (left / 15000f).coerceIn(0f, 1f)
                        delay(500)
                    }
                    player.pause()
                    player.volume = 1f
                    SleepTimer.state.value = Sleep()
                }
            }
        }
    }

    private fun applyEffects(s: Settings) {
        runCatching {
            equalizer?.let { eq ->
                val (min, max) = eq.bandLevelRange.let { it[0] to it[1] }
                for (i in 0 until eq.numberOfBands) {
                    val v = s.eqBands.getOrElse(i) { 0f }
                    val level = if (v >= 0) v * max else -v * min
                    eq.setBandLevel(i.toShort(), level.toInt().toShort())
                }
                eq.enabled = s.eqEnabled
            }
            bass?.let {
                it.setStrength((s.bass * 1000).toInt().toShort())
                it.enabled = s.eqEnabled && s.bass > 0f
            }
            virtualizer?.let {
                it.setStrength((s.surround * 1000).toInt().toShort())
                it.enabled = s.eqEnabled && s.surround > 0f
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        equalizer?.release()
        bass?.release()
        virtualizer?.release()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
