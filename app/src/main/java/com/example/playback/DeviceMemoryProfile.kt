package com.example.playback

import android.app.ActivityManager
import android.content.Context

enum class DeviceMemoryTier {
    ULTRA_LOW_RAM,
    CONSTRAINED_4GB,
    HIGH_RAM
}

data class MemoryBudgetConfig(
    val tier: DeviceMemoryTier,
    val coilMemoryPercent: Double,
    val coilDiskCacheBytes: Long,
    val coilUseRgb565: Boolean,
    val coilCrossfade: Boolean,
    val exoMinBufferMs: Int,
    val exoMaxBufferMs: Int,
    val exoBufferForPlaybackMs: Int,
    val exoBufferAfterRebufferMs: Int,
    val exoTargetBufferBytes: Int,
    val firestoreCacheBytes: Long,
    val defaultMaxVideoWidth: Int = PlaybackQuality.MAX_8K_WIDTH,
    val defaultMaxVideoHeight: Int = PlaybackQuality.MAX_8K_HEIGHT,
    val forceHighestBitrate: Boolean = false,
    val maxLoadableRetryCount: Int = 4,
    val guestMaxRemoteChannels: Int = 1200,
    val guestMaxPerPriorityCountry: Int = 80
)

object DeviceMemoryProfile {
    private const val MB = 1024L * 1024L

    fun classifyMemoryTier(
        isLowRamFlag: Boolean,
        totalMemBytes: Long,
        maxHeapBytes: Long
    ): DeviceMemoryTier = when {
        isLowRamFlag ||
            (totalMemBytes in 1L..(2_500L * MB)) ||
            maxHeapBytes <= 256L * MB -> DeviceMemoryTier.ULTRA_LOW_RAM
        totalMemBytes in 1L..(4_500L * MB) -> DeviceMemoryTier.CONSTRAINED_4GB
        else -> DeviceMemoryTier.HIGH_RAM
    }

    fun budgetFor(tier: DeviceMemoryTier): MemoryBudgetConfig = when (tier) {
        DeviceMemoryTier.ULTRA_LOW_RAM -> MemoryBudgetConfig(
            tier = tier,
            coilMemoryPercent = 0.08,
            coilDiskCacheBytes = 24L * MB,
            coilUseRgb565 = true,
            coilCrossfade = false,
            exoMinBufferMs = 10_000,
            exoMaxBufferMs = 22_000,
            exoBufferForPlaybackMs = 750,
            exoBufferAfterRebufferMs = 1_900,
            exoTargetBufferBytes = 8 * 1024 * 1024,
            firestoreCacheBytes = 32L * MB,
            defaultMaxVideoWidth = 1280,
            defaultMaxVideoHeight = 720,
            forceHighestBitrate = false,
            maxLoadableRetryCount = 2,
            guestMaxRemoteChannels = 1000,
            guestMaxPerPriorityCountry = 60
        )
        DeviceMemoryTier.CONSTRAINED_4GB -> MemoryBudgetConfig(
            tier = tier,
            coilMemoryPercent = 0.11,
            coilDiskCacheBytes = 36L * MB,
            coilUseRgb565 = false,
            coilCrossfade = false,
            exoMinBufferMs = 14_000,
            exoMaxBufferMs = 32_000,
            exoBufferForPlaybackMs = 800,
            exoBufferAfterRebufferMs = 2_150,
            exoTargetBufferBytes = 14 * 1024 * 1024,
            firestoreCacheBytes = 40L * MB,
            defaultMaxVideoWidth = 1920,
            defaultMaxVideoHeight = 1080,
            forceHighestBitrate = false,
            maxLoadableRetryCount = 3,
            guestMaxRemoteChannels = 2500,
            guestMaxPerPriorityCountry = 140
        )
        DeviceMemoryTier.HIGH_RAM -> MemoryBudgetConfig(
            tier = tier,
            coilMemoryPercent = 0.16,
            coilDiskCacheBytes = 64L * MB,
            coilUseRgb565 = false,
            coilCrossfade = true,
            exoMinBufferMs = 18_000,
            exoMaxBufferMs = 45_000,
            exoBufferForPlaybackMs = 850,
            exoBufferAfterRebufferMs = 2_450,
            exoTargetBufferBytes = 28 * 1024 * 1024,
            firestoreCacheBytes = 80L * MB,
            defaultMaxVideoWidth = PlaybackQuality.MAX_8K_WIDTH,
            defaultMaxVideoHeight = PlaybackQuality.MAX_8K_HEIGHT,
            forceHighestBitrate = false,
            maxLoadableRetryCount = 4,
            guestMaxRemoteChannels = 5000,
            guestMaxPerPriorityCountry = 250
        )
    }

    fun budgetForContext(context: Context): MemoryBudgetConfig {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            runCatching { am.getMemoryInfo(memInfo) }
        }
        val tier = classifyMemoryTier(
            isLowRamFlag = am?.isLowRamDevice == true,
            totalMemBytes = memInfo.totalMem,
            maxHeapBytes = Runtime.getRuntime().maxMemory()
        )
        return budgetFor(tier)
    }
}
