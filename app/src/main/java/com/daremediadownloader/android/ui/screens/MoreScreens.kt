// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daremediadownloader.android.BuildConfig
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SupportedFormatOptions
import com.daremediadownloader.android.service.GitHubService
import com.daremediadownloader.android.service.MediaSourceDetector
import com.daremediadownloader.android.ui.MainViewModel
import com.daremediadownloader.android.ui.MoreSection

@Composable
fun MoreScreen(
    vm: MainViewModel,
    t: (String) -> String,
    onShowLicenseDialog: () -> Unit
) {
    val section by vm.moreSection.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        if (section != MoreSection.MENU) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.openMoreSection(MoreSection.MENU) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = t("NavBack"))
                }
                Text(
                    text = when (section) {
                        MoreSection.FAVORITES -> t("TabFavorites")
                        MoreSection.HISTORY -> t("TabHistory")
                        MoreSection.SETTINGS -> t("TabSettings")
                        MoreSection.UPDATES -> t("TabUpdates")
                        MoreSection.CHANGELOG -> t("TabChangelog")
                        MoreSection.STATS -> t("TabStats")
                        MoreSection.ABOUT -> t("TabHelp")
                        MoreSection.MENU -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            HorizontalDivider()
        }

        when (section) {
            MoreSection.MENU -> MoreMenuContent(vm, t)
            MoreSection.FAVORITES -> FavoritesContent(vm, t)
            MoreSection.HISTORY -> HistoryContent(vm, t)
            MoreSection.SETTINGS -> SettingsContent(vm, t)
            MoreSection.UPDATES -> UpdatesContent(vm, t)
            MoreSection.CHANGELOG -> ChangelogContent(vm, t)
            MoreSection.STATS -> StatsContent(vm, t)
            MoreSection.ABOUT -> AboutContent(t, onShowLicenseDialog)
        }
    }
}

@Composable
private fun MoreMenuContent(vm: MainViewModel, t: (String) -> String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        MenuRow(Icons.Default.Favorite, t("TabFavorites"), t("MoreFavoritesDesc")) {
            vm.openMoreSection(MoreSection.FAVORITES)
        }
        MenuRow(Icons.Default.History, t("TabHistory"), t("MoreHistoryDesc")) {
            vm.openMoreSection(MoreSection.HISTORY)
        }
        MenuRow(Icons.Default.Settings, t("TabSettings"), t("MoreSettingsDesc")) {
            vm.openMoreSection(MoreSection.SETTINGS)
        }
        MenuRow(Icons.Default.SystemUpdate, t("TabUpdates"), t("MoreUpdatesDesc")) {
            vm.openMoreSection(MoreSection.UPDATES)
        }
        MenuRow(Icons.Default.NewReleases, t("TabChangelog"), t("MoreChangelogDesc")) {
            vm.openMoreSection(MoreSection.CHANGELOG)
        }
        MenuRow(Icons.Default.BarChart, t("TabStats"), t("MoreStatsDesc")) {
            vm.openMoreSection(MoreSection.STATS)
        }
        MenuRow(Icons.Default.Info, t("TabHelp"), t("MoreAboutDesc")) {
            vm.openMoreSection(MoreSection.ABOUT)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick)
    )
    HorizontalDivider()
}

@Composable
private fun FavoritesContent(vm: MainViewModel, t: (String) -> String) {
    val favorites by vm.favorites.collectAsState()
    var filter by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = filter,
            onValueChange = {
                filter = it
                vm.refreshFavorites(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(t("FavoritesFilterLabel")) }
        )
        if (favorites.isNotEmpty()) {
            OutlinedButton(onClick = { vm.clearFavorites() }) {
                Text(t("BtnClearFavorites"))
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(favorites, key = { it.url }) { fav ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fav.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${fav.author} • ${fav.source} • ${fav.durationDisplay}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { vm.playMediaItem(fav.title, fav.url) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Pusti")
                        }
                        IconButton(onClick = {
                            vm.openActionSheet(
                                MediaSearchResult(
                                    title = fav.title,
                                    author = fav.author,
                                    durationDisplay = fav.durationDisplay,
                                    source = fav.source,
                                    url = fav.url,
                                    thumbnailUrl = fav.thumbnailUrl,
                                    isPlaylist = fav.isPlaylist
                                )
                            )
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Preuzmi")
                        }
                        IconButton(onClick = { vm.removeFavorite(fav.url) }) {
                            Icon(Icons.Default.Delete, contentDescription = t("BtnRemoveFavorite"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryContent(vm: MainViewModel, t: (String) -> String) {
    val history by vm.history.collectAsState()
    var filter by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = filter,
            onValueChange = {
                filter = it
                vm.refreshHistory(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(t("HistoryFilterLabel")) }
        )
        if (history.isNotEmpty()) {
            OutlinedButton(onClick = { vm.clearHistory() }) {
                Text(t("BtnClearHistory"))
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${item.kind.name} • ${item.format} • ${item.quality} • ${item.fileSize}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.filePath.isNotBlank()) {
                            IconButton(onClick = { vm.playMediaItem(item.title, item.filePath) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Pusti")
                            }
                        }
                        IconButton(onClick = {
                            vm.enqueueDownload(item.title, item.url, item.kind, item.format, item.quality)
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = t("BtnRedownload"))
                        }
                        IconButton(onClick = { vm.deleteHistoryItem(item.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = t("BtnDeleteItem"))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsContent(vm: MainViewModel, t: (String) -> String) {
    val current by vm.settings.collectAsState()
    var draft by remember(current) { mutableStateOf(current) }
    var selectedSettingsTab by remember { mutableIntStateOf(0) }

    val tabTitles = listOf(
        t("OptCatGeneral"),
        t("OptCatDownloads"),
        t("OptCatPlayer"),
        t("TabUpdates"),
        t("TabChangelog")
    )

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedSettingsTab, edgePadding = 8.dp) {
            tabTitles.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedSettingsTab == idx,
                    onClick = { selectedSettingsTab = idx },
                    text = { Text(label) }
                )
            }
        }

        when (selectedSettingsTab) {
            0 -> {
                // TAB 1: GENERAL (Language, History, Save/Reset)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(t("SettingsLanguageLabel"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupportedFormatOptions.supportedLanguages.forEach { lang ->
                            FilterChip(
                                selected = draft.language.equals(lang.code, true),
                                onClick = {
                                    draft = draft.copy(language = lang.code)
                                    vm.saveSettings(draft)
                                },
                                label = { Text(lang.nativeName) }
                            )
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("SettingsSaveHistoryCheck"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = draft.saveDownloadHistory,
                            onCheckedChange = { draft = draft.copy(saveDownloadHistory = it) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("SettingsAutoUpdateCheck"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = draft.autoCheckUpdates,
                            onCheckedChange = { draft = draft.copy(autoCheckUpdates = it) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("SettingsAutoUpdateYtCheck"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = draft.autoUpdateYtDlp,
                            onCheckedChange = { draft = draft.copy(autoUpdateYtDlp = it) }
                        )
                    }

                    Button(onClick = { vm.saveSettings(draft) }, modifier = Modifier.fillMaxWidth()) {
                        Text(t("BtnSaveSettings"))
                    }
                    OutlinedButton(onClick = { vm.resetSettings() }, modifier = Modifier.fillMaxWidth()) {
                        Text(t("BtnResetSettings"))
                    }
                }
            }

            1 -> {
                // TAB 2: DOWNLOADS (Audio/Video defaults, Output Naming, Resume Incomplete)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(t("SettingsAudioFmtLabel"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupportedFormatOptions.audioFormatNames.forEach { fmt ->
                            FilterChip(
                                selected = draft.defaultAudioFormat.equals(fmt, true),
                                onClick = { draft = draft.copy(defaultAudioFormat = fmt) },
                                label = { Text(fmt) }
                            )
                        }
                    }

                    Text(t("SettingsAudioQualityLabel"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupportedFormatOptions.audioBitrates.forEach { br ->
                            FilterChip(
                                selected = draft.defaultAudioQuality == br,
                                onClick = { draft = draft.copy(defaultAudioQuality = br) },
                                label = { Text("$br kbps") }
                            )
                        }
                    }

                    HorizontalDivider()
                    Text(t("SettingsVideoFmtLabel"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupportedFormatOptions.videoFormats.forEach { fmt ->
                            FilterChip(
                                selected = draft.defaultVideoFormat.equals(fmt.id, true),
                                onClick = { draft = draft.copy(defaultVideoFormat = fmt.id) },
                                label = { Text(fmt.id.uppercase()) }
                            )
                        }
                    }

                    Text(t("SettingsVideoResLabel"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SupportedFormatOptions.videoResolutions.forEach { r ->
                            FilterChip(
                                selected = draft.defaultVideoResolution.equals(r.id, true),
                                onClick = { draft = draft.copy(defaultVideoResolution = r.id) },
                                label = { Text(r.id) }
                            )
                        }
                    }

                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("OptResumeIncomplete"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = draft.resumeIncompleteDownloads,
                            onCheckedChange = { draft = draft.copy(resumeIncompleteDownloads = it) }
                        )
                    }

                    Button(onClick = { vm.saveSettings(draft) }, modifier = Modifier.fillMaxWidth()) {
                        Text(t("BtnSaveSettings"))
                    }
                }
            }

            2 -> {
                // TAB 3: PLAYER (Stop Playback on Back, Volume/Speed defaults)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(t("PlayerStopOnBack"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.stopPlaybackOnBack,
                            onCheckedChange = { draft = draft.copy(stopPlaybackOnBack = it) }
                        )
                    }
                    OutlinedButton(onClick = { vm.setPlayerVolume(50) }, modifier = Modifier.fillMaxWidth()) {
                        Text(t("PlayerResetVolume50"))
                    }
                    OutlinedButton(onClick = { vm.setPlayerSpeed(1.0f) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${t("PlayerSpeedLabel")} 1.0x")
                    }
                    Button(onClick = { vm.saveSettings(draft) }, modifier = Modifier.fillMaxWidth()) {
                        Text(t("BtnSaveSettings"))
                    }
                }
            }

            3 -> UpdatesContent(vm, t, onJumpToWhatsNew = { selectedSettingsTab = 4 })
            4 -> ChangelogContent(vm, t)
        }
    }
}

@Composable
private fun UpdatesContent(
    vm: MainViewModel,
    t: (String) -> String,
    onJumpToWhatsNew: (() -> Unit)? = null
) {
    val info by vm.updateInfo.collectAsState()
    val checking by vm.isCheckingUpdate.collectAsState()
    val ytDlpVer by vm.ytDlpVersion.collectAsState()
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val windowsLatestUrl = "https://github.com/daretadija-code/Dare-Media-Downloader/releases/latest"
    val androidLatestUrl = "https://github.com/daretadija-code/Dare-Media-Downloader-Android/releases/latest"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${t("UpdatesCurrentVersion")}: ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold)
                Text("${t("UpdatesLatestVersion")}: ${info.latestVersion}")
                Text("yt-dlp: $ytDlpVer")
                Text(info.message, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (checking) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        Button(
            onClick = { vm.checkForAppUpdates() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(t("BtnCheckUpdates"))
        }

        if (info.isUpdateAvailable && info.apkDownloadUrl.isNotBlank()) {
            FilledTonalButton(
                onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkDownloadUrl)))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("${t("BtnDownloadNewApk")} (${info.latestVersion})")
            }
        }

        FilledTonalButton(
            onClick = { vm.updateYtDlpComponent() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(t("BtnUpdateYtDlp"))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val diag = "Dare Media Downloader ${BuildConfig.VERSION_NAME} (Android)\nyt-dlp: $ytDlpVer\nLatest: ${info.latestVersion}"
                    clipboard.setText(AnnotatedString(diag))
                    vm.showStatus(t("StatusInfoCopied"))
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("BtnCopyVersionInfo"))
            }
            OutlinedButton(
                onClick = {
                    if (onJumpToWhatsNew != null) onJumpToWhatsNew()
                    else vm.openMoreSection(MoreSection.CHANGELOG)
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(t("TabChangelog"))
            }
        }

        // Direct Official Download Links for BOTH Windows & Android (Dare World Radio pattern)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("UpdateDirectLinksHeading"), fontWeight = FontWeight.Bold)
                FilledTonalButton(
                    onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(androidLatestUrl))) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(t("UpdateBtnDirectAndroid"))
                }
                OutlinedButton(
                    onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(windowsLatestUrl))) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(t("UpdateBtnDirectWindows"))
                }
            }
        }

        if (info.releaseNotes.isNotBlank()) {
            Text(t("UpdatesNotesHeader"), fontWeight = FontWeight.Bold)
            Text(info.releaseNotes, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChangelogContent(vm: MainViewModel, t: (String) -> String) {
    val entries by vm.changelog.collectAsState()
    val note by vm.changelogNote.collectAsState()
    val clipboard = LocalClipboardManager.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedVersion by remember(entries) { mutableStateOf(entries.firstOrNull()?.version ?: "") }

    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) entries
        else entries.filter {
            it.title.contains(q, true) || it.version.contains(q, true) || it.body.contains(q, true)
        }
    }
    val activeEntry = filteredEntries.firstOrNull { it.version == selectedVersion } ?: filteredEntries.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(note, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { vm.loadChangelog() }) {
                Text(t("BtnRefreshChangelog"))
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(t("FavoritesFilterLabel").replace("_", "")) }
        )

        // Version selector chips: Current version first, then previous versions
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            filteredEntries.forEach { e ->
                FilterChip(
                    selected = activeEntry?.version == e.version,
                    onClick = { selectedVersion = e.version },
                    label = { Text(if (e.isLatest) "v${e.version} ★" else "v${e.version}") }
                )
            }
        }

        // Copy Current Version / Copy All Versions buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    activeEntry?.let { e ->
                        val cleanBody = GitHubService.sanitizeReleaseNotesBody(e.body)
                        clipboard.setText(AnnotatedString("${e.title} (${e.tagName})\n\n$cleanBody"))
                        vm.showStatus(t("WhatsNewCopiedCurrent"))
                    }
                },
                enabled = activeEntry != null,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 3.dp))
                Text(t("WhatsNewBtnCopyCurrent"))
            }
            Button(
                onClick = {
                    val fullText = buildString {
                        appendLine("Dare Media Downloader — What's New")
                        appendLine("====================================")
                        entries.forEach { e ->
                            val cleanBody = GitHubService.sanitizeReleaseNotesBody(e.body)
                            appendLine()
                            appendLine("${e.title} (${e.tagName})")
                            if (e.publishedAt.isNotBlank()) appendLine(e.publishedAt)
                            appendLine(cleanBody)
                            appendLine("------------------------------------")
                        }
                    }.trim()
                    if (fullText.isNotBlank()) {
                        clipboard.setText(AnnotatedString(fullText))
                        vm.showStatus(t("WhatsNewCopiedAll"))
                    }
                },
                enabled = entries.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 3.dp))
                Text(t("WhatsNewBtnCopyAll"))
            }
        }

        // Strictly shows ONLY the sanitized release changes of the selected version
        activeEntry?.let { e ->
            val cleanBody = remember(e.body) { GitHubService.sanitizeReleaseNotesBody(e.body) }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = e.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (e.publishedAt.isNotBlank()) {
                        Text(e.publishedAt, style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider()
                    Text(cleanBody, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StatsContent(vm: MainViewModel, t: (String) -> String) {
    val stats by vm.stats.collectAsState()
    val ctx = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${t("StatsApkLabel")}: ${stats.apkDownloads}", fontWeight = FontWeight.Bold)
                Text("${t("StatsTotalLabel")}: ${stats.totalDownloads}")
                Text("${t("StatsLatestLabel")}: ${stats.latestReleaseTag} (${stats.statusNote})", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.refreshStats() }, modifier = Modifier.weight(1f)) {
                Text(t("StatsRefreshBtn"))
            }
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubService.REPO_HTML_URL))) },
                modifier = Modifier.weight(1f)
            ) {
                Text("GitHub")
            }
        }
        stats.assets.forEach { asset ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(asset.assetName, fontWeight = FontWeight.SemiBold)
                    Text("${asset.releaseTag} • ${asset.packageType} • ${asset.downloadCount} preuzimanja", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text(t("StatsDisclaimer"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AboutContent(t: (String) -> String, onShowLicenseDialog: () -> Unit) {
    val ctx = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. App Overview Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${t("AppTitle")} (Android)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(t("AboutAndroidPlatform"))
                Text(t("HelpLicenseInfo"))
            }
        }

        // 2. Author Information Card (moved cleanly into About)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = t("AboutAuthorSectionTitle"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(t("HelpAuthorInfo"))
                Text(t("HelpAuthorBio"), style = MaterialTheme.typography.bodySmall)
            }
        }

        // 3. Privacy Notice Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = t("AboutPrivacyTitle"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(t("AboutPrivacyBody"), style = MaterialTheme.typography.bodySmall)
            }
        }

        // 4. Supported Sources & Multi-Engine Architecture Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = t("SupportedSourcesEnginesHeader"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                MediaSourceDetector.getSupportedSourcesSummary().forEach { cat ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${cat.category} (${cat.engine})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        Text(cat.platforms, style = MaterialTheme.typography.bodySmall)
                        Text(cat.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 5. Accessibility Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = t("AboutTalkBackTitle"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(t("AboutTalkBackBody"), style = MaterialTheme.typography.bodySmall)
            }
        }

        Button(onClick = onShowLicenseDialog, modifier = Modifier.fillMaxWidth()) {
            Text(t("BtnOpenLicense"))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubService.REPO_HTML_URL))) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Android GitHub")
            }
            OutlinedButton(
                onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubService.WINDOWS_REPO_HTML_URL))) },
                modifier = Modifier.weight(1f)
            ) {
                Text("Windows GitHub")
            }
        }
        OutlinedButton(
            onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubService.AUTHOR_TELEGRAM))) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Telegram: @Dare988")
        }
    }
}

@Composable
fun LicenseDialog(
    licenseText: String,
    t: (String) -> String,
    mustAccept: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!mustAccept) onDismiss() },
        title = { Text(t("LicenseHeader")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(licenseText, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text("I Agree")
            }
        },
        dismissButton = {
            if (!mustAccept) {
                TextButton(onClick = onDismiss) {
                    Text(t("BtnClose"))
                }
            }
        }
    )
}
