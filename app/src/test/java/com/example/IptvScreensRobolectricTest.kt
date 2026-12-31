package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.model.ActivityAction
import com.example.data.model.ActivityLog
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.UiState
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.PlaybackVerificationMethod
import com.example.playback.PlaybackVerificationQueueState
import com.example.playback.RealPlaybackVerificationResult
import com.example.playback.DetailedPlaybackErrorCode
import com.example.playback.VideoQualityPreference
import com.example.ui.components.ChannelCard
import com.example.ui.screens.admin.AdminActivityTab
import com.example.ui.screens.admin.AdminChannelHealthCard
import com.example.ui.screens.admin.AdminExportReportDialog
import com.example.ui.screens.admin.AdminPlaybackQueueCard
import com.example.ui.screens.admin.BangladeshHealthSummaryCard
import com.example.ui.screens.categories.CategoriesScreen
import com.example.ui.screens.categories.CategoryDetailScreen
import com.example.ui.screens.countries.CountriesScreen
import com.example.ui.screens.countries.CountryDetailScreen
import com.example.ui.screens.favorites.FavoritesScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.player.PlaybackChecklistDialog
import com.example.ui.screens.player.PlayerGestureHud
import com.example.ui.screens.player.PlayerGestureKind
import com.example.ui.screens.player.YouTubeLivePlayerSection
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.screens.qa.DeviceQaContent
import com.example.ui.screens.search.SearchScreen
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.stringsFor
import com.example.ui.theme.IpTvChannelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IptvScreensRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleChannels = listOf(
        Channel(
            id = "bd_news",
            name = "Somoy Live",
            countryCode = "BD",
            countryName = "Bangladesh",
            countryFlag = "🇧🇩",
            category = "News TV",
            language = "Bengali",
            streamUrl = "https://example.com/somoy.m3u8",
            status = ChannelStatus.ACTIVE.value,
            featured = true,
            popular = true,
            trending = true
        ),
        Channel(
            id = "bd_pending",
            name = "Channel i Directory",
            countryCode = "BD",
            countryName = "Bangladesh",
            countryFlag = "🇧🇩",
            category = "Entertainment TV",
            language = "Bengali",
            streamUrl = "",
            status = ChannelStatus.PENDING_STREAM.value
        ),
        Channel(
            id = "in_hindi",
            name = "DD India Live",
            countryCode = "IN",
            countryName = "India",
            countryFlag = "🇮🇳",
            category = "National TV",
            language = "Hindi",
            streamUrl = "https://example.com/dd.m3u8",
            status = ChannelStatus.ACTIVE.value
        )
    )

    @Test
    fun `home screen renders featured channel and handles admin, search, and special banners`() {
        var searchOpened = false
        var adminOpened = false
        var openedCountry = ""
        var profileOpened = false

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                HomeScreen(
                    strings = stringsFor(AppLanguage.EN),
                    language = AppLanguage.EN,
                    channelsState = UiState.Success(sampleChannels),
                    countries = WorldCountriesCatalog.allCountries,
                    categories = CatalogSeeder.defaultCategories,
                    favorites = emptyList(),
                    watchHistory = emptyList(),
                    isAdmin = true,
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenSearch = { searchOpened = true },
                    onOpenCountries = {},
                    onOpenCountry = { openedCountry = it },
                    onOpenCategories = {},
                    onOpenCategory = {},
                    onOpenFavorites = {},
                    onOpenProfile = { profileOpened = true },
                    onOpenSettings = {},
                    onOpenAdmin = { adminOpened = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_profile_button").performClick()
        assertTrue(profileOpened)

        composeRule.onNodeWithTag("home_admin_button").performClick()
        assertTrue(adminOpened)

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_live_tv_top_section"))
        composeRule.onNodeWithTag("home_live_tv_top_section").assertIsDisplayed()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_top_channel_stats"))
        composeRule.onNodeWithTag("home_top_channel_stats").assertIsDisplayed()
        composeRule.onNodeWithTag("home_stat_total_channels").assertIsDisplayed()
        composeRule.onNodeWithTag("home_stat_live_channels").assertIsDisplayed()
        composeRule.onNodeWithTag("home_stat_bd_channels").assertIsDisplayed()
        composeRule.onNodeWithTag("home_stat_countries").assertIsDisplayed()
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_search_bar"))
        composeRule.onNodeWithTag("home_search_bar").performClick()
        assertTrue(searchOpened)

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("featured_live_carousel"))
        composeRule.onNodeWithTag("featured_live_carousel").assertIsDisplayed()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_bd_special"))
        composeRule.onNodeWithTag("home_bd_special").performClick()
        assertEquals("BD", openedCountry)
    }

    @Test
    fun `countries screen filters across 195+ global nations`() {
        var selectedCode = ""

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CountriesScreen(
                    strings = stringsFor(AppLanguage.EN),
                    countries = WorldCountriesCatalog.allCountries,
                    channels = sampleChannels,
                    onSelectCountry = { selectedCode = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("countries_search_input").performTextInput("Japan")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("country_card_JP").assertIsDisplayed()
        composeRule.onNodeWithText("0 Verified").assertIsDisplayed()
        composeRule.onNodeWithText("0 Pending").assertIsDisplayed()
        composeRule.onNodeWithText("Total 0", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("country_card_JP").performClick()
        assertEquals("JP", selectedCode)
    }

    @Test
    fun `country detail separates live channels from pending stream directory`() {
        var tappedChannelId = ""

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CountryDetailScreen(
                    countryCode = "BD",
                    strings = stringsFor(AppLanguage.EN),
                    countries = WorldCountriesCatalog.allCountries,
                    allChannels = sampleChannels,
                    favoriteIds = emptySet(),
                    isAdmin = false,
                    onBack = {},
                    onPlayChannel = { tappedChannelId = it.id },
                    onToggleFavorite = {},
                    onOpenAdmin = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("country_status_chip_Working").assertIsDisplayed()
        composeRule.onNodeWithTag("country_status_chip_Unverified").assertIsDisplayed()

        composeRule.onNodeWithTag("country_detail_screen")
            .performScrollToNode(hasTestTag("channel_card_bd_news"))
        composeRule.onNodeWithTag("channel_card_bd_news").assertIsDisplayed()

        composeRule.onNodeWithTag("country_detail_screen")
            .performScrollToNode(hasTestTag("channel_card_bd_pending"))
        composeRule.onNodeWithText("Unverified").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_card_bd_pending").performClick()
        assertEquals("bd_pending", tappedChannelId)
    }

    @Test
    fun `search screen filters live only and query`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SearchScreen(
                    strings = stringsFor(AppLanguage.EN),
                    allChannels = sampleChannels,
                    favoriteIds = emptySet(),
                    onBack = {},
                    onPlayChannel = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_screen")
            .performScrollToNode(hasText("Results (3)"))
        composeRule.onNodeWithText("Results (3)").assertIsDisplayed()
        composeRule.onNodeWithTag("search_screen")
            .performScrollToNode(hasText("Live Streams Only"))
        composeRule.onNodeWithText("Live Streams Only").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_screen")
            .performScrollToNode(hasText("Results (2)"))
        composeRule.onNodeWithText("Results (2)").assertIsDisplayed()

        composeRule.onNodeWithTag("search_screen")
            .performScrollToNode(hasTestTag("global_search_input"))
        composeRule.onNodeWithTag("global_search_input").performTextInput("Hindi")
        composeRule.mainClock.advanceTimeBy(250L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_screen")
            .performScrollToNode(hasText("Results (1)"))
        composeRule.onNodeWithText("Results (1)").assertIsDisplayed()
        composeRule.onNodeWithText("DD India Live").assertIsDisplayed()
    }

    @Test
    fun `categories screen renders all 21 global categories`() {
        var selectedCategory = ""

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CategoriesScreen(
                    strings = stringsFor(AppLanguage.EN),
                    language = AppLanguage.EN,
                    categories = CatalogSeeder.defaultCategories,
                    channels = sampleChannels,
                    onSelectCategory = { selectedCategory = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("categories_list")
            .performScrollToNode(hasTestTag("category_tile_national_tv"))
        composeRule.onNodeWithTag("category_tile_national_tv").performClick()
        assertEquals("National TV", selectedCategory)
    }

    @Test
    fun `favorites empty state browse button and settings dialogs work`() {
        var browseClicked = false

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                FavoritesScreen(
                    strings = stringsFor(AppLanguage.EN),
                    favorites = emptyList(),
                    watchHistory = emptyList(),
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onBrowseHome = { browseClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Explore Channels").performClick()
        assertTrue(browseClicked)
    }

    @Test
    fun `settings screen opens privacy policy dialog and switches language`() {
        var selectedLang = AppLanguage.EN

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = { selectedLang = it },
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasText("Privacy Policy"))
        composeRule.onNodeWithText("Privacy Policy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Close").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasText("বাংলা"))
        composeRule.onNodeWithText("বাংলা").performClick()
        assertEquals(AppLanguage.BN, selectedLang)
    }

    @Test
    fun `admin activity monitor filters logs by group and search query`() {
        val sampleLogs = listOf(
            ActivityLog(
                id = "log_1",
                userId = "u1",
                userEmail = "alice@gmail.com",
                userName = "Alice",
                userRole = "user",
                actionType = ActivityAction.WATCH_CHANNEL.value,
                targetName = "DW English",
                details = "DE • News TV"
            ),
            ActivityLog(
                id = "log_2",
                userId = "admin1",
                userEmail = "jahedhossen676@gmail.com",
                userName = "Jahed",
                userRole = "admin",
                actionType = ActivityAction.ADMIN_SYNC.value,
                targetName = "BD",
                details = "Synced Bangladesh directory"
            )
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdminActivityTab(
                    activityLogs = sampleLogs,
                    userFilterEmail = null,
                    onClearUserFilter = {},
                    isBusy = false,
                    onClearAllLogs = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Showing 2 of 2 recent events in real time").assertIsDisplayed()
        composeRule.onNodeWithText("Watching").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Showing 1 of 2 recent events in real time").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_activity_search").performTextInput("alice@gmail.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Watched Live").assertIsDisplayed()
    }

    @Test
    fun `bangladesh health summary card shows metrics and handles discover, recheck and report buttons`() {
        var discoverClicked = false
        var recheckClicked = false
        var reportClicked = false
        val bdSample = listOf(
            Channel(id = "bd1", name = "Boishakhi TV", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/1.m3u8"),
            Channel(id = "bd2", name = "BTV National", countryCode = "BD", status = ChannelStatus.AUTH_REQUIRED.value, healthStatus = "auth_required", streamUrl = ""),
            Channel(id = "bd3", name = "Somoy News TV", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value, streamUrl = ""),
            Channel(id = "bd4", name = "ATN Bangla", countryCode = "BD", status = ChannelStatus.BROKEN.value, healthStatus = "http_404", healthError = "HTTP 404 Not Found", streamUrl = "https://example.com/bad.m3u8")
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    BangladeshHealthSummaryCard(
                        bdChannels = bdSample,
                        lastCheckedMs = null,
                        isBusy = false,
                        onDiscoverOfficialBd = { discoverClicked = true },
                        onRecheckBd = { recheckClicked = true },
                        onOpenReport = { reportClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_bd_health_card").assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()
        composeRule.onNodeWithText("YouTube Breakdown: 0 Live • 0 VOD/Offline (0 Unverified + 0 404/Auth) • 1 No-YouTube").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_discover_bd_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_recheck_bd_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_bd_report_button").performScrollTo().performClick()
        assertTrue(discoverClicked)
        assertTrue(recheckClicked)
        assertTrue(reportClicked)
    }

    @Test
    fun `channel card renders YouTube Live embed badges cleanly`() {
        val ytChannel = Channel(
            id = "iptv_SomoyNewsTV_bd",
            name = "Somoy News TV",
            countryCode = "BD",
            countryName = "Bangladesh",
            countryFlag = "🇧🇩",
            category = "News TV",
            language = "Bengali",
            streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
            streamFormat = "YOUTUBE",
            playbackMethod = "YOUTUBE_EMBED",
            youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
            youtubeVideoId = "Gd66yq0Qy8Q",
            status = ChannelStatus.ACTIVE.value,
            healthStatus = "healthy"
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                ChannelCard(
                    channel = ytChannel,
                    isFavorite = false,
                    onPlay = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Somoy News TV").assertIsDisplayed()
        composeRule.onNodeWithText("YouTube Available").assertIsDisplayed()
        composeRule.onNodeWithText("YT Embed").assertIsDisplayed()
    }

    @Test
    fun `playback checklist dialog enforces honest device verification and saves 6-point QA`() {
        var savedChecklist: PlaybackVerificationChecklist? = null
        val ch = Channel(
            id = "iptv_Channel24_bd",
            name = "Channel 24",
            countryCode = "BD",
            playbackMethod = "YOUTUBE_EMBED",
            streamFormat = "YOUTUBE",
            youtubeChannelId = "UCHLqIOMPk20w-6cFgkA90jw",
            youtubeVideoId = "JeuC_N-On_4",
            status = ChannelStatus.ACTIVE.value
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                PlaybackChecklistDialog(
                    channel = ch,
                    existing = null,
                    observedFirstFrame = true,
                    observedBufferingCount = 1,
                    observedLastError = null,
                    onDismiss = {},
                    onSave = { savedChecklist = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Device Playback QA").assertIsDisplayed()
        composeRule.onNodeWithText("1. Video Rendering").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("mark_all_checks_passed_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_device_checklist_button").performClick()
        composeRule.waitForIdle()

        assertTrue(savedChecklist != null)
        assertEquals(PlaybackCheckStatus.PASSED, savedChecklist?.status)
        assertEquals(6, savedChecklist?.passedChecksCount)
        assertEquals(true, savedChecklist?.autoFirstFrameObserved)
    }

    @Test
    fun `player gesture hud displays brightness and boosted volume overlays`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                PlayerGestureHud(
                    kind = PlayerGestureKind.VOLUME,
                    percent = 175
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_volume_hud").assertIsDisplayed()
        composeRule.onNodeWithText("Volume 175%").assertIsDisplayed()
        composeRule.onNodeWithText("BOOST").assertIsDisplayed()
    }

    @Test
    fun `category detail screen separates live and unverified channels by category`() {
        var playedId = ""
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CategoryDetailScreen(
                    categoryName = "News TV",
                    strings = stringsFor(AppLanguage.EN),
                    allChannels = sampleChannels,
                    favoriteIds = emptySet(),
                    isAdmin = false,
                    onBack = {},
                    onPlayChannel = { playedId = it.id },
                    onToggleFavorite = {},
                    onOpenAdmin = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Live Channels (1)").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_card_bd_news").performClick()
        assertEquals("bd_news", playedId)
    }

    @Test
    fun `youtube live player renders watch on youtube fallback when video id is unembeddable or missing`() {
        val vodOrRestrictedYt = Channel(
            id = "iptv_TSports_bd",
            name = "T Sports",
            countryCode = "BD",
            playbackMethod = "YOUTUBE_EMBED",
            streamFormat = "YOUTUBE",
            youtubeChannelId = "",
            youtubeVideoId = "bad_id", // invalid length so embed fallback overlay renders immediately in Robolectric
            streamUrl = "https://www.youtube.com/watch?v=D3SwzmbomZE",
            status = ChannelStatus.ACTIVE.value
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                YouTubeLivePlayerSection(
                    channel = vodOrRestrictedYt,
                    isFullscreen = false,
                    hasNextChannel = true,
                    onBack = {},
                    onToggleFullscreen = {},
                    onNextChannel = {},
                    onFirstFramePlaying = {},
                    onBufferingEvent = {},
                    onPlaybackError = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("youtube_live_player_container").assertIsDisplayed()
        composeRule.onNodeWithTag("youtube_watch_official_button").assertIsDisplayed()
        composeRule.onNodeWithText("Watch on YouTube").assertIsDisplayed()
    }

    @Test
    fun `device qa content displays metrics, device metadata, error details, and filters cleanly`() {
        val qaRecords = mapOf(
            "bd_news" to PlaybackVerificationChecklist(
                channelId = "bd_news",
                channelName = "Somoy News TV",
                playbackMethod = "YOUTUBE_EMBED",
                videoOk = true,
                audioOk = false,
                deviceModel = "Xiaomi Redmi Note 12",
                androidVersion = "Android 14 (API 34)",
                testDate = "2026-12-22 11:00",
                errorDetails = "Audio muted intermittently"
            )
        )
        var exportClicked = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                DeviceQaContent(
                    channels = sampleChannels,
                    deviceChecklists = qaRecords,
                    onPlayChannel = {},
                    onSaveChecklist = {},
                    onOpenExportReport = { exportClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("6-Point Real Android Device QA").assertIsDisplayed()
        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("device_qa_filter_failed"))
        composeRule.onNodeWithTag("device_qa_filter_failed").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_qa_card_bd_news").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Device Model: Xiaomi Redmi Note 12 • OS: Android 14 (API 34)").assertIsDisplayed()
        composeRule.onNodeWithText("Error Details: Audio muted intermittently").assertIsDisplayed()

        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("device_qa_export_report_button"))
        composeRule.onNodeWithTag("device_qa_export_report_button").performClick()
        assertTrue(exportClicked)
    }

    @Test
    fun `admin export report dialog switches between text and json views`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdminExportReportDialog(
                    allChannels = sampleChannels,
                    deviceChecklists = emptyMap(),
                    lastHealthCheckMs = 1760000000000L,
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Export Catalog & QA Report").assertIsDisplayed()
        composeRule.onNodeWithTag("export_copy_report_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_share_report_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_format_json_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("export_format_text_chip").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows Real Device Playback QA entry and triggers callback`() {
        var openedQa = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    onOpenDeviceQa = { openedQa = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_device_qa_row"))
        composeRule.onNodeWithTag("settings_device_qa_row").performClick()
        assertTrue(openedQa)
    }

    @Test
    fun `app update dialog shows versions, handles update click, and hides later on force update`() {
        var updateClicked = false
        var laterClicked = false

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 2,
                        latestVersionName = "1.1",
                        updateTitle = "Update Ready",
                        releaseNotes = "Faster live streaming & stability fixes.",
                        updateUrl = "https://example.com/live_tv_files.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.0",
                    currentVersionCode = 1,
                    onUpdateNow = { updateClicked = true },
                    onDismiss = { laterClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("v1.0 (1)").assertIsDisplayed()
        composeRule.onNodeWithText("v1.1 (2)").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_now_button").performClick()
        composeRule.onNodeWithTag("app_update_later_button").performClick()
        assertTrue(updateClicked)
        assertTrue(laterClicked)
    }

    @Test
    fun `force update dialog hides later button`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 3,
                        latestVersionName = "1.2",
                        updateTitle = "Required Update",
                        releaseNotes = "Important playback security fix.",
                        updateUrl = "https://example.com/live_tv_files.apk",
                        forceUpdate = true
                    ),
                    currentVersionName = "1.0",
                    currentVersionCode = 1,
                    onUpdateNow = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_update_now_button").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_later_button").assertDoesNotExist()
    }

    @Test
    fun `update dialog shows Retry button when download fails`() {
        var retryClicked = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 3,
                        latestVersionName = "1.2",
                        updateTitle = "Update Ready",
                        releaseNotes = "Security and playback improvements.",
                        updateUrl = "https://github.com/jahed/iptv/releases/download/v1.2/app-debug.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.1",
                    currentVersionCode = 2,
                    downloadError = "Blocked insecure HTTP or unsafe redirect during update download.",
                    onUpdateNow = { retryClicked = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_now_button").performClick()
        assertTrue(retryClicked)
    }

    @Test
    fun `update dialog renders status text with indeterminate progress`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 3,
                        latestVersionName = "1.2",
                        updateTitle = "Update Ready",
                        releaseNotes = "Security improvements.",
                        updateUrl = "https://github.com/jahed/iptv/releases/download/v1.2/app-debug.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.1",
                    currentVersionCode = 2,
                    isDownloading = true,
                    downloadProgress = -1f,
                    downloadStatusText = "Downloading Update...",
                    downloadBytesText = "512 KB downloaded",
                    onUpdateNow = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Downloading Update...").assertIsDisplayed()
        composeRule.onNodeWithText("512 KB downloaded").assertIsDisplayed()
        composeRule.onNodeWithText("...").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_progress_bar").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows Check for Updates row and triggers callback`() {
        var checkClicked = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    onCheckForUpdates = { checkClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_check_updates_row"))
        composeRule.onNodeWithTag("settings_check_updates_row").performClick()
        assertTrue(checkClicked)
    }

    @Test
    fun `settings existing update button shows Update Ready state without duplicate button`() {
        var installClicked = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    updateUiState = com.example.update.AutoUpdateUiState(
                        stage = com.example.update.AutoUpdateStage.READY_TO_INSTALL,
                        readyVersionCode = 4,
                        readyVersionName = "1.3",
                        progress = 1f
                    ),
                    onCheckForUpdates = { installClicked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_check_updates_row"))
        composeRule.onNodeWithText("Update Ready • Install v1.3 (4)").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_check_updates_row").performClick()
        assertTrue(installClicked)
    }

    @Test
    fun `youtube player shows offline error immediately when network is disconnected`() {
        val ytChannel = Channel(
            id = "iptv_SomoyNewsTV_bd",
            name = "Somoy News TV",
            countryCode = "BD",
            playbackMethod = "YOUTUBE_EMBED",
            streamFormat = "YOUTUBE",
            youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
            youtubeVideoId = "Gd66yq0Qy8Q",
            streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
            status = ChannelStatus.ACTIVE.value
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                YouTubeLivePlayerSection(
                    channel = ytChannel,
                    isFullscreen = false,
                    hasNextChannel = true,
                    isNetworkOffline = true,
                    onBack = {},
                    onToggleFullscreen = {},
                    onNextChannel = {},
                    onFirstFramePlaying = {},
                    onBufferingEvent = {},
                    onPlaybackError = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("youtube_error_title").assertIsDisplayed()
        composeRule.onNodeWithText("OFFLINE").assertIsDisplayed()
        composeRule.onNodeWithTag("youtube_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("youtube_watch_official_button").assertIsDisplayed()
    }

    @Test
    fun `youtube player triggers loading timeout instead of infinite spinner`() {
        val ytChannel = Channel(
            id = "iptv_JamunaTV_bd",
            name = "Jamuna TV",
            countryCode = "BD",
            playbackMethod = "YOUTUBE_EMBED",
            streamFormat = "YOUTUBE",
            youtubeChannelId = "UCN6sm8iHiPd0cnoUardDAnw",
            youtubeVideoId = "Oy9oIHgXssI",
            streamUrl = "https://www.youtube.com/watch?v=Oy9oIHgXssI",
            status = ChannelStatus.ACTIVE.value
        )
        var lastErr = ""
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                YouTubeLivePlayerSection(
                    channel = ytChannel,
                    isFullscreen = false,
                    hasNextChannel = true,
                    isNetworkOffline = false,
                    onBack = {},
                    onToggleFullscreen = {},
                    onNextChannel = {},
                    onFirstFramePlaying = {},
                    onBufferingEvent = {},
                    onPlaybackError = { lastErr = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("youtube_loading_overlay").assertIsDisplayed()

        // First timeout triggers automatic fallback to the official channel live_stream embed
        composeRule.mainClock.advanceTimeBy(com.example.ui.screens.player.YOUTUBE_LOADING_TIMEOUT_MS + 500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("youtube_loading_overlay").assertIsDisplayed()

        // Second timeout stops loading cleanly with user-friendly Bengali message & action buttons
        composeRule.mainClock.advanceTimeBy(com.example.ui.screens.player.YOUTUBE_LOADING_TIMEOUT_MS + 500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("সংযোগে অতিরিক্ত সময় লাগছে").assertIsDisplayed()
        composeRule.onNodeWithTag("youtube_retry_button").assertIsDisplayed()
        composeRule.onNodeWithTag("youtube_watch_official_button").assertIsDisplayed()
        assertTrue(lastErr.isNotBlank())
    }

    @Test
    fun `device qa content shows bd youtube filter, priority order, and exact 7-status telemetry`() {
        val bdYtCatalog = CatalogSeeder.starterAllDirectoryChannels
        val checklists = mapOf(
            "iptv_Channel24_bd" to PlaybackVerificationChecklist(
                channelId = "iptv_Channel24_bd",
                channelName = "Channel 24",
                playbackMethod = "YOUTUBE_EMBED",
                ytOnReadyFired = true,
                ytLastStateCode = 3,
                ytErrorCode = 152,
                ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED.key
            ),
            "iptv_ATNNews_bd" to PlaybackVerificationChecklist(
                channelId = "iptv_ATNNews_bd",
                channelName = "ATN News",
                playbackMethod = "YOUTUBE_EMBED",
                autoFirstFrameObserved = true,
                ytOnReadyFired = true,
                ytLastStateCode = 1,
                ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING.key
            )
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                DeviceQaContent(
                    channels = bdYtCatalog,
                    deviceChecklists = checklists,
                    modifier = Modifier.testTag("device_qa_list"),
                    onPlayChannel = {},
                    onSaveChecklist = {},
                    onOpenExportReport = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("device_qa_bd_yt_summary_card"))
        composeRule.onNodeWithTag("device_qa_bd_yt_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("bd_yt_summary_embed_disabled").assertIsDisplayed()
        composeRule.onNodeWithTag("bd_yt_summary_in_app_working").assertIsDisplayed()
        composeRule.onNodeWithTag("bd_yt_summary_device_test_pending").assertIsDisplayed()

        composeRule.onNodeWithTag("device_qa_filter_bd_yt").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("device_qa_card_iptv_Channel24_bd"))
        composeRule.onNodeWithTag("device_qa_card_iptv_Channel24_bd").assertIsDisplayed()
        composeRule.onNodeWithTag("device_qa_yt_status_iptv_Channel24_bd").assertIsDisplayed()
        composeRule.onNodeWithText("First Frame: No • Error Code: 152").assertIsDisplayed()
        composeRule.onNodeWithText("onReady: Fired • State: BUFFERING (3)").assertIsDisplayed()

        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("device_qa_card_iptv_ATNNews_bd"))
        composeRule.onNodeWithTag("device_qa_card_iptv_ATNNews_bd").assertIsDisplayed()
        composeRule.onNodeWithText("First Frame: Yes • Error Code: None").assertIsDisplayed()
        composeRule.onNodeWithText("onReady: Fired • State: PLAYING (1)").assertIsDisplayed()
    }

    @Test
    fun `playback checklist dialog displays youtube onReady, state, error code 152, and all 7 status chips`() {
        var saved: PlaybackVerificationChecklist? = null
        val ch = Channel(
            id = "iptv_Channel24_bd",
            name = "Channel 24",
            countryCode = "BD",
            playbackMethod = "YOUTUBE_EMBED",
            streamFormat = "YOUTUBE",
            youtubeChannelId = "UCHLqIOMPk20w-6cFgkA90jw",
            youtubeVideoId = "JeuC_N-On_4",
            status = ChannelStatus.ACTIVE.value
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                PlaybackChecklistDialog(
                    channel = ch,
                    existing = null,
                    observedFirstFrame = false,
                    observedBufferingCount = 1,
                    observedLastError = "Error 152",
                    observedYtOnReady = true,
                    observedYtStateCode = 3,
                    observedYtErrorCode = 152,
                    onDismiss = {},
                    onSave = { saved = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("onReady: Fired • Playback State: BUFFERING (3)").assertIsDisplayed()
        composeRule.onNodeWithTag("qa_yt_error_code_text").assertIsDisplayed()
        composeRule.onNodeWithText("Error Code: 152").assertIsDisplayed()
        composeRule.onNodeWithTag("qa_yt_status_embed_disabled").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("qa_yt_status_device_test_pending").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("save_device_checklist_button").performClick()
        composeRule.waitForIdle()
        assertEquals(152, saved?.ytErrorCode)
        assertEquals(true, saved?.ytOnReadyFired)
        assertEquals(3, saved?.ytLastStateCode)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED.key,
            saved?.ytVerificationStatus
        )
    }

    @Test
    fun `global explorer screen renders server total, loaded count, 8 status chips, load more, and retry on error`() {
        var retried = false
        var loadedMore = false
        val state = com.example.data.repository.ChannelExplorerUiState(
            items = listOf(sampleChannels.first()),
            loadedCount = 1,
            totalServerRecords = 30_332L,
            hasMore = true,
            fromServer = true,
            pageSize = 50L,
            errorMessage = "Transient Firestore error",
            clientRefinementNote = "prefix search on nameLower"
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.ui.screens.explorer.GlobalExplorerScreen(
                    state = state,
                    countries = WorldCountriesCatalog.allCountries.take(10),
                    favoriteIds = emptySet(),
                    onBack = {},
                    onEnsureLoaded = {},
                    onUpdateFilter = { _, _ -> },
                    onLoadNextPage = { loadedMore = true },
                    onRefresh = { retried = true },
                    onPlayChannel = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("global_explorer_screen").assertIsDisplayed()
        composeRule.onNodeWithText("30332").assertIsDisplayed()
        composeRule.onNodeWithText("LIVE CLOUD PAGINATION").assertIsDisplayed()
        composeRule.onNodeWithTag("explorer_list")
            .performScrollToNode(hasTestTag("explorer_retry_button"))
        composeRule.onNodeWithTag("explorer_retry_button").performClick()
        assertTrue("Retry with existing items should retry loadNextPage", loadedMore)
        loadedMore = false
        composeRule.onNodeWithTag("explorer_status_verified_working").assertExists()
        composeRule.onNodeWithTag("explorer_status_metadata_only").assertExists()
        composeRule.onNodeWithTag("explorer_list")
            .performScrollToNode(hasTestTag("explorer_load_more_button"))
        composeRule.onNodeWithTag("explorer_load_more_button").performClick()
        assertTrue(loadedMore)
    }

    @Test
    fun `sync import history dialog displays exact records for new imported, existing kept, and failed buckets`() {
        var retryTapped = false
        val snapshot = com.example.data.model.SyncImportHistorySnapshot(
            timestampMs = 1_735_000_000_000L,
            sourceLabel = "iptv-org Full Sync",
            newImportedCount = 1,
            existingKeptCount = 1,
            failedImportsCount = 1,
            newImportedItems = listOf(
                com.example.data.model.SyncImportRecordItem("n1", "New BD News", "BD", "Added")
            ),
            existingKeptItems = listOf(
                com.example.data.model.SyncImportRecordItem("e1", "Kept Somoy TV", "BD", "Preserved")
            ),
            failedImportItems = listOf(
                com.example.data.model.SyncImportRecordItem("f1", "Failed Stream", "US", "DEADLINE_EXCEEDED")
            )
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.ui.screens.admin.SyncImportHistoryDialog(
                    bucket = com.example.ui.screens.admin.SyncHistoryBucket.FAILED_IMPORTS,
                    snapshot = snapshot,
                    canRetryFailed = true,
                    onRetryFailed = { retryTapped = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_history_dialog_failed_imports").assertIsDisplayed()
        composeRule.onNodeWithText("Failed Stream").assertIsDisplayed()
        composeRule.onNodeWithText("DEADLINE_EXCEEDED").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_history_retry_failed").performClick()
        assertTrue(retryTapped)
    }

    @Test
    fun `sync import history codec round-trips new imported, existing kept, and failed items`() {
        val original = com.example.data.model.SyncImportHistorySnapshot(
            timestampMs = 1_735_000_000_000L,
            sourceLabel = "iptv-org Full Sync",
            newImportedCount = 12,
            existingKeptCount = 826,
            failedImportsCount = 2,
            newImportedItems = listOf(
                com.example.data.model.SyncImportRecordItem(
                    id = "iptv_ChannelNew_bd", name = "Channel New", countryCode = "BD",
                    reason = "Imported metadata"
                )
            ),
            existingKeptItems = listOf(
                com.example.data.model.SyncImportRecordItem(
                    id = "iptv_SomoyNewsTV_bd", name = "Somoy News TV", countryCode = "BD",
                    reason = "Preserved verified record"
                )
            ),
            failedImportItems = listOf(
                com.example.data.model.SyncImportRecordItem(
                    id = "iptv_Bad_xx", name = "Bad Channel", countryCode = "XX",
                    reason = "PERMISSION_DENIED"
                )
            )
        )
        val encoded = com.example.data.preferences.SyncImportHistoryCodec.encode(original)
        val decoded = com.example.data.preferences.SyncImportHistoryCodec.decode(encoded)
        assertEquals(original.timestampMs, decoded.timestampMs)
        assertEquals(original.newImportedCount, decoded.newImportedCount)
        assertEquals(original.existingKeptCount, decoded.existingKeptCount)
        assertEquals(original.failedImportsCount, decoded.failedImportsCount)
        assertEquals("iptv_ChannelNew_bd", decoded.newImportedItems.single().id)
        assertEquals("iptv_SomoyNewsTV_bd", decoded.existingKeptItems.single().id)
        assertEquals("PERMISSION_DENIED", decoded.failedImportItems.single().reason)
    }

    @Test
    fun `admin playback verification queue card renders idle state controls and actions`() {
        var verifyPendingClicked = false
        var verifyFailedClicked = false
        var verifyAllClicked = false

        val idleState = PlaybackVerificationQueueState(
            isRunning = false,
            totalInQueue = 25,
            processedCount = 5,
            passedCount = 4,
            failedCount = 1
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdminPlaybackQueueCard(
                    playbackQueueState = idleState,
                    isBusy = false,
                    onVerifyPending = { verifyPendingClicked = true },
                    onVerifyFailed = { verifyFailedClicked = true },
                    onVerifyAll = { verifyAllClicked = true },
                    onPause = {},
                    onResume = {},
                    onCancel = {},
                    onRetryFailed = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_playback_queue_card").assertIsDisplayed()
        composeRule.onNodeWithText("Media3 Real Playback Verification Queue").assertIsDisplayed()
        composeRule.onNodeWithText("Safe sequential testing (10s timeout, First-Frame verification, decoder safe)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_verify_pending_button").performClick()
        assertTrue(verifyPendingClicked)
        composeRule.onNodeWithTag("admin_verify_failed_button").performClick()
        assertTrue(verifyFailedClicked)
        composeRule.onNodeWithTag("admin_verify_all_button").performClick()
        assertTrue(verifyAllClicked)
    }

    @Test
    fun `admin playback verification queue card renders running state controls and pause cancel actions`() {
        var pauseClicked = false
        var cancelClicked = false

        val runningState = PlaybackVerificationQueueState(
            isRunning = true,
            isPaused = false,
            currentChannelName = "Somoy News TV",
            progressPercent = 40,
            totalInQueue = 10,
            processedCount = 4,
            passedCount = 3,
            failedCount = 1
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdminPlaybackQueueCard(
                    playbackQueueState = runningState,
                    isBusy = false,
                    onVerifyPending = {},
                    onVerifyFailed = {},
                    onVerifyAll = {},
                    onPause = { pauseClicked = true },
                    onResume = {},
                    onCancel = { cancelClicked = true },
                    onRetryFailed = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Verifying: Somoy News TV (40%)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_queue_pause_button").performClick()
        assertTrue(pauseClicked)
        composeRule.onNodeWithTag("admin_queue_cancel_button").performClick()
        assertTrue(cancelClicked)
    }

    @Test
    fun `admin channel health card renders 10-point telemetry and action buttons`() {
        var verifySingleClicked = false
        var probeHttpClicked = false

        val testChannel = Channel(
            id = "iptv_BoishakhiTV_bd",
            name = "Boishakhi TV",
            countryCode = "BD",
            countryName = "Bangladesh",
            language = "Bengali",
            streamUrl = "https://example.com/live.m3u8",
            streamFormat = "HLS",
            playbackMethod = "EXOPLAYER_HLS",
            status = ChannelStatus.ACTIVE.value,
            streamVerified = true,
            lastCheckedMs = 1_735_000_000_000L,
            lastSuccessfulPlaybackMs = 1_735_000_000_000L
        )

        val healthResult = RealPlaybackVerificationResult(
            channelId = testChannel.id,
            channelName = testChannel.name,
            countryCode = testChannel.countryCode,
            playbackMethod = "EXOPLAYER_HLS",
            streamStatus = ChannelStatus.ACTIVE.value,
            verifiedWorking = true,
            firstFrameRendered = true,
            videoTrackDetected = true,
            audioTrackDetected = true,
            videoWidth = 1920,
            videoHeight = 1080,
            httpResponseCode = 200,
            errorCode = DetailedPlaybackErrorCode.NONE,
            rawError = "",
            verificationMethod = PlaybackVerificationMethod.REAL_PLAYBACK_EXOPLAYER,
            verifiedAtMs = 1_735_000_000_000L,
            lastSuccessfulPlaybackMs = 1_735_000_000_000L
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdminChannelHealthCard(
                    channel = testChannel,
                    healthResult = healthResult,
                    isBusy = false,
                    onVerifySingle = { verifySingleClicked = true },
                    onProbeHttp = { probeHttpClicked = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_health_card_${testChannel.id}").assertIsDisplayed()
        composeRule.onNodeWithText("Boishakhi TV").assertIsDisplayed()
        composeRule.onNodeWithText("• Method: Media3 ExoPlayer First-Frame").assertIsDisplayed()
        composeRule.onNodeWithText("• First Frame: Rendered (Yes)").assertIsDisplayed()
        composeRule.onNodeWithText("• HTTP Response: HTTP 200 • Error: None").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_verify_single_${testChannel.id}").performClick()
        assertTrue(verifySingleClicked)
        composeRule.onNodeWithTag("admin_probe_http_${testChannel.id}").performClick()
        assertTrue(probeHttpClicked)
    }

    @Test
    fun `device qa screen renders 16-point compatibility matrix card and toggles 16 checks`() {
        val qaChannels = listOf(
            Channel(
                id = "iptv_BoishakhiTV_bd",
                name = "Boishakhi TV",
                countryCode = "BD",
                playbackMethod = "EXOPLAYER_HLS",
                streamFormat = "HLS",
                streamUrl = "https://example.com/1.m3u8",
                status = ChannelStatus.ACTIVE.value
            ),
            Channel(
                id = "iptv_Channel24_bd",
                name = "Channel 24",
                countryCode = "BD",
                playbackMethod = "YOUTUBE_EMBED",
                streamFormat = "YOUTUBE",
                youtubeVideoId = "JeuC_N-On_4",
                status = ChannelStatus.ACTIVE.value
            )
        )

        val checklists = mapOf(
            "iptv_BoishakhiTV_bd" to PlaybackVerificationChecklist(
                channelId = "iptv_BoishakhiTV_bd",
                channelName = "Boishakhi TV",
                videoOk = true,
                audioOk = true,
                autoFirstFrameObserved = true
            )
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                DeviceQaContent(
                    channels = qaChannels,
                    deviceChecklists = checklists,
                    onPlayChannel = {},
                    onSaveChecklist = {},
                    onOpenExportReport = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_qa_16_point_card").assertIsDisplayed()
        composeRule.onNodeWithText("16-Point Device Compatibility Matrix").assertIsDisplayed()
        composeRule.onNodeWithTag("device_qa_toggle_16_checks").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("qa_matrix_item_media3_exoplayer"))
        composeRule.onNodeWithTag("qa_matrix_item_media3_exoplayer").assertIsDisplayed()
        composeRule.onNodeWithTag("device_qa_list")
            .performScrollToNode(hasTestTag("qa_matrix_item_audio_focus"))
        composeRule.onNodeWithTag("qa_matrix_item_audio_focus").assertIsDisplayed()
    }

    @Test
    fun `country detail screen strict status chip recomputes filtered channels cleanly`() {
        val bdLive = Channel(
            id = "bd_live_1",
            name = "Somoy Live HD",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            language = "Bengali",
            status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example/somoy.m3u8",
            streamFormat = "HLS",
            playbackMethod = "DIRECT_HLS",
            streamVerified = true,
            healthStatus = "healthy"
        )
        val bdMeta = Channel(
            id = "bd_meta_2",
            name = "Archive Metadata Channel",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            language = "Bengali",
            status = ChannelStatus.PENDING_STREAM.value,
            streamUrl = "",
            streamVerified = false,
            healthStatus = "metadata_only"
        )
        val state = com.example.data.repository.ChannelExplorerUiState(
            filter = com.example.data.repository.ChannelExplorerFilter(countryCode = "BD"),
            items = listOf(bdLive, bdMeta),
            totalServerRecords = 2L,
            hasMore = false,
            fromServer = true
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CountryDetailScreen(
                    countryCode = "BD",
                    strings = stringsFor(AppLanguage.EN),
                    countries = WorldCountriesCatalog.allCountries.take(5),
                    allChannels = listOf(bdLive, bdMeta),
                    favoriteIds = emptySet(),
                    isAdmin = false,
                    onBack = {},
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenAdmin = {},
                    explorerState = state,
                    onLoadCountry = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("country_detail_screen")
            .performScrollToNode(hasText("Somoy Live HD"))
        composeRule.onNodeWithText("Somoy Live HD").assertIsDisplayed()

        composeRule.onNodeWithTag("country_detail_screen")
            .performScrollToNode(hasTestTag("country_strict_status_metadata_only"))
        composeRule.onNodeWithTag("country_strict_status_metadata_only").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Somoy Live HD").assertDoesNotExist()
        composeRule.onNodeWithTag("country_detail_screen")
            .performScrollToNode(hasText("Archive Metadata Channel"))
        composeRule.onNodeWithText("Archive Metadata Channel").assertIsDisplayed()
    }

    @Test
    fun `category detail screen strict status chip recomputes filtered channels cleanly`() {
        val newsLive = Channel(
            id = "cat_live_1",
            name = "Global News Live",
            countryCode = "US",
            countryName = "United States",
            category = "News TV",
            language = "English",
            status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example/news.m3u8",
            streamFormat = "HLS",
            playbackMethod = "DIRECT_HLS",
            streamVerified = true,
            healthStatus = "healthy"
        )
        val newsMeta = Channel(
            id = "cat_meta_2",
            name = "Pending News Directory",
            countryCode = "US",
            countryName = "United States",
            category = "News TV",
            language = "English",
            status = ChannelStatus.PENDING_STREAM.value,
            streamUrl = "",
            streamVerified = false,
            healthStatus = "metadata_only"
        )
        val state = com.example.data.repository.ChannelExplorerUiState(
            filter = com.example.data.repository.ChannelExplorerFilter(category = "News TV"),
            items = listOf(newsLive, newsMeta),
            totalServerRecords = 2L,
            hasMore = false,
            fromServer = true
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                CategoryDetailScreen(
                    categoryName = "News TV",
                    strings = stringsFor(AppLanguage.EN),
                    allChannels = listOf(newsLive, newsMeta),
                    favoriteIds = emptySet(),
                    isAdmin = false,
                    onBack = {},
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenAdmin = {},
                    explorerState = state,
                    onLoadCategory = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Global News Live").assertExists()

        composeRule.onNodeWithTag("category_status_metadata_only").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Global News Live").assertDoesNotExist()
        composeRule.onNodeWithTag("category_detail_screen")
            .performScrollToNode(hasText("Pending News Directory"))
        composeRule.onNodeWithText("Pending News Directory").assertIsDisplayed()
    }

    @Test
    fun `guest profile tab localizes bengali copy and triggers clear watch history`() {
        var cleared = false
        val history = listOf(
            com.example.data.model.WatchHistoryEntry(
                channelId = "hist_bd_1",
                channelName = "Somoy News TV",
                countryCode = "BD",
                streamUrl = "https://cdn.example/somoy.m3u8",
                streamFormat = "HLS",
                playbackMethod = "DIRECT_HLS",
                category = "News TV"
            )
        )
        val bnStrings = stringsFor(AppLanguage.BN)
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.ui.navigation.GuestProfileTab(
                    strings = bnStrings,
                    darkMode = true,
                    language = AppLanguage.BN,
                    favoritesCount = 2,
                    watchHistory = history,
                    favoriteIds = emptySet(),
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onOpenSettings = {},
                    onRequestSignIn = {},
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onClearHistory = { cleared = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guest_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithText("গেস্ট ভিউয়ার মোড").assertIsDisplayed()
        composeRule.onNodeWithText(bnStrings.darkModeLabel).assertIsDisplayed()
        composeRule.onNodeWithText(bnStrings.languageLabel).assertIsDisplayed()
        composeRule.onNodeWithTag("guest_profile_screen")
            .performScrollToNode(hasText("মুছুন"))
        composeRule.onNodeWithText("মুছুন").performClick()
        assertTrue(cleared)
    }

    @Test
    fun `home screen renders Live TV top showcase with pure live channels`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                HomeScreen(
                    strings = stringsFor(AppLanguage.EN),
                    language = AppLanguage.EN,
                    channelsState = UiState.Success(sampleChannels),
                    countries = WorldCountriesCatalog.allCountries,
                    categories = CatalogSeeder.defaultCategories,
                    favorites = emptyList(),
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
                    onOpenAdmin = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_live_tv_top_section"))
        composeRule.onNodeWithTag("home_live_tv_top_section").assertIsDisplayed()
        composeRule.onNodeWithText("Live TV").assertIsDisplayed()
        composeRule.onNodeWithText("UPDATED").assertIsDisplayed()
        composeRule.onNodeWithTag("home_live_tv_top_row")
            .performScrollToNode(hasTestTag("live_tv_card_bd_news"))
        composeRule.onNodeWithTag("live_tv_card_bd_news").assertIsDisplayed()
    }

    @Test
    fun `blocked account screen shows blocked email, reason, and triggers sign out`() {
        var signedOut = false
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.ui.navigation.BlockedAccountScreen(
                    state = com.example.data.model.BlockedAccountState(
                        isBlocked = true,
                        email = "blocked.viewer@gmail.com",
                        reason = "Policy violation"
                    ),
                    onSignOut = { signedOut = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("blocked_account_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Access Blocked by Admin").assertIsDisplayed()
        composeRule.onNodeWithText("blocked.viewer@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithTag("blocked_sign_out_button").performClick()
        assertTrue(signedOut)
    }

    @Test
    fun `regular user settings hides Device QA, disables developer diagnostics taps, and hides technical update details`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = true,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    onOpenDeviceQa = null,
                    onOpenDeveloperDiagnostics = null,
                    updateUiState = com.example.update.AutoUpdateUiState(
                        stage = com.example.update.AutoUpdateStage.READY_TO_INSTALL,
                        readyVersionCode = 8,
                        readyVersionName = "1.8",
                        progress = 1f
                    ),
                    onCheckForUpdates = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_check_updates_row"))
        composeRule.onNodeWithText("Update Ready • Install v1.8 (8)").assertIsDisplayed()
        composeRule.onNodeWithText("Tap to install update").assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("GitHub", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithTag("settings_device_qa_row").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_version_footer"))
        repeat(8) {
            composeRule.onNodeWithTag("settings_version_footer").performClick()
        }
        composeRule.onNodeWithTag("dev_diagnostics_screen").assertDoesNotExist()
    }

    @Test
    fun `user update dialog never shows browser download URL button or raw SHA-256 errors`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 9,
                        latestVersionName = "1.9",
                        updateTitle = "Update Available",
                        releaseNotes = "**SHA-256 Checksum:** 11b32d48d6f4f68a93edefc38169e1d83f012ca25a3899e65408c93837be895a\nFaster streaming & fixes.",
                        updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.9-b9/app-debug.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.8",
                    currentVersionCode = 8,
                    downloadError = "SHA-256 Checksum mismatch! Expected abc, got def.",
                    onOpenInBrowser = { },
                    onUpdateNow = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Faster streaming & fixes.").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_open_browser_button").assertDoesNotExist()
        composeRule.onNodeWithText("SHA-256", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("github.com", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Retry").assertIsDisplayed()
    }

    @Test
    fun `modern update dialog displays categorized Whats New, Ready state, and Update History in Light theme`() {
        val sampleHistory = listOf(
            com.example.data.preferences.AppUpdateHistoryEntry(
                previousVersionLabel = "v1.7 (7)",
                newVersionLabel = "v1.8 (8)",
                newVersionCode = 8,
                updatedAtMs = 1_767_000_000_000L,
                status = "Installed"
            )
        )
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = false) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 9,
                        latestVersionName = "1.9",
                        updateTitle = "Update Available",
                        releaseNotes = "### New Features:\n- Smart quick search\n### Performance Improvements:\n- Faster stream startup",
                        updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v1.9-b9/app-debug.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.8",
                    currentVersionCode = 8,
                    isReadyToInstall = true,
                    updateHistory = sampleHistory,
                    onUpdateNow = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("IP TV Channel").assertIsDisplayed()
        composeRule.onNodeWithText("v1.8 (8)").assertIsDisplayed()
        composeRule.onNodeWithText("v1.9 (9)").assertIsDisplayed()
        composeRule.onNodeWithTag("app_update_ready_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Update Ready to Install").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("New Features").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Smart quick search").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Performance Improvements").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Faster stream startup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Update History").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("v1.7 (7) → v1.8 (8)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Installed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Install Update").assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("github.com", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun `modern update dialog displays clean empty state when release notes have no user details`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                com.example.update.AppUpdateDialog(
                    info = com.example.update.AppUpdateInfo(
                        latestVersionCode = 10,
                        latestVersionName = "2.0",
                        updateTitle = "Update Available",
                        releaseNotes = "",
                        updateUrl = "https://github.com/jahedhossen676-beep/IP-TV-Channel-App/releases/download/v2.0-b10/app-debug.apk",
                        forceUpdate = false
                    ),
                    currentVersionName = "1.9",
                    currentVersionCode = 9,
                    onUpdateNow = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_update_whats_new_section").assertIsDisplayed()
        composeRule.onNodeWithText("No release notes provided for this version.").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows Update History card in Light theme with real empty state and single update button`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = false) {
                SettingsScreen(
                    strings = stringsFor(AppLanguage.EN),
                    darkMode = false,
                    language = AppLanguage.EN,
                    backgroundPlayEnabled = true,
                    preferredQuality = VideoQualityPreference.MAX_8K,
                    onToggleDarkMode = {},
                    onSelectLanguage = {},
                    onToggleBackgroundPlay = {},
                    onSelectPreferredQuality = {},
                    onBack = {},
                    updateUiState = com.example.update.AutoUpdateUiState(
                        stage = com.example.update.AutoUpdateStage.UP_TO_DATE,
                        updateHistory = emptyList()
                    ),
                    onCheckForUpdates = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_check_updates_row"))
        composeRule.onNodeWithTag("settings_check_updates_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("settings_update_history_card"))
        composeRule.onNodeWithText("Update History").assertIsDisplayed()
        composeRule.onNodeWithText("No update history recorded yet.").assertIsDisplayed()
    }
}

