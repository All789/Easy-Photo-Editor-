package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.work.impl.WorkDatabase_Impl
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun workDatabaseImplNoArgConstructorExistsForStartupReflection() {
        val constructor = WorkDatabase_Impl::class.java.getDeclaredConstructor()
        assertNotNull(constructor)
        val instance = constructor.newInstance()
        assertNotNull(instance)
    }

    @Test
    fun appLaunchesNavigatesThroughSettingsPrivacyAndExitDialogWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertNotNull(context)

        // Intro screen -> skip to Home
        composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Home screen primary tools visible
        composeRule.onNodeWithTag("home_new_project_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_settings_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Settings dialog shows version & developer info
        composeRule.onNodeWithTag("home_settings_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Ismail Nurul Islam • Bangladesh").assertIsDisplayed()
        composeRule.onNodeWithTag("privacy_policy_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Privacy policy opens and returns back to Home
        composeRule.onNodeWithTag("privacy_back_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Back press on Home opens Exit panel with Yes/No
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_exit_dialog").assertIsDisplayed()

        // No dismisses Exit panel
        composeRule.onNodeWithTag("exit_app_no_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_new_project_card").assertIsDisplayed()

        // Back again + Yes finishes activity
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_app_yes_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
    }
}
