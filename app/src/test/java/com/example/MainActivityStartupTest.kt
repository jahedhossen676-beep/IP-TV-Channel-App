package com.example

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.playback.configureAppCheck
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityStartupTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_launchesCleanlyAndRendersBrandAndFirstScreenWithoutCrash() {
        composeRule.waitForIdle()
        val activity = composeRule.activity
        assertNotNull("MainActivity instance should be created", activity)
        val hasFirebaseConfig = activity.resources.getIdentifier(
            "google_app_id",
            "string",
            activity.packageName
        ) != 0
        if (hasFirebaseConfig) {
            assertTrue(
                "FirebaseApp should be initialized when google-services config is present",
                FirebaseApp.getApps(activity).isNotEmpty()
            )
        }
        val authScreenNodes = composeRule.onAllNodes(
            hasTestTag("auth_screen"),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        val fallbackNodes = composeRule.onAllNodes(
            hasTestTag("firebase_unavailable_screen"),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertTrue(
            "Expected either auth_screen or firebase_unavailable_screen on startup",
            authScreenNodes.isNotEmpty() || fallbackNodes.isNotEmpty()
        )
        if (authScreenNodes.isNotEmpty()) {
            composeRule.onNodeWithTag("auth_screen").assertIsDisplayed()
            composeRule.onNodeWithText("IP TV Channel").assertIsDisplayed()
        } else {
            composeRule.onNodeWithTag("firebase_unavailable_screen").assertIsDisplayed()
        }
    }

    @Test
    fun configureAppCheck_andEnsureFirebaseInitialized_doNotThrow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val hasFirebaseConfig = context.resources.getIdentifier(
            "google_app_id",
            "string",
            context.packageName
        ) != 0
        val ready = ensureFirebaseInitialized(context)
        if (hasFirebaseConfig) {
            assertTrue("Expected ensureFirebaseInitialized to succeed with workspace config", ready)
        } else {
            assertFalse("Expected ensureFirebaseInitialized to return false safely without google-services.json", ready)
        }
        configureAppCheck(context, null)
    }

    @Test
    fun launchTheme_definesDarkObsidianWindowBackground() {
        val activity = composeRule.activity
        val typedValue = TypedValue()
        val resolved = activity.theme.resolveAttribute(android.R.attr.windowBackground, typedValue, true)
        assertTrue("Theme.MyApplication should resolve android:windowBackground", resolved)
        val bg = activity.window.decorView.background
        if (bg is ColorDrawable) {
            assertEquals(0xFF0A0A0D.toInt(), bg.color)
        } else {
            assertEquals(R.color.obsidian_black, typedValue.resourceId)
        }
    }

    @Test
    fun startupCrashRecorder_sanitizesPersistsReadsAndClearsReport() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        assertNull(StartupCrashRecorder.readLastCrash(context))

        val error = IllegalStateException(
            "Failure for user test@example.com password=MySecret123 jwt=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.sigXYZ with token abcdefghijklmnopqrstuvwxyz0123456789"
        )
        val report = StartupCrashRecorder.buildReport("main", error)
        assertTrue(report.contains("IllegalStateException"))
        assertTrue(report.contains("[redacted-email]"))
        assertTrue(report.contains("[redacted-jwt]"))
        assertTrue(report.contains("password=[redacted]"))
        assertTrue(report.contains("[redacted-token]"))
        assertFalse(report.contains("test@example.com"))
        assertFalse(report.contains("MySecret123"))
        assertFalse(report.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(report.contains("abcdefghijklmnopqrstuvwxyz0123456789"))

        StartupCrashRecorder.saveReport(context, report)
        val saved = StartupCrashRecorder.readLastCrash(context)
        assertNotNull(saved)
        assertTrue(saved!!.contains("IllegalStateException"))

        StartupCrashRecorder.clearLastCrash(context)
        assertNull(StartupCrashRecorder.readLastCrash(context))
    }
}
