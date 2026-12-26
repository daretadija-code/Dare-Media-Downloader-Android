// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.core.content.ContextCompat
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.ui.MainTab
import com.daremediadownloader.android.ui.MainViewModel
import com.daremediadownloader.android.ui.components.MediaActionSheet
import com.daremediadownloader.android.ui.screens.DownloadsScreen
import com.daremediadownloader.android.ui.screens.HomeScreen
import com.daremediadownloader.android.ui.screens.LicenseDialog
import com.daremediadownloader.android.ui.screens.MoreScreen
import com.daremediadownloader.android.ui.screens.PlayerScreen
import com.daremediadownloader.android.ui.screens.SearchScreen
import com.daremediadownloader.android.ui.theme.DareMediaDownloaderTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional notification permission */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        setContent {
            DareMediaDownloaderTheme {
                DareMediaDownloaderRoot(
                    vm = viewModel,
                    onLicenseAccepted = { requestOptionalPermissions() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.handleSharedUrl(sharedText)
            }
        }
    }

    private fun requestOptionalPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DareMediaDownloaderRoot(
    vm: MainViewModel,
    onLicenseAccepted: () -> Unit = {}
) {
    val selectedTab by vm.selectedTab.collectAsState()
    val strings by vm.localization.strings.collectAsState()
    val settings by vm.settings.collectAsState()
    val settingsLoaded by vm.settingsLoaded.collectAsState()
    val statusBanner by vm.statusBanner.collectAsState()
    val actionSheetItem by vm.actionSheetItem.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    var showLicenseManually by remember { mutableStateOf(false) }

    val t: (String) -> String = remember(strings) {
        { key -> vm.localization.get(key) }
    }

    // CRITICAL FIX: Handle hardware/gesture Back cleanly so pressing Back from Player (or any tab/sheet)
    // returns to the previous screen instead of closing the application!
    val moreSection by vm.moreSection.collectAsState()
    BackHandler(enabled = actionSheetItem != null || selectedTab != MainTab.HOME || moreSection != com.daremediadownloader.android.ui.MoreSection.MENU) {
        vm.navigateBack()
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner.isNotBlank()) {
            snackbarHostState.showSnackbar(statusBanner)
            vm.clearStatus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t("AppTitle")) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == MainTab.HOME,
                    onClick = { vm.selectTab(MainTab.HOME) },
                    icon = { Icon(Icons.Default.Home, contentDescription = t("NavHome")) },
                    label = { Text(t("NavHome")) }
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.SEARCH,
                    onClick = { vm.selectTab(MainTab.SEARCH) },
                    icon = { Icon(Icons.Default.Search, contentDescription = t("NavSearch")) },
                    label = { Text(t("NavSearch")) }
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.DOWNLOADS,
                    onClick = { vm.selectTab(MainTab.DOWNLOADS) },
                    icon = { Icon(Icons.Default.Download, contentDescription = t("NavDownloads")) },
                    label = { Text(t("NavDownloads")) }
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.PLAYER,
                    onClick = { vm.selectTab(MainTab.PLAYER) },
                    icon = { Icon(Icons.Default.PlayCircle, contentDescription = t("NavPlayer")) },
                    label = { Text(t("NavPlayer")) }
                )
                NavigationBarItem(
                    selected = selectedTab == MainTab.MORE,
                    onClick = { vm.selectTab(MainTab.MORE) },
                    icon = { Icon(Icons.Default.Menu, contentDescription = t("NavMore")) },
                    label = { Text(t("NavMore")) }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                MainTab.HOME -> HomeScreen(vm, t)
                MainTab.SEARCH -> SearchScreen(vm, t)
                MainTab.DOWNLOADS -> DownloadsScreen(vm, t)
                MainTab.PLAYER -> PlayerScreen(vm, t)
                MainTab.MORE -> MoreScreen(vm, t, onShowLicenseDialog = { showLicenseManually = true })
            }
        }
    }

    actionSheetItem?.let { item ->
        MediaActionSheet(
            item = item,
            defaultResolution = settings.defaultVideoResolution,
            t = t,
            onDismiss = { vm.dismissActionSheet() },
            onPlay = { vm.playMediaItem(item.title, item.url) },
            onDownloadAudio = { format, quality ->
                vm.enqueueDownload(
                    title = item.title,
                    url = item.url,
                    kind = MediaDownloadKind.AUDIO,
                    format = format,
                    quality = quality,
                    isPlaylist = item.isPlaylist
                )
            },
            onDownloadVideo = { format, resolution ->
                vm.enqueueDownload(
                    title = item.title,
                    url = item.url,
                    kind = MediaDownloadKind.VIDEO,
                    format = format,
                    quality = resolution,
                    isPlaylist = item.isPlaylist
                )
            },
            onOpenPlaylist = { vm.openPlaylist(item.url) },
            onToggleFavorite = { vm.toggleFavorite(item) },
            onCopyLink = {
                clipboard.setText(AnnotatedString(item.url))
                vm.showStatus(t("StatusLinkCopied"))
            }
        )
    }

    val mustAcceptLicense = settingsLoaded && !settings.licenseAccepted
    if (mustAcceptLicense || showLicenseManually) {
        val licenseText = remember { vm.loadLicenseText() }
        LicenseDialog(
            licenseText = licenseText,
            t = t,
            mustAccept = mustAcceptLicense,
            onAccept = {
                vm.acceptLicense()
                showLicenseManually = false
                onLicenseAccepted()
            },
            onDismiss = { showLicenseManually = false }
        )
    }
}
