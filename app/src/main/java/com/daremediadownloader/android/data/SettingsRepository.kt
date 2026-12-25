// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.daremediadownloader.android.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dmd_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_AUDIO_QUALITY = stringPreferencesKey("default_audio_quality")
        val DEFAULT_VIDEO_FORMAT = stringPreferencesKey("default_video_format")
        val DEFAULT_VIDEO_RESOLUTION = stringPreferencesKey("default_video_resolution")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val LANGUAGE = stringPreferencesKey("language")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val AUTO_UPDATE_YTDLP = booleanPreferencesKey("auto_update_ytdlp")
        val SAVE_HISTORY = booleanPreferencesKey("save_download_history")
        val LICENSE_ACCEPTED = booleanPreferencesKey("license_accepted")
        val PLAYER_VOLUME = intPreferencesKey("player_volume")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            defaultAudioFormat = p[Keys.DEFAULT_AUDIO_FORMAT] ?: "MP3",
            defaultAudioQuality = p[Keys.DEFAULT_AUDIO_QUALITY] ?: "192",
            defaultVideoFormat = p[Keys.DEFAULT_VIDEO_FORMAT] ?: "mp4",
            defaultVideoResolution = p[Keys.DEFAULT_VIDEO_RESOLUTION] ?: "1080p",
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 4),
            language = p[Keys.LANGUAGE] ?: "sr-Latn",
            autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: true,
            autoUpdateYtDlp = p[Keys.AUTO_UPDATE_YTDLP] ?: true,
            saveDownloadHistory = p[Keys.SAVE_HISTORY] ?: true,
            licenseAccepted = p[Keys.LICENSE_ACCEPTED] ?: false,
            playerVolume = (p[Keys.PLAYER_VOLUME] ?: AppSettings.DEFAULT_PLAYER_VOLUME).coerceIn(0, 100)
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.dataStore.edit { p ->
            p[Keys.DEFAULT_AUDIO_FORMAT] = settings.defaultAudioFormat
            p[Keys.DEFAULT_AUDIO_QUALITY] = settings.defaultAudioQuality
            p[Keys.DEFAULT_VIDEO_FORMAT] = settings.defaultVideoFormat
            p[Keys.DEFAULT_VIDEO_RESOLUTION] = settings.defaultVideoResolution
            p[Keys.MAX_CONCURRENT] = settings.maxConcurrentDownloads.coerceIn(1, 4)
            p[Keys.LANGUAGE] = settings.language
            p[Keys.AUTO_CHECK_UPDATES] = settings.autoCheckUpdates
            p[Keys.AUTO_UPDATE_YTDLP] = settings.autoUpdateYtDlp
            p[Keys.SAVE_HISTORY] = settings.saveDownloadHistory
            p[Keys.LICENSE_ACCEPTED] = settings.licenseAccepted
            p[Keys.PLAYER_VOLUME] = settings.playerVolume.coerceIn(0, 100)
        }
    }

    suspend fun setLicenseAccepted(accepted: Boolean) {
        context.dataStore.edit { it[Keys.LICENSE_ACCEPTED] = accepted }
    }

    suspend fun setPlayerVolume(volume: Int) {
        context.dataStore.edit { it[Keys.PLAYER_VOLUME] = volume.coerceIn(0, 100) }
    }

    suspend fun resetDefaults(keepLicense: Boolean = true) {
        context.dataStore.edit { p ->
            val lic = if (keepLicense) (p[Keys.LICENSE_ACCEPTED] ?: false) else false
            p.clear()
            p[Keys.LICENSE_ACCEPTED] = lic
            p[Keys.PLAYER_VOLUME] = AppSettings.DEFAULT_PLAYER_VOLUME
        }
    }
}
