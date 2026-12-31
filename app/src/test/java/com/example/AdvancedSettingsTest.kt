package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.FavoriteChannel
import com.example.data.model.UiState
import com.example.data.preferences.AppPreferences
import com.example.playback.VideoQualityPreference
import com.example.settings.AppCacheCleaner
import com.example.settings.AppThemeMode
import com.example.settings.AppUserSettings
import com.example.settings.AppUserSettingsCodec
import com.example.settings.BufferProfile
import com.example.settings.ChannelViewMode
import com.example.settings.FontScaleOption
import com.example.settings.PlayerDecoderPreference
import com.example.settings.SettingsExperienceMode
import com.example.settings.ThemePresets
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.stringsFor
import com.example.ui.theme.IpTvChannelTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdvancedSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `codec round trip and backup validator protect against malformed json`() {
        val original = AppUserSettings(
            settingsMode = SettingsExperienceMode.ADVANCED,
            themeMode = AppThemeMode.CUSTOM,
            customPrimaryArgb = ThemePresets.NetflixCrimson.primaryArgb,
            cardCornerRadiusDp = 22,
            decoderPreference = PlayerDecoderPreference.HARDWARE,
            bufferProfile = BufferProfile.STABLE_HIGH,
            fontScaleOption = FontScaleOption.LARGE,
            highContrastMode = true
        )
        val encoded = AppUserSettingsCodec.encode(original)
        val parsed = AppUserSettingsCodec.tryDecodeValidatedBackup(encoded)
        assertTrue(parsed.isSuccess)
        assertEquals(original, parsed.getOrThrow())

        val invalid = AppUserSettingsCodec.tryDecodeValidatedBackup("""{"hello":"world"}""")
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `app preferences reset preserves update history and top level route`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppPreferences(context)
        prefs.setLastTopLevelRoute("explorer")
        prefs.recordUpdateHistoryEvent(
            com.example.data.preferences.AppUpdateHistoryEntry(
                previousVersionLabel = "v1.1 (2)",
                newVersionLabel = "v1.2 (3)",
                newVersionCode = 3,
                updatedAtMs = System.currentTimeMillis(),
                status = "INSTALLED"
            )
        )
        prefs.updateUserSettings {
            it.copy(
                themeMode = AppThemeMode.AMOLED,
                bufferProfile = BufferProfile.STABLE_HIGH,
                highContrastMode = true
            )
        }

        prefs.resetAppearanceOnly()
        val afterAppearanceReset = prefs.userSettingsFlow.first()
        assertEquals(AppThemeMode.DARK, afterAppearanceReset.themeMode)
        assertEquals(BufferProfile.STABLE_HIGH, afterAppearanceReset.bufferProfile)

        prefs.resetAllSafePreferences()
        val afterFullReset = prefs.userSettingsFlow.first()
        assertEquals(AppUserSettings(), afterFullReset)
        assertEquals("explorer", prefs.lastTopLevelRouteFlow.first())
        assertTrue(prefs.updateHistoryFlow.first().isNotEmpty())
    }

    @Test
    fun `cache cleaner removes temporary cache only and preserves databases and updates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File(context.cacheDir, "temp_logo_test.img").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(2048) { 7 })
        }
        val dbDir = File(context.filesDir.parentFile, "databases").apply { mkdirs() }
        val roomDb = File(dbDir, "iptv_local_catalog.db").apply { writeText("protected-room-db") }
        val updateDir = File(context.filesDir, "app_updates").apply { mkdirs() }
        val stagedApk = File(updateDir, "staged.apk").apply { writeText("protected-apk") }

        assertTrue(AppCacheCleaner.calculateCacheBytes(context) >= 2048L)
        val freed = AppCacheCleaner.clearTemporaryCachesOnly(context)
        assertTrue(freed >= 2048L)
        assertFalse(tempFile.exists())
        assertTrue("Room DB must remain untouched", roomDb.exists())
        assertTrue("Staged update APK must remain untouched", stagedApk.exists())
    }

    @Test
    fun `theme engine applies amoled black, custom primary color, and font scaling live`() {
        var resolvedBg = Color.Unspecified
        var resolvedPrimary = Color.Unspecified
        var resolvedFontScale = 1f

        val customSettings = AppUserSettings(
            themeMode = AppThemeMode.AMOLED,
            fontScaleOption = FontScaleOption.LARGE
        )
        composeRule.setContent {
            IpTvChannelTheme(userSettings = customSettings) {
                resolvedBg = MaterialTheme.colorScheme.background
                resolvedPrimary = MaterialTheme.colorScheme.primary
                resolvedFontScale = LocalDensity.current.fontScale
            }
        }
        composeRule.runOnIdle {
            assertEquals(Color.Black, resolvedBg)
            assertTrue(resolvedPrimary != Color.Unspecified)
            assertTrue(resolvedFontScale >= 1.10f)
        }
    }

    @Test
    fun `settings screen supports mode switch, search filter, and locked mandatory security notification`() {
        var capturedSettings = AppUserSettings(settingsMode = SettingsExperienceMode.SIMPLE)

        composeRule.setContent {
            IpTvChannelTheme(userSettings = capturedSettings) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.AUTO,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    userSettings = capturedSettings,
                    onUpdateUserSettings = { capturedSettings = it }
                )
            }
        }

        // Switch to Advanced Customization mode
        composeRule.onNodeWithTag("settings_mode_advanced").performClick()
        assertEquals(SettingsExperienceMode.ADVANCED, capturedSettings.settingsMode)

        // Filter via Search Bar for Backup & check mandatory security alert lock when searching Notifications
        composeRule.onNodeWithTag("settings_search_input").performTextInput("notification")
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_mandatory_security_notif_switch"))
        composeRule.onNodeWithTag("settings_mandatory_security_notif_switch")
            .assertIsDisplayed()
            .assertIsOn()
            .assertIsNotEnabled()
    }

    @Test
    fun `home screen respects showFavoritesSection and grid layout preferences`() {
        val sample = listOf(
            Channel(
                id = "c1",
                name = "Somoy Live",
                countryCode = "BD",
                countryName = "Bangladesh",
                countryFlag = "🇧🇩",
                category = "News TV",
                language = "Bengali",
                streamUrl = "https://example.com/somoy.m3u8",
                status = ChannelStatus.ACTIVE.value,
                featured = true
            )
        )
        val favs = listOf(
            FavoriteChannel(channelId = "c1", channelName = "Somoy Live", streamUrl = "https://example.com/somoy.m3u8")
        )
        val customHomeSettings = AppUserSettings(
            channelViewMode = ChannelViewMode.GRID,
            showFavoritesSection = true,
            showCategorySection = false
        )

        composeRule.setContent {
            IpTvChannelTheme(userSettings = customHomeSettings) {
                HomeScreen(
                    strings = stringsFor(AppLanguage.EN),
                    language = AppLanguage.EN,
                    channelsState = UiState.Success(sample),
                    countries = emptyList(),
                    categories = emptyList(),
                    favorites = favs,
                    watchHistory = emptyList(),
                    isAdmin = false,
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenSearch = {},
                    onOpenCountries = {},
                    onOpenCountry = {},
                    onOpenCategories = {},
                    onOpenCategory = {},
                    onOpenFavorites = {},
                    onOpenSettings = {},
                    onOpenAdmin = {},
                    userSettings = customHomeSettings
                )
            }
        }

        composeRule.onNodeWithTag("home_favorites_section").assertIsDisplayed()
    }
}
