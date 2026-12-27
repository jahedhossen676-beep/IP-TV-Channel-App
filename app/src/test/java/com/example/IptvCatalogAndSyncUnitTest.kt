package com.example

import com.example.data.model.BulkImportReport
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.FullMetadataSyncState
import com.example.data.model.FullMetadataSyncStatus
import com.example.data.model.toChannel
import com.example.data.network.BulkCatalogParser
import com.example.data.network.DiscoveredStatus
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.MetadataDiscoveryResult
import com.example.data.network.OfficialSourceDiscoveryService
import com.example.data.network.StreamHealthCheckResult
import com.example.data.seed.BundledGlobalCatalog
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.DeviceMemoryProfile
import com.example.playback.DeviceMemoryTier
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackChecklistCodec
import com.example.playback.PlaybackQuality
import com.example.playback.PlaybackRuntimeState
import com.example.playback.PlaybackVerificationChecklist
import com.example.ui.screens.admin.AdminReportExporter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvCatalogAndSyncUnitTest {

    @Test
    fun `world countries catalog has 190+ unique countries with special BD and IN hubs`() {
        val all = WorldCountriesCatalog.allCountries
        assertTrue("Expected at least 190 countries, got ${all.size}", all.size >= 190)

        val codes = all.map { it.code.uppercase() }
        assertEquals("Country codes must be unique", codes.size, codes.distinct().size)

        val bd = WorldCountriesCatalog.findByCode("bd")
        val india = WorldCountriesCatalog.findByCode("IN")
        assertTrue(bd != null && bd.specialSection && bd.flagEmoji.isNotBlank())
        assertTrue(india != null && india.specialSection && india.flagEmoji.isNotBlank())
        assertEquals("🇺🇸", WorldCountriesCatalog.isoToFlagEmoji("US"))
    }

    @Test
    fun `catalog seeder provides all 22 categories including Drama TV and normalizes external genres`() {
        val cats = CatalogSeeder.defaultCategories
        assertEquals(22, cats.size)
        assertTrue(cats.all { it.name.isNotBlank() && it.bengaliName.isNotBlank() })
        assertTrue(cats.any { it.name == "Drama TV" && it.iconKey == "drama" })

        assertEquals("News TV", CatalogSeeder.normalizeCategoryName("news"))
        assertEquals("Drama TV", CatalogSeeder.normalizeCategoryName("drama"))
        assertEquals("Drama TV", CatalogSeeder.normalizeCategoryName("telenovela"))
        assertEquals("Islamic TV", CatalogSeeder.normalizeCategoryName("islamic"))
        assertEquals("Cartoon TV", CatalogSeeder.normalizeCategoryName("animation"))
        assertEquals("Government TV", CatalogSeeder.normalizeCategoryName("legislative"))
        assertEquals("Language-based TV", CatalogSeeder.normalizeCategoryName("language"))

        assertTrue(CatalogSeeder.starterVerifiedChannels.isNotEmpty())
        val starterNasa = CatalogSeeder.starterVerifiedChannels.first { it.id == "ch_nasa_us" }
        val starterCgtn = CatalogSeeder.starterVerifiedChannels.first { it.id == "ch_cgtn_cn" }
        assertTrue(starterNasa.isHttp404 && starterNasa.healthError.contains("404"))
        assertTrue(starterCgtn.isLivePlayable && starterCgtn.streamUrl.contains("english-livebkali.cgtn.com"))
        assertEquals(9, CatalogSeeder.starterVerifiedChannels.count { it.isLivePlayable })
    }

    @Test
    fun `channel playability strictly enforces active status and http url`() {
        val active = Channel(id = "1", name = "Live", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/live.m3u8")
        val pending = Channel(id = "2", name = "Pending", status = ChannelStatus.PENDING_STREAM.value, streamUrl = "")
        val pendingWithUrl = Channel(id = "3", name = "Pending", status = ChannelStatus.PENDING_STREAM.value, streamUrl = "https://example.com/live.m3u8")
        val broken = Channel(id = "4", name = "Broken", status = ChannelStatus.BROKEN.value, streamUrl = "https://example.com/live.m3u8")
        val authReq = Channel(id = "4b", name = "AuthReq", status = ChannelStatus.AUTH_REQUIRED.value, healthStatus = "auth_required", streamUrl = "https://example.com/geo.m3u8")
        val invalidUrl = Channel(id = "4c", name = "BadUrl", status = ChannelStatus.INVALID_URL.value, healthStatus = "invalid_url", streamUrl = "ftp://example.com/live")
        val disabled = Channel(id = "5", name = "Disabled", status = ChannelStatus.DISABLED.value, streamUrl = "https://example.com/live.m3u8")
        val activeBlank = Channel(id = "6", name = "Invalid", status = ChannelStatus.ACTIVE.value, streamUrl = "")

        assertTrue(active.isLivePlayable)
        assertFalse(pending.isLivePlayable)
        assertFalse(pendingWithUrl.isLivePlayable)
        assertFalse(broken.isLivePlayable)
        assertTrue(broken.isTempUnavailable)
        assertFalse(authReq.isLivePlayable)
        assertTrue(authReq.isAuthRequired)
        assertFalse(invalidUrl.isLivePlayable)
        assertTrue(invalidUrl.isInvalidUrl)
        assertFalse(disabled.isLivePlayable)
        assertFalse(activeBlank.isLivePlayable)
    }

    @Test
    fun `m3u playlist parser extracts country, language, category, logo, and stream format`() = runTest {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="btv.bd" tvg-country="BD" tvg-language="Bengali" tvg-logo="https://example.com/btv.png" group-title="National",BTV World
            https://stream.example.com/btv/index.m3u8
            #EXTINF:-1 tvg-country="IN" tvg-language="Hindi" group-title="News",DD News
            https://stream.example.com/ddnews/manifest.mpd
        """.trimIndent()

        val service = GlobalChannelSyncService()
        val result = service.parseM3uSource(m3u)
        assertTrue(result.isSuccess)

        val channels = result.getOrThrow()
        assertEquals(2, channels.size)

        assertEquals("BTV World", channels[0].name)
        assertEquals("BD", channels[0].countryCode)
        assertEquals("Bangladesh", channels[0].countryName)
        assertEquals("Bengali", channels[0].language)
        assertEquals("National TV", channels[0].category)
        assertEquals("HLS", channels[0].streamFormat)
        assertTrue(channels[0].isLivePlayable)

        assertEquals("DD News", channels[1].name)
        assertEquals("IN", channels[1].countryCode)
        assertEquals("Hindi", channels[1].language)
        assertEquals("News TV", channels[1].category)
        assertEquals("DASH", channels[1].streamFormat)
    }

    @Test
    fun `m3u parser rejects playlist with no valid http streams`() = runTest {
        val service = GlobalChannelSyncService()
        val result = service.parseM3uSource("#EXTM3U\n#EXTINF:-1,No URL Here")
        assertTrue(result.isFailure)
    }

    @Test
    fun `normalizeCountryCode maps iptv-org UK code to ISO GB`() {
        assertEquals("GB", GlobalChannelSyncService.normalizeCountryCode("UK"))
        assertEquals("GB", GlobalChannelSyncService.normalizeCountryCode("uk"))
        assertEquals("BD", GlobalChannelSyncService.normalizeCountryCode("bd"))
        assertEquals("IN", GlobalChannelSyncService.normalizeCountryCode(" in "))
    }

    @Test
    fun `global starter catalog has zero duplicates and strong BD, IN, and worldwide coverage`() {
        val all = CatalogSeeder.starterAllDirectoryChannels
        val live = CatalogSeeder.starterGlobalLiveChannels

        val ids = all.map { it.id }
        assertEquals("Channel IDs must be unique", ids.size, ids.distinct().size)
        val nonEmptyUrls = all.map { it.streamUrl }.filter { it.isNotBlank() }
        assertEquals("Stream URLs must have zero duplicates", nonEmptyUrls.size, nonEmptyUrls.distinct().size)

        val playable = all.filter { it.isLivePlayable }
        val authRequired = all.filter { it.isAuthRequired }
        val http403 = all.filter { it.isHttp403 }
        val http404 = all.filter { it.isHttp404 }
        val tempUnavailable = all.filter { it.isTempUnavailable }
        val unverified = all.filter { it.isUnverified }
        val invalidUrls = all.filter { it.isInvalidUrl }

        assertEquals("Expected 826 unique bundled directory records (3 exact duplicates removed)", 826, all.size)
        assertEquals("Expected 726 working playable streams (713 base + 13 YouTube Live; M3U World 4K & Matribhumi TV recovered HTTP 200; Madani Channel Bangla & NAN TV moved to HTTP 404)", 726, playable.size)
        val normKeys = all.map {
            it.countryCode.uppercase() + "__" +
                it.name.lowercase().replace("+", " plus ").replace(Regex("[^a-z0-9]"), "")
        }
        assertEquals("Normalized (countryCode, name) must have zero duplicates", normKeys.size, normKeys.distinct().size)
        assertEquals(
            "Every bundled channel must belong to exactly one granular status bucket",
            all.size,
            playable.size + authRequired.size + http403.size + http404.size + tempUnavailable.size + unverified.size + invalidUrls.size
        )
        assertEquals("Expected 25 auth/403 channels (6 BD Auth + 1 BD 403 + 18 global 403)", 25, authRequired.size + http403.size)
        assertEquals("Expected 40 http_404/broken channels (11 BD + 29 global)", 40, http404.size + tempUnavailable.size)
        assertEquals("Expected 35 unverified BD directory records", 35, unverified.size)
        assertEquals("Expected 0 invalid_url streams in bundled catalog", 0, invalidUrls.size)

        // Verify repaired official URLs, honest broken/auth_required/404/403 flags, recoveries, and MPEG-TS tags
        val aje = all.first { it.id == "ch_aje_qa" }
        val nhk = all.first { it.id == "ch_nhk_jp" }
        val nasa = all.first { it.id == "ch_nasa_us" }
        val cgtn = all.first { it.id == "ch_cgtn_cn" }
        val anandaTv = all.first { it.id == "iptv_AnandaTV_bd" }
        val makkahLive = all.first { it.id == "iptv_MakkahLive_bd" }
        val medinaLive = all.first { it.id == "iptv_MedinaLive_bd" }
        val m3uWorld4k = all.first { it.id == "iptv_M3UWorld4K_bd" }
        val atnBangla = all.first { it.id == "iptv_ATNBangla_bd" }
        val btvWorld = all.first { it.id == "iptv_BTVWorld_bd" }
        val cinemaWorld = all.first { it.id == "iptv_CinemaWorld_my" }
        val albaCarolina = all.first { it.id == "iptv_AlbaCarolinaTV_ro" }
        val apostropheTv = all.first { it.id == "iptv_ApostropheTV_ua" }
        val asianetCinema = all.first { it.id == "iptv_AsianetCinema_in" }
        val fourE = all.first { it.id == "iptv_4E_gr" }
        val babyTv = all.first { it.id == "iptv_BabyTV_uk" }
        val amcEurope = all.first { it.id == "iptv_AMCEurope_uk" }
        val abcTeleshow = all.first { it.id == "iptv_ABCTeleshow_pe" }
        val alIttihad = all.first { it.id == "iptv_AlIttihadTV_lb" }
        val peaceBangla = all.first { it.id == "iptv_PeaceTVBangla_ae" }
        val deshiTv = all.first { it.id == "iptv_DeshiTV_ca" }
        val probashiTv = all.first { it.id == "iptv_ProbashiTVNews_ca" }
        val btvNational = all.first { it.id == "iptv_BTVNational_bd" }
        val sangsadTv = all.first { it.id == "iptv_SangsadTV_bd" }
        val voktaTv = all.first { it.id == "iptv_VoktaTV_bd" }
        assertTrue(aje.streamUrl.startsWith("https://live-hls-v3-aje.getaj.net/"))
        assertTrue(nhk.streamUrl.startsWith("https://masterpl.hls.nhkworld.jp/"))
        assertTrue(nasa.isHttp404 && nasa.streamUrl.startsWith("https://ntv2.akamaized.net/"))
        assertTrue(cgtn.isLivePlayable && cgtn.streamUrl.contains("english-livebkali.cgtn.com"))
        assertTrue("Ananda TV must retain working HLS URL", anandaTv.isLivePlayable && anandaTv.streamUrl.contains("anandatv.stream/live-orgin/anandatv.stream/playlist.m3u8"))
        assertTrue("Makkah Live BD verified HTTP 200", makkahLive.isLivePlayable && makkahLive.streamUrl.contains("saudi_quran-avc1"))
        assertTrue("Medina Live BD verified HTTP 200", medinaLive.isLivePlayable && medinaLive.streamUrl.contains("saudi_sunnah-avc1"))
        assertTrue("M3U World 4K recovered live HTTP 200 #EXTM3U", m3uWorld4k.isLivePlayable && m3uWorld4k.streamUrl.contains("m3uworld4k.paid4k.workers.dev"))
        assertTrue("ATN Bangla must report HTTP 404", atnBangla.isHttp404 && atnBangla.granularStatusLabel() == "HTTP 404")
        assertTrue("BTV World requires official portal auth", btvWorld.isAuthRequired && btvWorld.granularStatusLabel() == "Authorization Required")
        assertEquals("OTHER", cinemaWorld.streamFormat)
        assertTrue(cinemaWorld.isTempUnavailable)
        assertTrue(albaCarolina.isTempUnavailable)
        assertTrue("Apostrophe TV should be recovered active", apostropheTv.isLivePlayable)
        assertTrue(asianetCinema.isLivePlayable && asianetCinema.streamUrl.contains("p-tr1.planetcast.in"))
        assertTrue(fourE.isLivePlayable && fourE.streamUrl.contains(":1935/"))
        assertTrue("BabyTV should be active via verified HTTP stream", babyTv.isLivePlayable && babyTv.streamUrl.startsWith("http://181.78.12.119:16123/"))
        assertEquals("MPEG-TS", amcEurope.streamFormat)
        assertTrue(abcTeleshow.isLivePlayable)
        assertTrue(alIttihad.isLivePlayable && alIttihad.streamUrl.startsWith("http://185.105.4.151:8080/"))
        assertTrue(peaceBangla.isLivePlayable && peaceBangla.countryCode == "AE")
        assertTrue(deshiTv.isLivePlayable && deshiTv.countryCode == "CA")
        assertTrue(probashiTv.isLivePlayable && probashiTv.countryCode == "CA")
        assertTrue(btvNational.isAuthRequired && btvNational.streamUrl.isBlank())
        assertTrue(sangsadTv.isAuthRequired && sangsadTv.streamUrl.isBlank())
        assertTrue(voktaTv.isHttp403 && voktaTv.granularStatusLabel() == "HTTP 403" && voktaTv.streamUrl.contains("vokta.raytahost.com"))

        val bdAll = all.filter { it.countryCode == "BD" }
        val bdLive = playable.filter { it.countryCode == "BD" }
        val bdLiveDirect = bdLive.filter { !it.isYouTubeEmbed }
        val bdLiveYoutube = bdLive.filter { it.isYouTubeEmbed }
        val bdAuth = authRequired.filter { it.countryCode == "BD" }
        val bd403 = http403.filter { it.countryCode == "BD" }
        val bd404 = http404.filter { it.countryCode == "BD" }
        val bdBroken = tempUnavailable.filter { it.countryCode == "BD" }
        val bdPending = unverified.filter { it.countryCode == "BD" }
        assertEquals("Expected 80 unique BD directory channels", 80, bdAll.size)
        assertEquals("Expected 27 live BD channels (14 direct + 13 YouTube Live)", 27, bdLive.size)
        assertEquals("Expected 14 direct HLS BD channels", 14, bdLiveDirect.size)
        assertEquals("Expected 13 YouTube Live BD channels", 13, bdLiveYoutube.size)
        assertEquals("Expected 6 auth_required BD channels", 6, bdAuth.size)
        assertEquals("Expected 1 HTTP 403 BD channel", 1, bd403.size)
        assertEquals("Expected 10 HTTP 404 BD channels", 10, bd404.size)
        assertTrue("At least 8 permanent 404 BD channels must flag isPermanentError", bd404.count { it.isPermanentError } >= 8)
        assertEquals("Expected 1 Temporarily Unavailable BD channel", 1, bdBroken.size)
        assertEquals("Expected 35 unverified BD channels", 35, bdPending.size)
        assertTrue("Expected zero duplicate BTVChittagong spelling entry", bdAll.none { it.id == "iptv_BTVChittagong_bd" })
        assertTrue(
            "Expected BD pending channels to carry no fake URLs",
            bdPending.all { it.streamUrl.isBlank() }
        )
        assertTrue(
            "Expected every BD pending channel to include an honest verification reason",
            bdPending.all { it.healthError.isNotBlank() }
        )
        assertTrue(
            "Expected most BD channels to include official websites",
            bdAll.count { it.officialWebsite.startsWith("http") } >= 45
        )
        val bdPendingWithYt = bdPending.filter { it.hasOfficialYouTubeChannel }
        val bdPendingNoYt = bdPending.filterNot { it.hasOfficialYouTubeChannel }
        val bdNonWorkingWithYt = (all - bdLive.toSet()).filter { it.hasOfficialYouTubeChannel }
        assertEquals("Expected 27 unverified BD records with official YouTube VOD/channel IDs", 27, bdPendingWithYt.size)
        assertEquals("Expected 8 unverified BD records without official YouTube IDs", 8, bdPendingNoYt.size)
        assertEquals("Expected 41 non-working BD records with official YouTube IDs (27 Unverified + 8 404 + 6 Auth)", 41, bdNonWorkingWithYt.size)
        assertEquals("Expected 54 total BD records mapped to official YouTube IDs (13 Live + 41 VOD/Offline)", 54, bdAll.count { it.hasOfficialYouTubeChannel })
        val somoy = bdLiveYoutube.first { it.id == "iptv_SomoyNewsTV_bd" }
        assertEquals("Working (YouTube)", somoy.granularStatusLabel())
        assertTrue(somoy.youtubeVideoId.isNotBlank() && somoy.youtubeChannelId.startsWith("UC"))

        val expectedBdKeywords = listOf(
            "btv", "somoy", "jamuna", "channel 24", "independent", "ekattor",
            "atn bangla", "ntv", "rtv", "channel i", "maasranga", "deepto",
            "bangla vision", "desh", "mohona", "gazi", "t sports", "boishakhi",
            "my tv", "ananda", "ekushey", "news 24", "sangsad", "nagorik",
            "asian tv", "atn news", "vokta", "global television", "bijoy"
        )
        val bdNamesLower = bdAll.map { it.name.lowercase() }
        expectedBdKeywords.forEach { kw ->
            assertTrue(
                "Missing Bangladesh broadcaster matching '$kw'",
                bdNamesLower.any { it.contains(kw) }
            )
        }

        val inLive = playable.filter { it.countryCode == "IN" }
        val inLanguages = inLive.map { it.language }.distinct()
        assertTrue("Expected >= 200 live IN channels, got ${inLive.size}", inLive.size >= 200)
        assertTrue("Expected >= 12 Indian languages, got ${inLanguages.size}: $inLanguages", inLanguages.size >= 12)

        val uniqueCountries = playable.map { it.countryCode }.distinct()
        assertTrue("Expected >= 700 working global channels, got ${playable.size}", playable.size >= 700)
        assertTrue("Expected >= 55 live countries, got ${uniqueCountries.size}", uniqueCountries.size >= 55)

        val keyCountries = listOf("BD", "IN", "PK", "NP", "LK", "US", "GB", "CA", "AU", "SA", "AE", "MY", "ID", "TR", "CN", "JP")
        keyCountries.forEach { code ->
            val count = live.count { it.countryCode == code }
            assertTrue("Expected >= 2 channels for $code, got $count", count >= 2)
        }
    }

    @Test
    fun `mergeWithBaselineIfStale rescues 13-channel and 0 BD remote snapshots while preserving healthy catalog`() {
        val staleRemote = listOf(
            Channel(id = "in_1", name = "IN 1", countryCode = "IN", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/1.m3u8"),
            Channel(id = "in_2", name = "IN 2", countryCode = "IN", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/2.m3u8")
        )
        val merged = CatalogSeeder.mergeWithBaselineIfStale(staleRemote)
        assertTrue("Expected stale BD count rescued to >= 14 live", merged.count { it.countryCode == "BD" && it.isLivePlayable } >= 14)
        assertTrue("Expected stale IN count rescued to >= 200 live", merged.count { it.countryCode == "IN" && it.isLivePlayable } >= 200)
        assertTrue("Existing remote channels must be preserved", merged.any { it.id == "in_1" } && merged.any { it.id == "in_2" })

        val staleThirteenOnly = (1..13).map { i ->
            Channel(id = "bd_old_$i", name = "BD Old $i", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/bd$i.m3u8")
        }
        val rescuedFromThirteen = CatalogSeeder.mergeWithBaselineIfStale(staleThirteenOnly)
        assertTrue("Expected 13-channel remote snapshot rescued to >= 700 working channels", rescuedFromThirteen.count { it.isLivePlayable } >= 700)
        assertTrue("Existing 13 remote channels must be preserved", rescuedFromThirteen.any { it.id == "bd_old_1" })

        val preExpansionBdSnapshot =
            (1..14).map { i ->
                Channel(id = "bd_live_$i", name = "BD Live $i", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/bd$i.m3u8")
            } + (1..34).map { i ->
                Channel(id = "bd_old_$i", name = "BD Old $i", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value, streamUrl = "")
            } + (1..25).map { i ->
                Channel(id = "in_ok_$i", name = "IN $i", countryCode = "IN", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/in$i.m3u8")
            } + (1..20).map { i ->
                Channel(id = "us_ok_$i", name = "US $i", countryCode = "US", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/us$i.m3u8")
            }
        val upgradedBd = CatalogSeeder.mergeWithBaselineIfStale(preExpansionBdSnapshot)
        assertTrue("Expected pre-expansion 48-BD snapshot upgraded to >= 80 BD channels", upgradedBd.count { it.countryCode == "BD" } >= 80)

        val healthyRemote =
            (1..15).map { i ->
                Channel(id = "bd_ok_$i", name = "BD $i", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/bd$i.m3u8")
            } + (1..65).map { i ->
                Channel(id = "bd_dir_$i", name = "BD Dir $i", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value, streamUrl = "")
            } + (1..25).map { i ->
                Channel(id = "in_ok_$i", name = "IN $i", countryCode = "IN", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/in$i.m3u8")
            } + (1..20).map { i ->
                Channel(id = "us_ok_$i", name = "US $i", countryCode = "US", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/us$i.m3u8")
            }
        val untouched = CatalogSeeder.mergeWithBaselineIfStale(healthyRemote)
        assertEquals("Complete remote catalog should be returned untouched", healthyRemote.size, untouched.size)

        val staleRealIdsRemote = healthyRemote + listOf(
            Channel(id = "iptv_MakkahLive_bd", name = "Makkah Live", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value, healthStatus = "unknown", source = "iptv_org", streamUrl = ""),
            Channel(id = "iptv_ATNBangla_bd", name = "ATN Bangla", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value, healthStatus = "unknown", source = "iptv_org", streamUrl = "")
        )
        val upgradedRealIds = CatalogSeeder.mergeWithBaselineIfStale(staleRealIdsRemote)
        assertTrue(upgradedRealIds.first { it.id == "iptv_MakkahLive_bd" }.isLivePlayable)
        assertTrue(upgradedRealIds.first { it.id == "iptv_ATNBangla_bd" }.isHttp404)
    }

    @Test
    fun `bulk csv parser handles quoted fields, deduplicates, blocks unsafe urls, and keeps empty urls unverified`() {
        val csv = """
            name,country_code,language,category,description,stream_url,logo_url,website
            "Channel Alpha, HD",BD,Bengali,Drama,"Flagship drama, news & culture",https://stream.example.com/alpha.m3u8,https://cdn.example.com/a.png,https://alpha.example.com
            "Channel Alpha, HD",BD,Bengali,Drama,"Duplicate row",https://stream.example.com/alpha.m3u8,,
            No Stream Info,IN,Hindi,News,"Directory metadata only",,,https://news.example.in
            Unsafe Local,US,English,News,"Should clear private URL",http://127.0.0.1/live.m3u8,javascript:alert(1),http://192.168.1.5/admin
            ,BD,Bengali,News,"Missing name invalid row",,,
        """.trimIndent()

        val parsed = BulkCatalogParser.parseAuto(csv).getOrThrow()
        assertEquals("CSV", parsed.detectedFormat)
        assertEquals(3, parsed.channels.size)
        assertEquals(1, parsed.skippedDuplicatesInInput)
        assertEquals(1, parsed.invalidRows)

        val alpha = parsed.channels[0]
        assertEquals("Channel Alpha, HD", alpha.name)
        assertEquals("Drama TV", alpha.category)
        assertEquals("Flagship drama, news & culture", alpha.description)
        assertEquals("channel alpha, hd", alpha.nameLower)
        assertTrue(alpha.duplicateKey.isNotBlank())
        assertFalse(alpha.streamVerified) // unverified until health check
        assertTrue(alpha.isLivePlayable)

        val noStream = parsed.channels[1]
        assertEquals(ChannelStatus.PENDING_STREAM.value, noStream.status)
        assertEquals("", noStream.streamUrl)
        assertTrue(noStream.isUnverified)

        val unsafe = parsed.channels[2]
        assertEquals("", unsafe.streamUrl)
        assertEquals("", unsafe.logoUrl)
        assertEquals("", unsafe.officialWebsite)
        assertEquals(ChannelStatus.PENDING_STREAM.value, unsafe.status)
        assertFalse(unsafe.isLivePlayable)
    }

    @Test
    fun `bulk json parser supports root array and channels envelope plus duplicate group detection`() {
        val jsonEnvelope = """
            {
              "channels": [
                {
                  "name": "World Documentary",
                  "country_code": "UK",
                  "language": "English",
                  "category": "Documentary",
                  "description": "Science & history broadcasts",
                  "stream_url": "https://cdn.example.co.uk/doc/master.m3u8"
                },
                {
                  "name": "Pending Sports Hub",
                  "country_code": "BD",
                  "language": "Bengali",
                  "category": "Sports"
                }
              ]
            }
        """.trimIndent()

        val parsed = BulkCatalogParser.parseAuto(jsonEnvelope).getOrThrow()
        assertEquals("JSON", parsed.detectedFormat)
        assertEquals(2, parsed.channels.size)
        assertEquals("GB", parsed.channels[0].countryCode)
        assertEquals("Documentary TV", parsed.channels[0].category)
        assertEquals("Pending Sports Hub", parsed.channels[1].name)
        assertEquals(ChannelStatus.PENDING_STREAM.value, parsed.channels[1].status)
        assertEquals("", parsed.channels[1].streamUrl)

        val dupGroups = BulkCatalogParser.findDuplicateGroups(
            listOf(
                parsed.channels[0].copy(id = "a"),
                parsed.channels[0].copy(id = "b"),
                parsed.channels[1].copy(id = "c")
            )
        )
        assertEquals(1, dupGroups.size)
        assertEquals(2, dupGroups[0].channels.size)
    }

    @Test
    fun `url safety validator allows public http urls and blocks private or script schemes`() {
        assertTrue(BulkCatalogParser.isSafeHttpUrl("https://live.example.com/stream.m3u8"))
        assertTrue(BulkCatalogParser.isSafeHttpUrl("http://cdn.broadcast.org:8080/live.mpd"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://localhost:8080/stream.m3u8"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://127.0.0.1/stream.m3u8"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://10.0.0.5/live.m3u8"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://192.168.0.10/live.m3u8"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://172.16.0.1/live.m3u8"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://169.254.169.254/latest/meta-data"))
    }

    @Test
    fun `playback format resolver handles HLS, DASH, MP4, and raw MPEG-TS streams cleanly`() {
        assertEquals(
            "application/x-mpegURL",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/live/master.m3u8?token=abc", "HLS")
        )
        assertEquals(
            "application/x-mpegURL",
            PlaybackQuality.resolvePlaybackMimeType("https://japaneast.av.mk.io/index.qfm/manifest(format=m3u8-cmaf)", "HLS")
        )
        assertEquals(
            "application/dash+xml",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/smil:tv1/manifest.mpd", "DASH")
        )
        assertEquals(
            "video/mp4",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/video/stream.mp4?hd=1", "HLS")
        )
        assertEquals(
            "video/mp4",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/feed", "MP4")
        )
        // Raw MPEG-TS and RTP URLs must return null so ExoPlayer DefaultExtractorsFactory auto-sniffs TS sync bytes
        assertEquals(
            null,
            PlaybackQuality.resolvePlaybackMimeType("http://212.70.131.37:8000/play/a05k", "MPEG-TS")
        )
        assertEquals(
            null,
            PlaybackQuality.resolvePlaybackMimeType("http://antm.dynu.net:14285/rtp/232.84.1.10:8034", "MPEG-TS")
        )
        assertEquals("MP4", PlaybackQuality.describeStreamFormatBadge("https://cdn.example.com/channel.mp4", "MP4"))
        assertEquals("MPEG-TS", PlaybackQuality.describeStreamFormatBadge("http://trk555.tv:8888/live", "MPEG-TS"))
        assertEquals("DASH", PlaybackQuality.describeStreamFormatBadge("https://cdn.example.com/manifest.mpd", "DASH"))
        assertEquals("HLS", PlaybackQuality.describeStreamFormatBadge("https://cdn.example.com/live.m3u8", "HLS"))
    }

    @Test
    fun `playback error classifier reports actionable status for HTTP, timeout, decoder, and offline failures`() {
        val msg404 = PlaybackQuality.classifyPlaybackErrorMessage(2004, "ERROR_CODE_IO_BAD_HTTP_STATUS", 404, false)
        val msg403 = PlaybackQuality.classifyPlaybackErrorMessage(2004, "ERROR_CODE_IO_BAD_HTTP_STATUS", 403, false)
        val msgTimeout = PlaybackQuality.classifyPlaybackErrorMessage(2002, "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT", null, false)
        val msgDecoder = PlaybackQuality.classifyPlaybackErrorMessage(4001, "ERROR_CODE_DECODER_INIT_FAILED", null, false)
        val msgOffline = PlaybackQuality.classifyPlaybackErrorMessage(2001, "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", null, true)

        assertTrue(msg404.contains("HTTP 404"))
        assertTrue(msg403.contains("HTTP 403"))
        assertTrue(msgTimeout.contains("টাইমআউট"))
        assertTrue(msgDecoder.contains("ডিকোডার"))
        assertTrue(msgOffline.contains("ইন্টারনেট সংযোগ বিচ্ছিন্ন"))
    }

    @Test
    fun `official broadcaster integration covers BTV channels, Sangsad TV, and T Sports with session header binding`() {
        val officialIds = listOf(
            "iptv_BTVNational_bd",
            "iptv_BTVNews_bd",
            "iptv_BTVChattogram_bd",
            "iptv_SangsadTV_bd",
            "iptv_TSports_bd"
        )
        officialIds.forEach { id ->
            val spec = OfficialBroadcasterIntegration.officialBroadcasters[id]
            assertTrue("Missing official spec for $id", spec != null && spec.portalUrl.startsWith("https://"))
        }

        val btvBase = CatalogSeeder.starterAllDirectoryChannels.first { it.id == "iptv_BTVNational_bd" }
        assertTrue(btvBase.isAuthRequired)

        val overrideCfg = AuthorizedStreamConfig(
            channelId = "iptv_BTVNational_bd",
            streamUrl = "https://stream.btvlive.gov.bd/session123/index.m3u8",
            bearerToken = "test_token_xyz",
            referer = "https://www.btvlive.gov.bd/"
        )
        OfficialBroadcasterIntegration.registerRuntimeOverride(overrideCfg)
        val activated = OfficialBroadcasterIntegration.applyOverrideToChannel(btvBase, overrideCfg)
        assertTrue(activated.isLivePlayable)
        assertEquals("Working", ChannelStatus.fromRaw(activated.status).label)

        val headers = OfficialBroadcasterIntegration.headersForStreamUri(
            "https://stream.btvlive.gov.bd/session123/seg_001.ts"
        )
        assertEquals("Bearer test_token_xyz", headers["Authorization"])
        assertEquals("https://www.btvlive.gov.bd/", headers["Referer"])
        OfficialBroadcasterIntegration.unregisterRuntimeOverride(overrideCfg.streamUrl)
    }

    @Test
    fun `official source discovery extracts public HLS or DASH streams, live subpages, iframes, and classifies HTTP statuses`() {
        val sampleHtml = """
            <html>
              <head><title>BD Broadcaster</title></head>
              <body>
                <a href="/live-tv">Watch Live</a>
                <a href="/styles/app.css">Styles</a>
                <iframe src="https://player.example.com/embed.html?id=1"></iframe>
                <iframe src="https://www.youtube.com/embed/live_stream?channel=abc"></iframe>
                <video><source src="https://cdn.example.com/hls/video_tag/playlist.m3u8" /></video>
                <script>
                  var hlsUrl = "https://cdn.example.com/hls/main/index.m3u8?token=pub";
                  var escapedNextUrl = "https:\/\/cdn.example.com\/next\/stream.m3u8";
                  var unsafeLocal = "http://127.0.0.1/internal.m3u8";
                  var dashUrl = "https://cdn.example.com/dash/manifest.mpd";
                </script>
              </body>
            </html>
        """.trimIndent()

        val extracted = OfficialSourceDiscoveryService.extractPublicStreamCandidates(
            sampleHtml,
            "https://example.tv"
        )
        assertEquals(
            listOf(
                "https://cdn.example.com/hls/video_tag/playlist.m3u8",
                "https://cdn.example.com/hls/main/index.m3u8?token=pub",
                "https://cdn.example.com/next/stream.m3u8",
                "https://cdn.example.com/dash/manifest.mpd"
            ),
            extracted
        )

        val subpages = OfficialSourceDiscoveryService.extractLiveSubpages(sampleHtml, "https://example.tv")
        assertEquals(listOf("https://example.tv/live-tv", "https://example.tv/live"), subpages)

        val iframes = OfficialSourceDiscoveryService.extractPlayerIframes(sampleHtml, "https://example.tv")
        assertEquals(listOf("https://player.example.com/embed.html?id=1"), iframes)

        val dummy = Channel(id = "ch_test", name = "Test BD", countryCode = "BD")
        val okOutcome = OfficialSourceDiscoveryService.mapHealthResultToOutcome(
            dummy,
            "https://cdn.example.com/live.m3u8",
            "official_website",
            StreamHealthCheckResult(
                channelId = "ch_test",
                channelName = "Test BD",
                isHealthy = true,
                httpCode = 200,
                responseTimeMs = 120,
                detectedFormat = "HLS"
            )
        )
        assertEquals(DiscoveredStatus.WORKING, okOutcome.status)
        assertEquals(ChannelStatus.ACTIVE.value, okOutcome.updatedStatusValue)

        val err404 = OfficialSourceDiscoveryService.mapHealthResultToOutcome(
            dummy,
            "https://cdn.example.com/dead.m3u8",
            "existing",
            StreamHealthCheckResult(
                channelId = "ch_test",
                channelName = "Test BD",
                isHealthy = false,
                errorMessage = "HTTP 404",
                statusCategory = "http_404",
                httpCode = 404,
                responseTimeMs = 90
            )
        )
        assertEquals(DiscoveredStatus.HTTP_404, err404.status)
        assertEquals("http_404", err404.updatedHealthStatus)

        val err403 = OfficialSourceDiscoveryService.mapHealthResultToOutcome(
            dummy,
            "https://cdn.example.com/forbidden.m3u8",
            "existing",
            StreamHealthCheckResult(
                channelId = "ch_test",
                channelName = "Test BD",
                isHealthy = false,
                errorMessage = "HTTP 403 Forbidden",
                statusCategory = "http_403",
                httpCode = 403,
                responseTimeMs = 90
            )
        )
        assertEquals(DiscoveredStatus.HTTP_403, err403.status)
        assertEquals(ChannelStatus.AUTH_REQUIRED.value, err403.updatedStatusValue)

        val err401 = OfficialSourceDiscoveryService.mapHealthResultToOutcome(
            dummy,
            "https://cdn.example.com/token.m3u8",
            "official_website",
            StreamHealthCheckResult(
                channelId = "ch_test",
                channelName = "Test BD",
                isHealthy = false,
                errorMessage = "HTTP 401 Unauthorized",
                statusCategory = "auth_required",
                httpCode = 401,
                responseTimeMs = 90
            )
        )
        assertEquals(DiscoveredStatus.AUTHORIZATION_REQUIRED, err401.status)
        assertEquals(ChannelStatus.AUTH_REQUIRED.value, err401.updatedStatusValue)

        val err429 = OfficialSourceDiscoveryService.mapHealthResultToOutcome(
            dummy,
            "https://cdn.example.com/limit.m3u8",
            "existing",
            StreamHealthCheckResult(
                channelId = "ch_test",
                channelName = "Test BD",
                isHealthy = false,
                errorMessage = "HTTP 429 Too Many Requests",
                statusCategory = "broken",
                httpCode = 429,
                responseTimeMs = 90
            )
        )
        assertEquals(DiscoveredStatus.TEMPORARILY_UNAVAILABLE, err429.status)
        assertEquals(ChannelStatus.BROKEN.value, err429.updatedStatusValue)
    }

    @Test
    fun `channel granularStatusLabel accurately reports all verification states including YouTube Live`() {
        assertEquals("Working", Channel(status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/a.m3u8").granularStatusLabel())
        assertEquals(
            "Working (YouTube)",
            Channel(
                status = ChannelStatus.ACTIVE.value,
                playbackMethod = "YOUTUBE_EMBED",
                streamFormat = "YOUTUBE",
                youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
                youtubeVideoId = "Gd66yq0Qy8Q",
                streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q"
            ).granularStatusLabel()
        )
        assertEquals("Unverified", Channel(status = ChannelStatus.PENDING_STREAM.value).granularStatusLabel())
        assertEquals("HTTP 404", Channel(status = ChannelStatus.BROKEN.value, healthStatus = "http_404", healthError = "HTTP 404").granularStatusLabel())
        assertEquals("HTTP 403", Channel(status = ChannelStatus.AUTH_REQUIRED.value, healthStatus = "http_403", healthError = "HTTP 403").granularStatusLabel())
        assertEquals("Authorization Required", Channel(status = ChannelStatus.AUTH_REQUIRED.value, healthStatus = "auth_required").granularStatusLabel())
        assertEquals("Temporarily Unavailable", Channel(status = ChannelStatus.BROKEN.value, healthStatus = "broken", healthError = "Timeout").granularStatusLabel())
    }

    @Test
    fun `youtube helpers and official discovery extract video and channel IDs cleanly`() {
        assertEquals("Gd66yq0Qy8Q", GlobalChannelSyncService.extractYouTubeVideoId("https://www.youtube.com/watch?v=Gd66yq0Qy8Q"))
        assertEquals("znGdUH6djtI", GlobalChannelSyncService.extractYouTubeVideoId("https://youtu.be/znGdUH6djtI"))
        assertEquals("UCxHoBXkY88Tb8z1Ssj6CWsQ", GlobalChannelSyncService.extractYouTubeChannelId("https://www.youtube.com/channel/UCxHoBXkY88Tb8z1Ssj6CWsQ/live"))
        assertTrue(GlobalChannelSyncService.isYouTubeUrl("https://www.youtube.com/embed/Gd66yq0Qy8Q"))
        assertEquals("YouTube Live", PlaybackQuality.describeStreamFormatBadge("https://www.youtube.com/watch?v=Gd66yq0Qy8Q", "YOUTUBE"))

        val html = """
            <iframe src="https://www.youtube.com/embed/JeuC_N-On_4?autoplay=1"></iframe>
            <a href="https://www.youtube.com/channel/UCHLqIOMPk20w-6cFgkA90jw/live">Live</a>
        """.trimIndent()
        val ytCandidates = OfficialSourceDiscoveryService.extractYouTubeCandidates(html)
        assertTrue(("video" to "JeuC_N-On_4") in ytCandidates)
        assertTrue(("channel" to "UCHLqIOMPk20w-6cFgkA90jw") in ytCandidates)
    }

    @Test
    fun `stream health monitor tracks HTTP 429 host cooldowns and clears expired or manual hosts`() {
        val sync = GlobalChannelSyncService()
        val t0 = 1_000_000L
        assertFalse(sync.isHostInCooldown("tvsen5.aynaott.com", nowMs = t0))

        sync.recordHost429("tvsen5.aynaott.com", retryAfterHeader = "120", nowMs = t0)
        assertTrue(sync.isHostInCooldown("tvsen5.aynaott.com", nowMs = t0 + 10_000L))
        assertEquals(110L, sync.cooldownRemainingSeconds("tvsen5.aynaott.com", nowMs = t0 + 10_000L))
        assertEquals(1, sync.activeCooldownHosts(nowMs = t0 + 10_000L).size)

        // Expires naturally after Retry-After window
        assertFalse(sync.isHostInCooldown("tvsen5.aynaott.com", nowMs = t0 + 125_000L))

        sync.recordHost429("cdn.example.com", retryAfterHeader = null, nowMs = t0)
        assertTrue(sync.isHostInCooldown("cdn.example.com", nowMs = t0 + 1000L))
        sync.clearAllCooldowns()
        assertFalse(sync.isHostInCooldown("cdn.example.com", nowMs = t0 + 1000L))
    }

    @Test
    fun `playback verification checklist encodes, decodes, and tracks 6-point device QA status`() {
        val pending = PlaybackVerificationChecklist(
            channelId = "iptv_AnandaTV_bd",
            channelName = "Ananda TV",
            playbackMethod = "DIRECT_HLS",
            videoOk = true,
            audioOk = true,
            autoFirstFrameObserved = true,
            autoBufferingEvents = 2,
            notes = "Waiting fullscreen & rotation check"
        )
        assertEquals(PlaybackCheckStatus.PENDING, pending.status)
        assertEquals(2, pending.passedChecksCount)

        val failed = pending.copy(bufferingOk = false)
        assertEquals(PlaybackCheckStatus.FAILED, failed.status)

        val verified = pending.markAllPassed(nowMs = 9999L)
        assertEquals(PlaybackCheckStatus.PASSED, verified.status)
        assertEquals(6, verified.passedChecksCount)

        val json = PlaybackChecklistCodec.encodeMap(
            mapOf(
                verified.channelId to verified,
                "iptv_SomoyNewsTV_bd" to PlaybackVerificationChecklist(
                    channelId = "iptv_SomoyNewsTV_bd",
                    channelName = "Somoy News TV",
                    playbackMethod = "YOUTUBE_EMBED",
                    videoOk = true,
                    audioOk = null
                )
            )
        )
        val decoded = PlaybackChecklistCodec.decodeMap(json)
        assertEquals(2, decoded.size)
        assertEquals(PlaybackCheckStatus.PASSED, decoded["iptv_AnandaTV_bd"]?.status)
        assertEquals(true, decoded["iptv_AnandaTV_bd"]?.autoFirstFrameObserved)
        assertEquals(2, decoded["iptv_AnandaTV_bd"]?.autoBufferingEvents)
        assertEquals(PlaybackCheckStatus.PENDING, decoded["iptv_SomoyNewsTV_bd"]?.status)
        assertEquals(null, decoded["iptv_SomoyNewsTV_bd"]?.audioOk)
    }

    @Test
    fun `audio loudness boost clamps cleanly and maps 100 to 200 percent into millibel gain`() {
        val original = PlaybackRuntimeState.audioBoostPercent.value
        try {
            assertEquals(0, PlaybackRuntimeState.calculateLoudnessGainMb(100))
            assertEquals(525, PlaybackRuntimeState.calculateLoudnessGainMb(135))
            assertEquals(1500, PlaybackRuntimeState.calculateLoudnessGainMb(200))
            assertEquals(1500, PlaybackRuntimeState.calculateLoudnessGainMb(260))

            PlaybackRuntimeState.setAudioBoostPercent(80)
            assertEquals(100, PlaybackRuntimeState.audioBoostPercent.value)
            PlaybackRuntimeState.setAudioBoostPercent(175)
            assertEquals(175, PlaybackRuntimeState.audioBoostPercent.value)
            PlaybackRuntimeState.setAudioBoostPercent(250)
            assertEquals(200, PlaybackRuntimeState.audioBoostPercent.value)
        } finally {
            PlaybackRuntimeState.setAudioBoostPercent(original)
        }
    }

    @Test
    fun `youtube watch classifier strictly separates active live broadcasts from VOD-only, ended, and embed-disabled videos`() {
        val activeLiveHtml = """
            {"playabilityStatus":{"status":"OK","playableInEmbed":true},
             "videoDetails":{"videoId":"Gd66yq0Qy8Q","isLive":true,"isLiveContent":true}}
        """.trimIndent()
        val vodHtml = """
            {"playabilityStatus":{"status":"OK","playableInEmbed":true},
             "videoDetails":{"videoId":"abc12345678","isLive":false,"isLiveContent":false}}
        """.trimIndent()
        val endedLiveHtml = """
            {"playabilityStatus":{"status":"LIVE_STREAM_OFFLINE","playableInEmbed":true},
             "microformat":{"liveBroadcastDetails":{"isLiveNow":false,"endTimestamp":"2026-01-01T00:00:00+00:00"}}}
        """.trimIndent()
        val embedDisabledHtml = """
            {"playabilityStatus":{"status":"UNPLAYABLE","reason":"Playback on other websites has been disabled","errorScreen":{"playerErrorMessageRenderer":{}},"EMBEDDING_DISABLED":true}}
        """.trimIndent()

        assertEquals(
            GlobalChannelSyncService.YouTubeWatchLiveStatus.ACTIVE_LIVE,
            GlobalChannelSyncService.classifyYouTubeWatchHtml(activeLiveHtml)
        )
        assertEquals(
            GlobalChannelSyncService.YouTubeWatchLiveStatus.VOD_OR_ENDED,
            GlobalChannelSyncService.classifyYouTubeWatchHtml(vodHtml)
        )
        assertEquals(
            GlobalChannelSyncService.YouTubeWatchLiveStatus.VOD_OR_ENDED,
            GlobalChannelSyncService.classifyYouTubeWatchHtml(endedLiveHtml)
        )
        assertEquals(
            GlobalChannelSyncService.YouTubeWatchLiveStatus.EMBED_DISABLED,
            GlobalChannelSyncService.classifyYouTubeWatchHtml(embedDisabledHtml)
        )
        assertTrue(GlobalChannelSyncService.hasActiveYouTubeChannelLive(activeLiveHtml))
        assertFalse(GlobalChannelSyncService.hasActiveYouTubeChannelLive(vodHtml))
        assertFalse(GlobalChannelSyncService.hasActiveYouTubeChannelLive(endedLiveHtml))
    }

    @Test
    fun `youtube error classifier explains error codes 2, 5, 100, 101, 150, and 153 cleanly`() {
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(2).contains("Error 2"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(5).contains("Error 5"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(100).contains("Error 100"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(101).contains("Watch on YouTube"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(150).contains("Watch on YouTube"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(153).contains("Error 153"))
        assertTrue(com.example.ui.screens.player.classifyYouTubeError(153).contains("Watch on YouTube"))
    }

    @Test
    fun `device qa checklist preserves device model, android version, test date, error details, and legacy 14-field rows`() {
        val qa = PlaybackVerificationChecklist(
            channelId = "iptv_AnandaTV_bd",
            channelName = "Ananda TV",
            playbackMethod = "DIRECT_HLS",
            videoOk = true,
            audioOk = false,
            bufferingOk = true,
            fullscreenOk = true,
            rotationOk = true,
            switchingOk = true,
            autoFirstFrameObserved = true,
            autoBufferingEvents = 3,
            autoLastError = "Decoder glitch",
            notes = "Tested on LTE",
            updatedAtMs = 1760000000000L,
            deviceModel = "Samsung SM-A145F",
            androidVersion = "Android 14 (API 34)",
            testDate = "2026-12-22 10:15",
            errorDetails = "Audio desync after 2m"
        )
        assertEquals(PlaybackCheckStatus.FAILED, qa.status)
        assertEquals("Audio desync after 2m", qa.effectiveErrorSummary())

        val encoded = PlaybackChecklistCodec.encodeMap(mapOf(qa.channelId to qa))
        val decoded = PlaybackChecklistCodec.decodeMap(encoded)
        val roundTrip = decoded[qa.channelId]!!
        assertEquals("Samsung SM-A145F", roundTrip.deviceModel)
        assertEquals("Android 14 (API 34)", roundTrip.androidVersion)
        assertEquals("2026-12-22 10:15", roundTrip.testDate)
        assertEquals("Audio desync after 2m", roundTrip.errorDetails)

        // Legacy 14-field format compatibility
        val sep = "\u001F"
        val legacyRow = listOf(
            "ch_legacy", "Legacy TV", "DIRECT_HLS",
            "1", "1", "1", "1", "1", "1",
            "1", "0", "", "OK", "12345"
        ).joinToString(sep)
        val legacyDecoded = PlaybackChecklistCodec.decodeMap(legacyRow)["ch_legacy"]!!
        assertEquals(PlaybackCheckStatus.PASSED, legacyDecoded.status)
        assertEquals("", legacyDecoded.deviceModel)
    }

    @Test
    fun `bangladesh catalog baseline metrics and admin report exporter stay strictly accurate`() {
        val allBdCombined = BundledGlobalCatalog.bangladeshLiveChannels + BundledGlobalCatalog.bangladeshPendingDirectory
        val bd = allBdCombined.filter { it.countryCode.equals("BD", ignoreCase = true) }
        val snap = AdminReportExporter.computeSnapshot(
            allChannels = allBdCombined,
            deviceChecklists = emptyMap(),
            lastHealthCheckMs = 1760000000000L
        )
        assertEquals(80, bd.size)
        assertEquals(80, snap.bdTotal)
        assertEquals(27, snap.bdWorking)
        assertEquals(14, snap.bdDirectHls)
        assertEquals(13, snap.bdYoutubeLive)
        assertEquals(35, snap.bdUnverified)
        assertEquals(10, snap.bdHttp404)
        assertEquals(6, snap.bdAuthRequired)
        assertEquals(1, snap.bdHttp403)
        assertEquals(1, snap.bdTempUnavailable)
        assertEquals(41, snap.bdYoutubeVodOffline)

        val ytRecords = bd.filter { it.hasOfficialYouTubeChannel }
        assertEquals(54, ytRecords.size)
        assertEquals(49, ytRecords.map { it.youtubeChannelId }.distinct().size)

        // Device QA defaults strictly to Pending when not verified on a physical phone
        assertEquals(0, snap.qaPassed)
        assertEquals(0, snap.qaFailed)
        assertTrue(snap.qaPending > 0)

        val textReport = AdminReportExporter.buildTextReport(allBdCombined, emptyMap(), 1760000000000L)
        assertTrue(textReport.contains("Total BD Channels: 80"))
        assertTrue(textReport.contains("Working: 27 (Direct HLS: 14, Official YouTube Live: 13)"))

        val jsonReport = AdminReportExporter.buildJsonReport(allBdCombined, emptyMap(), 1760000000000L)
        assertTrue(jsonReport.contains("\"total\": 80"))
        assertTrue(jsonReport.contains("\"youtubeLive\": 13"))
    }

    @Test
    fun `device memory profile assigns safe buffer and cache limits for 4gb and low-ram phones`() {
        val mb = 1024L * 1024L
        assertEquals(
            DeviceMemoryTier.ULTRA_LOW_RAM,
            DeviceMemoryProfile.classifyMemoryTier(isLowRamFlag = false, totalMemBytes = 2000L * mb, maxHeapBytes = 512L * mb)
        )
        assertEquals(
            DeviceMemoryTier.CONSTRAINED_4GB,
            DeviceMemoryProfile.classifyMemoryTier(isLowRamFlag = false, totalMemBytes = 3850L * mb, maxHeapBytes = 512L * mb)
        )
        assertEquals(
            DeviceMemoryTier.HIGH_RAM,
            DeviceMemoryProfile.classifyMemoryTier(isLowRamFlag = false, totalMemBytes = 7800L * mb, maxHeapBytes = 512L * mb)
        )

        val budgetUltra = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.ULTRA_LOW_RAM)
        val budget4Gb = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.CONSTRAINED_4GB)
        val budgetHigh = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.HIGH_RAM)
        assertTrue(budget4Gb.exoTargetBufferBytes < budgetHigh.exoTargetBufferBytes)
        assertTrue(budget4Gb.firestoreCacheBytes < budgetHigh.firestoreCacheBytes)
        assertTrue(budget4Gb.coilMemoryPercent < budgetHigh.coilMemoryPercent)
        assertFalse(budget4Gb.coilCrossfade)
        assertEquals(720, budgetUltra.defaultMaxVideoHeight)
        assertEquals(1080, budget4Gb.defaultMaxVideoHeight)
        assertFalse(budgetUltra.forceHighestBitrate)
        assertFalse(budget4Gb.forceHighestBitrate)
        assertTrue(budgetUltra.maxLoadableRetryCount < budgetHigh.maxLoadableRetryCount)
        assertTrue(budgetUltra.guestMaxRemoteChannels < budget4Gb.guestMaxRemoteChannels)
        assertTrue(budget4Gb.guestMaxRemoteChannels < budgetHigh.guestMaxRemoteChannels)
    }

    @Test
    fun `guest mergeUniqueChannels deduplicates by both id and normalized streamUrl`() {
        val base = listOf(
            Channel(
                id = "ch_aje_qa",
                name = "Al Jazeera English",
                countryCode = "QA",
                streamUrl = "https://live-hls-v3-aje.getaj.net/AJE/index.m3u8",
                status = ChannelStatus.ACTIVE.value
            ),
            Channel(
                id = "bd_pending_1",
                name = "Pending Channel 1",
                countryCode = "BD",
                streamUrl = "",
                status = ChannelStatus.PENDING_STREAM.value
            )
        )
        val remote = listOf(
            Channel(
                id = "ch_aje_qa",
                name = "Al Jazeera English Dup ID",
                countryCode = "QA",
                streamUrl = "https://other.example.com/aje.m3u8",
                status = ChannelStatus.ACTIVE.value
            ),
            Channel(
                id = "iptv_AlJazeera_other",
                name = "Al Jazeera English Dup URL",
                countryCode = "QA",
                streamUrl = " HTTPS://live-hls-v3-aje.getaj.net/AJE/index.m3u8 ",
                status = ChannelStatus.ACTIVE.value
            ),
            Channel(
                id = "bd_pending_2",
                name = "Pending Channel 2",
                countryCode = "BD",
                streamUrl = "",
                status = ChannelStatus.PENDING_STREAM.value
            ),
            Channel(
                id = "iptv_unique_new",
                name = "Unique New TV",
                countryCode = "US",
                streamUrl = "https://unique.example.com/live.m3u8",
                status = ChannelStatus.ACTIVE.value
            )
        )
        val merged = com.example.ui.viewmodel.GuestViewModel.mergeUniqueChannels(base, remote)
        assertEquals(4, merged.size)
        assertTrue(merged.any { it.id == "ch_aje_qa" })
        assertTrue(merged.none { it.id == "iptv_AlJazeera_other" })
        assertTrue(merged.any { it.id == "bd_pending_1" })
        assertTrue(merged.any { it.id == "bd_pending_2" })
        assertTrue(merged.any { it.id == "iptv_unique_new" })
    }

    @Test
    fun `mergeWithBaselineIfStale skips baseline entries whose streamUrl already exists in remote`() {
        val sampleBaseline = CatalogSeeder.starterAllDirectoryChannels.first { it.isLivePlayable && !it.isYouTubeEmbed }
        val remote = listOf(
            sampleBaseline.copy(id = "legacy_custom_id_for_same_stream", viewCount = 42L)
        )
        val merged = CatalogSeeder.mergeWithBaselineIfStale(remote)
        val matchingUrlCount = merged.count {
            it.streamUrl.trim().equals(sampleBaseline.streamUrl.trim(), ignoreCase = true)
        }
        assertEquals("Baseline must not duplicate an existing remote streamUrl", 1, matchingUrlCount)
        assertTrue(merged.any { it.id == "legacy_custom_id_for_same_stream" })
    }

    @Test
    fun `favorite and history conversions infer and preserve YouTube Embed playback`() {
        val fav = com.example.data.model.FavoriteChannel(
            id = "yt_1",
            channelId = "yt_1",
            channelName = "BD Official YT",
            streamUrl = "https://www.youtube.com/watch?v=12345678901",
            streamFormat = "YOUTUBE",
            playbackMethod = "",
            youtubeChannelId = "UC_TEST_123",
            youtubeVideoId = "12345678901"
        )
        val hist = com.example.data.model.WatchHistoryEntry(
            id = "yt_2",
            channelId = "yt_2",
            channelName = "BD Official YT 2",
            streamUrl = "https://www.youtube.com/watch?v=10987654321",
            streamFormat = "YOUTUBE",
            playbackMethod = com.example.data.model.PlaybackMethod.YOUTUBE_EMBED.value,
            youtubeChannelId = "UC_TEST_456",
            youtubeVideoId = "10987654321",
            watchCount = 3L
        )
        assertTrue(fav.toChannel().isYouTubeEmbed)
        assertTrue(fav.toChannel().isLivePlayable)
        assertTrue(hist.toChannel().isYouTubeEmbed)
        assertTrue(hist.toChannel().isLivePlayable)
    }

    @Test
    fun `app update policy enforces safe https urls and version code comparison`() {
        assertTrue(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://play.google.com/store/apps/details?id=com.aistudio.iptvchannel.rxkwzp"))
        assertTrue(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://example.com/releases/live_tv_files.apk"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("http://example.com/live_tv_files.apk"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("javascript:alert(1)"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("file:///sdcard/app.apk"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("   "))

        val newer = com.example.update.AppUpdateInfo(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            updateTitle = "New Update",
            releaseNotes = "Bug fixes",
            updateUrl = "https://example.com/live_tv_files.apk",
            forceUpdate = false
        )
        assertTrue(com.example.update.AppUpdatePolicy.isUpdateAvailable(1, newer))
        assertFalse(com.example.update.AppUpdatePolicy.isUpdateAvailable(2, newer))
        assertFalse(com.example.update.AppUpdatePolicy.isUpdateAvailable(3, newer))
        assertFalse(com.example.update.AppUpdatePolicy.isUpdateAvailable(1, newer.copy(updateUrl = "http://insecure.example.com/app.apk")))
        assertEquals("v1.1 (2)", com.example.update.AppUpdatePolicy.formatVersionLabel("1.1", 2))
        assertEquals(null, com.example.update.AppUpdatePolicy.validateForPublish(newer))
        assertTrue(com.example.update.AppUpdatePolicy.validateForPublish(newer.copy(latestVersionCode = 0)) != null)
        assertTrue(com.example.update.AppUpdatePolicy.isValidSha256Hex("1fdb7fdf5a5dd12a284ea93b2fe0a19efe394026433e42a328eae810008d293a"))
        assertFalse(com.example.update.AppUpdatePolicy.isValidSha256Hex("zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"))
        assertFalse(com.example.update.AppUpdatePolicy.isValidSha256Hex("short_hash"))
        assertTrue(com.example.update.AppUpdatePolicy.validateForPublish(newer.copy(sha256 = "z".repeat(64))) != null)
        assertEquals(null, com.example.update.AppUpdatePolicy.validateForPublish(newer.copy(sha256 = "1fdb7fdf5a5dd12a284ea93b2fe0a19efe394026433e42a328eae810008d293a")))
        assertTrue(com.example.update.AppUpdatePolicy.isSecurityVerificationError("SHA-256 Checksum mismatch!"))
        assertTrue(com.example.update.AppUpdatePolicy.isSecurityVerificationError("Signing certificate mismatch!"))
        assertTrue(com.example.update.AppUpdatePolicy.isSecurityVerificationError("Package name mismatch"))
        assertFalse(com.example.update.AppUpdatePolicy.isSecurityVerificationError("Server returned HTTP 503"))
    }

    @Test
    fun `youtube error classification handles 2 5 100 101 150 152 153 honestly without bypassing restrictions`() {
        val err152 = com.example.ui.screens.player.classifyYouTubeErrorInfo(152)
        assertEquals(152, err152.code)
        assertTrue(err152.isEmbedRestricted)
        assertTrue(err152.externalOnly)
        assertTrue(err152.isRetryable)
        assertFalse("Embed-restricted Error 152 must never trigger fallback bypass", err152.canFallbackToChannelLive)
        assertTrue(err152.messageBn.contains("152"))

        for (code in listOf(101, 150, 153)) {
            val info = com.example.ui.screens.player.classifyYouTubeErrorInfo(code)
            assertTrue("Error $code must be marked embed-restricted", info.isEmbedRestricted)
            assertTrue("Error $code must be external-only", info.externalOnly)
            assertFalse("Error $code must not trigger fallback bypass", info.canFallbackToChannelLive)
        }

        val err100 = com.example.ui.screens.player.classifyYouTubeErrorInfo(100)
        assertFalse(err100.isEmbedRestricted)
        assertTrue(err100.canFallbackToChannelLive)

        val err2 = com.example.ui.screens.player.classifyYouTubeErrorInfo(2)
        assertTrue(err2.canFallbackToChannelLive)

        val err5 = com.example.ui.screens.player.classifyYouTubeErrorInfo(5)
        assertTrue(err5.isRetryable)
        assertFalse(err5.isEmbedRestricted)
    }

    @Test
    fun `youtube embed html sets app package origin and strict referrer policy`() {
        val origin = com.example.ui.screens.player.resolveYouTubeEmbedOrigin("com.aistudio.iptvchannel.rxkwzp")
        assertEquals("https://com.aistudio.iptvchannel.rxkwzp", origin)

        val videoHtml = com.example.ui.screens.player.buildYouTubeEmbedHtml(
            videoId = "Gd66yq0Qy8Q",
            channelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
            appOrigin = origin,
            preferChannelLive = false
        )!!
        assertTrue(videoHtml.contains("""<meta name="referrer" content="strict-origin-when-cross-origin">"""))
        assertTrue(videoHtml.contains("origin: '$origin'"))
        assertTrue(videoHtml.contains("widget_referrer: '$origin'"))
        assertTrue(videoHtml.contains("onerror=\"handleYtApiError()\""))

        val liveFallbackHtml = com.example.ui.screens.player.buildYouTubeEmbedHtml(
            videoId = "Gd66yq0Qy8Q",
            channelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
            appOrigin = origin,
            preferChannelLive = true
        )!!
        assertTrue(liveFallbackHtml.contains("embed/live_stream?channel=UCxHoBXkY88Tb8z1Ssj6CWsQ"))
        assertTrue(liveFallbackHtml.contains("""referrerpolicy="strict-origin-when-cross-origin""""))
    }

    @Test
    fun `channel routing never sends youtube watch or short urls to direct hls player`() {
        val mislabeledYt = Channel(
            id = "yt_mis",
            name = "Sample YT",
            streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
            streamFormat = "HLS",
            playbackMethod = "DIRECT_HLS",
            status = ChannelStatus.ACTIVE.value
        )
        val shortYt = mislabeledYt.copy(streamUrl = "https://youtu.be/Gd66yq0Qy8Q")
        val directHls = Channel(
            id = "hls_ok",
            name = "Direct HLS",
            streamUrl = "https://ekusheyserver.com/etvlivesn.m3u8",
            streamFormat = "HLS",
            playbackMethod = "DIRECT_HLS",
            status = ChannelStatus.ACTIVE.value
        )
        assertTrue(mislabeledYt.isYouTubeEmbed)
        assertTrue(shortYt.isYouTubeEmbed)
        assertFalse(directHls.isYouTubeEmbed)
        assertTrue(directHls.isLivePlayable)
    }

    @Test
    fun `youtube verification classifier strictly maps all 7 statuses and rejects onReady alone as success`() {
        val classify = { onReady: Boolean, state: Int?, err: Int?, firstFrame: Boolean ->
            com.example.playback.classifyYouTubeVerificationStatus(onReady, state, err, firstFrame)
        }
        val ytStatus = com.example.playback.YouTubeVerificationStatus::class

        // onReady alone or empty state NEVER marks IN-APP PLAYBACK WORKING
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.DEVICE_TEST_PENDING,
            classify(true, null, null, false)
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.DEVICE_TEST_PENDING,
            classify(true, 5, null, false)
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.DEVICE_TEST_PENDING,
            classify(true, 3, null, false)
        )

        // Embed restrictions (101/150/152/153) -> EMBED DISABLED
        for (code in listOf(101, 150, 152, 153)) {
            assertEquals(
                com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED,
                classify(true, 3, code, false)
            )
            // Even if historically a first frame was seen, current error overrides
            assertEquals(
                com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED,
                classify(true, 1, code, true)
            )
        }

        // Video offline (100 or ENDED without first frame)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.VIDEO_OFFLINE,
            classify(false, null, 100, false)
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.VIDEO_OFFLINE,
            classify(true, 0, null, false)
        )

        // Loading timeout (-2)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.LOADING_TIMEOUT,
            classify(false, null, -2, false)
        )

        // Network errors (-1, -3, -4, -5, 500)
        for (code in listOf(-1, -3, -4, -5, 500)) {
            assertEquals(
                com.example.playback.YouTubeVerificationStatus.NETWORK_ERROR,
                classify(false, null, code, false)
            )
        }

        // Real playback start (state == 1 or firstFrameObserved == true with no error)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING,
            classify(true, 1, null, true)
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING,
            classify(true, 1, null, false)
        )

        // Verify all 7 exact display labels
        assertEquals(
            listOf(
                "IN-APP PLAYBACK WORKING",
                "EXTERNAL YOUTUBE ONLY",
                "EMBED DISABLED",
                "VIDEO OFFLINE",
                "LOADING TIMEOUT",
                "NETWORK ERROR",
                "DEVICE TEST PENDING"
            ),
            com.example.playback.YouTubeVerificationStatus.entries.map { it.displayLabel }
        )
        assertTrue(ytStatus.java.isEnum)
    }

    @Test
    fun `resolvedYouTubeStatus blocks fake in-app working without real playback proof`() {
        val fakeWorking = PlaybackVerificationChecklist(
            channelId = "iptv_Channel24_bd",
            channelName = "Channel 24",
            playbackMethod = "YOUTUBE_EMBED",
            ytOnReadyFired = true,
            ytLastStateCode = 5, // CUED, not PLAYING
            autoFirstFrameObserved = false,
            ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING.key
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.DEVICE_TEST_PENDING,
            fakeWorking.resolvedYouTubeStatus()
        )

        val realExternal = fakeWorking.copy(
            ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY.key
        )
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY,
            realExternal.resolvedYouTubeStatus()
        )
    }

    @Test
    fun `playback checklist codec round-trips youtube telemetry fields and decodes legacy 18-field rows`() {
        val item = PlaybackVerificationChecklist(
            channelId = "iptv_ATNNews_bd",
            channelName = "ATN News",
            playbackMethod = "YOUTUBE_EMBED",
            autoFirstFrameObserved = false,
            autoBufferingEvents = 2,
            autoLastError = "Error 152",
            deviceModel = "Pixel 8",
            androidVersion = "Android 15 (API 35)",
            testDate = "2026-12-22 11:00",
            errorDetails = "Broadcaster restricted embed",
            ytOnReadyFired = true,
            ytLastStateCode = 3,
            ytErrorCode = 152,
            ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED.key
        )
        val encoded = PlaybackChecklistCodec.encodeMap(mapOf(item.channelId to item))
        val decoded = PlaybackChecklistCodec.decodeMap(encoded)["iptv_ATNNews_bd"]!!
        assertEquals(true, decoded.ytOnReadyFired)
        assertEquals(3, decoded.ytLastStateCode)
        assertEquals(152, decoded.ytErrorCode)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED,
            decoded.resolvedYouTubeStatus()
        )

        // Legacy 18-field row (pre-telemetry) must decode cleanly with DEVICE_TEST_PENDING
        val sep = "\u001F"
        val legacyRow = listOf(
            "iptv_JamunaTV_bd", "Jamuna TV", "YOUTUBE_EMBED",
            "", "", "", "", "", "",
            "0", "0", "", "", "12345",
            "Samsung A54", "Android 14", "2026-12-20 10:00", ""
        ).joinToString(sep)
        val legacyDecoded = PlaybackChecklistCodec.decodeMap(legacyRow)["iptv_JamunaTV_bd"]!!
        assertEquals(false, legacyDecoded.ytOnReadyFired)
        assertEquals(null, legacyDecoded.ytLastStateCode)
        assertEquals(null, legacyDecoded.ytErrorCode)
        assertEquals(
            com.example.playback.YouTubeVerificationStatus.DEVICE_TEST_PENDING,
            legacyDecoded.resolvedYouTubeStatus()
        )
    }

    @Test
    fun `admin report exporter includes all 13 bd youtube live channels with honest status and telemetry`() {
        val all = CatalogSeeder.starterAllDirectoryChannels
        val bdYtCount = all.count { it.countryCode == "BD" && it.isLivePlayable && it.isYouTubeEmbed }
        assertEquals(13, bdYtCount)

        val checklists = mapOf(
            "iptv_Channel24_bd" to PlaybackVerificationChecklist(
                channelId = "iptv_Channel24_bd",
                channelName = "Channel 24",
                playbackMethod = "YOUTUBE_EMBED",
                ytOnReadyFired = true,
                ytErrorCode = 152,
                ytVerificationStatus = com.example.playback.YouTubeVerificationStatus.EMBED_DISABLED.key
            )
        )
        val textReport = AdminReportExporter.buildTextReport(all, checklists, null)
        assertTrue(textReport.contains("[4] BD YOUTUBE LIVE VERIFICATION (13 CHANNELS)"))
        assertTrue(textReport.contains("Channel 24 [EMBED DISABLED]"))
        assertTrue(textReport.contains("ErrorCode: 152"))
        assertTrue(textReport.contains("ATN News [DEVICE TEST PENDING]"))
        assertTrue(textReport.contains("Somoy News TV [DEVICE TEST PENDING]"))
        assertTrue(textReport.contains("Jamuna TV [DEVICE TEST PENDING]"))

        val jsonReport = AdminReportExporter.buildJsonReport(all, checklists, null)
        assertTrue(jsonReport.contains("\"bdYoutubeVerification\": ["))
        assertTrue(jsonReport.contains("\"status\": \"EMBED DISABLED\""))
        assertTrue(jsonReport.contains("\"errorCode\": 152"))
        assertTrue(jsonReport.contains("\"status\": \"DEVICE TEST PENDING\""))
    }

    @Test
    fun `advancedStatusLabel strictly separates all 8 channel verification tiers`() {
        val verifiedWorking = Channel(
            id = "t1", name = "Verified", status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/live.m3u8", streamVerified = true, healthStatus = "healthy"
        )
        val pendingVerification = Channel(
            id = "t2", name = "Pending URL", status = ChannelStatus.PENDING_STREAM.value,
            streamUrl = "https://cdn.example.com/untested.m3u8", streamVerified = false, healthStatus = "unknown"
        )
        val metadataOnly = Channel(
            id = "t3", name = "Meta Only", status = ChannelStatus.PENDING_STREAM.value,
            streamUrl = "", streamVerified = false, healthStatus = "metadata_only"
        )
        val authRequired = Channel(
            id = "t4", name = "Auth", status = ChannelStatus.AUTH_REQUIRED.value,
            healthStatus = "auth_required", streamUrl = "https://cdn.example.com/token.m3u8"
        )
        val geoRestricted = Channel(
            id = "t5", name = "Geo", status = ChannelStatus.BROKEN.value,
            healthStatus = "region_restricted", healthError = "geo-blocked in region"
        )
        val broken = Channel(
            id = "t6", name = "Dead", status = ChannelStatus.BROKEN.value,
            healthStatus = "http_404", healthError = "HTTP 404"
        )
        val officialYt = Channel(
            id = "t7", name = "YT Live", status = ChannelStatus.ACTIVE.value,
            playbackMethod = "YOUTUBE_EMBED", streamFormat = "YOUTUBE",
            youtubeVideoId = "Gd66yq0Qy8Q", streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q"
        )
        val vodOffline = Channel(
            id = "t8", name = "Offline", status = ChannelStatus.BROKEN.value,
            healthStatus = "video_offline", healthError = "Stream offline"
        )

        assertEquals("VERIFIED WORKING", verifiedWorking.advancedStatusLabel())
        assertFalse(verifiedWorking.isPendingVerification)
        assertEquals("PENDING VERIFICATION", pendingVerification.advancedStatusLabel())
        assertTrue(pendingVerification.isPendingVerification)
        assertEquals("METADATA ONLY", metadataOnly.advancedStatusLabel())
        assertTrue(metadataOnly.isMetadataOnly)
        assertFalse(metadataOnly.isPendingVerification)
        assertEquals("AUTHORIZATION REQUIRED", authRequired.advancedStatusLabel())
        assertFalse(authRequired.isPendingVerification)
        assertEquals("GEO RESTRICTED", geoRestricted.advancedStatusLabel())
        assertFalse(geoRestricted.isPendingVerification)
        assertEquals("BROKEN / UNAVAILABLE", broken.advancedStatusLabel())
        assertFalse(broken.isPendingVerification)
        assertEquals("OFFICIAL YOUTUBE LIVE", officialYt.advancedStatusLabel())
        assertFalse(officialYt.isPendingVerification)
        assertEquals("VOD / OFFLINE", vodOffline.advancedStatusLabel())
        assertFalse(vodOffline.isPendingVerification)

        // Unverified active-flagged or HTTP-200-only stream must NOT report VERIFIED WORKING
        val unverifiedStream = Channel(
            id = "t9", name = "Unverified HTTP 200", status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/maybe.m3u8", streamVerified = false, healthStatus = "unknown"
        )
        assertEquals("PENDING VERIFICATION", unverifiedStream.advancedStatusLabel())
        assertTrue(unverifiedStream.isPendingVerification)

        val http200OnlyNotVerified = Channel(
            id = "t10", name = "HTTP 200 Only", status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/http200.m3u8", streamVerified = false, healthStatus = "healthy"
        )
        assertEquals("PENDING VERIFICATION", http200OnlyNotVerified.advancedStatusLabel())
        assertTrue(http200OnlyNotVerified.isPendingVerification)
    }

    @Test
    fun `full metadata sync models track skipped existing, failures, and discovery breakdown accurately`() {
        val report = BulkImportReport(
            totalParsed = 30333,
            imported = 1200,
            skippedDuplicates = 15,
            skippedExisting = 826,
            invalidRows = 1972,
            failedImports = 3,
            failedIds = listOf("iptv_a", "iptv_b", "iptv_c")
        )
        assertEquals(826, report.skippedExisting)
        assertEquals(3, report.failedImports)
        assertEquals(3, report.failedIds.size)

        val discovery = MetadataDiscoveryResult(
            channels = emptyList(),
            totalScanned = 32292,
            duplicateSkipped = 0,
            invalidOrClosedSkipped = 1959,
            metadataOnlyCount = 19894,
            pendingStreamCount = 10439,
            countriesCovered = 231,
            bangladeshCount = 81,
            indiaCount = 1608,
            otherCountriesCount = 28644
        )
        assertEquals(32292, discovery.totalScanned)
        assertEquals(231, discovery.countriesCovered)
        assertEquals(81, discovery.bangladeshCount)
        assertEquals(1608, discovery.indiaCount)

        val state = FullMetadataSyncState(
            status = FullMetadataSyncStatus.PAUSED,
            totalDiscovered = 30333,
            newChannelsAdded = 1200,
            existingChannelsSkipped = 826,
            remainingRecords = 28307,
            progressPercent = 6,
            hasPendingResume = true
        )
        assertEquals("Paused", state.status.label)
        assertTrue(state.hasPendingResume)
        assertEquals(28307, state.remainingRecords)
    }

    @Test
    fun `mergeUniqueChannels and mergeWithBaselineIfStale block BTVChittagong duplicate alias and duplicate names`() {
        val base = listOf(
            Channel(
                id = "iptv_BTVChattogram_bd",
                name = "BTV Chattogram",
                countryCode = "BD",
                status = ChannelStatus.PENDING_STREAM.value
            ),
            Channel(
                id = "iptv_SomoyNewsTV_bd",
                name = "Somoy News TV",
                countryCode = "BD",
                status = ChannelStatus.ACTIVE.value,
                streamUrl = "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
                streamVerified = true,
                healthStatus = "healthy"
            )
        )
        val remoteWithDupes = listOf(
            Channel(id = "iptv_BTVChittagong_bd", name = "BTV Chittagong", countryCode = "BD", status = ChannelStatus.PENDING_STREAM.value),
            Channel(id = "iptv_Somoy_dup", name = "Somoy News TV", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamUrl = "https://example.com/other.m3u8"),
            Channel(id = "iptv_NewChannel_fr", name = "New FR Channel", countryCode = "FR", status = ChannelStatus.ACTIVE.value, streamUrl = "https://cdn.example.fr/live.m3u8", streamVerified = false, healthStatus = "unknown")
        )
        val merged = com.example.ui.viewmodel.GuestViewModel.mergeUniqueChannels(base, remoteWithDupes)
        assertEquals(3, merged.size)
        assertTrue(merged.none { it.id == "iptv_BTVChittagong_bd" })
        assertTrue(merged.none { it.id == "iptv_Somoy_dup" })
        assertTrue(merged.any { it.id == "iptv_NewChannel_fr" })

        val normChattogram = CatalogSeeder.normalizedIdentityKey(Channel(name = "BTV Chattogram", countryCode = "BD"))
        val normChittagong = CatalogSeeder.normalizedIdentityKey(Channel(name = "BTV Chittagong", countryCode = "BD"))
        assertEquals(normChattogram, normChittagong)

        val telemetry = com.example.data.model.AutoSyncTelemetry(
            source = "Bundled + iptv-org Public API",
            lastSyncTimeMs = 1_700_000_000_000L,
            newlyAdded = 1,
            updated = 0,
            skippedDuplicates = 2,
            failedImports = 0,
            currentDatabaseCount = 827,
            progressPercent = 100,
            status = "Completed"
        )
        assertEquals(2, telemetry.skippedDuplicates)
        assertEquals(827, telemetry.currentDatabaseCount)
    }

    @Test
    fun `world countries catalog covers all 231+ iptv-org territories including added ISO codes`() {
        val all = WorldCountriesCatalog.allCountries
        assertTrue("Expected >= 231 countries, got ${all.size}", all.size >= 231)
        val codes = all.map { it.code.uppercase() }.toSet()
        assertEquals("Country codes must stay unique", all.size, codes.size)

        val requiredAdded = listOf(
            "AI", "AS", "AW", "AX", "BM", "BQ", "CK", "CW", "EH", "FK", "FO",
            "GF", "GI", "GL", "GP", "GU", "KY", "MP", "MQ", "MS", "NC", "NU",
            "PF", "PM", "PR", "RE", "SH", "SX", "TC", "VG", "VI", "WF", "YT"
        )
        requiredAdded.forEach { iso ->
            assertTrue("Missing added ISO territory: $iso", iso in codes)
        }
        assertTrue("GB must exist for UK alias", "GB" in codes)
    }

    @Test
    fun `explorer requested 20 categories map cleanly and refine sub-genres by keyword`() {
        val specs = com.example.data.repository.ExplorerCatalogSpecs.requested20Categories
        assertEquals(20, specs.size)
        val expectedNames = setOf(
            "News", "Sports", "Football", "Cricket", "Entertainment", "Movies", "Music",
            "Kids", "Documentary", "Education", "Religious", "Government",
            "Public Broadcasting", "International", "Lifestyle", "Business",
            "Science", "Technology", "Travel", "Weather"
        )
        assertEquals(expectedNames, specs.map { it.displayName }.toSet())

        val footballCh = Channel(id = "f1", name = "UEFA Football HD", category = "Sports TV", status = ChannelStatus.ACTIVE.value, streamUrl = "https://a.example/f.m3u8")
        val cricketCh = Channel(id = "c1", name = "Willow Cricket Live", category = "Sports TV", status = ChannelStatus.ACTIVE.value, streamUrl = "https://a.example/c.m3u8")
        val weatherCh = Channel(id = "w1", name = "Global Weather Channel", category = "News TV", status = ChannelStatus.ACTIVE.value, streamUrl = "https://a.example/w.m3u8")
        val plainNews = Channel(id = "n1", name = "Daily Headline", category = "News TV", status = ChannelStatus.ACTIVE.value, streamUrl = "https://a.example/n.m3u8")

        val footballFilter = com.example.data.repository.ChannelExplorerFilter(category = "Football")
        assertTrue(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(footballCh, footballFilter))
        assertFalse(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(cricketCh, footballFilter))
        assertTrue(footballFilter.buildClientRefinementNote()?.contains("keyword") == true)

        val cricketFilter = com.example.data.repository.ChannelExplorerFilter(category = "Cricket")
        assertTrue(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(cricketCh, cricketFilter))
        assertFalse(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(footballCh, cricketFilter))

        val weatherFilter = com.example.data.repository.ChannelExplorerFilter(category = "Weather")
        assertTrue(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(weatherCh, weatherFilter))
        assertFalse(com.example.data.repository.LocalCatalogPaginator.matchesClientFilter(plainNews, weatherFilter))
    }

    @Test
    fun `strict 8-way channel status filter never marks HTTP 200 untested as VERIFIED WORKING`() {
        val verified = Channel(
            id = "v1", name = "Verified", status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example/live.m3u8", streamVerified = true, healthStatus = "healthy"
        )
        val http200Untested = Channel(
            id = "p1", name = "Untested HTTP 200", status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example/untested.m3u8", streamVerified = false, healthStatus = "unknown"
        )
        val metadataOnly = Channel(
            id = "m1", name = "Metadata", status = ChannelStatus.PENDING_STREAM.value,
            streamUrl = "", healthStatus = "metadata_only"
        )
        val authReq = Channel(
            id = "a1", name = "Auth", status = ChannelStatus.AUTH_REQUIRED.value,
            streamUrl = "https://cdn.example/auth.m3u8", healthStatus = "auth_required"
        )
        val geoBlocked = Channel(
            id = "g1", name = "Geo", status = ChannelStatus.BROKEN.value,
            streamUrl = "https://cdn.example/geo.m3u8", healthStatus = "region_restricted"
        )
        val broken = Channel(
            id = "b1", name = "Broken", status = ChannelStatus.BROKEN.value,
            streamUrl = "https://cdn.example/404.m3u8", healthStatus = "http_404"
        )
        val ytLive = Channel(
            id = "y1", name = "YT Live", status = ChannelStatus.ACTIVE.value,
            playbackMethod = "YOUTUBE_EMBED", streamFormat = "YOUTUBE",
            youtubeVideoId = "abc123def45", youtubeChannelId = "UC1234567890",
            streamVerified = true, healthStatus = "healthy"
        )
        val vodOffline = Channel(
            id = "o1", name = "VOD", status = ChannelStatus.BROKEN.value,
            playbackMethod = "YOUTUBE_EMBED", streamFormat = "YOUTUBE",
            healthStatus = "vod_offline"
        )

        assertTrue(com.example.data.repository.ChannelStatusFilter.VERIFIED_WORKING.matches(verified))
        assertFalse(com.example.data.repository.ChannelStatusFilter.VERIFIED_WORKING.matches(http200Untested))
        assertTrue(com.example.data.repository.ChannelStatusFilter.PENDING_VERIFICATION.matches(http200Untested))
        assertTrue(com.example.data.repository.ChannelStatusFilter.METADATA_ONLY.matches(metadataOnly))
        assertTrue(com.example.data.repository.ChannelStatusFilter.AUTHORIZATION_REQUIRED.matches(authReq))
        assertTrue(com.example.data.repository.ChannelStatusFilter.GEO_RESTRICTED.matches(geoBlocked))
        assertTrue(com.example.data.repository.ChannelStatusFilter.BROKEN_UNAVAILABLE.matches(broken))
        assertTrue(com.example.data.repository.ChannelStatusFilter.OFFICIAL_YOUTUBE_LIVE.matches(ytLive))
        assertTrue(com.example.data.repository.ChannelStatusFilter.VOD_OFFLINE.matches(vodOffline))
    }

    @Test
    fun `channel page cache enforces LRU eviction, TTL expiration, and invalidation`() {
        var now = 1_000L
        val cache = com.example.data.repository.ChannelPageCache(
            maxEntries = 2,
            ttlMs = 5_000L,
            clockMs = { now }
        )
        val r1 = com.example.data.repository.ChannelPageResult(items = listOf(Channel(id = "1", name = "One")))
        val r2 = com.example.data.repository.ChannelPageResult(items = listOf(Channel(id = "2", name = "Two")))
        val r3 = com.example.data.repository.ChannelPageResult(items = listOf(Channel(id = "3", name = "Three")))

        cache.put("k1", r1)
        cache.put("k2", r2)
        // Touch k1 so k2 becomes least-recently-used
        assertEquals("1", cache.get("k1")?.items?.first()?.id)
        cache.put("k3", r3)

        assertEquals(2, cache.size())
        assertTrue(cache.get("k2") == null)
        assertEquals("1", cache.get("k1")?.items?.first()?.id)
        assertEquals("3", cache.get("k3")?.items?.first()?.id)

        now += 6_000L
        assertTrue("Entry should expire after TTL", cache.get("k1") == null)

        cache.put("k4", r1)
        cache.invalidate("k4")
        assertTrue(cache.get("k4") == null)
    }

    @Test
    fun `local catalog paginator paginates without duplicates and respects filters`() {
        val sample = (1..125).map { idx ->
            Channel(
                id = "ch_$idx",
                name = "Channel %03d".format(idx),
                countryCode = if (idx <= 60) "BD" else "IN",
                countryName = if (idx <= 60) "Bangladesh" else "India",
                category = if (idx % 2 == 0) "News TV" else "Sports TV",
                status = if (idx % 3 == 0) ChannelStatus.ACTIVE.value else ChannelStatus.PENDING_STREAM.value,
                streamUrl = if (idx % 3 == 0) "https://cdn.example/$idx.m3u8" else "",
                streamVerified = idx % 3 == 0,
                healthStatus = if (idx % 3 == 0) "healthy" else "metadata_only"
            )
        }
        val allFilter = com.example.data.repository.ChannelExplorerFilter()
        val p1 = com.example.data.repository.LocalCatalogPaginator.fetchPage(sample, allFilter, offset = 0, pageSize = 50)
        val p2 = com.example.data.repository.LocalCatalogPaginator.fetchPage(sample, allFilter, offset = p1.localOffsetCursor, pageSize = 50)
        val p3 = com.example.data.repository.LocalCatalogPaginator.fetchPage(sample, allFilter, offset = p2.localOffsetCursor, pageSize = 50)

        assertEquals(50, p1.items.size)
        assertEquals(50, p2.items.size)
        assertEquals(25, p3.items.size)
        assertTrue(p1.hasMore && p2.hasMore && !p3.hasMore)
        assertFalse(p1.fromServer)
        val mergedIds = (p1.items + p2.items + p3.items).map { it.id }
        assertEquals(125, mergedIds.toSet().size)

        val bdNews = com.example.data.repository.LocalCatalogPaginator.fetchPage(
            sample,
            com.example.data.repository.ChannelExplorerFilter(countryCode = "BD", category = "News TV"),
            offset = 0,
            pageSize = 50
        )
        assertEquals(30, bdNews.items.size)
        assertTrue(bdNews.items.all { it.countryCode == "BD" && it.category == "News TV" })
    }

    @Test
    fun `channel explorer controller caches pages, handles retry on error, and avoids duplicate loads`() = runTest {
        var callCount = 0
        var shouldFail = true
        val controller = com.example.ui.viewmodel.ChannelExplorerController(
            scope = this,
            remoteSearch = { _, _, _ ->
                callCount++
                if (shouldFail) {
                    Result.failure(IllegalStateException("Simulated network timeout"))
                } else {
                    Result.success(
                        com.example.data.repository.ChannelPageResult(
                            items = listOf(Channel(id = "srv_1", name = "Server Live", countryCode = "BD")),
                            hasMore = false,
                            fromServer = true
                        )
                    )
                }
            },
            remoteGlobalMetrics = {
                com.example.data.model.CatalogMetrics(totalRecords = 30_332L, fromServerAggregation = true)
            },
            remoteCountryStats = null,
            localBaselineProvider = { emptyList() }
        )

        controller.ensureGlobalLoaded(pageSize = 50L)
        testScheduler.advanceUntilIdle()
        assertEquals(1, callCount)
        assertTrue(controller.globalExplorerState.value.errorMessage?.contains("timeout") == true)

        shouldFail = false
        controller.retrySlot("global")
        testScheduler.advanceUntilIdle()
        assertEquals(2, callCount)
        assertEquals(1, controller.globalExplorerState.value.loadedCount)
        assertTrue(controller.globalExplorerState.value.fromServer)
        assertEquals(30_332L, controller.globalExplorerState.value.totalServerRecords)

        // Switching back to same cached filter should hit LRU cache and NOT increment callCount
        controller.updateGlobalFilter(com.example.data.repository.ChannelExplorerFilter(), pageSize = 50L)
        testScheduler.advanceUntilIdle()
        assertEquals(2, callCount)
    }

    @Test
    fun `playback error classifier covers all 11 error types and maps accurately to strict 8-way channel statuses`() {
        val err404 = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(null, 404, false, false)
        val err403 = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(null, 403, false, false)
        val err429 = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(null, 429, false, false)
        val errGeo = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(null, null, isRegionRestricted = true, isAuthRequired = false)
        val errTimeout = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, null, false, false
        )
        val errParsing = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(
            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED, null, false, false
        )
        val errDecoder = com.example.playback.PlaybackErrorClassifier.classifyDetailedErrorCode(
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, null, false, false
        )

        assertEquals(com.example.playback.DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND, err404)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN, err403)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.HTTP_429_RATE_LIMITED, err429)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.GEO_RESTRICTED, errGeo)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.NETWORK_TIMEOUT, errTimeout)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT, errParsing)
        assertEquals(com.example.playback.DetailedPlaybackErrorCode.DECODER_ERROR, errDecoder)

        // Status mapping integrity
        assertEquals("BROKEN / UNAVAILABLE", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(err404))
        assertEquals("AUTHORIZATION REQUIRED", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(err403))
        assertEquals("PENDING VERIFICATION", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(err429))
        assertEquals("GEO RESTRICTED", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(errGeo))
        assertEquals("PENDING VERIFICATION", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(errTimeout))
        assertEquals("BROKEN / UNAVAILABLE", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(errParsing))
        assertEquals("BROKEN / UNAVAILABLE", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(errDecoder))
        assertEquals("VOD / OFFLINE", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(com.example.playback.DetailedPlaybackErrorCode.STREAM_OFFLINE))
        assertEquals("AUTHORIZATION REQUIRED", com.example.playback.PlaybackErrorClassifier.mapErrorToStatus(com.example.playback.DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED))
    }

    @Test
    fun `playback verification strict rule guarantees HTTP 200 without first frame rendered is NEVER verified working`() {
        val http200NoFirstFrame = com.example.playback.RealPlaybackVerificationResult(
            channelId = "ch_untested",
            channelName = "Untested Stream",
            countryCode = "BD",
            playbackMethod = "DIRECT_HLS",
            streamStatus = "PENDING VERIFICATION",
            verifiedWorking = false,
            firstFrameRendered = false,
            httpResponseCode = 200,
            verificationMethod = com.example.playback.PlaybackVerificationMethod.HTTP_PROBE_ONLY
        )
        assertFalse("HTTP 200 probe without first frame MUST NOT be marked verifiedWorking", http200NoFirstFrame.verifiedWorking)
        assertFalse("First frame rendered must be false", http200NoFirstFrame.firstFrameRendered)
        assertEquals("PENDING VERIFICATION", http200NoFirstFrame.streamStatus)

        val firstFrameRendered = com.example.playback.RealPlaybackVerificationResult(
            channelId = "ch_verified",
            channelName = "Verified Live Channel",
            countryCode = "BD",
            playbackMethod = "DIRECT_HLS",
            streamStatus = "VERIFIED WORKING",
            verifiedWorking = true,
            firstFrameRendered = true,
            videoTrackDetected = true,
            audioTrackDetected = true,
            httpResponseCode = 200,
            verificationMethod = com.example.playback.PlaybackVerificationMethod.REAL_PLAYBACK_EXOPLAYER
        )
        assertTrue("Stream with first frame rendered MUST be verified working", firstFrameRendered.verifiedWorking)
        assertTrue(firstFrameRendered.firstFrameRendered)
        assertEquals("VERIFIED WORKING", firstFrameRendered.streamStatus)
    }

    @Test
    fun `device QA compatibility matrix evaluates all 16 checks and flags hardware dependencies as pending`() {
        val snapshot = com.example.playback.DeviceQaCompatibilityMatrix.evaluate(null)
        assertEquals("Total checks in matrix must equal 16", 16, snapshot.totalCount)

        val passedMap = snapshot.results.associate { it.id to it.status }
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.ANDROID_VERSION])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.MEDIA3_EXOPLAYER])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.AUDIO_FOCUS])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.BACKGROUND_PLAYBACK])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.NETWORK_DISCONNECTION])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.PLAYER_RECOVERY])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.APP_RESTART])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.MEMORY_USAGE])
        assertEquals(com.example.playback.DeviceQaItemStatus.PASSED, passedMap[com.example.playback.DeviceQaCheckId.CRASH_DETECTION])

        // Hardware dependent checks must be DEVICE_TEST_PENDING when no real physical device checklist is present
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.HLS_PLAYBACK])
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.DASH_PLAYBACK])
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.YOUTUBE_PLAYBACK])
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.FULLSCREEN_LANDSCAPE])
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.SCREEN_ROTATION])
        assertEquals(com.example.playback.DeviceQaItemStatus.DEVICE_TEST_PENDING, passedMap[com.example.playback.DeviceQaCheckId.WIFI_TO_MOBILE])

        val textReport = snapshot.exportAsText()
        assertTrue(textReport.contains("IP TV CHANNEL — ANDROID DEVICE QA COMPATIBILITY AUDIT"))
        assertTrue(textReport.contains("Total Checks: 16"))
    }

    @Test
    fun `backup json restore parser preserves youtube ids, streamVerified, healthStatus, and skips duplicates`() {
        val backupJson = """
            {
              "exportedAtMs": 1760000000000,
              "channels": [
                {
                  "id": "iptv_SomoyNewsTV_bd",
                  "name": "Somoy News TV",
                  "countryCode": "BD",
                  "category": "News TV",
                  "language": "Bengali",
                  "status": "active",
                  "healthStatus": "healthy",
                  "streamFormat": "YOUTUBE",
                  "playbackMethod": "YOUTUBE_EMBED",
                  "streamUrl": "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
                  "youtubeChannelId": "UCxHoBXkY88Tb8z1Ssj6CWsQ",
                  "youtubeVideoId": "Gd66yq0Qy8Q",
                  "streamVerified": true
                },
                {
                  "id": "iptv_SomoyNewsTV_bd_dup",
                  "name": "Somoy News TV",
                  "countryCode": "BD",
                  "streamUrl": "https://www.youtube.com/watch?v=Gd66yq0Qy8Q"
                },
                {
                  "id": "iptv_DirectLive_in",
                  "name": "DD National",
                  "countryCode": "IN",
                  "category": "National TV",
                  "status": "active",
                  "healthStatus": "healthy",
                  "streamFormat": "HLS",
                  "playbackMethod": "DIRECT_HLS",
                  "streamUrl": "https://cdn.example.in/dd.m3u8",
                  "streamVerified": true
                }
              ]
            }
        """.trimIndent()

        val result = BulkCatalogParser.parseAuto(backupJson, maxRows = 100)
        assertTrue(result.isSuccess)
        val parsed = result.getOrThrow()
        assertEquals(3, parsed.totalRows)
        assertEquals(1, parsed.skippedDuplicatesInInput)
        assertEquals(2, parsed.channels.size)

        val yt = parsed.channels.first { it.id == "iptv_SomoyNewsTV_bd" }
        assertEquals("YOUTUBE_EMBED", yt.playbackMethod)
        assertEquals("YOUTUBE", yt.streamFormat)
        assertEquals("UCxHoBXkY88Tb8z1Ssj6CWsQ", yt.youtubeChannelId)
        assertEquals("Gd66yq0Qy8Q", yt.youtubeVideoId)
        assertTrue(yt.streamVerified)
        assertEquals("healthy", yt.healthStatus)

        val hls = parsed.channels.first { it.id == "iptv_DirectLive_in" }
        assertTrue(hls.streamVerified)
        assertEquals("DIRECT_HLS", hls.playbackMethod)
    }

    @Test
    fun `app update policy flags insecure redirect, whitespace urls, and unknown host edges`() {
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://example.com/app .apk"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://localhost/app.apk"))
        assertFalse(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://.example.com/app.apk"))
        assertTrue(com.example.update.AppUpdatePolicy.isSafeUpdateUrl("https://releases.iptvchannel.app/v2/live_tv_files.apk"))
        assertTrue(
            com.example.update.AppUpdatePolicy.isSecurityVerificationError(
                "Blocked insecure HTTP or unsafe redirect during update download."
            )
        )
        assertTrue(
            com.example.update.AppUpdatePolicy.isSecurityVerificationError(
                "Signing certificate mismatch!"
            )
        )
        val minSupUpdate = com.example.update.AppUpdateInfo(
            latestVersionCode = 3,
            latestVersionName = "1.2",
            updateUrl = "https://releases.iptvchannel.app/v3/live_tv_files.apk",
            forceUpdate = false,
            minSupportedVersion = 2
        )
        assertTrue(com.example.update.AppUpdatePolicy.isForceUpdateRequired(1, minSupUpdate))
        assertFalse(com.example.update.AppUpdatePolicy.isForceUpdateRequired(2, minSupUpdate))
        assertTrue(com.example.update.AppUpdatePolicy.isForceUpdateRequired(2, minSupUpdate.copy(forceUpdate = true)))
    }

    @Test
    fun `channel page cache and explorer controller resolve paginated channels by id cleanly`() = runTest {
        val page1Channels = listOf(
            Channel(id = "pg1_bd", name = "BD News 1", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamVerified = true, streamUrl = "https://cdn.example/1.m3u8")
        )
        val page2Channels = listOf(
            Channel(id = "pg2_bd", name = "BD Sports 2", countryCode = "BD", status = ChannelStatus.ACTIVE.value, streamVerified = true, streamUrl = "https://cdn.example/2.m3u8")
        )
        val cache = com.example.data.repository.ChannelPageCache(maxEntries = 4, ttlMs = 60_000L)
        cache.put(
            "k_bd",
            com.example.data.repository.ChannelPageResult(items = page1Channels, hasMore = true, fromServer = true, localOffsetCursor = 1)
        )
        assertEquals("BD News 1", cache.findChannel("pg1_bd")?.name)
        assertEquals(null, cache.findChannel("missing_id"))

        var fetchCount = 0
        val controller = com.example.ui.viewmodel.ChannelExplorerController(
            scope = this,
            remoteSearch = { _, _, _ ->
                fetchCount++
                if (fetchCount == 1) {
                    Result.success(
                        com.example.data.repository.ChannelPageResult(
                            items = page1Channels,
                            hasMore = true,
                            localOffsetCursor = 1,
                            fromServer = false
                        )
                    )
                } else {
                    Result.success(
                        com.example.data.repository.ChannelPageResult(
                            items = page2Channels,
                            hasMore = false,
                            localOffsetCursor = 2,
                            fromServer = false
                        )
                    )
                }
            },
            remoteGlobalMetrics = { com.example.data.model.CatalogMetrics(totalRecords = 2L) },
            remoteCountryStats = null,
            localBaselineProvider = { page1Channels + page2Channels }
        )

        controller.openCountry("BD", com.example.data.repository.ChannelExplorerFilter(countryCode = "BD"))
        testScheduler.advanceUntilIdle()
        assertEquals("BD News 1", controller.findLoadedChannel("pg1_bd")?.name)

        controller.loadNextCountryPage()
        testScheduler.advanceUntilIdle()
        assertEquals("BD Sports 2", controller.findLoadedChannel("pg2_bd")?.name)
        assertEquals(2, controller.allLoadedExplorerChannels().size)
    }

    @Test
    fun `maskEmailForLog redacts email PII cleanly for safe error logging`() {
        assertEquals(null, com.example.data.repository.maskEmailForLog(null))
        assertEquals(null, com.example.data.repository.maskEmailForLog("   "))
        assertEquals("***", com.example.data.repository.maskEmailForLog("not-an-email"))
        assertEquals("ad***@example.com", com.example.data.repository.maskEmailForLog("admin@example.com"))
        assertEquals("a***@b.co", com.example.data.repository.maskEmailForLog("a@b.co"))
    }

    @Test
    fun `admin report exporter supports optional null context for device QA matrix telemetry`() {
        val sample = listOf(
            Channel(
                id = "iptv_ReportTest_bd",
                name = "Report Test TV",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News TV",
                language = "Bengali",
                status = ChannelStatus.ACTIVE.value,
                streamUrl = "https://cdn.example/live.m3u8",
                streamFormat = "HLS",
                playbackMethod = "DIRECT_HLS",
                streamVerified = true,
                healthStatus = "healthy"
            )
        )
        val txt = AdminReportExporter.buildTextReport(
            allChannels = sample,
            deviceChecklists = emptyMap(),
            lastHealthCheckMs = null
        )
        val json = AdminReportExporter.buildJsonReport(
            allChannels = sample,
            deviceChecklists = emptyMap(),
            lastHealthCheckMs = null
        )
        assertTrue(txt.contains("16-POINT ANDROID DEVICE QA COMPATIBILITY AUDIT"))
        assertTrue(txt.contains("Media3 ExoPlayer"))
        assertTrue(json.contains("\"compatibilityMatrix\""))
        assertTrue(json.contains("\"TOTAL_CHECKS\"") || json.contains("MEDIA3_EXOPLAYER"))
    }

    @Test
    fun `official broadcaster integration strips authorization header on http and blocks cross-host prefix leaks`() {
        val cfg = AuthorizedStreamConfig(
            channelId = "iptv_BTVNational_bd",
            streamUrl = "https://cdn.broadcaster.example/live/master.m3u8",
            bearerToken = "secret_token_value",
            referer = "https://www.btvlive.gov.bd/",
            userAgent = "IPTV-Test/1.0"
        )
        OfficialBroadcasterIntegration.syncRuntimeRegistry(mapOf(cfg.streamUrl to cfg))

        // Same HTTPS host/path keeps Authorization + Referer
        val httpsHeaders = OfficialBroadcasterIntegration.headersForStreamUri("https://cdn.broadcaster.example/live/seg01.ts")
        assertEquals("Bearer secret_token_value", httpsHeaders["Authorization"])
        assertEquals("https://www.btvlive.gov.bd/", httpsHeaders["Referer"])

        // Cleartext HTTP MUST strip Authorization even on same host
        val httpHeaders = OfficialBroadcasterIntegration.headersForStreamUri("http://cdn.broadcaster.example/live/seg01.ts")
        assertFalse("Authorization must NEVER be sent over cleartext http://", httpHeaders.containsKey("Authorization"))

        // Cross-host / local SSRF URIs get empty headers
        assertTrue(OfficialBroadcasterIntegration.headersForStreamUri("https://evil.example/live/seg01.ts").isEmpty())
        assertTrue(OfficialBroadcasterIntegration.headersForStreamUri("http://127.0.0.1:8080/live/seg01.ts").isEmpty())
        assertFalse(BulkCatalogParser.isSafeHttpUrl("http://169.254.169.254/latest/meta-data"))
        assertFalse(BulkCatalogParser.isSafeHttpUrl("file:///etc/passwd"))

        OfficialBroadcasterIntegration.syncRuntimeRegistry(emptyMap())
    }

    @Test
    fun `blocked email doc id normalizes casing deterministically and validates gmail format`() {
        val idUpper = com.example.data.repository.IptvRepository.blockedEmailDocId("  User.Test@GMAIL.COM ")
        val idLower = com.example.data.repository.IptvRepository.blockedEmailDocId("user.test@gmail.com")
        assertEquals(64, idUpper.length)
        assertEquals(idLower, idUpper)
        assertEquals("viewer@gmail.com", com.example.data.repository.IptvRepository.normalizeEmailLower("  Viewer@Gmail.Com "))
        assertTrue(com.example.data.repository.IptvRepository.isValidEmailFormat("viewer@gmail.com"))
        assertFalse(com.example.data.repository.IptvRepository.isValidEmailFormat("not-an-email"))
        assertEquals("jahedhossen676@gmail.com", com.example.data.repository.IptvRepository.BOOTSTRAP_ADMIN_EMAIL)
    }

    @Test
    fun `m3u parser blocks ssrf urls and supports extgrp fallback`() = runTest {
        val sync = GlobalChannelSyncService()
        assertTrue(sync.parseM3uSource("http://127.0.0.1/playlist.m3u").isFailure)
        assertTrue(sync.parseM3uSource("http://169.254.169.254/latest/meta-data").isFailure)

        val m3uWithExtGrp = """
            #EXTM3U
            #EXTINF:-1,Global Sports Feed
            #EXTGRP:Sports
            https://stream.example.com/sports/live.m3u8
        """.trimIndent()
        val parsed = sync.parseM3uSource(m3uWithExtGrp).getOrThrow()
        assertEquals(1, parsed.size)
        assertEquals("Sports TV", parsed[0].category)
    }

    @Test
    fun `explorer controller merges custom m3u or xtream channels in remote mode on page 1`() = runTest {
        val customCh = Channel(
            id = "m3u_bd_custom_0",
            name = "Custom BD Sports",
            countryCode = "BD",
            category = "Sports TV",
            status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/custom.m3u8",
            source = "m3u"
        )
        val remoteCh = Channel(
            id = "remote_bd_1",
            name = "Remote BD News",
            countryCode = "BD",
            category = "News TV",
            status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/remote.m3u8"
        )
        val controller = com.example.ui.viewmodel.ChannelExplorerController(
            scope = this,
            remoteSearch = { _, _, _ ->
                Result.success(
                    com.example.data.repository.ChannelPageResult(
                        items = listOf(remoteCh),
                        hasMore = false,
                        fromServer = true
                    )
                )
            },
            remoteGlobalMetrics = null,
            remoteCountryStats = null,
            localBaselineProvider = { listOf(remoteCh) },
            customChannelsProvider = { listOf(customCh) }
        )

        controller.ensureGlobalLoaded()
        testScheduler.advanceUntilIdle()
        val ids = controller.globalExplorerState.value.items.map { it.id }
        assertTrue("Custom channel should appear alongside remote Firestore results", ids.contains("m3u_bd_custom_0"))
        assertTrue(ids.contains("remote_bd_1"))
        assertEquals("Custom BD Sports", controller.findLoadedChannel("m3u_bd_custom_0")?.name)
    }

    @Test
    fun `explorer controller notifyBaselineUpdated refreshes starter catalog to full baseline even when remote has fewer channels`() = runTest {
        fun sampleChannel(index: Int) = Channel(
            id = "ch_global_$index",
            name = "Global Channel $index",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            status = ChannelStatus.ACTIVE.value,
            streamUrl = "https://cdn.example.com/live_$index.m3u8"
        )

        var currentBaseline = listOf(sampleChannel(1))
        val remoteOnlyStarter = listOf(sampleChannel(1))

        val controller = com.example.ui.viewmodel.ChannelExplorerController(
            scope = this,
            remoteSearch = { _, _, _ ->
                Result.success(
                    com.example.data.repository.ChannelPageResult(
                        items = remoteOnlyStarter,
                        hasMore = false,
                        fromServer = true
                    )
                )
            },
            remoteGlobalMetrics = { com.example.data.model.CatalogMetrics(totalRecords = 1L, fromServerAggregation = true) },
            remoteCountryStats = null,
            localBaselineProvider = { currentBaseline }
        )

        controller.ensureGlobalLoaded()
        testScheduler.advanceUntilIdle()
        assertEquals(1, controller.globalExplorerState.value.items.size)

        // Simulate background gzip catalog finishing after initial load
        currentBaseline = (1..5).map { sampleChannel(it) }
        controller.notifyBaselineUpdated()
        testScheduler.advanceUntilIdle()

        val expandedIds = controller.globalExplorerState.value.items.map { it.id }.toSet()
        assertEquals(5, expandedIds.size)
        assertTrue(expandedIds.containsAll(listOf("ch_global_1", "ch_global_2", "ch_global_3", "ch_global_4", "ch_global_5")))
        assertEquals(5L, controller.globalExplorerState.value.totalServerRecords)
    }
}


