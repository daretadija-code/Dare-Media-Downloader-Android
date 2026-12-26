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
import com.daremediadownloader.android.service.FfmpegConversionHelper
import com.daremediadownloader.android.service.GitHubService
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
        assertTrue(GitHubService.compareVersions("4.4", "4.3") > 0)
        assertEquals(0, GitHubService.compareVersions("v4.4", "4.4"))
        assertTrue(GitHubService.compareVersions("4.3", "4.4") < 0)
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
