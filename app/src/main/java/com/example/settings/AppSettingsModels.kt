package com.example.settings

import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SettingsExperienceMode(val key: String, val labelEn: String, val labelBn: String) {
    SIMPLE("simple", "Simple Mode", "সহজ মোড"),
    ADVANCED("advanced", "Advanced Customization", "অ্যাডভান্সড কাস্টমাইজেশন");

    companion object {
        fun fromKey(key: String?): SettingsExperienceMode =
            entries.firstOrNull { it.key == key } ?: SIMPLE
    }
}

enum class AppThemeMode(val key: String, val labelEn: String, val labelBn: String) {
    DARK("dark", "Dark Theme", "ডার্ক থিম"),
    LIGHT("light", "Light Theme", "লাইট থিম"),
    SYSTEM("system", "System Default", "সিস্টেম ডিফল্ট"),
    AMOLED("amoled", "AMOLED Black", "অ্যামোলেড ব্ল্যাক"),
    DYNAMIC("dynamic", "Dynamic Theme", "ডাইনামিক থিম"),
    CUSTOM("custom", "Custom Theme", "কাস্টম থিম");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

@Immutable
data class CustomThemePreset(
    val id: String,
    val name: String,
    val isDarkBase: Boolean,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val accentArgb: Long,
    val backgroundArgb: Long,
    val cardArgb: Long,
    val textArgb: Long,
    val navBarArgb: Long
)

object ThemePresets {
    val ElectricCobalt = CustomThemePreset(
        id = "electric_cobalt",
        name = "Electric Cobalt",
        isDarkBase = true,
        primaryArgb = 0xFF1E88FF,
        secondaryArgb = 0xFF8B5CF6,
        accentArgb = 0xFF60B6FF,
        backgroundArgb = 0xFF0A0A0D,
        cardArgb = 0xFF1A1A22,
        textArgb = 0xFFFFFFFF,
        navBarArgb = 0xFF121218
    )

    val NetflixCrimson = CustomThemePreset(
        id = "netflix_crimson",
        name = "Crimson Cinema",
        isDarkBase = true,
        primaryArgb = 0xFFE50914,
        secondaryArgb = 0xFFFF6B6B,
        accentArgb = 0xFFFF8A80,
        backgroundArgb = 0xFF09090C,
        cardArgb = 0xFF181418,
        textArgb = 0xFFFFFFFF,
        navBarArgb = 0xFF120F12
    )

    val EmeraldStream = CustomThemePreset(
        id = "emerald_stream",
        name = "Emerald Stream",
        isDarkBase = true,
        primaryArgb = 0xFF10B981,
        secondaryArgb = 0xFF0EA5E9,
        accentArgb = 0xFF34D399,
        backgroundArgb = 0xFF07110E,
        cardArgb = 0xFF10201B,
        textArgb = 0xFFF8FAFC,
        navBarArgb = 0xFF0B1814
    )

    val RoyalViolet = CustomThemePreset(
        id = "royal_violet",
        name = "Royal Violet",
        isDarkBase = true,
        primaryArgb = 0xFF8B5CF6,
        secondaryArgb = 0xFFEC4899,
        accentArgb = 0xFFC4B5FD,
        backgroundArgb = 0xFF0D0A18,
        cardArgb = 0xFF1B152C,
        textArgb = 0xFFFFFFFF,
        navBarArgb = 0xFF140F22
    )

    val DaylightSky = CustomThemePreset(
        id = "daylight_sky",
        name = "Daylight Sky",
        isDarkBase = false,
        primaryArgb = 0xFF1565C0,
        secondaryArgb = 0xFF6D28D9,
        accentArgb = 0xFF0284C7,
        backgroundArgb = 0xFFF4F7FC,
        cardArgb = 0xFFFFFFFF,
        textArgb = 0xFF091229,
        navBarArgb = 0xFFE8EFF9
    )

    val MidnightTeal = CustomThemePreset(
        id = "midnight_teal",
        name = "Midnight Teal",
        isDarkBase = true,
        primaryArgb = 0xFF14B8A6,
        secondaryArgb = 0xFF3B82F6,
        accentArgb = 0xFF5EEAD4,
        backgroundArgb = 0xFF061014,
        cardArgb = 0xFF102027,
        textArgb = 0xFFF1F5F9,
        navBarArgb = 0xFF0A181E
    )

    val all: List<CustomThemePreset> = listOf(
        ElectricCobalt,
        NetflixCrimson,
        EmeraldStream,
        RoyalViolet,
        MidnightTeal,
        DaylightSky
    )

    fun byId(id: String?): CustomThemePreset? = all.firstOrNull { it.id == id }
}

enum class HomeLayoutMode(val key: String, val label: String) {
    STANDARD("standard", "Showcase"),
    COMPACT("compact", "Compact"),
    CLASSIC("classic", "Classic Directory");

    companion object {
        fun fromKey(key: String?): HomeLayoutMode = entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

enum class ChannelViewMode(val key: String, val label: String) {
    LIST("list", "List View"),
    GRID("grid", "Grid View");

    companion object {
        fun fromKey(key: String?): ChannelViewMode = entries.firstOrNull { it.key == key } ?: LIST
    }
}

enum class ChannelCardStyle(val key: String, val label: String) {
    ELEVATED("elevated", "Elevated"),
    OUTLINED("outlined", "Outlined"),
    COMPACT("compact", "Minimal");

    companion object {
        fun fromKey(key: String?): ChannelCardStyle = entries.firstOrNull { it.key == key } ?: ELEVATED
    }
}

enum class LogoSizeOption(val key: String, val label: String, val sizeDp: Int) {
    SMALL("small", "Small", 42),
    MEDIUM("medium", "Medium", 54),
    LARGE("large", "Large", 66);

    companion object {
        fun fromKey(key: String?): LogoSizeOption = entries.firstOrNull { it.key == key } ?: MEDIUM
    }
}

enum class ChannelTextSizeOption(val key: String, val label: String, val scale: Float) {
    COMPACT("compact", "Compact", 0.90f),
    NORMAL("normal", "Standard", 1.00f),
    LARGE("large", "Large", 1.16f);

    companion object {
        fun fromKey(key: String?): ChannelTextSizeOption = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

enum class HomeContentOrder(val key: String, val label: String) {
    DEFAULT("default", "Balanced (Default)"),
    LIVE_FIRST("live_first", "Live Channels First"),
    PERSONAL_FIRST("personal_first", "Favorites & History First");

    companion object {
        fun fromKey(key: String?): HomeContentOrder = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

enum class PlaybackEngineMode(val key: String, val label: String) {
    EXOPLAYER_HYBRID("exo_hybrid", "ExoPlayer + Official Fallback"),
    EXOPLAYER_DIRECT("exo_direct", "ExoPlayer Direct");

    companion object {
        fun fromKey(key: String?): PlaybackEngineMode = entries.firstOrNull { it.key == key } ?: EXOPLAYER_HYBRID
    }
}

enum class ScreenOrientationPref(val key: String, val label: String) {
    AUTO_ROTATE("auto", "Auto (Sensor)"),
    LANDSCAPE("landscape", "Landscape Lock"),
    PORTRAIT("portrait", "Portrait Lock");

    companion object {
        fun fromKey(key: String?): ScreenOrientationPref = entries.firstOrNull { it.key == key } ?: AUTO_ROTATE
    }
}

enum class PlayerDecoderPreference(val key: String, val label: String) {
    AUTO("auto", "Auto (Recommended)"),
    HARDWARE("hardware", "Hardware Decoder"),
    SOFTWARE("software", "Software Decoder");

    companion object {
        fun fromKey(key: String?): PlayerDecoderPreference = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class BufferProfile(val key: String, val label: String, val extraStallMs: Long) {
    LOW_LATENCY("low_latency", "Low Latency (Fast Start)", -1_500L),
    BALANCED("balanced", "Balanced", 0L),
    STABLE_HIGH("stable", "Smooth Buffer (Anti-Freeze)", 3_000L);

    companion object {
        fun fromKey(key: String?): BufferProfile = entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

enum class AspectRatioMode(val key: String, val label: String) {
    FIT("fit", "Fit Screen"),
    FILL_CROP("crop", "Fill / Crop"),
    RATIO_16_9("16_9", "16:9 Widescreen"),
    RATIO_4_3("4_3", "4:3 Classic");

    companion object {
        fun fromKey(key: String?): AspectRatioMode = entries.firstOrNull { it.key == key } ?: FIT
    }
}

enum class DateFormatOption(val key: String, val pattern: String, val label: String) {
    DD_MM_YYYY("dmy", "dd/MM/yyyy", "DD/MM/YYYY"),
    MM_DD_YYYY("mdy", "MM/dd/yyyy", "MM/DD/YYYY"),
    YYYY_MM_DD("ymd", "yyyy-MM-dd", "YYYY-MM-DD"),
    MEDIUM_TEXT("med", "MMM d, yyyy", "Dec 30, 2026");

    companion object {
        fun fromKey(key: String?): DateFormatOption = entries.firstOrNull { it.key == key } ?: MEDIUM_TEXT
    }
}

enum class TimeFormatOption(val key: String, val pattern24: Boolean, val label: String) {
    HOUR_12("12h", false, "12-Hour (AM/PM)"),
    HOUR_24("24h", true, "24-Hour");

    companion object {
        fun fromKey(key: String?): TimeFormatOption = entries.firstOrNull { it.key == key } ?: HOUR_12
    }
}

enum class TimeZoneOption(val key: String, val zoneId: String?, val label: String) {
    SYSTEM("system", null, "Device Time Zone"),
    DHAKA("dhaka", "Asia/Dhaka", "Bangladesh (UTC+6)"),
    INDIA("india", "Asia/Kolkata", "India (UTC+5:30)"),
    UTC("utc", "UTC", "UTC / GMT");

    companion object {
        fun fromKey(key: String?): TimeZoneOption = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class ChannelRegionPref(val key: String, val label: String) {
    GLOBAL("global", "Global Mix"),
    HOME_COUNTRY_FIRST("country_first", "Default Country First"),
    SOUTH_ASIA("south_asia", "South Asia Priority");

    companion object {
        fun fromKey(key: String?): ChannelRegionPref = entries.firstOrNull { it.key == key } ?: GLOBAL
    }
}

enum class FontScaleOption(val key: String, val label: String, val scale: Float) {
    SMALL("small", "Small", 0.90f),
    NORMAL("normal", "Default", 1.00f),
    LARGE("large", "Large", 1.12f),
    EXTRA_LARGE("xl", "Extra Large", 1.24f);

    companion object {
        fun fromKey(key: String?): FontScaleOption = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

@Immutable
data class AppUserSettings(
    // Mode
    val settingsMode: SettingsExperienceMode = SettingsExperienceMode.SIMPLE,

    // Appearance & Theme
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val customPresetId: String = ThemePresets.ElectricCobalt.id,
    val customPrimaryArgb: Long = ThemePresets.ElectricCobalt.primaryArgb,
    val customSecondaryArgb: Long = ThemePresets.ElectricCobalt.secondaryArgb,
    val customAccentArgb: Long = ThemePresets.ElectricCobalt.accentArgb,
    val customBackgroundArgb: Long = ThemePresets.ElectricCobalt.backgroundArgb,
    val customCardArgb: Long = ThemePresets.ElectricCobalt.cardArgb,
    val customTextArgb: Long = ThemePresets.ElectricCobalt.textArgb,
    val customNavBarArgb: Long = ThemePresets.ElectricCobalt.navBarArgb,

    // Home Screen Customization
    val homeLayoutMode: HomeLayoutMode = HomeLayoutMode.STANDARD,
    val channelViewMode: ChannelViewMode = ChannelViewMode.LIST,
    val channelCardStyle: ChannelCardStyle = ChannelCardStyle.ELEVATED,
    val cardCornerRadiusDp: Int = 16,
    val channelLogoSize: LogoSizeOption = LogoSizeOption.MEDIUM,
    val channelNameTextSize: ChannelTextSizeOption = ChannelTextSizeOption.NORMAL,
    val showCategorySection: Boolean = true,
    val showRecentlyWatched: Boolean = true,
    val showFavoritesSection: Boolean = true,
    val homeContentOrder: HomeContentOrder = HomeContentOrder.DEFAULT,
    val defaultCountryCode: String = "BD",

    // Video Player Settings
    val playbackEngineMode: PlaybackEngineMode = PlaybackEngineMode.EXOPLAYER_HYBRID,
    val autoPlayEnabled: Boolean = true,
    val autoFullscreen: Boolean = false,
    val screenOrientationPref: ScreenOrientationPref = ScreenOrientationPref.AUTO_ROTATE,
    val keepScreenOn: Boolean = true,
    val decoderPreference: PlayerDecoderPreference = PlayerDecoderPreference.AUTO,
    val bufferProfile: BufferProfile = BufferProfile.BALANCED,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val subtitlesEnabled: Boolean = true,
    val preferredAudioLanguage: String = "",
    val playerGesturesEnabled: Boolean = true,

    // Language & Region
    val dateFormat: DateFormatOption = DateFormatOption.MEDIUM_TEXT,
    val timeFormat: TimeFormatOption = TimeFormatOption.HOUR_12,
    val timeZoneOption: TimeZoneOption = TimeZoneOption.SYSTEM,
    val channelRegionPref: ChannelRegionPref = ChannelRegionPref.GLOBAL,

    // Notification Settings (security/forced alerts remain mandatory & cannot be disabled)
    val updateCheckNotificationEnabled: Boolean = true,
    val downloadProgressNotificationEnabled: Boolean = true,
    val updateReadyNotificationEnabled: Boolean = true,
    val generalNotificationEnabled: Boolean = true,
    val notificationSoundEnabled: Boolean = false,

    // Playback & Network
    val autoRetryPlayback: Boolean = true,
    val connectionTimeoutSeconds: Int = 10,

    // Accessibility & Experience
    val fontScaleOption: FontScaleOption = FontScaleOption.NORMAL,
    val highContrastMode: Boolean = false,
    val reduceAnimation: Boolean = false,
    val uiAnimationsEnabled: Boolean = true,
    val largeTouchTarget: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true
) {
    val effectiveAnimationsEnabled: Boolean
        get() = uiAnimationsEnabled && !reduceAnimation

    fun withPreset(preset: CustomThemePreset): AppUserSettings = copy(
        themeMode = AppThemeMode.CUSTOM,
        customPresetId = preset.id,
        customPrimaryArgb = preset.primaryArgb,
        customSecondaryArgb = preset.secondaryArgb,
        customAccentArgb = preset.accentArgb,
        customBackgroundArgb = preset.backgroundArgb,
        customCardArgb = preset.cardArgb,
        customTextArgb = preset.textArgb,
        customNavBarArgb = preset.navBarArgb
    )
}

object AppUserSettingsCodec {
    fun encode(settings: AppUserSettings): String = JSONObject()
        .put("version", 1)
        .put("settingsMode", settings.settingsMode.key)
        .put("themeMode", settings.themeMode.key)
        .put("customPresetId", settings.customPresetId)
        .put("customPrimaryArgb", settings.customPrimaryArgb)
        .put("customSecondaryArgb", settings.customSecondaryArgb)
        .put("customAccentArgb", settings.customAccentArgb)
        .put("customBackgroundArgb", settings.customBackgroundArgb)
        .put("customCardArgb", settings.customCardArgb)
        .put("customTextArgb", settings.customTextArgb)
        .put("customNavBarArgb", settings.customNavBarArgb)
        .put("homeLayoutMode", settings.homeLayoutMode.key)
        .put("channelViewMode", settings.channelViewMode.key)
        .put("channelCardStyle", settings.channelCardStyle.key)
        .put("cardCornerRadiusDp", settings.cardCornerRadiusDp.coerceIn(6, 28))
        .put("channelLogoSize", settings.channelLogoSize.key)
        .put("channelNameTextSize", settings.channelNameTextSize.key)
        .put("showCategorySection", settings.showCategorySection)
        .put("showRecentlyWatched", settings.showRecentlyWatched)
        .put("showFavoritesSection", settings.showFavoritesSection)
        .put("homeContentOrder", settings.homeContentOrder.key)
        .put("defaultCountryCode", settings.defaultCountryCode.uppercase().take(8))
        .put("playbackEngineMode", settings.playbackEngineMode.key)
        .put("autoPlayEnabled", settings.autoPlayEnabled)
        .put("autoFullscreen", settings.autoFullscreen)
        .put("screenOrientationPref", settings.screenOrientationPref.key)
        .put("keepScreenOn", settings.keepScreenOn)
        .put("decoderPreference", settings.decoderPreference.key)
        .put("bufferProfile", settings.bufferProfile.key)
        .put("defaultAspectRatio", settings.defaultAspectRatio.key)
        .put("subtitlesEnabled", settings.subtitlesEnabled)
        .put("preferredAudioLanguage", settings.preferredAudioLanguage.take(12))
        .put("playerGesturesEnabled", settings.playerGesturesEnabled)
        .put("dateFormat", settings.dateFormat.key)
        .put("timeFormat", settings.timeFormat.key)
        .put("timeZoneOption", settings.timeZoneOption.key)
        .put("channelRegionPref", settings.channelRegionPref.key)
        .put("updateCheckNotificationEnabled", settings.updateCheckNotificationEnabled)
        .put("downloadProgressNotificationEnabled", settings.downloadProgressNotificationEnabled)
        .put("updateReadyNotificationEnabled", settings.updateReadyNotificationEnabled)
        .put("generalNotificationEnabled", settings.generalNotificationEnabled)
        .put("notificationSoundEnabled", settings.notificationSoundEnabled)
        .put("autoRetryPlayback", settings.autoRetryPlayback)
        .put("connectionTimeoutSeconds", settings.connectionTimeoutSeconds.coerceIn(5, 20))
        .put("fontScaleOption", settings.fontScaleOption.key)
        .put("highContrastMode", settings.highContrastMode)
        .put("reduceAnimation", settings.reduceAnimation)
        .put("uiAnimationsEnabled", settings.uiAnimationsEnabled)
        .put("largeTouchTarget", settings.largeTouchTarget)
        .put("hapticFeedbackEnabled", settings.hapticFeedbackEnabled)
        .toString()

    fun decode(raw: String?): AppUserSettings {
        if (raw.isNullOrBlank()) return AppUserSettings()
        return runCatching {
            val obj = JSONObject(raw)
            AppUserSettings(
                settingsMode = SettingsExperienceMode.fromKey(obj.optString("settingsMode")),
                themeMode = AppThemeMode.fromKey(obj.optString("themeMode")),
                customPresetId = obj.optString("customPresetId").ifBlank { ThemePresets.ElectricCobalt.id },
                customPrimaryArgb = obj.optLong("customPrimaryArgb", ThemePresets.ElectricCobalt.primaryArgb),
                customSecondaryArgb = obj.optLong("customSecondaryArgb", ThemePresets.ElectricCobalt.secondaryArgb),
                customAccentArgb = obj.optLong("customAccentArgb", ThemePresets.ElectricCobalt.accentArgb),
                customBackgroundArgb = obj.optLong("customBackgroundArgb", ThemePresets.ElectricCobalt.backgroundArgb),
                customCardArgb = obj.optLong("customCardArgb", ThemePresets.ElectricCobalt.cardArgb),
                customTextArgb = obj.optLong("customTextArgb", ThemePresets.ElectricCobalt.textArgb),
                customNavBarArgb = obj.optLong("customNavBarArgb", ThemePresets.ElectricCobalt.navBarArgb),
                homeLayoutMode = HomeLayoutMode.fromKey(obj.optString("homeLayoutMode")),
                channelViewMode = ChannelViewMode.fromKey(obj.optString("channelViewMode")),
                channelCardStyle = ChannelCardStyle.fromKey(obj.optString("channelCardStyle")),
                cardCornerRadiusDp = obj.optInt("cardCornerRadiusDp", 16).coerceIn(6, 28),
                channelLogoSize = LogoSizeOption.fromKey(obj.optString("channelLogoSize")),
                channelNameTextSize = ChannelTextSizeOption.fromKey(obj.optString("channelNameTextSize")),
                showCategorySection = obj.optBoolean("showCategorySection", true),
                showRecentlyWatched = obj.optBoolean("showRecentlyWatched", true),
                showFavoritesSection = obj.optBoolean("showFavoritesSection", true),
                homeContentOrder = HomeContentOrder.fromKey(obj.optString("homeContentOrder")),
                defaultCountryCode = obj.optString("defaultCountryCode", "BD").uppercase().take(8),
                playbackEngineMode = PlaybackEngineMode.fromKey(obj.optString("playbackEngineMode")),
                autoPlayEnabled = obj.optBoolean("autoPlayEnabled", true),
                autoFullscreen = obj.optBoolean("autoFullscreen", false),
                screenOrientationPref = ScreenOrientationPref.fromKey(obj.optString("screenOrientationPref")),
                keepScreenOn = obj.optBoolean("keepScreenOn", true),
                decoderPreference = PlayerDecoderPreference.fromKey(obj.optString("decoderPreference")),
                bufferProfile = BufferProfile.fromKey(obj.optString("bufferProfile")),
                defaultAspectRatio = AspectRatioMode.fromKey(obj.optString("defaultAspectRatio")),
                subtitlesEnabled = obj.optBoolean("subtitlesEnabled", true),
                preferredAudioLanguage = obj.optString("preferredAudioLanguage", "").take(12),
                playerGesturesEnabled = obj.optBoolean("playerGesturesEnabled", true),
                dateFormat = DateFormatOption.fromKey(obj.optString("dateFormat")),
                timeFormat = TimeFormatOption.fromKey(obj.optString("timeFormat")),
                timeZoneOption = TimeZoneOption.fromKey(obj.optString("timeZoneOption")),
                channelRegionPref = ChannelRegionPref.fromKey(obj.optString("channelRegionPref")),
                updateCheckNotificationEnabled = obj.optBoolean("updateCheckNotificationEnabled", true),
                downloadProgressNotificationEnabled = obj.optBoolean("downloadProgressNotificationEnabled", true),
                updateReadyNotificationEnabled = obj.optBoolean("updateReadyNotificationEnabled", true),
                generalNotificationEnabled = obj.optBoolean("generalNotificationEnabled", true),
                notificationSoundEnabled = obj.optBoolean("notificationSoundEnabled", false),
                autoRetryPlayback = obj.optBoolean("autoRetryPlayback", true),
                connectionTimeoutSeconds = obj.optInt("connectionTimeoutSeconds", 10).coerceIn(5, 20),
                fontScaleOption = FontScaleOption.fromKey(obj.optString("fontScaleOption")),
                highContrastMode = obj.optBoolean("highContrastMode", false),
                reduceAnimation = obj.optBoolean("reduceAnimation", false),
                uiAnimationsEnabled = obj.optBoolean("uiAnimationsEnabled", true),
                largeTouchTarget = obj.optBoolean("largeTouchTarget", false),
                hapticFeedbackEnabled = obj.optBoolean("hapticFeedbackEnabled", true)
            )
        }.getOrDefault(AppUserSettings())
    }

    /**
     * Strict backup validator before importing user JSON backup.
     */
    fun tryDecodeValidatedBackup(raw: String): Result<AppUserSettings> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Backup data is empty."))
        }
        return runCatching {
            val obj = JSONObject(trimmed)
            if (!obj.has("themeMode") && !obj.has("settingsMode") && !obj.has("homeLayoutMode")) {
                error("This JSON does not look like an IP TV Channel settings backup.")
            }
            decode(trimmed)
        }
    }
}

fun formatTimestampWithSettings(
    timestampMs: Long,
    settings: AppUserSettings,
    includeTime: Boolean = false
): String {
    if (timestampMs <= 0L) return "Recent"
    val timePart = if (settings.timeFormat.pattern24) "HH:mm" else "h:mm a"
    val pattern = if (includeTime) "${settings.dateFormat.pattern} • $timePart" else settings.dateFormat.pattern
    return runCatching {
        val sdf = SimpleDateFormat(pattern, Locale.getDefault())
        settings.timeZoneOption.zoneId?.let { sdf.timeZone = TimeZone.getTimeZone(it) }
        sdf.format(Date(timestampMs))
    }.getOrDefault("Recent")
}

fun isArgbDark(argb: Long): Boolean {
    val r = ((argb shr 16) and 0xFFL) / 255.0
    val g = ((argb shr 8) and 0xFFL) / 255.0
    val b = (argb and 0xFFL) / 255.0
    val luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b
    return luminance < 0.5
}

@Immutable
data class SettingsAccountSummary(
    val isGuest: Boolean = false,
    val displayName: String = "Guest Viewer",
    val email: String = "",
    val roleLabel: String = "Standard Viewer",
    val signedInSinceMs: Long = 0L
)

object AppCacheCleaner {
    fun calculateCacheBytes(context: android.content.Context): Long {
        var total = 0L
        val dirs = listOfNotNull(
            runCatching { context.cacheDir }.getOrNull(),
            runCatching { context.codeCacheDir }.getOrNull(),
            runCatching { context.externalCacheDir }.getOrNull()
        ).distinctBy { it.absolutePath }
        dirs.forEach { dir ->
            total += directorySizeBytes(dir)
        }
        return total
    }

    /**
     * Deletes ONLY temporary OS/image cache files in cacheDir / codeCacheDir / externalCacheDir.
     * Never touches Room databases (30,351 channels), DataStore preferences, Auth sessions,
     * Favorites, Watch History, or staged APK updates in filesDir.
     */
    fun clearTemporaryCachesOnly(context: android.content.Context): Long {
        val before = calculateCacheBytes(context)
        val dirs = listOfNotNull(
            runCatching { context.cacheDir }.getOrNull(),
            runCatching { context.codeCacheDir }.getOrNull(),
            runCatching { context.externalCacheDir }.getOrNull()
        ).distinctBy { it.absolutePath }
        dirs.forEach { dir ->
            clearDirectoryChildren(dir)
        }
        val after = calculateCacheBytes(context)
        return (before - after).coerceAtLeast(0L)
    }

    fun formatByteSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun directorySizeBytes(file: java.io.File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length().coerceAtLeast(0L)
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += directorySizeBytes(child)
        }
        return sum
    }

    private fun clearDirectoryChildren(dir: java.io.File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }
}

