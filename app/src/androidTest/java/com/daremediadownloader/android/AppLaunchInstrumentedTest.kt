// Dare Media Downloader 4.2 for Android — Original software by Darko Tadić
// Copyright (C) 2026 Darko Tadić
// SPDX-License-Identifier: GPL-3.0-only

package com.daremediadownloader.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppLaunchInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesAcceptsLicenseAndNavigatesMainTabs() {
        assertEquals("4.2", BuildConfig.VERSION_NAME)

        // Accept first-run GPL-3.0-only license dialog if displayed
        composeRule.waitForIdle()
        val agreeNodes = composeRule.onAllNodesWithText("I Agree").fetchSemanticsNodes()
        if (agreeNodes.isNotEmpty()) {
            composeRule.onNodeWithText("I Agree").performClick()
            composeRule.waitForIdle()
        }

        // Verify Home and main navigation tabs render cleanly
        composeRule.onNodeWithText("Dare Media Downloader 4.2").assertIsDisplayed()
        composeRule.onNodeWithText("Pretraga").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Preuzimanja").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Plejer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Više").performClick()
        composeRule.waitForIdle()
    }
}
