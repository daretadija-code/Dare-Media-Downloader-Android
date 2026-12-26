// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.model

import java.util.UUID

enum class MediaDownloadKind { AUDIO, VIDEO }

enum class FormatCategory { NATIVE_AVAILABLE, CONVERTED_FFMPEG }

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    CONVERTING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    FAILED
}

enum class SearchScope(val displayLabelKey: String) {
    YOUTUBE_VIDEOS_AND_PLAYLISTS("ScopeYtBoth"),
    YOUTUBE_VIDEOS_ONLY("ScopeYtVideos"),
    YOUTUBE_PLAYLISTS_ONLY("ScopeYtPlaylists"),
    YOUTUBE_CHANNELS_ONLY("SearchMenuChannels"),
    SOUNDCLOUD("ScopeSoundCloud")
}

enum class UrlContentType {
    INVALID,
    YOUTUBE_VIDEO,
    YOUTUBE_SHORT,
    YOUTUBE_CLIP,
    YOUTUBE_PLAYLIST,
    YOUTUBE_CHANNEL,
    GENERIC_MEDIA
}

enum class OutputNameComposition(val locKey: String) {
    NO_NUMBERING("NamingNoNumbering"),
    NO_NUMBERING_SUBFOLDER("NamingNoNumberingSubfolder"),
    NUMBERED("NamingNumbered"),
    NUMBERED_SUBFOLDER("NamingNumberedSubfolder")
}

data class AudioFormatPreset(
    val id: String,
    val displayName: String,
    val format: String,
    val quality: String,
    val category: FormatCategory = FormatCategory.NATIVE_AVAILABLE,
    val shortLabel: String = ""
) {
    val label: String get() = shortLabel.ifBlank { displayName }
}

data class VideoFormatOption(
    val id: String,
    val displayName: String,
    val category: FormatCategory = FormatCategory.NATIVE_AVAILABLE,
    val shortLabel: String = ""
) {
    val label: String get() = shortLabel.ifBlank { displayName }
}

data class VideoResolutionOption(
    val id: String,
    val displayName: String,
    val maxHeight: Int?
)

data class LanguageOption(
    val code: String,
    val nativeName: String
)

object SupportedFormatOptions {
    val supportedLanguages: List<LanguageOption> = listOf(
        LanguageOption("en", "English"),
        LanguageOption("sr-Latn", "Srpski (latinica)"),
        LanguageOption("sr-Cyrl", "Српски (ћирилица)"),
        LanguageOption("hr", "Hrvatski"),
        LanguageOption("bs", "Bosanski"),
        LanguageOption("de", "Deutsch"),
        LanguageOption("fr", "Français"),
        LanguageOption("es", "Español"),
        LanguageOption("it", "Italiano"),
        LanguageOption("ru", "Русский"),
        LanguageOption("pt", "Português"),
        LanguageOption("pl", "Polski"),
        LanguageOption("tr", "Türkçe"),
        LanguageOption("nl", "Nederlands"),
        LanguageOption("uk", "Українська"),
        LanguageOption("cs", "Čeština"),
        LanguageOption("ro", "Română"),
        LanguageOption("bg", "Български"),
        LanguageOption("el", "Ελληνικά"),
        LanguageOption("hu", "Magyar")
    )

    /** 10 functional audio formats: 4 native/direct + 6 FFmpeg-converted (matching Windows 4.2). */
    val contextAudioFormats: List<AudioFormatPreset> = listOf(
        // Dostupni / izvorni (4)
        AudioFormatPreset("mp3-192", "MP3 – 192 kbps (Univerzalni)", "mp3", "192K", FormatCategory.NATIVE_AVAILABLE, "1. MP3 (192 kbps)"),
        AudioFormatPreset("m4a", "M4A – AAC izvorni audio", "m4a", "0", FormatCategory.NATIVE_AVAILABLE, "2. M4A (AAC izvorni)"),
        AudioFormatPreset("opus", "OPUS – Visoki kvalitet (izvorni)", "opus", "0", FormatCategory.NATIVE_AVAILABLE, "3. OPUS (izvorni)"),
        AudioFormatPreset("aac", "AAC – Napredni audio", "aac", "0", FormatCategory.NATIVE_AVAILABLE, "4. AAC (napredni)"),

        // Konvertovani putem FFmpeg (6)
        AudioFormatPreset("flac", "FLAC – Bez gubitka (FFmpeg)", "flac", "0", FormatCategory.CONVERTED_FFMPEG, "5. FLAC (FFmpeg)"),
        AudioFormatPreset("wav", "WAV – Nekomprimovani PCM (FFmpeg)", "wav", "0", FormatCategory.CONVERTED_FFMPEG, "6. WAV (FFmpeg)"),
        AudioFormatPreset("ogg", "OGG – Vorbis (FFmpeg)", "ogg", "0", FormatCategory.CONVERTED_FFMPEG, "7. OGG Vorbis (FFmpeg)"),
        AudioFormatPreset("wma", "WMA – Windows Media Audio (FFmpeg)", "wma", "192K", FormatCategory.CONVERTED_FFMPEG, "8. WMA (FFmpeg)"),
        AudioFormatPreset("aiff", "AIFF – Studijski PCM (FFmpeg)", "aiff", "0", FormatCategory.CONVERTED_FFMPEG, "9. AIFF (FFmpeg)"),
        AudioFormatPreset("ac3", "AC3 – Dolby Digital (FFmpeg)", "ac3", "192K", FormatCategory.CONVERTED_FFMPEG, "0. AC3 (FFmpeg)")
    )

    val nativeAudioFormats: List<AudioFormatPreset>
        get() = contextAudioFormats.filter { it.category == FormatCategory.NATIVE_AVAILABLE }

    val convertedAudioFormats: List<AudioFormatPreset>
        get() = contextAudioFormats.filter { it.category == FormatCategory.CONVERTED_FFMPEG }

    val audioPresets: List<AudioFormatPreset> = listOf(
        AudioFormatPreset("mp3-64", "MP3 – 64 kbps (Data Saver)", "mp3", "64K", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("mp3-128", "MP3 – 128 kbps", "mp3", "128K", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("mp3-192", "MP3 – 192 kbps (Recommended)", "mp3", "192K", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("mp3-256", "MP3 – 256 kbps", "mp3", "256K", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("mp3-320", "MP3 – 320 kbps (Highest MP3)", "mp3", "320K", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("m4a", "M4A – AAC", "m4a", "0", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("opus", "OPUS", "opus", "0", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("aac", "AAC", "aac", "0", FormatCategory.NATIVE_AVAILABLE),
        AudioFormatPreset("flac", "FLAC – Lossless (FFmpeg)", "flac", "0", FormatCategory.CONVERTED_FFMPEG),
        AudioFormatPreset("wav", "WAV – PCM (FFmpeg)", "wav", "0", FormatCategory.CONVERTED_FFMPEG),
        AudioFormatPreset("ogg", "OGG – Vorbis (FFmpeg)", "ogg", "0", FormatCategory.CONVERTED_FFMPEG),
        AudioFormatPreset("wma", "WMA (FFmpeg)", "wma", "192K", FormatCategory.CONVERTED_FFMPEG),
        AudioFormatPreset("aiff", "AIFF (FFmpeg)", "aiff", "0", FormatCategory.CONVERTED_FFMPEG),
        AudioFormatPreset("ac3", "AC3 (FFmpeg)", "ac3", "192K", FormatCategory.CONVERTED_FFMPEG)
    )

    val audioFormatNames: List<String> = listOf(
        "MP3", "M4A", "OPUS", "AAC", "FLAC", "WAV", "OGG", "WMA", "AIFF", "AC3"
    )

    val audioBitrates: List<String> = listOf("64", "128", "192", "256", "320")
    val searchLimits: List<Int> = listOf(10, 25, 50, 75, 100, 250, 500)
    val seekStepsSeconds: List<Int> = listOf(1, 5, 10, 15, 30, 60, 300, 600, 900)

    /** 10 functional video formats: 4 native/remux + 6 FFmpeg-converted (matching Windows 4.2). */
    val videoFormats: List<VideoFormatOption> = listOf(
        // Dostupni / izvorni (4)
        VideoFormatOption("mp4", "MP4 (Najšira kompatibilnost)", FormatCategory.NATIVE_AVAILABLE, "1. MP4 (univerzalni)"),
        VideoFormatOption("mkv", "MKV (Matroska – bez gubitka)", FormatCategory.NATIVE_AVAILABLE, "2. MKV (Matroska)"),
        VideoFormatOption("webm", "WEBM (Izvorni web video)", FormatCategory.NATIVE_AVAILABLE, "3. WEBM (izvorni)"),
        VideoFormatOption("mov", "MOV (QuickTime / Apple)", FormatCategory.NATIVE_AVAILABLE, "4. MOV (QuickTime)"),

        // Konvertovani putem FFmpeg (6)
        VideoFormatOption("avi", "AVI (MPEG-4 / MP3 – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "5. AVI (FFmpeg)"),
        VideoFormatOption("wmv", "WMV (Windows Media Video – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "6. WMV (FFmpeg)"),
        VideoFormatOption("flv", "FLV (Flash Video – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "7. FLV (FFmpeg)"),
        VideoFormatOption("mpg", "MPEG (MPEG-2 DVD/TV – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "8. MPEG (FFmpeg)"),
        VideoFormatOption("ts", "TS (MPEG Transport Stream – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "9. TS (FFmpeg)"),
        VideoFormatOption("3gp", "3GP (Mobilni video – FFmpeg)", FormatCategory.CONVERTED_FFMPEG, "0. 3GP (FFmpeg)")
    )

    val nativeVideoFormats: List<VideoFormatOption>
        get() = videoFormats.filter { it.category == FormatCategory.NATIVE_AVAILABLE }

    val convertedVideoFormats: List<VideoFormatOption>
        get() = videoFormats.filter { it.category == FormatCategory.CONVERTED_FFMPEG }

    val videoResolutions: List<VideoResolutionOption> = listOf(
        VideoResolutionOption("360p", "360p", 360),
        VideoResolutionOption("480p", "480p", 480),
        VideoResolutionOption("720p", "720p HD", 720),
        VideoResolutionOption("1080p", "1080p Full HD", 1080),
        VideoResolutionOption("1440p", "1440p Quad HD", 1440),
        VideoResolutionOption("2160p", "2160p 4K Ultra HD", 2160),
        VideoResolutionOption("best", "Najbolji dostupan kvalitet", null)
    )

    fun findAudioPreset(format: String, quality: String): AudioFormatPreset {
        val fmt = format.trim().lowercase()
        val q = quality.trim().replace("K", "", ignoreCase = true)
        if (fmt == "mp3") {
            return audioPresets.firstOrNull { it.format == "mp3" && it.quality.startsWith(q, ignoreCase = true) }
                ?: audioPresets[1]
        }
        return audioPresets.firstOrNull { it.format == fmt } ?: audioPresets[1]
    }

    fun findVideoResolution(id: String): VideoResolutionOption =
        videoResolutions.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: videoResolutions[3]

    fun findVideoFormat(id: String): VideoFormatOption =
        videoFormats.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: videoFormats[0]
}

data class MediaSearchResult(
    val id: String = "",
    val title: String = "",
    val author: String = "",
    val durationSeconds: Double? = null,
    val durationDisplay: String = "-",
    val contentType: String = "Video / Audio",
    val isPlaylist: Boolean = false,
    val isChannel: Boolean = false,
    val playlistItemCount: Int? = null,
    val thumbnailUrl: String = "",
    val source: String = "YouTube",
    val url: String = "",
    val fileSizeEstimate: String = ""
)

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val kind: MediaDownloadKind,
    val format: String,
    val quality: String,
    val isPlaylist: Boolean = false,
    val isChannel: Boolean = false,
    val outputNameComposition: OutputNameComposition = OutputNameComposition.NO_NUMBERING,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Double = 0.0,
    val speed: String = "-",
    val eta: String = "-",
    val fileSize: String = "-",
    val outputPath: String = "",
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class FavoriteItem(
    val id: Long = 0,
    val title: String,
    val author: String = "",
    val durationDisplay: String = "-",
    val source: String = "YouTube",
    val url: String,
    val thumbnailUrl: String = "",
    val isPlaylist: Boolean = false,
    val isChannel: Boolean = false,
    val category: String = "video",
    val listName: String = "General",
    val addedAtMs: Long = System.currentTimeMillis()
)

data class HistoryItem(
    val id: Long = 0,
    val title: String,
    val url: String,
    val kind: MediaDownloadKind,
    val format: String,
    val quality: String,
    val filePath: String = "",
    val fileSize: String = "-",
    val downloadedAtMs: Long = System.currentTimeMillis()
)

data class ChangelogEntry(
    val version: String,
    val tagName: String,
    val title: String,
    val body: String,
    val publishedAt: String = "",
    val releaseUrl: String = "",
    val isLatest: Boolean = false
)

data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String = "",
    val isUpdateAvailable: Boolean = false,
    val releaseNotes: String = "",
    val releasePageUrl: String = "",
    val apkDownloadUrl: String = "",
    val apkFileName: String = "",
    val publishedAt: String = "",
    val message: String = ""
)

data class ReleaseAssetStat(
    val releaseTag: String,
    val releaseName: String,
    val assetName: String,
    val packageType: String,
    val downloadCount: Long,
    val sizeBytes: Long,
    val publishedAt: String = ""
)

data class GitHubStatsInfo(
    val repositoryUrl: String = "",
    val releaseCount: Int = 0,
    val latestReleaseTag: String = "-",
    val apkDownloads: Long = 0,
    val otherDownloads: Long = 0,
    val assets: List<ReleaseAssetStat> = emptyList(),
    val isFromCache: Boolean = false,
    val statusNote: String = ""
) {
    val totalDownloads: Long get() = apkDownloads + otherDownloads
}

data class AppSettings(
    val defaultAudioFormat: String = "MP3",
    val defaultAudioQuality: String = "192",
    val defaultVideoFormat: String = "mp4",
    val defaultVideoResolution: String = "1080p",
    val outputNameComposition: OutputNameComposition = OutputNameComposition.NO_NUMBERING,
    val maxConcurrentDownloads: Int = 2,
    val searchResultLimit: Int = 25,
    val resumeIncompleteDownloads: Boolean = true,
    val language: String = "en",
    val autoCheckUpdates: Boolean = true,
    val autoUpdateYtDlp: Boolean = true,
    val saveDownloadHistory: Boolean = true,
    val licenseAccepted: Boolean = false,
    val playerVolume: Int = DEFAULT_PLAYER_VOLUME,
    val playerSpeed: Float = 1.0f,
    val playerRewindSeconds: Int = 10,
    val playerForwardSeconds: Int = 10,
    val playerBestQuality: Boolean = true,
    val stopPlaybackOnBack: Boolean = false,
    val soundFeedbackEnabled: Boolean = true
) {
    companion object {
        const val DEFAULT_PLAYER_VOLUME = 50
    }
}
