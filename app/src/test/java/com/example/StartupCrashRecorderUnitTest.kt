package com.example

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AuthDiagnostics
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.ServiceLoader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StartupCrashRecorderUnitTest {

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        StartupCrashRecorder.install(context)
    }

    @Test
    fun appPreferences_andAuthDiagnosticsWebClientId_workCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        assertTrue(prefs.darkModeFlow.first())
        assertTrue(prefs.backgroundPlayFlow.first())
        assertEquals(false, prefs.guestModeFlow.first())

        val webClientId = AuthDiagnostics.resolveWebClientId(context)
        assertNotNull("Expected valid Firebase Web OAuth Client ID", webClientId)
        assertTrue(webClientId!!.endsWith(".apps.googleusercontent.com"))
    }

    @Test
    fun applicationAttachBaseContext_installsCrashRecorderBeforeOnCreate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.resetForTesting()
        assertFalse(StartupCrashRecorder.isInstalled())

        val app = IpTvApplication()
        val attachMethod = ContextWrapper::class.java.getDeclaredMethod("attachBaseContext", Context::class.java)
        attachMethod.isAccessible = true
        attachMethod.invoke(app, ContextWrapper(context))

        assertTrue(
            "StartupCrashRecorder must be installed during attachBaseContext before ContentProviders/onCreate",
            StartupCrashRecorder.isInstalled()
        )
    }

    @Test
    fun crashRecorder_capturesMainBackgroundThreadAndCoroutineExceptions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        StartupCrashRecorder.clearLastCrash(context)
        StartupCrashRecorder.resetForTesting()

        val originalDefault = Thread.getDefaultUncaughtExceptionHandler()
        try {
            // 1. Main-thread uncaught exception handler dispatch + previous handler chaining
            val mainPreviousCalled = CountDownLatch(1)
            Thread.setDefaultUncaughtExceptionHandler { _, _ ->
                mainPreviousCalled.countDown()
            }
            StartupCrashRecorder.install(context)
            val installedHandler = Thread.getDefaultUncaughtExceptionHandler()!!
            installedHandler.uncaughtException(
                Thread("main-sim"),
                IllegalStateException("Main thread startup crash user@test.com")
            )
            assertTrue(mainPreviousCalled.await(2, TimeUnit.SECONDS))
            val mainReport = StartupCrashRecorder.readLastCrash(context)
            assertNotNull(mainReport)
            assertTrue(mainReport!!.contains("Thread: main-sim"))
            assertTrue(mainReport.contains("IllegalStateException"))
            assertTrue(mainReport.contains("[redacted-email]"))

            // 2. Background Thread uncaught exception
            StartupCrashRecorder.clearLastCrash(context)
            StartupCrashRecorder.resetForTesting()
            val bgLatch = CountDownLatch(1)
            val previousWasInvoked = AtomicBoolean(false)
            Thread.setDefaultUncaughtExceptionHandler { _, _ ->
                previousWasInvoked.set(true)
                bgLatch.countDown()
            }
            StartupCrashRecorder.install(context)
            val worker = Thread({
                throw RuntimeException("Background worker token=secretValue999 crash")
            }, "bg-worker-test")
            worker.start()
            worker.join(3000)
            assertTrue(bgLatch.await(2, TimeUnit.SECONDS))
            assertTrue(previousWasInvoked.get())
            val bgReport = StartupCrashRecorder.readLastCrash(context)
            assertNotNull(bgReport)
            assertTrue(bgReport!!.contains("Thread: bg-worker-test"))
            assertTrue(bgReport.contains("token=[redacted]"))
            assertFalse(bgReport.contains("secretValue999"))

            // 3. Global CoroutineExceptionHandler registered via META-INF/services
            StartupCrashRecorder.clearLastCrash(context)
            val loadedHandlers = ServiceLoader.load(
                CoroutineExceptionHandler::class.java,
                IpTvApplication::class.java.classLoader
            ).toList()
            val globalCoroutineHandler = loadedHandlers.firstOrNull {
                it is StartupCoroutineCrashHandler
            }
            assertNotNull(
                "StartupCoroutineCrashHandler must be discoverable via ServiceLoader",
                globalCoroutineHandler
            )
            globalCoroutineHandler!!.handleException(
                Dispatchers.Default,
                IllegalArgumentException("Uncaught coroutine failure")
            )
            val corReport = StartupCrashRecorder.readLastCrash(context)
            assertNotNull(corReport)
            assertTrue(corReport!!.contains("Uncaught coroutine failure"))

            // 4. Explicit StartupCrashRecorder.coroutineExceptionHandler on SupervisorJob
            StartupCrashRecorder.clearLastCrash(context)
            val handlerJob = CoroutineScope(
                SupervisorJob() + Dispatchers.Default + StartupCrashRecorder.coroutineExceptionHandler(context)
            ).launch {
                throw UnsupportedOperationException("Supervised coroutine failure")
            }
            runBlocking { handlerJob.join() }
            val supervisedReport = StartupCrashRecorder.readLastCrash(context)
            assertNotNull(supervisedReport)
            assertTrue(supervisedReport!!.contains("Supervised coroutine failure"))
        } finally {
            StartupCrashRecorder.resetForTesting()
            Thread.setDefaultUncaughtExceptionHandler(originalDefault)
            StartupCrashRecorder.install(context)
        }
    }
}
