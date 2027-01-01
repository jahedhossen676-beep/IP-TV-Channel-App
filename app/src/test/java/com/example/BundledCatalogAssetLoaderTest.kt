package com.example

import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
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
        assertTrue("Expected >= 9,000 cleaned live channels, got ${loaded.size}", loaded.size >= 9_000)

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
            loaded.all { !it.streamVerified && it.healthStatus == "unknown" && it.isLivePlayable }
        )

        val movieMatches = loaded.count { ch ->
            val cat = ch.category.lowercase()
            val name = ch.name.lowercase()
            cat.contains("movie") || cat.contains("cinema") || cat.contains("film") ||
                name.contains("movie") || name.contains("cinema") || name.contains("film") ||
                name.contains("bollywood") || name.contains("hollywood") || name.contains("flix")
        }
        val strictSeriesMatches = loaded.count { ch ->
            val cat = ch.category.lowercase()
            val name = ch.name.lowercase()
            cat.contains("drama") || cat.contains("series") || cat.contains("soap") ||
                cat.contains("telenovela") || name.contains("drama") || name.contains("series") ||
                name.contains("novel") || name.contains("theater") || name.contains("theatre") ||
                name.contains("tv show")
        }
        val cartoonMatches = loaded.count { ch ->
            val cat = ch.category.lowercase()
            val name = ch.name.lowercase()
            cat.contains("cartoon") || cat.contains("kids") || cat.contains("animation") ||
                cat.contains("anime") || name.contains("cartoon") || name.contains("kids") ||
                name.contains("anime") || name.contains("toons") || name.contains("toon") ||
                name.contains("junior") || name.contains("disney") || name.contains("nick") ||
                name.contains("pogo") || name.contains("duronto")
        }
        val sportsMatches = loaded.count { it.category == "Sports TV" }

        assertTrue("Expected >= 500 Movie matches, got $movieMatches", movieMatches >= 500)
        assertTrue("Expected >= 250 strict Drama/Series matches, got $strictSeriesMatches", strictSeriesMatches >= 250)
        assertTrue("Expected >= 400 Cartoon/Kids matches, got $cartoonMatches", cartoonMatches >= 400)
        assertTrue("Expected >= 340 Sports TV channels, got $sportsMatches", sportsMatches >= 340)

        val merged = BundledCatalogAssetLoader.mergePreferringExisting(CatalogSeeder.starterAllDirectoryChannels, loaded)
        assertTrue("Merged catalog should exceed 9,000 live channels, got ${merged.size}", merged.size >= 9_000)
        val somoy = merged.firstOrNull { it.id == "iptv_SomoyNewsTV_bd" }
        assertTrue("Curated verified BD baseline must be preserved", somoy != null && somoy.isLivePlayable)

        val capped = BundledCatalogAssetLoader.prioritizeForCap(loaded, 4500)
        assertEquals(4500, capped.size)
        assertTrue("Capped set must preserve Movie TV channels", capped.any { it.category == "Movie TV" })
        assertTrue("Capped set must preserve Drama TV channels", capped.any { it.category == "Drama TV" })
        assertTrue("Capped set must preserve BD channels", capped.any { it.countryCode == "BD" })
    }
}
