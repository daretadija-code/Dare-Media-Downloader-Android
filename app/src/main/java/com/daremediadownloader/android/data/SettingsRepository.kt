// Dare Media Downloader 4.4 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.daremediadownloader.android.model.AppSettings
import com.daremediadownloader.android.model.OutputNameComposition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dmd_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_AUDIO_QUALITY = stringPreferencesKey("default_audio_quality")
        val DEFAULT_VIDEO_FORMAT = stringPreferencesKey("default_video_format")
        val DEFAULT_VIDEO_RESOLUTION = stringPreferencesKey("default_video_resolution")
        val OUTPUT_NAME_COMPOSITION = stringPreferencesKey("output_name_composition")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val SEARCH_LIMIT = intPreferencesKey("search_result_limit")
        val RESUME_INCOMPLETE = booleanPreferencesKey("resume_incomplete_downloads")
        val LANGUAGE = stringPreferencesKey("language")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val AUTO_UPDATE_YTDLP = booleanPreferencesKey("auto_update_ytdlp")
        val SAVE_HISTORY = booleanPreferencesKey("save_download_history")
        val LICENSE_ACCEPTED = booleanPreferencesKey("license_accepted")
        val PLAYER_VOLUME = intPreferencesKey("player_volume")
        val PLAYER_SPEED = floatPreferencesKey("player_speed")
        val PLAYER_REWIND_SEC = intPreferencesKey("player_rewind_seconds")
        val PLAYER_FORWARD_SEC = intPreferencesKey("player_forward_seconds")
        val PLAYER_BEST_QUALITY = booleanPreferencesKey("player_best_quality")
        val STOP_PLAYBACK_ON_BACK = booleanPreferencesKey("stop_playback_on_back")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { p ->
        val namingStr = p[Keys.OUTPUT_NAME_COMPOSITION] ?: OutputNameComposition.NO_NUMBERING.name
        val naming = runCatching { OutputNameComposition.valueOf(namingStr) }.getOrDefault(OutputNameComposition.NO_NUMBERING)
        AppSettings(
            defaultAudioFormat = p[Keys.DEFAULT_AUDIO_FORMAT] ?: "MP3",
            defaultAudioQuality = p[Keys.DEFAULT_AUDIO_QUALITY] ?: "192",
            defaultVideoFormat = p[Keys.DEFAULT_VIDEO_FORMAT] ?: "mp4",
            defaultVideoResolution = p[Keys.DEFAULT_VIDEO_RESOLUTION] ?: "1080p",
            outputNameComposition = naming,
            maxConcurrentDownloads = (p[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 4),
            searchResultLimit = (p[Keys.SEARCH_LIMIT] ?: 25).coerceIn(10, 500),
            resumeIncompleteDownloads = p[Keys.RESUME_INCOMPLETE] ?: true,
            language = p[Keys.LANGUAGE] ?: "en",
            autoCheckUpdates = p[Keys.AUTO_CHECK_UPDATES] ?: true,
            autoUpdateYtDlp = p[Keys.AUTO_UPDATE_YTDLP] ?: true,
            saveDownloadHistory = p[Keys.SAVE_HISTORY] ?: true,
            licenseAccepted = p[Keys.LICENSE_ACCEPTED] ?: false,
            playerVolume = (p[Keys.PLAYER_VOLUME] ?: AppSettings.DEFAULT_PLAYER_VOLUME).coerceIn(0, 100),
            playerSpeed = (p[Keys.PLAYER_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            playerRewindSeconds = (p[Keys.PLAYER_REWIND_SEC] ?: 10).coerceIn(1, 900),
            playerForwardSeconds = (p[Keys.PLAYER_FORWARD_SEC] ?: 10).coerceIn(1, 900),
            playerBestQuality = p[Keys.PLAYER_BEST_QUALITY] ?: true,
            stopPlaybackOnBack = p[Keys.STOP_PLAYBACK_ON_BACK] ?: false,
            soundFeedbackEnabled = p[Keys.SOUND_FEEDBACK] ?: true
        )
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.dataStore.edit { p ->
            p[Keys.DEFAULT_AUDIO_FORMAT] = settings.defaultAudioFormat
            p[Keys.DEFAULT_AUDIO_QUALITY] = settings.defaultAudioQuality
            p[Keys.DEFAULT_VIDEO_FORMAT] = settings.defaultVideoFormat
            p[Keys.DEFAULT_VIDEO_RESOLUTION] = settings.defaultVideoResolution
            p[Keys.OUTPUT_NAME_COMPOSITION] = settings.outputNameComposition.name
            p[Keys.MAX_CONCURRENT] = settings.maxConcurrentDownloads.coerceIn(1, 4)
            p[Keys.SEARCH_LIMIT] = settings.searchResultLimit.coerceIn(10, 500)
            p[Keys.RESUME_INCOMPLETE] = settings.resumeIncompleteDownloads
            p[Keys.LANGUAGE] = settings.language
            p[Keys.AUTO_CHECK_UPDATES] = settings.autoCheckUpdates
            p[Keys.AUTO_UPDATE_YTDLP] = settings.autoUpdateYtDlp
            p[Keys.SAVE_HISTORY] = settings.saveDownloadHistory
            p[Keys.LICENSE_ACCEPTED] = settings.licenseAccepted
            p[Keys.PLAYER_VOLUME] = settings.playerVolume.coerceIn(0, 100)
            p[Keys.PLAYER_SPEED] = settings.playerSpeed.coerceIn(0.5f, 2.0f)
            p[Keys.PLAYER_REWIND_SEC] = settings.playerRewindSeconds.coerceIn(1, 900)
            p[Keys.PLAYER_FORWARD_SEC] = settings.playerForwardSeconds.coerceIn(1, 900)
            p[Keys.PLAYER_BEST_QUALITY] = settings.playerBestQuality
            p[Keys.STOP_PLAYBACK_ON_BACK] = settings.stopPlaybackOnBack
            p[Keys.SOUND_FEEDBACK] = settings.soundFeedbackEnabled
        }
    }

    suspend fun setLicenseAccepted(accepted: Boolean) {
        context.dataStore.edit { it[Keys.LICENSE_ACCEPTED] = accepted }
    }

    suspend fun setPlayerVolume(volume: Int) {
        context.dataStore.edit { it[Keys.PLAYER_VOLUME] = volume.coerceIn(0, 100) }
    }

    suspend fun setPlayerSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYER_SPEED] = speed.coerceIn(0.5f, 2.0f) }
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
