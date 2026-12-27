// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.daremediadownloader.android.data.DatabaseHelper
import com.daremediadownloader.android.data.LocalizationManager
import com.daremediadownloader.android.data.SettingsRepository
import com.daremediadownloader.android.service.GitHubService
import com.daremediadownloader.android.service.MultiSourceEngineService
import com.daremediadownloader.android.service.YtDlpEngineService

class DareMediaDownloaderApp : Application() {

    lateinit var localization: LocalizationManager
        private set
    lateinit var database: DatabaseHelper
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var ytDlpEngine: YtDlpEngineService
        private set
    lateinit var multiSourceEngine: MultiSourceEngineService
        private set
    lateinit var gitHubService: GitHubService
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        localization = LocalizationManager(this)
        database = DatabaseHelper(this)
        settingsRepository = SettingsRepository(this)
        ytDlpEngine = YtDlpEngineService(this)
        multiSourceEngine = MultiSourceEngineService(this, ytDlpEngine)
        gitHubService = GitHubService(database)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                getString(R.string.download_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.download_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val DOWNLOAD_CHANNEL_ID = "dmd_downloads_channel"
    }
}
