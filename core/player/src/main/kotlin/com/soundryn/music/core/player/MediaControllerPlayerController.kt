package com.soundryn.music.core.player

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.soundryn.music.core.domain.AudioFormatInfo
import com.soundryn.music.core.domain.PlayItem
import com.soundryn.music.core.domain.PlaybackStatus
import com.soundryn.music.core.domain.PlayerController
import com.soundryn.music.core.domain.PlayerState
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ExecutionException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Singleton
class MediaControllerPlayerController @Inject constructor(
    @ApplicationContext context: Context,
) : PlayerController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var pendingItem: PlayItem? = null
    private var tickerRunning = false

    private val positionTicker = object : Runnable {
        override fun run() {
            val c = controller ?: run {
                tickerRunning = false
                return
            }
            if (!c.isPlaying) {
                tickerRunning = false
                return
            }
            _state.update { it.copy(positionMs = c.currentPosition.coerceAtLeast(0L)) }
            mainHandler.postDelayed(this, POSITION_POLL_MS)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateStateFrom(player)
        }
    }

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                try {
                    val connected = future.get()
                    controller = connected
                    connected.addListener(playerListener)
                    val pending = pendingItem
                    pendingItem = null
                    updateStateFrom(connected)
                    if (pending != null) {
                        playNow(connected, pending)
                    }
                } catch (e: Exception) {
                    pendingItem = null
                    val cause = (e as? ExecutionException)?.cause ?: e
                    val message = cause.message ?: cause::class.simpleName ?: "unknown error"
                    _state.update {
                        it.copy(
                            connected = false,
                            isPlaying = false,
                            error = "session connection failed: $message",
                        )
                    }
                }
            },
            appContext.mainExecutor,
        )
    }

    override fun play(item: PlayItem) {
        runOnMain {
            val active = controller
            if (active == null) {
                pendingItem = item
            } else {
                playNow(active, item)
            }
        }
    }

    override fun pause() {
        runOnMain { controller?.pause() }
    }

    override fun resume() {
        runOnMain { controller?.play() }
    }

    override fun seekTo(positionMs: Long) {
        runOnMain { controller?.seekTo(positionMs.coerceAtLeast(0L)) }
    }

    override fun stop() {
        runOnMain {
            pendingItem = null
            controller?.apply {
                stop()
                clearMediaItems()
            }
        }
    }

    private fun playNow(active: MediaController, item: PlayItem) {
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .apply { if (item.artist != null) setArtist(item.artist) }
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(item.uri)
            .setMediaMetadata(metadata)
            .apply { if (item.mimeType != null) setMimeType(item.mimeType) }
            .build()
        active.setMediaItem(mediaItem)
        active.prepare()
        active.play()
    }

    private fun updateStateFrom(player: Player) {
        val status = when (player.playbackState) {
            Player.STATE_BUFFERING -> PlaybackStatus.Buffering
            Player.STATE_READY -> PlaybackStatus.Ready
            Player.STATE_ENDED -> PlaybackStatus.Ended
            else -> PlaybackStatus.Idle
        }
        val rawDuration = player.duration
        val durationMs = if (rawDuration == C.TIME_UNSET || rawDuration < 0L) 0L else rawDuration
        val playing = player.isPlaying
        val errorText = player.playerError?.let { err ->
            "${err.errorCodeName}: ${err.message.orEmpty()}"
        }
        _state.value = PlayerState(
            connected = true,
            status = status,
            isPlaying = playing,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = durationMs,
            title = player.mediaMetadata.title?.toString(),
            format = extractAudioFormat(player.currentTracks),
            error = errorText,
        )
        syncTicker(playing)
    }

    private fun syncTicker(playing: Boolean) {
        if (playing && !tickerRunning) {
            tickerRunning = true
            mainHandler.postDelayed(positionTicker, POSITION_POLL_MS)
        } else if (!playing && tickerRunning) {
            tickerRunning = false
            mainHandler.removeCallbacks(positionTicker)
        }
    }

    @OptIn(markerClass = [UnstableApi::class])
    private fun extractAudioFormat(tracks: Tracks): AudioFormatInfo? {
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val f = group.getTrackFormat(i)
                return AudioFormatInfo(
                    mimeType = f.sampleMimeType,
                    codecs = f.codecs,
                    sampleRateHz = f.sampleRate.takeIf { it != Format.NO_VALUE },
                    channelCount = f.channelCount.takeIf { it != Format.NO_VALUE },
                    bitrate = f.averageBitrate.takeIf { it != Format.NO_VALUE },
                )
            }
        }
        return null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private companion object {
        const val POSITION_POLL_MS = 250L
    }
}
