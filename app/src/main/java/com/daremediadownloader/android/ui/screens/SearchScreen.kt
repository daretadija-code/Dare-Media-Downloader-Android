// Dare Media Downloader 4.6 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SearchScope
import com.daremediadownloader.android.model.SupportedFormatOptions
import com.daremediadownloader.android.ui.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: MainViewModel,
    t: (String) -> String
) {
    val query by vm.searchQuery.collectAsState()
    val scope by vm.searchScope.collectAsState()
    val limit by vm.searchLimit.collectAsState()
    val isSearching by vm.isSearching.collectAsState()
    val results by vm.searchResults.collectAsState()
    val settings by vm.settings.collectAsState()
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current

    // Tracks which song currently has its inline context menu expanded right below it
    var expandedItemKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = vm::updateSearchQuery,
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(t("BtnSearch")) },
                placeholder = { Text(t("SearchPlaceholder")) },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = { vm.updateSearchQuery("") }) {
                            Icon(Icons.Default.Clear, contentDescription = t("SearchMenuClear").replace("_", ""))
                        }
                    }
                }
            )
            Button(
                onClick = {
                    expandedItemKey = null
                    vm.performSearch()
                },
                enabled = !isSearching && query.isNotBlank()
            ) {
                Icon(Icons.Default.Search, contentDescription = t("BtnSearch"))
            }
        }

        // TCA Search Scope chips (Videos & Playlists, Videos, Playlists, Channels, SoundCloud)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchScope.entries.forEach { s ->
                FilterChip(
                    selected = scope == s,
                    onClick = { vm.updateSearchScope(s) },
                    label = { Text(t(s.displayLabelKey).replace("_", "")) }
                )
            }
        }

        // TCA Result limit selector (10, 25, 50, 100, 250)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(10, 25, 50, 100, 250).forEach { lim ->
                FilterChip(
                    selected = limit == lim,
                    onClick = { vm.updateSearchLimit(lim) },
                    label = { Text("$lim") }
                )
            }
        }

        if (isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t("InfoSelectItemHint"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Text(
                text = t("StatusSearchDone").replace("{0}", results.size.toString()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results, key = { "${it.url}_${it.title}" }) { item ->
                    val itemKey = "${item.url}_${item.title}"
                    val isExpanded = expandedItemKey == itemKey
                    MediaResultCardWithInlineMenu(
                        item = item,
                        isExpanded = isExpanded,
                        t = t,
                        onToggleExpand = {
                            expandedItemKey = if (isExpanded) null else itemKey
                        },
                        onPlay = { vm.playMediaItem(item.title, item.url) },
                        onQuickDownloadAudio = {
                            vm.enqueueDownload(
                                title = item.title,
                                url = item.url,
                                kind = MediaDownloadKind.AUDIO,
                                format = settings.defaultAudioFormat.lowercase(),
                                quality = settings.defaultAudioQuality,
                                isPlaylist = item.isPlaylist
                            )
                        },
                        onQuickDownloadVideo = {
                            vm.enqueueDownload(
                                title = item.title,
                                url = item.url,
                                kind = MediaDownloadKind.VIDEO,
                                format = settings.defaultVideoFormat.lowercase(),
                                quality = settings.defaultVideoResolution,
                                isPlaylist = item.isPlaylist
                            )
                        },
                        onMoreFormats = { vm.openActionSheet(item) },
                        onToggleFavorite = { vm.toggleFavorite(item) },
                        onOpenPlaylist = { vm.openPlaylist(item.url) },
                        onCopyLink = {
                            clipboard.setText(AnnotatedString(item.url))
                            vm.showStatus(t("StatusLinkCopied"))
                        },
                        onOpenWeb = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
                        },
                        onShare = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, item.title)
                                    putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
                                }
                                ctx.startActivity(Intent.createChooser(intent, t("CtxShare").replace("_", "")))
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Displays a search result with an inline TalkBack-accessible context menu directly below the selected song.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaResultCardWithInlineMenu(
    item: MediaSearchResult,
    isExpanded: Boolean,
    t: (String) -> String,
    onToggleExpand: () -> Unit,
    onPlay: () -> Unit,
    onQuickDownloadAudio: () -> Unit,
    onQuickDownloadVideo: () -> Unit,
    onMoreFormats: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenWeb: () -> Unit,
    onShare: () -> Unit
) {
    val typePrefix = when {
        item.isChannel -> "(Channel)"
        item.isPlaylist -> "(Playlist)"
        else -> "(Video)"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isExpanded) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant) else CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(10.dp)
                    .semantics {
                        contentDescription = "$typePrefix ${item.title}, ${item.author}, ${item.durationDisplay}, ${item.source}."
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 80.dp, height = 52.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$typePrefix ${item.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = listOfNotNull(
                            item.author.takeIf { it.isNotBlank() },
                            item.durationDisplay.takeIf { it != "-" },
                            item.source
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) t("BtnClose") else t("BtnUrlOptions")
                )
            }

            // Inline Context Menu directly below the selected song (predictable TalkBack focus order!)
            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider()

                    // 1. Primary Action: Play Song
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text(t("CtxPlayNow").replace("_", ""))
                    }

                    // 2. Quick Download Audio / Video
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onQuickDownloadAudio,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AudioFile, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text(t("BtnDownloadAudio"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onQuickDownloadVideo,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.VideoFile, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text(t("BtnDownloadVideo"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    // 3. Secondary actions (All 20 Formats, Favorites, Playlist, Share, Open Web, Copy Link)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = onMoreFormats) {
                            Icon(Icons.Default.MoreVert, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 2.dp))
                            Text(t("CtxCustomDownload").replace("_", ""))
                        }
                        OutlinedButton(onClick = onToggleFavorite) {
                            Icon(Icons.Default.Favorite, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 2.dp))
                            Text(t("CtxAddToFavorites").replace("_", ""))
                        }
                        if (item.isPlaylist) {
                            OutlinedButton(onClick = onOpenPlaylist) {
                                Icon(Icons.Default.PlaylistPlay, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 2.dp))
                                Text(t("BtnOpenPlaylist"))
                            }
                        }
                        OutlinedButton(onClick = onShare) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 2.dp))
                            Text(t("CtxShare").replace("_", ""))
                        }
                        OutlinedButton(onClick = onOpenWeb) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 2.dp))
                            Text(t("CtxOpenOnWeb").replace("_", ""))
                        }
                        OutlinedButton(onClick = onCopyLink) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 2.dp))
                            Text(t("CtxCopyLink").replace("_", ""))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaResultCard(
    item: MediaSearchResult,
    onPlay: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenMenu)
            .semantics {
                contentDescription = "${item.title}, ${item.author}, ${item.durationDisplay}, ${item.source}."
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 88.dp, height = 56.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        item.author.takeIf { it.isNotBlank() },
                        item.durationDisplay.takeIf { it != "-" },
                        item.source
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, contentDescription = item.title)
            }
            IconButton(onClick = onOpenMenu) {
                Icon(Icons.Default.MoreVert, contentDescription = item.title)
            }
        }
    }
}
