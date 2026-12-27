package com.example

import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.ui.screens.media.MediaHubFilter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledCatalogAssetLoaderTest {

    private fun openAssetFile(): File {
        val direct = File("src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}")
        if (direct.exists()) return direct
        val fromRoot = File("app/src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}")
        require(fromRoot.exists()) { "Missing asset: ${BundledCatalogAssetLoader.ASSET_FILE_NAME}" }
        return fromRoot
    }

    @Test
    fun `bundled global asset decompresses cleanly with real worldwide live channels`() {
        val asset = openAssetFile()
        val loaded = asset.inputStream().use { BundledCatalogAssetLoader.parseGzipTsv(it) }
        assertTrue("Expected > 10,000 real live channels, got ${loaded.size}", loaded.size >= 10_000)

        val uniqueIds = loaded.map { it.id }.toSet()
        assertEquals("Channel IDs must be unique", loaded.size, uniqueIds.size)
        assertFalse("Forbidden alias must be excluded", "iptv_BTVChittagong_bd" in uniqueIds)
        assertTrue("UK must be normalized to GB", loaded.none { it.countryCode == "UK" })
        assertTrue("GB channels must exist", loaded.any { it.countryCode == "GB" })
        assertTrue(
            "Every bundled channel must have a real http(s) URL",
            loaded.all { it.streamUrl.startsWith("http://") || it.streamUrl.startsWith("https://") }
        )
        assertTrue(
            "Untested directory entries must not be falsely flagged verified",
            loaded.all { !it.streamVerified && it.healthStatus == "unknown" }
        )

        val movieMatches = loaded.count { MediaHubFilter.matchesMovieChannel(it) }
        val strictSeriesMatches = loaded.count { MediaHubFilter.matchesSeriesChannel(it, includeEntertainment = false) }
        val cartoonMatches = loaded.count { MediaHubFilter.matchesCartoonChannel(it) }
        val sportsMatches = loaded.count { it.category == "Sports TV" }

        assertTrue("Expected >= 600 Movie matches, got $movieMatches", movieMatches >= 600)
        assertTrue("Expected >= 300 strict Drama/Series matches, got $strictSeriesMatches", strictSeriesMatches >= 300)
        assertTrue("Expected >= 450 Cartoon/Kids matches, got $cartoonMatches", cartoonMatches >= 450)
        assertTrue("Expected >= 400 Sports TV channels, got $sportsMatches", sportsMatches >= 400)

        val merged = BundledCatalogAssetLoader.mergePreferringExisting(CatalogSeeder.starterAllDirectoryChannels, loaded)
        assertTrue("Merged catalog should exceed 10,000 channels, got ${merged.size}", merged.size >= 10_000)
        val btv = merged.firstOrNull { it.id == "iptv_BTVNational_bd" }
        assertTrue("Curated verified BD baseline must be preserved", btv != null)

        val capped = BundledCatalogAssetLoader.prioritizeForCap(loaded, 4500)
        assertEquals(4500, capped.size)
        assertTrue("Capped set must preserve Movie TV channels", capped.any { it.category == "Movie TV" })
        assertTrue("Capped set must preserve Drama TV channels", capped.any { it.category == "Drama TV" })
        assertTrue("Capped set must preserve BD channels", capped.any { it.countryCode == "BD" })
    }
}
