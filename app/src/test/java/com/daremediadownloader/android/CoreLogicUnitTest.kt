// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicUnitTest {

    @Test
    fun tenAudioAndTenVideoFormatsMatchWindows42() {
        assertEquals(10, SupportedFormatOptions.contextAudioFormats.size)
        assertEquals(4, SupportedFormatOptions.nativeAudioFormats.size)
        assertEquals(6, SupportedFormatOptions.convertedAudioFormats.size)

        assertEquals(10, SupportedFormatOptions.videoFormats.size)
        assertEquals(4, SupportedFormatOptions.nativeVideoFormats.size)
        assertEquals(6, SupportedFormatOptions.convertedVideoFormats.size)

        assertEquals(10, SupportedFormatOptions.supportedLanguages.size)
        assertEquals(50, AppSettings.DEFAULT_PLAYER_VOLUME)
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
        val json = """{"id":"abc123","title":"Pesma","uploader":"Izvodjac","duration":185,"ie_key":"Youtube"}"""
        val list = YtDlpEngineService.parseJsonLines(json)
        assertEquals(1, list.size)
        assertEquals("Pesma", list[0].title)
        assertEquals("https://www.youtube.com/watch?v=abc123", list[0].url)
        assertEquals("3:05", list[0].durationDisplay)
        assertEquals("YouTube", list[0].source)
        assertFalse(list[0].isPlaylist)
    }

    @Test
    fun mnemonicCleaningAndVersionComparisonWork() {
        assertEquals("Pusti", LocalizationManager.cleanMnemonic("_Pusti"))
        assertEquals("Preuzmi", LocalizationManager.cleanMnemonic("P_reuzmi"))
        assertTrue(GitHubService.compareVersions("4.3", "4.2") > 0)
        assertEquals(0, GitHubService.compareVersions("v4.2", "4.2"))
        assertTrue(GitHubService.compareVersions("4.1", "4.2") < 0)
    }
}
