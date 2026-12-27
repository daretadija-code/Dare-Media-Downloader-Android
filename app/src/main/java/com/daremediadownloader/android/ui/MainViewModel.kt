// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.daremediadownloader.android.BuildConfig
import com.daremediadownloader.android.DareMediaDownloaderApp
import com.daremediadownloader.android.model.AppSettings
import com.daremediadownloader.android.model.ChangelogEntry
import com.daremediadownloader.android.model.DownloadItem
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.FavoriteItem
import com.daremediadownloader.android.model.GitHubStatsInfo
import com.daremediadownloader.android.model.HistoryItem
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.SearchScope
import com.daremediadownloader.android.model.UpdateInfo
import com.daremediadownloader.android.service.DownloadEngineType
import com.daremediadownloader.android.service.DownloadForegroundService
import com.daremediadownloader.android.service.MediaContentPreview
import com.daremediadownloader.android.service.MediaSourceDetector
import com.daremediadownloader.android.service.SourceDetectionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab { HOME, SEARCH, DOWNLOADS, PLAYER, MORE }
enum class MoreSection { MENU, FAVORITES, HISTORY, SETTINGS, UPDATES, CHANGELOG, STATS, ABOUT }
enum class DownloadsSubTab { QUEUE, DIRECT_URL, PLAYLISTS }

data class PlayerUiState(
    val title: String = "",
    val source: String = "",
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val isMuted: Boolean = false,
    val volumePercent: Int = AppSettings.DEFAULT_PLAYER_VOLUME,
    val playbackSpeed: Float = 1.0f,
    val showVideoSurface: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DareMediaDownloaderApp
    val localization = app.localization
    private val db = app.database
    private val settingsRepo = app.settingsRepository
    private val engine = app.ytDlpEngine
    private val multiSource = app.multiSourceEngine
    private val github = app.gitHubService

    private val _selectedTab = MutableStateFlow(MainTab.HOME)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _tabBackStack = MutableStateFlow<List<MainTab>>(emptyList())
    val canNavigateBack: Boolean
        get() = _actionSheetItem.value != null ||
            (_selectedTab.value == MainTab.MORE && _moreSection.value != MoreSection.MENU) ||
            _tabBackStack.value.isNotEmpty() ||
            _selectedTab.value != MainTab.HOME

    private val _moreSection = MutableStateFlow(MoreSection.MENU)
    val moreSection: StateFlow<MoreSection> = _moreSection.asStateFlow()

    private val _downloadsSubTab = MutableStateFlow(DownloadsSubTab.QUEUE)
    val downloadsSubTab: StateFlow<DownloadsSubTab> = _downloadsSubTab.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    private val _statusBanner = MutableStateFlow("")
    val statusBanner: StateFlow<String> = _statusBanner.asStateFlow()

    // Engine status
    private val _ytDlpVersion = MutableStateFlow("...")
    val ytDlpVersion: StateFlow<String> = _ytDlpVersion.asStateFlow()

    private val _engineReady = MutableStateFlow(false)
    val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

    private val _ffmpegReady = MutableStateFlow(false)
    val ffmpegReady: StateFlow<Boolean> = _ffmpegReady.asStateFlow()

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchScope = MutableStateFlow(SearchScope.YOUTUBE_VIDEOS_AND_PLAYLISTS)
    val searchScope: StateFlow<SearchScope> = _searchScope.asStateFlow()

    private val _searchLimit = MutableStateFlow(15)
    val searchLimit: StateFlow<Int> = _searchLimit.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaSearchResult>>(emptyList())
    val searchResults: StateFlow<List<MediaSearchResult>> = _searchResults.asStateFlow()

    // Playlists
    private val _playlistInput = MutableStateFlow("")
    val playlistInput: StateFlow<String> = _playlistInput.asStateFlow()

    private val _isLoadingPlaylist = MutableStateFlow(false)
    val isLoadingPlaylist: StateFlow<Boolean> = _isLoadingPlaylist.asStateFlow()

    private val _playlistItems = MutableStateFlow<List<MediaSearchResult>>(emptyList())
    val playlistItems: StateFlow<List<MediaSearchResult>> = _playlistItems.asStateFlow()

    // Direct URL input & v5.0 Multi-Source Preview
    private val _directUrlInput = MutableStateFlow("")
    val directUrlInput: StateFlow<String> = _directUrlInput.asStateFlow()

    private val _detectedSource = MutableStateFlow(MediaSourceDetector.detect(null))
    val detectedSource: StateFlow<SourceDetectionResult> = _detectedSource.asStateFlow()

    private val _inspectedItem = MutableStateFlow<MediaSearchResult?>(null)
    val inspectedItem: StateFlow<MediaSearchResult?> = _inspectedItem.asStateFlow()

    private val _contentPreview = MutableStateFlow<MediaContentPreview?>(null)
    val contentPreview: StateFlow<MediaContentPreview?> = _contentPreview.asStateFlow()

    private val _isInspectingPreview = MutableStateFlow(false)
    val isInspectingPreview: StateFlow<Boolean> = _isInspectingPreview.asStateFlow()

    // Downloads
    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()
    private val downloadJobs = mutableMapOf<String, Job>()
    private var downloadSemaphore = Semaphore(2)

    // Favorites & History
    private val _favorites = MutableStateFlow<List<FavoriteItem>>(emptyList())
    val favorites: StateFlow<List<FavoriteItem>> = _favorites.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryItem>>(emptyList())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    // Updates, Changelog, Stats
    private val _updateInfo = MutableStateFlow(
        UpdateInfo(
            currentVersion = BuildConfig.VERSION_NAME,
            latestVersion = BuildConfig.VERSION_NAME,
            message = "Dare Media Downloader ${BuildConfig.VERSION_NAME}"
        )
    )
    val updateInfo: StateFlow<UpdateInfo> = _updateInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _changelog = MutableStateFlow<List<ChangelogEntry>>(emptyList())
    val changelog: StateFlow<List<ChangelogEntry>> = _changelog.asStateFlow()

    private val _changelogNote = MutableStateFlow("")
    val changelogNote: StateFlow<String> = _changelogNote.asStateFlow()

    private val _stats = MutableStateFlow(GitHubStatsInfo())
    val stats: StateFlow<GitHubStatsInfo> = _stats.asStateFlow()

    // Selected item for 4.2 action sheet
    private val _actionSheetItem = MutableStateFlow<MediaSearchResult?>(null)
    val actionSheetItem: StateFlow<MediaSearchResult?> = _actionSheetItem.asStateFlow()

    // Player (Media3 ExoPlayer)
    val exoPlayer: ExoPlayer = ExoPlayer.Builder(application).build()
    private val _playerState = MutableStateFlow(PlayerUiState())
    val playerState: StateFlow<PlayerUiState> = _playerState.asStateFlow()

    init {
        exoPlayer.volume = AppSettings.DEFAULT_PLAYER_VOLUME / 100f
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playerState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _playerState.update {
                    it.copy(
                        isLoading = playbackState == Player.STATE_BUFFERING,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _playerState.update {
                    it.copy(
                        isLoading = false,
                        isPlaying = false,
                        errorMessage = error.message ?: localization.get("PlayerError")
                    )
                }
            }
        })

        viewModelScope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying || exoPlayer.playbackState == Player.STATE_READY) {
                    _playerState.update {
                        it.copy(
                            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                            durationMs = exoPlayer.duration.coerceAtLeast(0L)
                        )
                    }
                }
                delay(500)
            }
        }

        viewModelScope.launch {
            settingsRepo.settingsFlow.collectLatest { loaded ->
                _settings.value = loaded
                _settingsLoaded.value = true
                localization.setLanguage(loaded.language)
                downloadSemaphore = Semaphore(loaded.maxConcurrentDownloads.coerceIn(1, 4))
                if (!_playerState.value.isMuted) {
                    exoPlayer.volume = loaded.playerVolume / 100f
                }
                _playerState.update { it.copy(volumePercent = loaded.playerVolume) }
            }
        }

        refreshFavorites()
        refreshHistory()
        initializeEngine()
        loadChangelog()
    }

    private fun initializeEngine() {
        viewModelScope.launch {
            val ok = engine.ensureInitialized()
            _engineReady.value = ok
            _ffmpegReady.value = engine.isFfmpegReady
            _ytDlpVersion.value = if (ok) engine.getVersion() else "N/A"
        }
    }

    fun selectTab(tab: MainTab, pushHistory: Boolean = true) {
        val current = _selectedTab.value
        if (pushHistory && current != tab) {
            _tabBackStack.update { stack -> (stack + current).takeLast(12) }
        }
        _selectedTab.value = tab
        if (tab != MainTab.MORE) {
            _moreSection.value = MoreSection.MENU
        }
    }

    /**
     * Handles hardware/gesture Back press cleanly without ever closing the app unexpectedly
     * when returning from Player or sub-screens.
     */
    fun navigateBack(): Boolean {
        if (_actionSheetItem.value != null) {
            _actionSheetItem.value = null
            return true
        }
        if (_selectedTab.value == MainTab.MORE && _moreSection.value != MoreSection.MENU) {
            _moreSection.value = MoreSection.MENU
            return true
        }
        if (_selectedTab.value == MainTab.PLAYER && _settings.value.stopPlaybackOnBack) {
            stopPlayback()
        }
        val stack = _tabBackStack.value
        if (stack.isNotEmpty()) {
            val prev = stack.last()
            _tabBackStack.value = stack.dropLast(1)
            _selectedTab.value = prev
            return true
        }
        if (_selectedTab.value != MainTab.HOME) {
            _selectedTab.value = MainTab.HOME
            return true
        }
        return false
    }

    fun openMoreSection(section: MoreSection) {
        _selectedTab.value = MainTab.MORE
        _moreSection.value = section
        when (section) {
            MoreSection.FAVORITES -> refreshFavorites()
            MoreSection.HISTORY -> refreshHistory()
            MoreSection.UPDATES -> checkForAppUpdates()
            MoreSection.CHANGELOG -> loadChangelog()
            MoreSection.STATS -> refreshStats()
            else -> Unit
        }
    }

    fun selectDownloadsSubTab(sub: DownloadsSubTab) {
        _downloadsSubTab.value = sub
    }

    fun showStatus(message: String) {
        _statusBanner.value = message
    }

    fun clearStatus() {
        _statusBanner.value = ""
    }

    fun handleSharedUrl(sharedText: String) {
        val urlMatch = Regex("""https?://\S+""").find(sharedText)?.value ?: sharedText.trim()
        if (urlMatch.isNotBlank()) {
            _directUrlInput.value = urlMatch
            _searchQuery.value = urlMatch
            _selectedTab.value = MainTab.DOWNLOADS
            _downloadsSubTab.value = DownloadsSubTab.DIRECT_URL
            inspectDirectUrl(urlMatch)
        }
    }

    // --- License ---

    fun acceptLicense() {
        viewModelScope.launch {
            settingsRepo.setLicenseAccepted(true)
        }
    }

    fun loadLicenseText(): String = runCatching {
        app.assets.open("LICENSE").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrDefault("GNU General Public License v3.0 only (GPL-3.0-only)\nCopyright © 2026 Darko Tadić")

    // --- Search ---

    fun updateSearchQuery(q: String) { _searchQuery.value = q }
    fun updateSearchScope(scope: SearchScope) { _searchScope.value = scope }
    fun updateSearchLimit(limit: Int) { _searchLimit.value = limit.coerceIn(10, 500) }

    fun performSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchQuery.value).trim()
        if (q.isEmpty()) return
        _searchQuery.value = q
        _selectedTab.value = MainTab.SEARCH
        viewModelScope.launch {
            _isSearching.value = true
            val res = engine.search(q, _searchScope.value, _searchLimit.value)
            _isSearching.value = false
            res.onSuccess { list ->
                _searchResults.value = list
                showStatus("${list.size} rezultata za \"$q\"")
            }.onFailure { err ->
                showStatus("Greška pretrage: ${err.message ?: "nepoznata greška"}")
            }
        }
    }

    // --- Direct URL, Automatic Source Detection & Pre-Download Preview ---

    fun updateDirectUrl(url: String) {
        _directUrlInput.value = url
        val det = MediaSourceDetector.detect(url)
        _detectedSource.value = det
        if (_contentPreview.value?.source?.normalizedUrl != det.normalizedUrl) {
            _contentPreview.value = if (det.engine == DownloadEngineType.UNSUPPORTED_DRM) {
                MediaContentPreview(
                    source = det,
                    title = det.platformName,
                    contentType = "DRM Protected",
                    warningMessage = det.note
                )
            } else {
                null
            }
            _inspectedItem.value = null
        }
    }

    fun inspectDirectUrl(urlOverride: String? = null) {
        val u = (urlOverride ?: _directUrlInput.value).trim()
        if (u.isEmpty()) return
        if (urlOverride != null) updateDirectUrl(u)
        val det = MediaSourceDetector.detect(u)
        _detectedSource.value = det
        if (det.engine == DownloadEngineType.INVALID) {
            showStatus(localization.get("ErrorInvalidUrl"))
            return
        }
        viewModelScope.launch {
            _isInspectingPreview.value = true
            showStatus("${localization.get("StatusInspecting")} (${det.platformName})")
            val preview = multiSource.inspectContentPreview(u)
            _isInspectingPreview.value = false
            _contentPreview.value = preview
            if (preview.isSupported) {
                _inspectedItem.value = MediaSearchResult(
                    title = preview.title,
                    author = preview.author,
                    durationDisplay = preview.durationDisplay,
                    contentType = preview.contentType,
                    isPlaylist = preview.isCollection,
                    playlistItemCount = preview.itemCount.takeIf { it > 0 },
                    thumbnailUrl = preview.thumbnailUrl,
                    source = preview.source.platformName,
                    url = preview.source.normalizedUrl,
                    fileSizeEstimate = preview.fileSizeDisplay
                )
            }
            showStatus(preview.accessibleSummary)
        }
    }

    fun updatePlaylistInput(input: String) { _playlistInput.value = input }

    fun openPlaylist(urlOrQuery: String) {
        _playlistInput.value = urlOrQuery
        _selectedTab.value = MainTab.DOWNLOADS
        _downloadsSubTab.value = DownloadsSubTab.PLAYLISTS
        loadPlaylist(urlOrQuery)
    }

    fun loadPlaylist(inputOverride: String? = null) {
        val raw = (inputOverride ?: _playlistInput.value).trim()
        if (raw.isEmpty()) return
        viewModelScope.launch {
            _isLoadingPlaylist.value = true
            val res = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                engine.loadPlaylistItems(raw, maxItems = 100)
            } else {
                engine.search(raw, SearchScope.YOUTUBE_PLAYLISTS_ONLY, maxResults = 20)
            }
            _isLoadingPlaylist.value = false
            res.onSuccess { list ->
                _playlistItems.value = list
                showStatus("Učitano stavki plejliste: ${list.size}")
            }.onFailure { err ->
                showStatus("Greška učitavanja plejliste: ${err.message}")
            }
        }
    }

    // --- Action Sheet (Windows 4.2 Context Menu equivalent) ---

    fun openActionSheet(item: MediaSearchResult) {
        _actionSheetItem.value = item
    }

    fun dismissActionSheet() {
        _actionSheetItem.value = null
    }

    // --- Downloads ---

    fun enqueueDownload(
        title: String,
        url: String,
        kind: MediaDownloadKind,
        format: String,
        quality: String,
        isPlaylist: Boolean = false
    ) {
        if (url.isBlank()) return
        val det = MediaSourceDetector.detect(url)
        if (det.engine == DownloadEngineType.UNSUPPORTED_DRM) {
            showStatus(det.note)
            return
        }
        val item = DownloadItem(
            title = title.ifBlank { url },
            url = url.trim(),
            kind = kind,
            format = format.lowercase(),
            quality = quality,
            isPlaylist = isPlaylist,
            status = DownloadStatus.QUEUED
        )
        // Append at end so TalkBack focus on existing items NEVER shifts or jumps to top!
        _downloads.update { it + item }
        showStatus("${localization.get("StatusDownloadStarted")}: ${item.title} (${det.platformName} • ${item.format.uppercase()})")
        startDownloadJob(item)
    }

    private fun startDownloadJob(item: DownloadItem) {
        val job = viewModelScope.launch {
            downloadSemaphore.withPermit {
                val appNotifTitle = "Dare Media Downloader ${BuildConfig.VERSION_NAME}"
                DownloadForegroundService.startOrUpdate(
                    app,
                    appNotifTitle,
                    "${item.title} (${item.format.uppercase()})",
                    0
                )
                val onProgressUpdate: (DownloadItem) -> Unit = { updated ->
                    updateDownloadInList(updated)
                    if (updated.status == DownloadStatus.DOWNLOADING || updated.status == DownloadStatus.CONVERTING) {
                        val label = if (updated.status == DownloadStatus.CONVERTING) {
                            "Converting (${updated.format.uppercase()}): ${updated.title}"
                        } else {
                            "${updated.progressPercent.toInt()}% • ${updated.title}"
                        }
                        DownloadForegroundService.startOrUpdate(
                            app,
                            appNotifTitle,
                            label,
                            updated.progressPercent.toInt().coerceIn(0, 100)
                        )
                    }
                }

                // Preserve existing YouTube engine completely untouched; route non-YouTube URLs to dedicated engines
                val detected = MediaSourceDetector.detect(item.url)
                val finalItem = if (detected.engine == DownloadEngineType.YOUTUBE_EXISTING) {
                    engine.executeDownload(item, onProgressUpdate)
                } else {
                    multiSource.executeNonYouTubeDownload(item, detected, onProgressUpdate)
                }
                updateDownloadInList(finalItem)
                if (finalItem.status == DownloadStatus.COMPLETED && _settings.value.saveDownloadHistory) {
                    withContext(Dispatchers.IO) {
                        db.addHistory(
                            HistoryItem(
                                title = finalItem.title,
                                url = finalItem.url,
                                kind = finalItem.kind,
                                format = finalItem.format.uppercase(),
                                quality = finalItem.quality,
                                filePath = finalItem.outputPath,
                                fileSize = finalItem.fileSize
                            )
                        )
                    }
                    refreshHistory()
                }
                if (_downloads.value.none { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.CONVERTING || it.status == DownloadStatus.QUEUED }) {
                    DownloadForegroundService.stop(app)
                }
            }
        }
        downloadJobs[item.id] = job
    }

    private fun updateDownloadInList(updated: DownloadItem) {
        _downloads.update { list ->
            list.map { if (it.id == updated.id) updated else it }
        }
    }

    fun cancelDownload(id: String) {
        engine.cancelDownload(id)
        downloadJobs[id]?.cancel()
        downloadJobs.remove(id)
        _downloads.update { list ->
            list.map { if (it.id == id) it.copy(status = DownloadStatus.CANCELLED) else it }
        }
        if (_downloads.value.none { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.CONVERTING }) {
            DownloadForegroundService.stop(app)
        }
    }

    fun retryDownload(item: DownloadItem) {
        val reset = item.copy(status = DownloadStatus.QUEUED, progressPercent = 0.0, errorMessage = "", speed = "-", eta = "-")
        updateDownloadInList(reset)
        startDownloadJob(reset)
    }

    fun retryAllFailed() {
        _downloads.value
            .filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }
            .forEach { retryDownload(it) }
    }

    fun clearCompletedDownloads() {
        _downloads.update { list ->
            list.filterNot { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.CANCELLED }
        }
    }

    fun clearFailedDownloads() {
        _downloads.update { list ->
            list.filterNot { it.status == DownloadStatus.FAILED }
        }
    }

    // --- Built-in Media3 Player (Default 50% volume, persisted, speed & back-safe) ---

    fun playMediaItem(title: String, urlOrPath: String, audioOnly: Boolean = false) {
        // Push current tab onto backstack so pressing Back returns cleanly instead of closing the app!
        selectTab(MainTab.PLAYER, pushHistory = true)
        _playerState.update {
            it.copy(title = title, source = urlOrPath, isLoading = true, errorMessage = "")
        }

        val isLocal = urlOrPath.startsWith("content://") ||
            urlOrPath.startsWith("file://") ||
            File(urlOrPath).exists()

        if (isLocal) {
            val uri = if (urlOrPath.startsWith("content://") || urlOrPath.startsWith("file://")) {
                Uri.parse(urlOrPath)
            } else {
                Uri.fromFile(File(urlOrPath))
            }
            startExoPlayback(uri)
            return
        }

        val detected = MediaSourceDetector.detect(urlOrPath)
        if (detected.engine == DownloadEngineType.UNSUPPORTED_DRM) {
            _playerState.update { it.copy(isLoading = false, errorMessage = detected.note) }
            showStatus(detected.note)
            return
        }
        if (detected.engine == DownloadEngineType.DIRECT_MEDIA_HTTP || detected.engine == DownloadEngineType.HLS_DASH_STREAM) {
            startExoPlayback(Uri.parse(detected.normalizedUrl))
            return
        }

        viewModelScope.launch {
            val resolved = engine.resolvePlayableStreamUrl(urlOrPath, audioOnly)
            resolved.onSuccess { streamUrl ->
                startExoPlayback(Uri.parse(streamUrl))
            }.onFailure { err ->
                _playerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: localization.get("PlayerError")
                    )
                }
            }
        }
    }

    private fun startExoPlayback(uri: Uri) {
        exoPlayer.stop()
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        val vol = if (_playerState.value.isMuted) 0f else (_settings.value.playerVolume / 100f)
        exoPlayer.volume = vol
        exoPlayer.playWhenReady = true
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun stopPlayback() {
        exoPlayer.stop()
        _playerState.update { it.copy(isPlaying = false, positionMs = 0L) }
    }

    fun seekRelative(deltaMs: Long) {
        val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
        exoPlayer.seekTo(target)
        _playerState.update { it.copy(positionMs = target) }
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
        _playerState.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun setPlayerVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        exoPlayer.volume = clamped / 100f
        _playerState.update { it.copy(volumePercent = clamped, isMuted = clamped == 0) }
        viewModelScope.launch {
            settingsRepo.setPlayerVolume(clamped)
        }
    }

    fun toggleMute() {
        val nowMuted = !_playerState.value.isMuted
        exoPlayer.volume = if (nowMuted) 0f else (_playerState.value.volumePercent / 100f)
        _playerState.update { it.copy(isMuted = nowMuted) }
    }

    fun setPlayerSpeed(speed: Float) {
        val clamped = (Math.round(speed.coerceIn(0.5f, 2.0f) * 10f) / 10f)
        exoPlayer.setPlaybackSpeed(clamped)
        _playerState.update { it.copy(playbackSpeed = clamped) }
        viewModelScope.launch { settingsRepo.setPlayerSpeed(clamped) }
    }

    fun toggleVideoSurface() {
        _playerState.update { it.copy(showVideoSurface = !it.showVideoSurface) }
    }

    fun exportDatabaseBackupJson(): String = db.exportBackupJson()

    fun importDatabaseBackupJson(json: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching { db.importBackupJson(json) }.getOrDefault(0)
            _favorites.value = db.getFavorites()
            withContext(Dispatchers.Main) {
                showStatus(localization.get("StatusBackupRestored").replace("{0}", count.toString()).replace("{1}", "0"))
            }
        }
    }

    // --- Favorites ---

    fun refreshFavorites(filter: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            _favorites.value = db.getFavorites(filter)
        }
    }

    fun toggleFavorite(item: MediaSearchResult) {
        viewModelScope.launch(Dispatchers.IO) {
            val exists = db.isFavorite(item.url)
            if (exists) {
                db.deleteFavoriteByUrl(item.url)
                withContext(Dispatchers.Main) { showStatus("${localization.get("FavRemoved")}: ${item.title}") }
            } else {
                db.upsertFavorite(
                    FavoriteItem(
                        title = item.title,
                        author = item.author,
                        durationDisplay = item.durationDisplay,
                        source = item.source,
                        url = item.url,
                        thumbnailUrl = item.thumbnailUrl,
                        isPlaylist = item.isPlaylist
                    )
                )
                withContext(Dispatchers.Main) { showStatus("${localization.get("FavAdded")}: ${item.title}") }
            }
            _favorites.value = db.getFavorites()
        }
    }

    fun removeFavorite(url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteFavoriteByUrl(url)
            _favorites.value = db.getFavorites()
        }
    }

    fun clearFavorites() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearFavorites()
            _favorites.value = emptyList()
        }
    }

    // --- History ---

    fun refreshHistory(filter: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            _history.value = db.getHistory(filter)
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteHistoryItem(id)
            _history.value = db.getHistory()
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearHistory()
            _history.value = emptyList()
        }
    }

    // --- Settings ---

    fun saveSettings(updated: AppSettings) {
        viewModelScope.launch {
            settingsRepo.saveSettings(updated)
            showStatus(localization.get("StatusSettingsSaved"))
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            settingsRepo.resetDefaults(keepLicense = true)
            showStatus(localization.get("StatusSettingsReset"))
        }
    }

    // --- Updates, yt-dlp self-update, Changelog, Stats ---

    fun checkForAppUpdates() {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateInfo.value = github.checkForUpdates()
            _isCheckingUpdate.value = false
        }
    }

    fun updateYtDlpComponent() {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            val (ok, msg) = engine.updateYtDlp()
            _ytDlpVersion.value = engine.getVersion()
            _isCheckingUpdate.value = false
            showStatus(if (ok) "yt-dlp ažuriran: $msg" else "Greška ažuriranja yt-dlp: $msg")
        }
    }

    fun loadChangelog() {
        viewModelScope.launch {
            val (entries, note) = github.fetchChangelog()
            _changelog.value = entries
            _changelogNote.value = note
        }
    }

    fun refreshStats() {
        viewModelScope.launch {
            _stats.value = github.fetchStats()
        }
    }

    override fun onCleared() {
        super.onCleared()
        exoPlayer.release()
    }
}
