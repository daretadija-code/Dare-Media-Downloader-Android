// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daremediadownloader.android.model.DownloadItem
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.SupportedFormatOptions
import com.daremediadownloader.android.ui.DownloadsSubTab
import com.daremediadownloader.android.ui.MainViewModel

@Composable
fun DownloadsScreen(
    vm: MainViewModel,
    t: (String) -> String
) {
    val subTab by vm.downloadsSubTab.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab.ordinal) {
            Tab(
                selected = subTab == DownloadsSubTab.QUEUE,
                onClick = { vm.selectDownloadsSubTab(DownloadsSubTab.QUEUE) },
                text = { Text(t("SubTabQueue")) }
            )
            Tab(
                selected = subTab == DownloadsSubTab.DIRECT_URL,
                onClick = { vm.selectDownloadsSubTab(DownloadsSubTab.DIRECT_URL) },
                text = { Text(t("SubTabDirectUrl")) }
            )
            Tab(
                selected = subTab == DownloadsSubTab.PLAYLISTS,
                onClick = { vm.selectDownloadsSubTab(DownloadsSubTab.PLAYLISTS) },
                text = { Text(t("SubTabPlaylists")) }
            )
        }

        when (subTab) {
            DownloadsSubTab.QUEUE -> QueueContent(vm, t)
            DownloadsSubTab.DIRECT_URL -> DirectUrlContent(vm, t)
            DownloadsSubTab.PLAYLISTS -> PlaylistsContent(vm, t)
        }
    }
}

@Composable
private fun QueueContent(vm: MainViewModel, t: (String) -> String) {
    val downloads by vm.downloads.collectAsState()
    val active = downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.CONVERTING }
    val queued = downloads.count { it.status == DownloadStatus.QUEUED }
    val completed = downloads.count { it.status == DownloadStatus.COMPLETED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "${t("DownloadsActiveLabel")}: $active  •  ${t("DownloadsQueuedLabel")}: $queued  •  ${t("DownloadsCompletedLabel")}: $completed",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { vm.retryAllFailed() },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("BtnRetryAll"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { vm.clearCompletedDownloads() },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("BtnClearCompleted"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { vm.clearFailedDownloads() },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("CtxClearFailed"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (downloads.isEmpty()) {
            Text(
                text = t("DownloadsEmptyHint"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(downloads, key = { it.id }) { item ->
                    DownloadItemCard(
                        item = item,
                        onCancel = { vm.cancelDownload(item.id) },
                        onRetry = { vm.retryDownload(item) },
                        onPlay = {
                            if (item.outputPath.isNotBlank()) {
                                vm.playMediaItem(item.title, item.outputPath)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadItemCard(
    item: DownloadItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.kind.name} • ${item.format.uppercase()} • ${item.status.name} • ${item.fileSize}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when (item.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.CONVERTING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Default.Cancel, contentDescription = "Otkaži preuzimanje")
                        }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) {
                            Icon(Icons.Default.Refresh, contentDescription = "Pokušaj ponovo")
                        }
                    }
                    DownloadStatus.COMPLETED -> {
                        if (item.outputPath.isNotBlank()) {
                            IconButton(onClick = onPlay) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Pusti preuzetu datoteku")
                            }
                        }
                    }
                    else -> Unit
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.CONVERTING) {
                LinearProgressIndicator(
                    progress = { (item.progressPercent.toFloat() / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${item.progressPercent.toInt()}% • ${item.speed} • ETA ${item.eta}",
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (item.outputPath.isNotBlank() && item.status == DownloadStatus.COMPLETED) {
                Text(
                    text = "Sačuvano: Download/Dare Media Downloader",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (item.errorMessage.isNotBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DirectUrlContent(vm: MainViewModel, t: (String) -> String) {
    val url by vm.directUrlInput.collectAsState()
    val inspected by vm.inspectedItem.collectAsState()
    val settings by vm.settings.collectAsState()
    val clipboard = LocalClipboardManager.current

    var kind by remember { mutableStateOf(MediaDownloadKind.AUDIO) }
    var audioFormat by remember(settings.defaultAudioFormat) { mutableStateOf(settings.defaultAudioFormat.lowercase()) }
    var audioBitrate by remember(settings.defaultAudioQuality) { mutableStateOf(settings.defaultAudioQuality) }
    var videoFormat by remember(settings.defaultVideoFormat) { mutableStateOf(settings.defaultVideoFormat.lowercase()) }
    var videoResolution by remember(settings.defaultVideoResolution) { mutableStateOf(settings.defaultVideoResolution) }
    var isPlaylist by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = vm::updateDirectUrl,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(t("UrlPlaceholder")) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotBlank()) vm.updateDirectUrl(clip.trim())
                }) {
                    Icon(Icons.Default.ContentPaste, contentDescription = t("PasteFromClipboard"))
                }
            }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.inspectDirectUrl() },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("BtnInspectLink"))
            }
            if (url.isNotBlank()) {
                FilledTonalButton(
                    onClick = { vm.playMediaItem(inspected?.title ?: url, url) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text(t("PlayerPlay"))
                }
            }
        }

        inspected?.let { info ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(info.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("${info.author} • ${info.source} • ${info.durationDisplay}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = kind == MediaDownloadKind.AUDIO,
                onClick = { kind = MediaDownloadKind.AUDIO },
                label = { Text(t("Audio10Label")) }
            )
            FilterChip(
                selected = kind == MediaDownloadKind.VIDEO,
                onClick = { kind = MediaDownloadKind.VIDEO },
                label = { Text(t("Video10Label")) }
            )
        }

        if (kind == MediaDownloadKind.AUDIO) {
            Text(t("CtxFormatsAvailableHeader"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SupportedFormatOptions.nativeAudioFormats.forEach { f ->
                    FilterChip(
                        selected = audioFormat.equals(f.format, true),
                        onClick = { audioFormat = f.format },
                        label = { Text(f.format.uppercase()) }
                    )
                }
            }
            Text(t("CtxFormatsConvertedHeader"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SupportedFormatOptions.convertedAudioFormats.forEach { f ->
                    FilterChip(
                        selected = audioFormat.equals(f.format, true),
                        onClick = { audioFormat = f.format },
                        label = { Text(f.format.uppercase()) }
                    )
                }
            }
            if (audioFormat.equals("mp3", true)) {
                Text(t("Mp3QualityLabel"), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SupportedFormatOptions.audioBitrates.forEach { br ->
                        FilterChip(
                            selected = audioBitrate == br,
                            onClick = { audioBitrate = br },
                            label = { Text("$br kbps") }
                        )
                    }
                }
            }
        } else {
            Text(t("CtxFormatsAvailableHeader"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SupportedFormatOptions.nativeVideoFormats.forEach { f ->
                    FilterChip(
                        selected = videoFormat.equals(f.id, true),
                        onClick = { videoFormat = f.id },
                        label = { Text(f.id.uppercase()) }
                    )
                }
            }
            Text(t("CtxFormatsConvertedHeader"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SupportedFormatOptions.convertedVideoFormats.forEach { f ->
                    FilterChip(
                        selected = videoFormat.equals(f.id, true),
                        onClick = { videoFormat = f.id },
                        label = { Text(f.id.uppercase()) }
                    )
                }
            }
            Text(t("VideoResolutionLabel"), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SupportedFormatOptions.videoResolutions.forEach { r ->
                    FilterChip(
                        selected = videoResolution.equals(r.id, true),
                        onClick = { videoResolution = r.id },
                        label = { Text(r.displayName) }
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isPlaylist, onCheckedChange = { isPlaylist = it })
            Text(t("AudioPlaylistCheck"), style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (url.isNotBlank()) {
                    vm.enqueueDownload(
                        title = inspected?.title ?: url,
                        url = url,
                        kind = kind,
                        format = if (kind == MediaDownloadKind.AUDIO) audioFormat else videoFormat,
                        quality = if (kind == MediaDownloadKind.AUDIO) audioBitrate else videoResolution,
                        isPlaylist = isPlaylist
                    )
                    vm.selectDownloadsSubTab(DownloadsSubTab.QUEUE)
                }
            },
            enabled = url.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.padding(horizontal = 4.dp))
            Text(if (kind == MediaDownloadKind.AUDIO) t("BtnStartAudio") else t("BtnStartVideo"))
        }
    }
}

@Composable
private fun PlaylistsContent(vm: MainViewModel, t: (String) -> String) {
    val input by vm.playlistInput.collectAsState()
    val loading by vm.isLoadingPlaylist.collectAsState()
    val items by vm.playlistItems.collectAsState()
    val settings by vm.settings.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = vm::updatePlaylistInput,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(t("PlaylistInputLabel")) }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { vm.loadPlaylist() },
                enabled = !loading && input.isNotBlank(),
                modifier = Modifier.weight(1f)
            ) {
                Text(t("BtnLoadPlaylist"))
            }
            if (input.startsWith("http://", true) || input.startsWith("https://", true)) {
                FilledTonalButton(
                    onClick = {
                        vm.enqueueDownload(
                            title = "Plejlista",
                            url = input,
                            kind = MediaDownloadKind.AUDIO,
                            format = settings.defaultAudioFormat,
                            quality = settings.defaultAudioQuality,
                            isPlaylist = true
                        )
                        vm.selectDownloadsSubTab(DownloadsSubTab.QUEUE)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(t("BtnDownloadEntirePlaylist"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        HorizontalDivider()

        if (loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { "${it.url}_${it.title}" }) { item ->
                    MediaResultCard(
                        item = item,
                        onPlay = { vm.playMediaItem(item.title, item.url) },
                        onOpenMenu = { vm.openActionSheet(item) }
                    )
                }
            }
        }
    }
}
