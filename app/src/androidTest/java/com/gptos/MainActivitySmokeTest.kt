package com.gptos

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeControlCenterSettingsAndStoreAreReachable() {
        composeRule.onNodeWithText("Welcome back").assertExists()

        composeRule.onNodeWithContentDescription("Control center").performClick()
        composeRule.onNodeWithText("Open Settings").performClick()
        composeRule.onNodeWithText("Dark appearance").assertExists()
        composeRule.onNodeWithText("Desktop wallpaper").assertExists()

        composeRule.onNodeWithContentDescription("Control center").performClick()
        composeRule.onNodeWithText("App Store").performClick()
        composeRule.onNodeWithText("GptOS Store").assertExists()
        composeRule.onNodeWithText("Calculator").assertExists()
    }
}
