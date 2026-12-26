// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SupportedFormatOptions

/**
 * Android counterpart of Windows 4.2 cascading context menu:
 * - Pusti (Play immediately in built-in player at 50% default volume)
 * - Audio preuzimanje (10 formats: 4 Native + 6 FFmpeg)
 * - Video preuzimanje (10 formats: 4 Native + 6 FFmpeg + Resolution)
 * - Open Playlist, Favorite, Copy Link
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaActionSheet(
    item: MediaSearchResult,
    defaultResolution: String,
    t: (String) -> String,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onDownloadAudio: (format: String, quality: String) -> Unit,
    onDownloadVideo: (format: String, resolution: String) -> Unit,
    onOpenPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopyLink: () -> Unit
) {
    var selectedMode by remember { mutableStateOf<MediaDownloadKind?>(null) }
    var selectedRes by remember { mutableStateOf(defaultResolution) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = listOfNotNull(
                    item.author.takeIf { it.isNotBlank() },
                    item.source,
                    item.durationDisplay.takeIf { it != "-" }
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Primary action: Pusti (Play)
            Button(
                onClick = {
                    onPlay()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(t("CtxPlayNow"))
            }

            // Audio / Video format section toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        selectedMode = if (selectedMode == MediaDownloadKind.AUDIO) null else MediaDownloadKind.AUDIO
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Audio (10)")
                }
                FilledTonalButton(
                    onClick = {
                        selectedMode = if (selectedMode == MediaDownloadKind.VIDEO) null else MediaDownloadKind.VIDEO
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Video (10)")
                }
            }

            if (selectedMode == MediaDownloadKind.AUDIO) {
                HorizontalDivider()
                Text(
                    text = t("CtxFormatsAvailableHeader"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedFormatOptions.nativeAudioFormats.forEach { preset ->
                        FilledTonalButton(
                            onClick = {
                                onDownloadAudio(preset.format, preset.quality)
                                onDismiss()
                            }
                        ) {
                            Text(preset.label)
                        }
                    }
                }
                Text(
                    text = t("CtxFormatsConvertedHeader"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedFormatOptions.convertedAudioFormats.forEach { preset ->
                        OutlinedButton(
                            onClick = {
                                onDownloadAudio(preset.format, preset.quality)
                                onDismiss()
                            }
                        ) {
                            Text(preset.label)
                        }
                    }
                }
            }

            if (selectedMode == MediaDownloadKind.VIDEO) {
                HorizontalDivider()
                Text(
                    text = t("VideoResolutionLabel"),
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SupportedFormatOptions.videoResolutions.forEach { res ->
                        FilterChip(
                            selected = selectedRes.equals(res.id, ignoreCase = true),
                            onClick = { selectedRes = res.id },
                            label = { Text(res.id) }
                        )
                    }
                }
                Text(
                    text = t("CtxFormatsAvailableHeader"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedFormatOptions.nativeVideoFormats.forEach { fmt ->
                        FilledTonalButton(
                            onClick = {
                                onDownloadVideo(fmt.id, selectedRes)
                                onDismiss()
                            }
                        ) {
                            Text(fmt.label)
                        }
                    }
                }
                Text(
                    text = t("CtxFormatsConvertedHeader"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedFormatOptions.convertedVideoFormats.forEach { fmt ->
                        OutlinedButton(
                            onClick = {
                                onDownloadVideo(fmt.id, selectedRes)
                                onDismiss()
                            }
                        ) {
                            Text(fmt.label)
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("CtxAddToFavorites"))
                }
                OutlinedButton(
                    onClick = {
                        onCopyLink()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("CtxCopyLink"))
                }
            }

            val ctx = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, item.title)
                                putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
                            }
                            ctx.startActivity(Intent.createChooser(shareIntent, t("CtxShare").replace("_", "")))
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("CtxShare").replace("_", ""))
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                        }
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("CtxOpenOnWeb").replace("_", ""))
                }
            }

            if (item.isPlaylist) {
                OutlinedButton(
                    onClick = {
                        onOpenPlaylist()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PlaylistPlay, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(t("BtnOpenPlaylist"))
                }
            }
        }
    }
}
