package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.os.Build
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.playback.DeviceMemoryProfile

/**
 * Application entry point configuring Coil image caching, RAM-tier memory bounds,
 * and OS memory-pressure trimming so budget and 4GB RAM Android devices stay responsive without hanging.
 */
class IpTvApplication : Application(), ImageLoaderFactory {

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
