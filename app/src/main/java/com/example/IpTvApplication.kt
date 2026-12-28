package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.playback.DeviceMemoryProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only crash report recorder that persists the latest uncaught exception
 * (without PII, tokens, or network upload) to app-private storage so a user can
 * view and copy the exact device stack trace on the next launch.
 *
 * Covers pre-onCreate / ContentProvider initialization (via attachBaseContext),
 * Main thread crashes, background Thread crashes, and uncaught Coroutine failures.
 */
object StartupCrashRecorder {
    private const val FILE_NAME = "last_crash_report.txt"
    private const val MAX_REPORT_CHARS = 4000
    private const val MAX_STACK_LINES = 28

    @Volatile
    private var installed = false

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var lastRecordedIdentity: Int = 0

    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    internal fun isInstalled(): Boolean = installed

    internal fun resetForTesting() {
        synchronized(this) {
            if (installed) {
                Thread.setDefaultUncaughtExceptionHandler(previousHandler)
                previousHandler = null
                installed = false
                appContextRef = null
                lastRecordedIdentity = 0
            }
        }
    }

    fun install(context: Context) {
        val appCtx = context.applicationContext ?: context
        appContextRef = appCtx
        if (installed) return
        synchronized(this) {
            if (installed) return
            val existing = Thread.getDefaultUncaughtExceptionHandler()
            previousHandler = existing
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordException(appCtx, thread.name, throwable)
                }
                existing?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun recordIfInstalled(threadName: String, throwable: Throwable) {
        if (!installed) return
        val ctx = appContextRef ?: return
        recordException(ctx, threadName, throwable)
    }

    fun recordException(context: Context, threadName: String, throwable: Throwable) {
        if (throwable is CancellationException) return
        val identity = System.identityHashCode(throwable)
        if (identity != 0 && identity == lastRecordedIdentity) return
        lastRecordedIdentity = identity
        val appCtx = context.applicationContext ?: context
        saveReport(appCtx, buildReport(threadName, throwable))
    }

    fun coroutineExceptionHandler(context: Context): CoroutineExceptionHandler {
        val appCtx = context.applicationContext ?: context
        return CoroutineExceptionHandler { _, throwable ->
            if (throwable is CancellationException) return@CoroutineExceptionHandler
            runCatching {
                recordException(appCtx, Thread.currentThread().name, throwable)
            }
        }
    }

    internal fun buildReport(threadName: String, throwable: Throwable): String {
        val timestamp = runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        }.getOrDefault("unknown-time")
        val sanitizedMessage = sanitize(throwable.message.orEmpty().ifBlank { "(no message)" })
        val header = buildString {
            appendLine("Time: $timestamp")
            appendLine("App: ${BuildConfig.APPLICATION_ID} v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Thread: $threadName")
            appendLine("Exception: ${throwable.javaClass.name}: $sanitizedMessage")
            appendLine("--- Stack Trace ---")
        }
        val traceLines = mutableListOf<String>()
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 3 && traceLines.size < MAX_STACK_LINES) {
            if (depth > 0) {
                traceLines.add("Caused by: ${current.javaClass.name}: ${sanitize(current.message.orEmpty())}")
            }
            val remaining = (MAX_STACK_LINES - traceLines.size).coerceAtLeast(1)
            current.stackTrace.take(remaining).forEach { frame ->
                traceLines.add("  at $frame")
            }
            current = current.cause?.takeIf { it !== current }
            depth++
        }
        return (header + traceLines.joinToString("\n")).take(MAX_REPORT_CHARS)
    }

    private fun sanitize(input: String): String = input
        .replace(Regex("[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}"), "[redacted-email]")
        .replace(Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+(?:\\.[A-Za-z0-9_-]+)?"), "[redacted-jwt]")
        .replace(
            Regex("(?i)(password|passwd|pwd|secret|token|apikey|api_key|authorization)\\s*([:=])\\s*\\S+"),
            "$1$2[redacted]"
        )
        .replace(Regex("[A-Za-z0-9_-]{32,}"), "[redacted-token]")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(300)

    internal fun reportFile(context: Context): File? {
        val baseDir = runCatching { context.filesDir ?: context.cacheDir }.getOrNull() ?: return null
        return File(baseDir, FILE_NAME)
    }

    internal fun saveReport(context: Context, report: String) {
        val file = reportFile(context) ?: return
        file.parentFile?.mkdirs()
        file.writeText(report.take(MAX_REPORT_CHARS), Charsets.UTF_8)
    }

    fun readLastCrash(context: Context): String? = runCatching {
        val file = reportFile(context) ?: return@runCatching null
        if (!file.exists()) null
        else file.readText(Charsets.UTF_8).trim().takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            val file = reportFile(context) ?: return@runCatching
            if (file.exists()) file.delete()
        }
    }
}

/**
 * Application entry point configuring pre-onCreate crash recording, Coil image caching,
 * RAM-tier memory bounds, and OS memory-pressure trimming so budget and 4GB RAM Android
 * devices stay responsive without crashing or hanging.
 */
class IpTvApplication : Application(), ImageLoaderFactory {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        runCatching {
            StartupCrashRecorder.install(this)
        }.onFailure { err ->
            Log.w("IpTvApplication", "Pre-onCreate StartupCrashRecorder setup skipped", err)
        }
    }

    override fun onCreate() {
        super.onCreate()
        runCatching {
            StartupCrashRecorder.install(this)
        }.onFailure { err ->
            Log.w("IpTvApplication", "StartupCrashRecorder setup skipped", err)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val budget = runCatching { DeviceMemoryProfile.budgetForContext(this) }
            .getOrNull()

        val builder = ImageLoader.Builder(this)
            .respectCacheHeaders(false)

        if (budget != null) {
            runCatching {
                MemoryCache.Builder(this)
                    .maxSizePercent(budget.coilMemoryPercent)
                    .build()
            }.getOrNull()?.let { cache ->
                builder.memoryCache { cache }
            }
            runCatching {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(budget.coilDiskCacheBytes)
                    .build()
            }.getOrNull()?.let { disk ->
                builder.diskCache { disk }
            }
            builder
                .bitmapConfig(if (budget.coilUseRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
                .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !budget.coilUseRgb565)
                .crossfade(budget.coilCrossfade)
        }
        return builder.build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                val cache = Coil.imageLoader(this).memoryCache ?: return@runCatching
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    cache.clear()
                } else {
                    cache.trimMemory(level)
                }
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching {
            Coil.imageLoader(this).memoryCache?.clear()
        }
    }
}

/**
 * Global Kotlin Coroutines ServiceLoader exception handler loaded automatically by
 * `kotlinx.coroutines` so uncaught exceptions inside any coroutine (UI, ViewModel,
 * IO, or Default dispatcher) are persisted by StartupCrashRecorder even on OEM ROMs
 * that alter ThreadGroup exception routing.
 */
class StartupCoroutineCrashHandler :
    AbstractCoroutineContextElement(CoroutineExceptionHandler),
    CoroutineExceptionHandler {
    override fun handleException(context: CoroutineContext, exception: Throwable) {
        if (exception is CancellationException) return
        runCatching {
            StartupCrashRecorder.recordIfInstalled(Thread.currentThread().name, exception)
        }
    }
}
