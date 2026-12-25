// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.ui.DownloadsSubTab
import com.daremediadownloader.android.ui.MainTab
import com.daremediadownloader.android.ui.MainViewModel
import com.daremediadownloader.android.ui.MoreSection

@Composable
fun HomeScreen(
    vm: MainViewModel,
    t: (String) -> String
) {
    val downloads by vm.downloads.collectAsState()
    val favorites by vm.favorites.collectAsState()
    val history by vm.history.collectAsState()
    val settings by vm.settings.collectAsState()
    val ytDlpVersion by vm.ytDlpVersion.collectAsState()
    val engineReady by vm.engineReady.collectAsState()
    val ffmpegReady by vm.ffmpegReady.collectAsState()

    val clipboard = LocalClipboardManager.current
    var quickInput by rememberSaveable { mutableStateOf("") }

    val activeCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.CONVERTING ||
            it.status == DownloadStatus.QUEUED
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = t("HomeWelcome"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Autor: Darko Tadić • Android • Verzija 4.2 • GNU GPL-3.0-only",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = t("HomeDesc"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // Quick Search / URL Input
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = t("HomeQuickLabel"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("YouTube, SoundCloud, Vimeo, URL...") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = clipboard.getText()?.text.orEmpty()
                                if (clip.isNotBlank()) quickInput = clip.trim()
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Nalepi iz privremene memorije")
                        }
                    }
                )
                Button(
                    onClick = { if (quickInput.isNotBlank()) vm.performSearch(quickInput) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(t("BtnSearchContent"))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (quickInput.startsWith("http://", true) || quickInput.startsWith("https://", true)) {
                                vm.enqueueDownload(
                                    title = quickInput,
                                    url = quickInput,
                                    kind = MediaDownloadKind.AUDIO,
                                    format = settings.defaultAudioFormat,
                                    quality = settings.defaultAudioQuality
                                )
                                vm.selectTab(MainTab.DOWNLOADS)
                            } else if (quickInput.isNotBlank()) {
                                vm.performSearch(quickInput)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AudioFile, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 2.dp))
                        Text("Audio (${settings.defaultAudioFormat})")
                    }
                    FilledTonalButton(
                        onClick = {
                            if (quickInput.startsWith("http://", true) || quickInput.startsWith("https://", true)) {
                                vm.enqueueDownload(
                                    title = quickInput,
                                    url = quickInput,
                                    kind = MediaDownloadKind.VIDEO,
                                    format = settings.defaultVideoFormat,
                                    quality = settings.defaultVideoResolution
                                )
                                vm.selectTab(MainTab.DOWNLOADS)
                            } else if (quickInput.isNotBlank()) {
                                vm.performSearch(quickInput)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.VideoFile, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 2.dp))
                        Text("Video (${settings.defaultVideoFormat.uppercase()})")
                    }
                }
            }
        }

        // Live Counters Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMiniCard(
                title = t("DownloadsActiveLabel"),
                value = "$activeCount / ${downloads.size}",
                modifier = Modifier.weight(1f)
            )
            StatMiniCard(
                title = t("HomeTotalFavorites"),
                value = favorites.size.toString(),
                modifier = Modifier.weight(1f)
            )
            StatMiniCard(
                title = t("HomeTotalHistory"),
                value = history.size.toString(),
                modifier = Modifier.weight(1f)
            )
        }

        // Engine Status Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = t("HomeToolsStatus"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "yt-dlp: ${if (engineReady) "OK ($ytDlpVersion)" else "Inicijalizacija..."}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "FFmpeg (10 audio + 10 video formata): ${if (ffmpegReady) "OK (Spremno)" else "Inicijalizacija..."}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Quick Navigation Grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        vm.selectTab(MainTab.DOWNLOADS)
                        vm.selectDownloadsSubTab(DownloadsSubTab.PLAYLISTS)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlaylistPlay, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Plejliste")
                }
                OutlinedButton(
                    onClick = { vm.selectTab(MainTab.PLAYER) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayCircle, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Plejer (50%)")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { vm.openMoreSection(MoreSection.FAVORITES) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Favorite, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Omiljeni")
                }
                OutlinedButton(
                    onClick = { vm.openMoreSection(MoreSection.HISTORY) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("Istorija")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { vm.openMoreSection(MoreSection.SETTINGS) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("TabSettings"))
                }
                OutlinedButton(
                    onClick = { vm.openMoreSection(MoreSection.UPDATES) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text(t("TabUpdates"))
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(title: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}
