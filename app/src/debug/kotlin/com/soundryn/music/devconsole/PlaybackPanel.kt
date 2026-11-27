package com.soundryn.music.devconsole

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.soundryn.music.core.domain.AudioFormatInfo
import com.soundryn.music.core.domain.PlayItem
import com.soundryn.music.core.domain.PlayerController
import com.soundryn.music.core.domain.PlayerState
import com.soundryn.music.core.domain.formatPlaybackTime

fun playbackPanel(player: PlayerController) = DevConsolePanel(
    title = "Playback"
) {
    PlaybackPanelContent(player = player)
}

@Composable
fun PlaybackPanelContent(
    player: PlayerController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by player.state.collectAsState()
    val decoderLines = remember { deviceDecoderLines() }

    val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var notifGranted by remember(context) { mutableStateOf(hasNotificationPermission(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notifGranted = granted
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
        }
        val title = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "Audio"
        val mimeType = context.contentResolver.getType(uri)
        player.play(PlayItem(uri = uri.toString(), title = title, artist = null, mimeType = mimeType))
    }

    val notifStatus = when {
        !needsNotifPerm -> "not needed"
        notifGranted -> "granted"
        else -> "denied"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Session: ${if (state.connected) "connected" else "connecting..."}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Notifications: $notifStatus",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (needsNotifPerm && !notifGranted) {
                OutlinedButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                ) {
                    Text("Allow notifications")
                }
            }
        }

        OutlinedButton(onClick = { pickAudioLauncher.launch(arrayOf("audio/*")) }) {
            Text("Pick audio file")
        }

        Text(
            text = "Track: ${state.title ?: "none"}   Status: ${state.status.name}   Playing: ${if (state.isPlaying) "yes" else "no"}",
            style = MaterialTheme.typography.bodyMedium,
        )

        Text(
            text = "Time: ${formatPlaybackTime(state.positionMs)} / ${formatPlaybackTime(state.durationMs)}",
            style = MaterialTheme.typography.bodyMedium,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedButton(
                enabled = state.connected,
                onClick = { seekBy(player, state, -SEEK_STEP_MS) },
            ) {
                Text("-10 s")
            }
            OutlinedButton(
                enabled = state.connected,
                onClick = { if (state.isPlaying) player.pause() else player.resume() },
            ) {
                Text(if (state.isPlaying) "Pause" else "Play")
            }
            OutlinedButton(
                enabled = state.connected,
                onClick = { seekBy(player, state, SEEK_STEP_MS) },
            ) {
                Text("+10 s")
            }
            OutlinedButton(
                enabled = state.connected,
                onClick = { player.stop() },
            ) {
                Text("Stop")
            }
        }

        LinearProgressIndicator(
            progress = { state.progress },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "Format: ${formatAudioLine(state.format)}",
            style = MaterialTheme.typography.bodyMedium,
        )

        Text(
            text = "Error: ${state.error ?: "none"}",
            style = MaterialTheme.typography.bodyMedium,
        )

        Text(
            text = "Decoders on this phone:",
            style = MaterialTheme.typography.titleSmall,
        )
        for (line in decoderLines) {
            Text(
                text = "  $line",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private const val SEEK_STEP_MS = 10_000L

private fun seekBy(player: PlayerController, state: PlayerState, deltaMs: Long) {
    val raw = (state.positionMs + deltaMs).coerceAtLeast(0L)
    val target = if (state.durationMs > 0L) raw.coerceAtMost(state.durationMs) else raw
    player.seekTo(target)
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
            } else {
                null
            }
        }
    } catch (_: Exception) {
        null
    }
}

private fun formatAudioLine(format: AudioFormatInfo?): String {
    if (format == null) return "none"
    val parts = buildList {
        (format.mimeType ?: format.codecs)?.let { add(it) }
        format.sampleRateHz?.let { add("$it Hz") }
        format.channelCount?.let { add("$it ch") }
        format.bitrate?.takeIf { it > 0 }?.let { add("${it / 1000} kbps") }
    }
    return if (parts.isEmpty()) "none" else parts.joinToString(", ")
}
