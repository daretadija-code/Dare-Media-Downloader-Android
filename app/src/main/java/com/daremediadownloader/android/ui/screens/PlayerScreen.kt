// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.daremediadownloader.android.service.YtDlpEngineService
import com.daremediadownloader.android.ui.MainViewModel

@Composable
fun PlayerScreen(
    vm: MainViewModel,
    t: (String) -> String
) {
    val state by vm.playerState.collectAsState()

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.playMediaItem(uri.lastPathSegment ?: "Lokalni medij", uri.toString())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = t("TabPlayer"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() }
        )

        // Video / Audio Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = vm.exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== vm.exoPlayer) {
                        view.player = vm.exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (state.isLoading) {
                CircularProgressIndicator()
            }
        }

        // Now playing title & status
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = state.title.ifBlank { t("PlayerEmptyHint") },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val statusText = when {
                    state.isLoading -> t("PlayerLoadingStream")
                    state.isPlaying -> t("PlayerPlaying")
                    state.positionMs > 0 -> t("PlayerPaused")
                    else -> t("PlayerStopped")
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (state.errorMessage.isNotBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Seek bar
                val maxDur = state.durationMs.coerceAtLeast(1L)
                Slider(
                    value = (state.positionMs.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { frac -> vm.seekTo((frac * maxDur).toLong()) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        YtDlpEngineService.formatDuration(state.positionMs / 1000.0),
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        YtDlpEngineService.formatDuration(state.durationMs / 1000.0),
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                // Transport buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.seekRelative(-10_000L) }) {
                        Icon(Icons.Default.Replay10, contentDescription = t("PlayerRewind"))
                    }
                    Button(onClick = { vm.togglePlayPause() }) {
                        Icon(
                            if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) t("PlayerPause") else t("PlayerPlay")
                        )
                        Spacer(Modifier.padding(horizontal = 3.dp))
                        Text(if (state.isPlaying) t("PlayerPause") else t("PlayerPlay"))
                    }
                    IconButton(onClick = { vm.stopPlayback() }) {
                        Icon(Icons.Default.Stop, contentDescription = t("PlayerStop"))
                    }
                    IconButton(onClick = { vm.seekRelative(10_000L) }) {
                        Icon(Icons.Default.Forward10, contentDescription = t("PlayerForward"))
                    }
                }
            }
        }

        // Volume Control Card (Default 50%, auto-remembered)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${t("PlayerVolumeLabel")} ${if (state.isMuted) "0% (${t("PlayerMutedShort")})" else "${state.volumePercent}%"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = { vm.toggleMute() }) {
                        Icon(
                            if (state.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = if (state.isMuted) t("PlayerUnmute") else t("PlayerMute")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = { vm.setPlayerVolume(state.volumePercent - 5) }) {
                        Icon(Icons.Default.VolumeDown, contentDescription = t("PlayerVolumeDown"))
                    }
                    Slider(
                        value = state.volumePercent / 100f,
                        onValueChange = { vm.setPlayerVolume((it * 100).toInt()) },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { vm.setPlayerVolume(state.volumePercent + 5) }) {
                        Icon(Icons.Default.VolumeUp, contentDescription = t("PlayerVolumeUp"))
                    }
                }
            }
        }

        // Open Local Audio/Video File
        FilledTonalButton(
            onClick = { openFileLauncher.launch(arrayOf("audio/*", "video/*")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null)
            Spacer(Modifier.padding(horizontal = 4.dp))
            Text(t("PlayerOpenFile"))
        }

        // Playback Speed Control Card (TCA 0.5x – 2.0x)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${t("PlayerSpeedLabel")} ${String.format("%.1fx", state.playbackSpeed)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = state.playbackSpeed,
                    onValueChange = { vm.setPlayerSpeed(it) },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { vm.setPlayerSpeed(1.0f) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${t("PlayerSpeedLabel")} 1.0x")
                }
            }
        }

        OutlinedButton(
            onClick = { vm.setPlayerVolume(50) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(t("PlayerResetVolume50"))
        }
    }
}
