package com.example

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCrashReportFlowTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        runBlocking {
            AppPreferences(context).setGuestMode(false)
        }
    }

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        runBlocking {
            AppPreferences(context).setGuestMode(false)
        }
    }

    @Test
    fun previousCrashReportScreen_displaysCopiesAndContinuesToAuthScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleReport = StartupCrashRecorder.buildReport(
            threadName = "main",
            throwable = RuntimeException("Simulated startup device failure")
        )
        StartupCrashRecorder.saveReport(context, sampleReport)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("startup_crash_report_screen").assertIsDisplayed()
            composeRule.onNodeWithText("Previous Crash Report").assertIsDisplayed()

            composeRule.onNodeWithTag("copy_crash_report_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
            assertNotNull("Expected crash log in clipboard", clipText)
            assertTrue(clipText!!.contains("Simulated startup device failure"))

            composeRule.onNodeWithTag("dismiss_crash_report_button").performScrollTo().performClick()
            composeRule.waitForIdle()

            assertNull(
                "Crash report file should be cleared after Continue to App",
                StartupCrashRecorder.readLastCrash(context)
            )
            val hasFirebaseConfig = context.resources.getIdentifier(
                "google_app_id",
                "string",
                context.packageName
            ) != 0
            if (hasFirebaseConfig) {
                composeRule.onNodeWithTag("auth_screen").assertIsDisplayed()
            } else {
                composeRule.onNodeWithTag("firebase_unavailable_screen").assertIsDisplayed()
            }
        }
    }

    @Test
    fun guestModeColdStart_rendersHomeScreenOrMissingConfigWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        runBlocking {
            AppPreferences(context).setGuestMode(true)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            val hasFirebaseConfig = context.resources.getIdentifier(
                "google_app_id",
                "string",
                context.packageName
            ) != 0
            val expectedTag = if (hasFirebaseConfig) "home_screen" else "firebase_unavailable_screen"
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag(expectedTag), useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeRule.onNodeWithTag(expectedTag).assertIsDisplayed()
            assertNull(
                "No crash should be recorded during Guest/Home cold start",
                StartupCrashRecorder.readLastCrash(context)
            )
        }
    }
}
