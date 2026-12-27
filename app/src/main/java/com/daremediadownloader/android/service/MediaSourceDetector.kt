// Dare Media Downloader 5.0 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.service

import com.daremediadownloader.android.model.MediaSearchResult
import com.daremediadownloader.android.model.UrlContentType
import java.net.URI

enum class DownloadEngineType {
    INVALID,
    YOUTUBE_EXISTING,
    YT_DLP_MULTI_SITE,
    DIRECT_MEDIA_HTTP,
    HLS_DASH_STREAM,
    PODCAST_RSS_FEED,
    UNSUPPORTED_DRM
}

data class SourceDetectionResult(
    val normalizedUrl: String,
    val engine: DownloadEngineType,
    val platformName: String,
    val contentKindHint: String,
    val legacyUrlType: UrlContentType,
    val isSupported: Boolean,
    val mayRequireCookies: Boolean = false,
    val engineDisplayName: String = "",
    val note: String = "",
    val extraYtDlpArgs: List<String> = emptyList()
) {
    val summaryBanner: String
        get() = if (isSupported) {
            buildString {
                append("$platformName ($contentKindHint) — $engineDisplayName")
                if (note.isNotBlank()) append(" | $note")
            }
        } else {
            "$platformName — $note"
        }
}

data class MediaContentPreview(
    val source: SourceDetectionResult,
    val title: String = "",
    val author: String = "",
    val durationDisplay: String = "-",
    val fileSizeDisplay: String = "-",
    val uploadDate: String = "-",
    val contentType: String = "Media",
    val formatSummary: String = "",
    val descriptionSnippet: String = "",
    val thumbnailUrl: String = "",
    val isLive: Boolean = false,
    val isCollection: Boolean = false,
    val itemCount: Int = 0,
    val warningMessage: String = "",
    val items: List<MediaSearchResult> = emptyList()
) {
    val isSupported: Boolean get() = source.isSupported

    val accessibleSummary: String
        get() {
            if (!isSupported) return "${source.platformName}: $warningMessage"
            val parts = mutableListOf(
                source.platformName,
                source.engineDisplayName,
                title
            )
            if (author.isNotBlank()) parts += author
            if (isCollection && itemCount > 0) parts += "$itemCount items"
            else if (durationDisplay.isNotBlank() && durationDisplay != "-") parts += durationDisplay
            if (fileSizeDisplay.isNotBlank() && fileSizeDisplay != "-") parts += fileSizeDisplay
            if (formatSummary.isNotBlank()) parts += formatSummary
            if (warningMessage.isNotBlank()) parts += warningMessage
            return parts.joinToString(". ")
        }
}

data class SupportedSourceCategory(
    val category: String,
    val engine: String,
    val platforms: String,
    val notes: String
)

/**
 * Automatically detects the media source from a URL and routes YouTube to its preserved
 * existing mechanism while routing non-YouTube sources to dedicated engines (Direct HTTP,
 * HLS/DASH FFmpeg, Podcast/RSS Feed parser, or site-profiled yt-dlp multi-site extractors)
 * and honestly flagging DRM-protected platforms.
 */
object MediaSourceDetector {

    private val directAudioExtensions = setOf(
        ".mp3", ".m4a", ".aac", ".ogg", ".opus", ".flac", ".wav", ".wma", ".aiff", ".aif", ".ac3", ".oga"
    )

    private val directVideoExtensions = setOf(
        ".mp4", ".mkv", ".webm", ".mov", ".avi", ".wmv", ".flv", ".mpg", ".mpeg", ".ts", ".m2ts", ".3gp", ".m4v", ".ogv"
    )

    private val streamManifestExtensions = setOf(".m3u8", ".mpd")

    private val drmPlatforms = listOf(
        "netflix.com" to "Netflix",
        "open.spotify.com" to "Spotify",
        "spotify.com" to "Spotify",
        "disneyplus.com" to "Disney+",
        "max.com" to "Max (HBO)",
        "hbomax.com" to "HBO Max",
        "primevideo.com" to "Amazon Prime Video",
        "tv.apple.com" to "Apple TV+",
        "hulu.com" to "Hulu",
        "paramountplus.com" to "Paramount+",
        "peacocktv.com" to "Peacock",
        "tidal.com" to "TIDAL",
        "deezer.com" to "Deezer"
    )

    fun detect(rawInput: String?): SourceDetectionResult {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return SourceDetectionResult(
                normalizedUrl = "",
                engine = DownloadEngineType.INVALID,
                platformName = "Invalid",
                contentKindHint = "Invalid",
                legacyUrlType = UrlContentType.INVALID,
                isSupported = false,
                engineDisplayName = "None",
                note = "Enter a valid HTTP or HTTPS URL."
            )
        }

        val uri = runCatching { URI(trimmed) }.getOrNull()
        val scheme = uri?.scheme?.lowercase().orEmpty()
        val rawHost = uri?.host?.lowercase().orEmpty()
        if (uri == null || (scheme != "http" && scheme != "https") || rawHost.isBlank()) {
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.INVALID,
                platformName = "Invalid",
                contentKindHint = "Invalid",
                legacyUrlType = UrlContentType.INVALID,
                isSupported = false,
                engineDisplayName = "None",
                note = "Only HTTP and HTTPS URLs are supported."
            )
        }

        val host = rawHost.removePrefix("www.")
        val path = (uri.rawPath ?: "").lowercase()
        val query = (uri.rawQuery ?: "").lowercase()
        val lastSeg = path.substringAfterLast('/', "")
        val ext = if ('.' in lastSeg) ".${lastSeg.substringAfterLast('.')}" else ""

        // 1. Preserve EXISTING YouTube mechanism strictly unchanged
        if (host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be") {
            val ytType = YtDlpEngineService.detectUrlType(trimmed)
            val kindHint = when (ytType) {
                UrlContentType.YOUTUBE_SHORT -> "Shorts"
                UrlContentType.YOUTUBE_CLIP -> "Clip"
                UrlContentType.YOUTUBE_PLAYLIST -> "Playlist"
                UrlContentType.YOUTUBE_CHANNEL -> "Channel"
                else -> "Video / Audio"
            }
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.YOUTUBE_EXISTING,
                platformName = "YouTube",
                contentKindHint = kindHint,
                legacyUrlType = ytType,
                isSupported = true,
                engineDisplayName = "YouTube Engine (Existing)"
            )
        }

        // 2. Honestly identify DRM-protected subscription services
        for ((fragment, name) in drmPlatforms) {
            if (host == fragment || host.endsWith(".$fragment")) {
                return SourceDetectionResult(
                    normalizedUrl = trimmed,
                    engine = DownloadEngineType.UNSUPPORTED_DRM,
                    platformName = "$name (DRM)",
                    contentKindHint = "DRM Protected",
                    legacyUrlType = UrlContentType.GENERIC_MEDIA,
                    isSupported = false,
                    engineDisplayName = "Unsupported (DRM)",
                    note = "$name uses DRM / subscription protection and cannot be downloaded."
                )
            }
        }

        // 3. Dedicated HLS / DASH stream manifest engine (FFmpeg)
        if (ext in streamManifestExtensions || "/manifest.mpd" in path || ".m3u8" in path) {
            val kind = if (ext == ".mpd" || ".mpd" in path) "DASH Stream" else "HLS Stream"
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.HLS_DASH_STREAM,
                platformName = "Streaming Media",
                contentKindHint = kind,
                legacyUrlType = UrlContentType.GENERIC_MEDIA,
                isSupported = true,
                engineDisplayName = "FFmpeg Stream Engine (HLS/DASH)",
                note = "Direct manifest remux/conversion via FFmpeg."
            )
        }

        // 4. Dedicated Direct HTTP Audio/Video File engine
        if (ext in directAudioExtensions) {
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.DIRECT_MEDIA_HTTP,
                platformName = "Direct Audio File",
                contentKindHint = ext.removePrefix(".").uppercase(),
                legacyUrlType = UrlContentType.GENERIC_MEDIA,
                isSupported = true,
                engineDisplayName = "Direct HTTP Engine",
                note = "Direct file download with resume and format conversion."
            )
        }
        if (ext in directVideoExtensions) {
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.DIRECT_MEDIA_HTTP,
                platformName = "Direct Video File",
                contentKindHint = ext.removePrefix(".").uppercase(),
                legacyUrlType = UrlContentType.GENERIC_MEDIA,
                isSupported = true,
                engineDisplayName = "Direct HTTP Engine",
                note = "Direct file download with resume and format conversion."
            )
        }

        // 5. Dedicated Podcast / RSS Feed parser engine
        if (isPodcastOrRssUrl(host, path, query, ext)) {
            return SourceDetectionResult(
                normalizedUrl = trimmed,
                engine = DownloadEngineType.PODCAST_RSS_FEED,
                platformName = "Podcast / RSS Feed",
                contentKindHint = "Audio Feed",
                legacyUrlType = UrlContentType.GENERIC_MEDIA,
                isSupported = true,
                engineDisplayName = "Podcast & RSS Feed Engine",
                note = "Parses RSS/Atom podcast episodes for preview, playback, and direct download."
            )
        }

        // 6. Site-profiled Multi-Site Extractor Engine (yt-dlp non-YouTube profiles)
        return detectMultiSitePlatform(trimmed, host, path)
    }

    private fun isPodcastOrRssUrl(host: String, path: String, query: String, ext: String): Boolean {
        if (ext == ".rss" || ext == ".xml" || ext == ".atom") return true
        if (path.endsWith("/feed") || path.endsWith("/feed/") || path.endsWith("/rss") || path.endsWith("/rss/") ||
            "/podcast/rss" in path || "/feeds/" in path
        ) return true
        if ("format=rss" in query || "feed=podcast" in query) return true
        if (host.startsWith("feeds.") ||
            ("anchor.fm" in host && "/podcast/rss" in path) ||
            ("buzzsprout.com" in host && ext == ".rss") ||
            "simplecast.com" in host ||
            "megaphone.fm" in host ||
            ("transistor.fm" in host && "rss" in path) ||
            ("podbean.com" in host && "feed" in path)
        ) return true
        return false
    }

    private fun detectMultiSitePlatform(url: String, host: String, path: String): SourceDetectionResult {
        fun multi(
            platform: String,
            kind: String,
            mayNeedCookies: Boolean = false,
            note: String = "",
            extraArgs: List<String> = listOf("--extractor-retries", "3")
        ) = SourceDetectionResult(
            normalizedUrl = url,
            engine = DownloadEngineType.YT_DLP_MULTI_SITE,
            platformName = platform,
            contentKindHint = kind,
            legacyUrlType = UrlContentType.GENERIC_MEDIA,
            isSupported = true,
            mayRequireCookies = mayNeedCookies,
            engineDisplayName = "Multi-Site Extractor (yt-dlp)",
            note = note,
            extraYtDlpArgs = extraArgs
        )

        return when {
            host == "soundcloud.com" || host.endsWith(".soundcloud.com") || host == "on.soundcloud.com" ->
                multi("SoundCloud", if ("/sets/" in path) "Playlist / Set" else "Audio Track", note = "Public SoundCloud tracks and playlists.")
            host == "vimeo.com" || host.endsWith(".vimeo.com") ->
                multi("Vimeo", "Video", note = "Public Vimeo videos.", extraArgs = listOf("--add-header", "Referer:https://vimeo.com/", "--extractor-retries", "3"))
            host == "dailymotion.com" || host.endsWith(".dailymotion.com") || host == "dai.ly" ->
                multi("Dailymotion", if ("/playlist/" in path) "Playlist" else "Video", note = "Public Dailymotion videos and playlists.")
            host == "tiktok.com" || host.endsWith(".tiktok.com") || host == "vm.tiktok.com" || host == "vt.tiktok.com" ->
                multi("TikTok", "Short Video", note = "Public TikTok videos.", extraArgs = listOf("--extractor-retries", "3", "--http-chunk-size", "10M"))
            host == "instagram.com" || host.endsWith(".instagram.com") || host == "instagr.am" ->
                multi("Instagram", if ("/reel" in path) "Reel" else "Post / Video", mayNeedCookies = true, note = "Public posts/reels; private posts require login cookies.")
            host == "facebook.com" || host.endsWith(".facebook.com") || host == "fb.watch" || host == "fb.com" ->
                multi("Facebook", if ("/reel" in path) "Reel" else "Video", mayNeedCookies = true, note = "Public Facebook videos and Reels.")
            host == "x.com" || host == "twitter.com" || host.endsWith(".twitter.com") || host == "fxtwitter.com" || host == "vxtwitter.com" ->
                multi("X (Twitter)", if ("/spaces/" in path) "Audio Space" else "Video / Media", mayNeedCookies = true, note = "Public X/Twitter videos and Spaces.")
            host == "twitch.tv" || host.endsWith(".twitch.tv") || host == "clips.twitch.tv" ->
                multi("Twitch", if ("/clip" in path || host.startsWith("clips.")) "Clip" else "VOD / Stream", note = "Public Twitch VODs and Clips.")
            host == "reddit.com" || host.endsWith(".reddit.com") || host == "v.redd.it" || host == "redd.it" ->
                multi("Reddit", "Video", note = "Public Reddit videos (auto-merges audio and video).")
            host == "bandcamp.com" || host.endsWith(".bandcamp.com") ->
                multi("Bandcamp", if ("/album/" in path) "Album" else "Audio Track", note = "Public Bandcamp tracks and albums.")
            host == "mixcloud.com" || host.endsWith(".mixcloud.com") ->
                multi("Mixcloud", "Audio Mix", note = "Public Mixcloud mixes and shows.")
            host == "rumble.com" || host.endsWith(".rumble.com") ->
                multi("Rumble", "Video", note = "Public Rumble videos.")
            host == "odysee.com" || host.endsWith(".odysee.com") ->
                multi("Odysee", "Video / Audio", note = "Public Odysee content.")
            host == "bilibili.com" || host.endsWith(".bilibili.com") || host == "b23.tv" ->
                multi("Bilibili", "Video", note = "Public Bilibili videos.", extraArgs = listOf("--add-header", "Referer:https://www.bilibili.com/", "--extractor-retries", "3"))
            host == "vk.com" || host.endsWith(".vk.com") || host == "vkvideo.ru" ->
                multi("VK Video", "Video", mayNeedCookies = true, note = "Public VK videos.")
            host == "ok.ru" || host.endsWith(".ok.ru") ->
                multi("OK.ru", "Video", note = "Public OK.ru videos.")
            host == "archive.org" || host.endsWith(".archive.org") ->
                multi("Internet Archive", "Audio / Video Archive", note = "Public Internet Archive items.")
            host == "bbc.co.uk" || host.endsWith(".bbc.co.uk") || host == "bbc.com" || host.endsWith(".bbc.com") ->
                multi("BBC", "Broadcast / Clip", note = "Public BBC clips (region dependent).")
            host == "ted.com" || host.endsWith(".ted.com") ->
                multi("TED", "Talk Video", note = "Public TED Talks.")
            host == "arte.tv" || host.endsWith(".arte.tv") ->
                multi("ARTE", "Video", note = "Public ARTE videos (region dependent).")
            host == "rts.rs" || host.endsWith(".rts.rs") || host == "rtv.rs" || host.endsWith(".rtv.rs") ->
                multi("RTS / RTV", "Broadcast Media", note = "Public web media on best-effort basis.")
            host == "hearthis.at" || host.endsWith(".hearthis.at") || host == "audiomack.com" || host.endsWith(".audiomack.com") ->
                multi(if ("hearthis" in host) "hearthis.at" else "Audiomack", "Audio", note = "Public audio tracks and sets.")
            host == "kick.com" || host.endsWith(".kick.com") ->
                multi("Kick", "VOD / Clip", note = "Public Kick VODs and clips.")
            host == "pinterest.com" || host.endsWith(".pinterest.com") || host == "pin.it" ->
                multi("Pinterest", "Video Pin", note = "Public Pinterest video pins.")
            host == "linkedin.com" || host.endsWith(".linkedin.com") ->
                multi("LinkedIn", "Video", mayNeedCookies = true, note = "Public LinkedIn videos.")
            host == "streamable.com" || host.endsWith(".streamable.com") ->
                multi("Streamable", "Video", note = "Public Streamable videos.")
            else ->
                multi(host, "Web Media", note = "Automatic multi-site detection (public non-DRM content only).", extraArgs = listOf("--extractor-retries", "2"))
        }
    }

    fun getSupportedSourcesSummary(): List<SupportedSourceCategory> = listOf(
        SupportedSourceCategory(
            "YouTube (Existing Engine)",
            "YouTube Existing Engine",
            "YouTube Videos, Shorts, Clips, Playlists, Channels, YouTube Music",
            "Preserved original mechanism with progressive playback and yt-dlp updates."
        ),
        SupportedSourceCategory(
            "Video & Social Platforms",
            "Multi-Site Extractor (yt-dlp)",
            "Vimeo, Dailymotion, TikTok, Facebook, Instagram, X (Twitter), Twitch, Reddit, Rumble, Odysee, Bilibili, VK, OK.ru, Kick, Streamable, Pinterest, LinkedIn",
            "Public non-DRM content. Private or login-gated content may not be accessible."
        ),
        SupportedSourceCategory(
            "Audio & Music Platforms",
            "Multi-Site Extractor (yt-dlp)",
            "SoundCloud, Bandcamp (tracks & albums), Mixcloud, Audiomack, hearthis.at, Internet Archive",
            "Supports audio extraction and conversion to all 10 audio formats."
        ),
        SupportedSourceCategory(
            "Public Broadcasters & Talks",
            "Multi-Site Extractor (yt-dlp)",
            "BBC, TED, ARTE, RTS/RTV, Wikimedia, PeerTube & 1000+ yt-dlp sites",
            "Best-effort extraction; geo-restricted items depend on region."
        ),
        SupportedSourceCategory(
            "Direct Audio & Video Files",
            "Direct HTTP Engine (Native)",
            "Direct .mp3, .m4a, .flac, .wav, .ogg, .opus, .mp4, .mkv, .webm, .mov, .avi links",
            "Native HTTP downloader with Range resume and optional FFmpeg conversion."
        ),
        SupportedSourceCategory(
            "Stream Manifests",
            "FFmpeg Stream Engine",
            "HLS (.m3u8) and DASH (.mpd) public streams",
            "Direct FFmpeg remux or transcoding to selected Audio/Video format."
        ),
        SupportedSourceCategory(
            "Podcasts & Audio Feeds",
            "Podcast & RSS Feed Engine (Native)",
            "Standard RSS 2.0 & Atom podcast feeds (.rss, .xml, /feed)",
            "Parses episodes with titles, durations, and sizes for preview, play, or download."
        ),
        SupportedSourceCategory(
            "Not Supported (DRM)",
            "Blocked / Honest Notice",
            "Netflix, Spotify, Disney+, Max/HBO, Prime Video, Apple TV+, Hulu, Paramount+, TIDAL, Deezer",
            "DRM-encrypted or paywalled platforms are intentionally not bypassed."
        )
    )
}
