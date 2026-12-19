package com.firmwarejourney.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirmwareJourneyUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesAndNavigatesAllFourTabsOffline() {
        // Dismiss first-launch onboarding walkthrough if visible
        runCatching {
            composeRule.onNodeWithText("Skip").performClick()
        }

        // Default Home / Welcome tab
        composeRule.onNodeWithText("Home").assertIsDisplayed()

        // Navigate to Modules
        composeRule.onNodeWithText("Modules").performClick()
        composeRule.onNodeWithText(" Create Module").assertIsDisplayed()

        // Navigate to Activity (Contribution Graph)
        composeRule.onNodeWithText("Activity").performClick()
        composeRule.onNodeWithText("Learning Activity").assertIsDisplayed()

        // Navigate to Settings
        composeRule.onNodeWithText("Settings").performClick()
        composeRule.onNodeWithText("Local Progress Backup").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()
    }
}
