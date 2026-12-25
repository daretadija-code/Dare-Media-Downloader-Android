// Dare Media Downloader 4.3 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLaunchInstrumentedTest {

    @get:Rule(order = 0)
    val permissionRule: GrantPermissionRule = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        GrantPermissionRule.grant()
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesInEnglishByDefaultAcceptsLicenseAndNavigatesMainTabs() {
        assertEquals("4.3", BuildConfig.VERSION_NAME)

        composeRule.waitForIdle()
        // Accept first-run GPL-3.0-only license dialog if displayed
        val agreeNodes = composeRule.onAllNodesWithText("I Agree").fetchSemanticsNodes()
        if (agreeNodes.isNotEmpty()) {
            composeRule.onNodeWithText("I Agree").performClick()
            composeRule.waitForIdle()
        }

        // Clean install MUST default to English (v4.3)
        composeRule.onNodeWithText("Dare Media Downloader 4.3").assertIsDisplayed()
        composeRule.onNodeWithText("Search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Downloads").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Player").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("More").performClick()
        composeRule.waitForIdle()
    }
}
