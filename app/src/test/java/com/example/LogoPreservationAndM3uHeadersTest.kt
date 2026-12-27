package com.example

import com.example.data.model.Channel
import com.example.data.network.BulkCatalogParser
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.IptvOrgLiveApi
import com.example.data.seed.BundledCatalogAssetLoader
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class LogoPreservationAndM3uHeadersTest {

    @Before
    fun setUp() {
        IptvOrgLiveApi.clearForTesting()
    }

    @After
    fun tearDown() {
        IptvOrgLiveApi.clearForTesting()
    }

    @Test
    fun mergePreservingExistingMetadata_neverOverwritesValidLogoOrFieldsWithBlank() {
        val existing = Channel(
            id = "iptv_DunyaTV_az",
            name = "Dunya TV",
            logoUrl = "https://dunyatv.az/logo.png",
            countryCode = "AZ",
            countryName = "Azerbaijan",
            countryFlag = "🇦🇿",
            category = "News TV",
            language = "Azerbaijani",
            networkType = "Public",
            description = "Original description",
            officialWebsite = "https://dunyatv.az",
            streamUrl = "https://example.com/live/dunya.m3u8"
        )
        val incomingBlank = existing.copy(
            name = "   ",
            logoUrl = "",
            countryCode = "",
            countryName = "",
            countryFlag = "",
            category = "",
            language = "",
            networkType = "",
            description = "",
            officialWebsite = "javascript:alert(1)"
        )

        val merged = BulkCatalogParser.mergePreservingExistingMetadata(existing, incomingBlank)
        assertEquals("Dunya TV", merged.name)
        assertEquals("https://dunyatv.az/logo.png", merged.logoUrl)
        assertEquals("AZ", merged.countryCode)
        assertEquals("Azerbaijan", merged.countryName)
        assertEquals("🇦🇿", merged.countryFlag)
        assertEquals("News TV", merged.category)
        assertEquals("Azerbaijani", merged.language)
        assertEquals("Public", merged.networkType)
        assertEquals("Original description", merged.description)
        assertEquals("https://dunyatv.az", merged.officialWebsite)
    }

    @Test
    fun mergePreferringExisting_backfillsMissingLogoFromBundledWithoutDuplicatesOrOverwrites() {
        val remoteMissingLogo = Channel(
            id = "iptv_AntennaTre_it",
            name = "Antenna Tre",
            logoUrl = "",
            countryCode = "IT",
            countryName = "Italy",
            category = "News TV",
            language = "",
            officialWebsite = "",
            streamUrl = "https://example.com/live/antennatre.m3u8",
            source = "firestore"
        )
        val remoteKeepingLogo = Channel(
            id = "iptv_KeepMe_us",
            name = "Keep Me TV",
            logoUrl = "https://custom.example.com/keep.png",
            countryCode = "US",
            countryName = "United States",
            category = "Entertainment TV",
            language = "English",
            streamUrl = "https://example.com/live/keepme.m3u8",
            source = "firestore"
        )
        val bundled = listOf(
            remoteMissingLogo.copy(
                logoUrl = "https://antennatre.medianordest.it/wp-content/uploads/2020/10/A3iPhoneIcon.png",
                language = "Italian",
                officialWebsite = "https://antennatre.medianordest.it",
                source = "iptv_org_bundled"
            ),
            remoteKeepingLogo.copy(
                logoUrl = "https://bundled.example.com/other.png",
                language = "Spanish",
                source = "iptv_org_bundled"
            )
        )

        val merged = BundledCatalogAssetLoader.mergePreferringExisting(
            existing = listOf(remoteMissingLogo, remoteKeepingLogo),
            bundled = bundled
        )
        assertEquals("Must not duplicate existing channels", 2, merged.size)

        val antenna = merged.first { it.id == "iptv_AntennaTre_it" }
        assertEquals(
            "https://antennatre.medianordest.it/wp-content/uploads/2020/10/A3iPhoneIcon.png",
            antenna.logoUrl
        )
        assertEquals("Italian", antenna.language)
        assertEquals("https://antennatre.medianordest.it", antenna.officialWebsite)
        assertEquals("firestore", antenna.source)

        val kept = merged.first { it.id == "iptv_KeepMe_us" }
        assertEquals("https://custom.example.com/keep.png", kept.logoUrl)
        assertEquals("English", kept.language)
    }

    @Test
    fun bundledCatalogAsset_preservesAll10402ChannelsAndIncludes28RestoredHttpsLogos() {
        val asset = File("src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}").takeIf { it.exists() }
            ?: File("app/src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}")
        assertTrue("Bundled catalog asset missing", asset.exists())

        val parsed = asset.inputStream().use { BundledCatalogAssetLoader.parseGzipTsv(it) }
        assertEquals("Total channel count must remain 10,402", 10_402, parsed.size)
        assertEquals("All channel IDs must remain unique", 10_402, parsed.map { it.id }.toSet().size)

        val withLogo = parsed.filter { it.logoUrl.startsWith("https://") }
        val httpOnlyLogo = parsed.filter { it.logoUrl.startsWith("http://") }
        assertEquals("Expected 10,298 verified HTTPS logos (10,270 original + 28 restored)", 10_298, withLogo.size)
        assertEquals("No insecure HTTP logo URLs expected", 0, httpOnlyLogo.size)

        val byId = parsed.associateBy { it.id }
        assertEquals("https://dunyatv.az/logo.png", byId["iptv_DunyaTV_az"]?.logoUrl)
        assertEquals(
            "https://antennatre.medianordest.it/wp-content/uploads/2020/10/A3iPhoneIcon.png",
            byId["iptv_AntennaTre_it"]?.logoUrl
        )
        assertEquals(
            "https://news1live.com/icons/icon-192.png",
            byId["iptv_News1_th"]?.logoUrl
        )
        // Parent-company/generic favicons must stay blank rather than misattributing logos
        assertEquals("", byId["iptv_cinebox_bg"]?.logoUrl)
        assertEquals("", byId["iptv_Totalmusic2000s_uk"]?.logoUrl)
    }

    @Test
    fun parseM3uSource_parsesAndRegistersExtVlcOptHeaders() = runBlocking {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://cdn.example.com/logo.png" tvg-country="BD" tvg-language="Bengali" group-title="News",Test Header News
            #EXTVLCOPT:http-referrer=https://broadcaster.example.com/live
            #EXTVLCOPT:http-user-agent=CustomPlayer/1.0
            https://stream.example.com/news/index.m3u8
        """.trimIndent()

        val result = GlobalChannelSyncService().parseM3uSource(m3u)
        assertTrue(result.isSuccess)
        val channels = result.getOrThrow()
        assertEquals(1, channels.size)
        assertEquals("Test Header News", channels.first().name)
        assertEquals("https://cdn.example.com/logo.png", channels.first().logoUrl)

        val headers = IptvOrgLiveApi.headersForUri("https://stream.example.com/news/index.m3u8")
        assertEquals("https://broadcaster.example.com/live", headers["Referer"])
        assertEquals("CustomPlayer/1.0", headers["User-Agent"])
    }
}
