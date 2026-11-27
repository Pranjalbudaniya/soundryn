package com.soundryn.music.core.domain

import kotlinx.coroutines.flow.StateFlow

data class PlayItem(
    val uri: String,
    val title: String,
    val artist: String? = null,
    val mimeType: String? = null,
)

enum class PlaybackStatus {
    Idle,
    Buffering,
    Ready,
    Ended,
}

data class AudioFormatInfo(
    val mimeType: String?,
    val codecs: String?,
    val sampleRateHz: Int?,
    val channelCount: Int?,
    val bitrate: Int?,
)

data class PlayerState(
    val connected: Boolean = false,
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val title: String? = null,
    val format: AudioFormatInfo? = null,
    val error: String? = null,
) {
    val progress: Float
        get() = if (durationMs <= 0L) {
            0f
        } else {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
}

interface PlayerController {
    val state: StateFlow<PlayerState>
    fun play(item: PlayItem)
    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun stop()
}

fun formatPlaybackTime(ms: Long): String {
    if (ms < 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${twoDigits(minutes)}:${twoDigits(seconds)}"
    } else {
        "$minutes:${twoDigits(seconds)}"
    }
}

private fun twoDigits(value: Long): String = if (value < 10L) "0$value" else value.toString()
