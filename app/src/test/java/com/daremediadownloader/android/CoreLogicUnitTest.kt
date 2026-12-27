// Dare Media Downloader 4.3 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android

import com.daremediadownloader.android.data.LocalizationManager
import com.daremediadownloader.android.model.AppSettings
import com.daremediadownloader.android.model.DownloadItem
import com.daremediadownloader.android.model.DownloadStatus
import com.daremediadownloader.android.model.MediaDownloadKind
import com.daremediadownloader.android.model.SupportedFormatOptions
import com.daremediadownloader.android.service.DownloadEngineType
import com.daremediadownloader.android.service.FfmpegConversionHelper
import com.daremediadownloader.android.service.GitHubService
import com.daremediadownloader.android.service.MediaSourceDetector
import com.daremediadownloader.android.service.MultiSourceEngineService
import com.daremediadownloader.android.service.YtDlpEngineService
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoreLogicUnitTest {

    @Test
    fun twentyLanguagesEnglishDefaultAnd20FormatsMatchWindows43() {
        assertEquals(10, SupportedFormatOptions.contextAudioFormats.size)
        assertEquals(4, SupportedFormatOptions.nativeAudioFormats.size)
        assertEquals(6, SupportedFormatOptions.convertedAudioFormats.size)

        assertEquals(10, SupportedFormatOptions.videoFormats.size)
        assertEquals(4, SupportedFormatOptions.nativeVideoFormats.size)
        assertEquals(6, SupportedFormatOptions.convertedVideoFormats.size)

        assertEquals(20, SupportedFormatOptions.supportedLanguages.size)
        assertEquals("en", SupportedFormatOptions.supportedLanguages.first().code)
        assertEquals("en", AppSettings().language)
        assertEquals("en", LocalizationManager.DEFAULT_LANGUAGE)
        assertEquals("en", LocalizationManager.normalizeLanguageCode(null))
        assertEquals(50, AppSettings.DEFAULT_PLAYER_VOLUME)
    }

    @Test
    fun all20LocalizationAssetsHave100PercentKeyParity() {
        val locDir = File("src/main/assets/localization")
        assertTrue("Expected localization dir at ${locDir.absolutePath}", locDir.isDirectory)

        val enFile = File(locDir, "en.json")
        assertTrue("Missing en.json", enFile.exists())
        val enJson = JSONObject(enFile.readText(Charsets.UTF_8))
        val enKeys = enJson.keys().asSequence().toSet()
        assertTrue("Expected >= 240 keys in en.json, got ${enKeys.size}", enKeys.size >= 240)

        for (lang in SupportedFormatOptions.supportedLanguages) {
            val f = File(locDir, "${lang.code}.json")
            assertTrue("Missing asset for language ${lang.code}", f.exists())
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            for (k in enKeys) {
                assertTrue("Language ${lang.code} missing key $k", obj.has(k))
                assertTrue(
                    "Language ${lang.code} has blank value for $k",
                    obj.optString(k, "").isNotBlank()
                )
            }
        }
    }

    @Test
    fun ffmpegConversionArgsCoverAll20Formats() {
        for (audio in SupportedFormatOptions.contextAudioFormats) {
            val args = FfmpegConversionHelper.buildAudioConversionArgs("in.wav", "out.${audio.format}", audio.format, "192")
            assertTrue(args.contains("-i"))
            assertTrue(args.last().endsWith(".${audio.format}"))
        }
        for (video in SupportedFormatOptions.videoFormats) {
            val args = FfmpegConversionHelper.buildVideoConversionArgs("in.mkv", "out.${video.id}", video.id)
            assertTrue(args.contains("-i"))
            assertTrue(args.last().endsWith(".${video.id}"))
        }
    }

    @Test
    fun progressParsingExtractsPercentageSpeedAndEta() {
        val item = DownloadItem(
            title = "Test Song",
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            kind = MediaDownloadKind.AUDIO,
            format = "mp3",
            quality = "192K"
        )
        val updated = YtDlpEngineService.parseProgressLine(
            "[download]  42.5% of 4.20MiB at 1.25MiB/s ETA 00:03",
            item
        )
        assertEquals(42.5, updated.progressPercent, 0.01)
        assertEquals("4.20MiB", updated.fileSize)
        assertEquals("1.25MiB/s", updated.speed)
        assertEquals("00:03", updated.eta)
        assertEquals(DownloadStatus.DOWNLOADING, updated.status)
    }

    @Test
    fun jsonLinesParserNormalizesYouTubeEntries() {
        val json = """{"id":"abc123","title":"Song","uploader":"Artist","duration":185,"ie_key":"Youtube"}"""
        val list = YtDlpEngineService.parseJsonLines(json)
        assertEquals(1, list.size)
        assertEquals("Song", list[0].title)
        assertEquals("https://www.youtube.com/watch?v=abc123", list[0].url)
        assertEquals("3:05", list[0].durationDisplay)
        assertEquals("YouTube", list[0].source)
        assertFalse(list[0].isPlaylist)
    }

    @Test
    fun mnemonicCleaningAndVersionComparisonWork() {
        assertEquals("Play", LocalizationManager.cleanMnemonic("_Play"))
        assertEquals("Download", LocalizationManager.cleanMnemonic("_Download"))
        assertTrue(GitHubService.compareVersions("5.0", "4.6") > 0)
        assertEquals(0, GitHubService.compareVersions("v5.0", "5.0"))
        assertTrue(GitHubService.compareVersions("4.6", "5.0") < 0)
    }

    @Test
    fun mediaSourceDetectorPreservesYouTubeRoutesMultiSiteAndFlagsDrm() {
        val yt = MediaSourceDetector.detect("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals(DownloadEngineType.YOUTUBE_EXISTING, yt.engine)
        assertEquals("YouTube", yt.platformName)
        assertTrue(yt.isSupported)

        assertEquals("SoundCloud", MediaSourceDetector.detect("https://soundcloud.com/artist/track").platformName)
        assertEquals(DownloadEngineType.YT_DLP_MULTI_SITE, MediaSourceDetector.detect("https://www.tiktok.com/@user/video/123").engine)
        assertEquals("Instagram", MediaSourceDetector.detect("https://www.instagram.com/reel/abc123/").platformName)
        assertEquals("Facebook", MediaSourceDetector.detect("https://fb.watch/abc123/").platformName)
        assertEquals("X (Twitter)", MediaSourceDetector.detect("https://x.com/user/status/123").platformName)
        assertEquals("Vimeo", MediaSourceDetector.detect("https://vimeo.com/123456789").platformName)
        assertEquals("Bandcamp", MediaSourceDetector.detect("https://artist.bandcamp.com/album/demo").platformName)

        assertEquals(DownloadEngineType.DIRECT_MEDIA_HTTP, MediaSourceDetector.detect("https://example.com/audio/song.mp3").engine)
        assertEquals(DownloadEngineType.DIRECT_MEDIA_HTTP, MediaSourceDetector.detect("https://example.com/video/movie.mp4").engine)
        assertEquals(DownloadEngineType.HLS_DASH_STREAM, MediaSourceDetector.detect("https://cdn.example.com/live/master.m3u8").engine)
        assertEquals(DownloadEngineType.HLS_DASH_STREAM, MediaSourceDetector.detect("https://cdn.example.com/vod/manifest.mpd").engine)
        assertEquals(DownloadEngineType.PODCAST_RSS_FEED, MediaSourceDetector.detect("https://feeds.example.com/show.rss").engine)

        val netflix = MediaSourceDetector.detect("https://www.netflix.com/watch/12345")
        assertEquals(DownloadEngineType.UNSUPPORTED_DRM, netflix.engine)
        assertFalse(netflix.isSupported)

        val spotify = MediaSourceDetector.detect("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT")
        assertEquals(DownloadEngineType.UNSUPPORTED_DRM, spotify.engine)
        assertFalse(spotify.isSupported)
    }

    @Test
    fun multiSourceParsesPodcastRssXmlCorrectly() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Accessible Tech Show</title>
                <itunes:author>Dare Audio</itunes:author>
                <description>Weekly accessible media show.</description>
                <item>
                  <title>Ep 1: Multi-Source</title>
                  <guid>ep1</guid>
                  <itunes:duration>625</itunes:duration>
                  <enclosure url="https://cdn.example.com/ep1.mp3" length="10485760" type="audio/mpeg" />
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val det = MediaSourceDetector.detect("https://feeds.example.com/show.rss")
        val preview = MultiSourceEngineService.parsePodcastRssXml(xml, det)
        assertEquals("Accessible Tech Show", preview.title)
        assertEquals("Dare Audio", preview.author)
        assertEquals(1, preview.itemCount)
        assertEquals("Ep 1: Multi-Source", preview.items[0].title)
        assertEquals("https://cdn.example.com/ep1.mp3", preview.items[0].url)
        assertEquals("10:25", preview.items[0].durationDisplay)
    }

    @Test
    fun whatsNewSanitizerStripsAuthorBioPrivacyLinksAndSha256() {
        val bundled = GitHubService.bundledChangelog()
        assertEquals("5.0", bundled.first().version)
        assertTrue(bundled.size >= 6)

        val dirty = """
            # Dare Media Downloader 5.0 (Android)
            **Autor:** Darko Tadić (`dare.tadija@gmail.com` | https://t.me/Dare988)
            ## Preuzimanje / Download
            - [APK](https://github.com/daretadija-code/Dare-Media-Downloader-Android/releases/download/v5.0/app.apk)
            ## Šta je novo u verziji 5.0
            - Automatsko prepoznavanje izvora.
            - Pregled sadržaja pre preuzimanja.
            ## Politika privatnosti
            Bez prikupljanja podataka.
            ## SHA-256 kontrolni zbir
            ```text
            e1d6ba23317e621e0a8268a459a0e763a641bc0d85abcdef0123456789abcdef  app.apk
            ```
        """.trimIndent()

        val clean = GitHubService.sanitizeReleaseNotesBody(dirty)
        assertTrue(clean.contains("Automatsko prepoznavanje izvora"))
        assertTrue(clean.contains("Pregled sadržaja pre preuzimanja"))
        assertFalse(clean.contains("Darko Tadić"))
        assertFalse(clean.contains("dare.tadija@gmail.com"))
        assertFalse(clean.contains("releases/download"))
        assertFalse(clean.contains("Politika privatnosti"))
        assertFalse(clean.contains("e1d6ba23317e621e"))
    }

    @Test
    fun tcaUrlDetectionAndPlayerDefaultsWork() {
        assertEquals(com.daremediadownloader.android.model.UrlContentType.YOUTUBE_VIDEO, YtDlpEngineService.detectUrlType("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.YOUTUBE_SHORT, YtDlpEngineService.detectUrlType("https://www.youtube.com/shorts/abc123"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.YOUTUBE_CLIP, YtDlpEngineService.detectUrlType("https://www.youtube.com/clip/Ugkx123"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.YOUTUBE_PLAYLIST, YtDlpEngineService.detectUrlType("https://www.youtube.com/playlist?list=PL123"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.YOUTUBE_CHANNEL, YtDlpEngineService.detectUrlType("https://www.youtube.com/@SomeChannel"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.GENERIC_MEDIA, YtDlpEngineService.detectUrlType("https://vimeo.com/123456"))
        assertEquals(com.daremediadownloader.android.model.UrlContentType.INVALID, YtDlpEngineService.detectUrlType("hello"))

        val s = AppSettings()
        assertFalse(s.stopPlaybackOnBack)
        assertEquals(1.0f, s.playerSpeed, 0.01f)
    }
}
