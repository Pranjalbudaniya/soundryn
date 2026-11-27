package com.soundryn.music.devconsole

import android.media.MediaCodecList

private val DECODER_TARGETS = listOf(
    "FLAC" to "audio/flac",
    "ALAC" to "audio/alac",
    "AAC" to "audio/mp4a-latm",
    "Opus" to "audio/opus",
    "Vorbis" to "audio/vorbis",
    "MP3" to "audio/mpeg",
    "WAV" to "audio/raw",
)

fun deviceDecoderLines(): List<String> {
    val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
    return DECODER_TARGETS.map { (label, mime) ->
        val names = decoders
            .filter { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
            .joinToString(", ") { it.name }
            .ifEmpty { "none" }
        "$label  $mime: $names"
    }
}
