package com.example

import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaFilter
import com.example.data.network.InternetArchiveVodService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class InternetArchiveVodIntegrationTest {

    @Test
    fun parseSearchResponseJson_filtersUnsafeAndMapsResolvableItems() {
        val sampleJson = """
            {
              "response": {
                "numFound": 42,
                "docs": [
                  {
                    "identifier": "his_girl_friday",
                    "title": "His Girl Friday",
                    "description": "<b>Classic</b> screwball comedy film in the public domain.",
                    "year": "1940",
                    "language": "eng",
                    "subject": ["Comedy", "Romance", "Feature Film"],
                    "creator": "Howard Hawks",
                    "downloads": 185000,
                    "avg_rating": 4.4
                  },
                  {
                    "identifier": "sex_madness_bad",
                    "title": "Sex Madness",
                    "description": "Exploitation drama",
                    "year": "1938",
                    "subject": ["Adult", "Sex"]
                  },
                  {
                    "identifier": "random_lecture_1",
                    "title": "Friday Khutbah",
                    "description": "Weekly sermon",
                    "year": "2020",
                    "subject": ["sermon"]
                  }
                ]
              }
            }
        """.trimIndent()

        val result = InternetArchiveVodService.parseSearchResponseJson(
            json = sampleJson,
            contentType = EntertainmentContentType.MOVIE,
            page = 1,
            rows = 20
        )

        assertEquals(42, result.totalResults)
        assertEquals(3, result.totalPages)
        assertTrue(result.hasMorePages)
        assertEquals(1, result.items.size)

        val movie = result.items.first()
        assertEquals("ia_his_girl_friday", movie.id)
        assertEquals("His Girl Friday", movie.displayTitle)
        assertEquals(1940, movie.releaseYear)
        assertEquals("English", movie.language)
        assertEquals("Comedy", movie.genre)
        assertTrue(movie.posterUrl.startsWith("https://archive.org/services/img/his_girl_friday"))
        assertTrue(EntertainmentDomainHelpers.isResolvablePublicArchiveItem(movie))
        assertEquals(ContentAvailabilityStatus.AVAILABLE, EntertainmentDomainHelpers.computeAvailability(movie))
        assertFalse(movie.description.contains("<b>"))
    }

    @Test
    fun parseMetadataFilesToPlayable_standaloneMovieSelectsBestMp4AndBackup() {
        val sampleMeta = """
            {
              "metadata": {
                "title": "His Girl Friday",
                "description": "Newspaper comedy classic.",
                "date": "1940-01-11",
                "language": "eng",
                "subject": ["Comedy"]
              },
              "files": [
                {"name": "his_girl_friday.mp4", "format": "h.264", "size": "575000000", "length": "5504.57"},
                {"name": "his_girl_friday_512kb.mp4", "format": "512Kb MPEG4", "size": "401000000", "length": "5504.52"},
                {"name": "his_girl_friday_thumb.mp4", "format": "h.264", "size": "9000000"},
                {"name": "poster.jpg", "format": "JPEG", "size": "120000"}
              ]
            }
        """.trimIndent()

        val detail = InternetArchiveVodService.parseMetadataFilesToPlayable(
            identifier = "his_girl_friday",
            json = sampleMeta,
            contentType = EntertainmentContentType.MOVIE
        )

        val item = detail.item
        assertNotNull(item)
        assertEquals("standalone", item!!.mediaForm)
        assertEquals("https://archive.org/download/his_girl_friday/his_girl_friday.mp4", item.authorizedPlaybackSource)
        assertEquals(listOf("https://archive.org/download/his_girl_friday/his_girl_friday_512kb.mp4"), item.backupPlaybackSources)
        assertEquals(91, item.durationMinutes)
        assertTrue(detail.episodes.isEmpty())
        assertTrue(EntertainmentDomainHelpers.isPlayableMedia(item))
    }

    @Test
    fun parseMetadataFilesToPlayable_multiFileSeriesCreatesEpisodesWithEncodedUrls() {
        val sampleMeta = """
            {
              "metadata": {
                "title": "Classic Cartoon Anthology",
                "year": "1952",
                "subject": ["Animation", "Cartoon"]
              },
              "files": [
                {"name": "Episode 02 - Cat Chase.mp4", "format": "h.264", "size": "45000000", "length": "420"},
                {"name": "Episode 01 - Mouse Trap.mp4", "format": "h.264", "size": "48000000", "length": "390"},
                {"name": "Episode 01 - Mouse Trap_512kb.mp4", "format": "512Kb MPEG4", "size": "22000000", "length": "390"},
                {"name": "tiny_sample.mp4", "format": "h.264", "size": "100000", "length": "10"}
              ]
            }
        """.trimIndent()

        val detail = InternetArchiveVodService.parseMetadataFilesToPlayable(
            identifier = "classic_cartoons_pack",
            json = sampleMeta,
            contentType = EntertainmentContentType.SERIES
        )

        val item = detail.item
        assertNotNull(item)
        assertEquals("episodic", item!!.mediaForm)
        assertEquals(1, detail.seasons.size)
        assertEquals(2, detail.episodes.size)
        assertEquals(2, item.episodesCount)

        val ep1 = detail.episodes[0]
        val ep2 = detail.episodes[1]
        assertEquals(1, ep1.episodeNumber)
        assertEquals(2, ep2.episodeNumber)
        assertEquals(
            "https://archive.org/download/classic_cartoons_pack/Episode%2001%20-%20Mouse%20Trap.mp4",
            ep1.playbackUrl
        )
        assertEquals(1, ep1.backupPlaybackSources.size)
        assertEquals(
            "https://archive.org/download/classic_cartoons_pack/Episode%2002%20-%20Cat%20Chase.mp4",
            ep2.playbackUrl
        )
        assertTrue(EntertainmentDomainHelpers.isPlayableEpisode(ep1))
        assertTrue(EntertainmentDomainHelpers.isPlayableEpisode(ep2))
    }

    @Test
    fun parseMetadataFilesToPlayable_noVideoFilesReportsSourceMissingHonestly() {
        val sampleMeta = """
            {
              "metadata": {"title": "Poster Only Archive"},
              "files": [{"name": "cover.jpg", "format": "JPEG", "size": "50000"}]
            }
        """.trimIndent()

        val detail = InternetArchiveVodService.parseMetadataFilesToPlayable(
            identifier = "poster_only",
            json = sampleMeta,
            contentType = EntertainmentContentType.MOVIE
        )

        assertNotNull(detail.item)
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(detail.item!!))
        assertNotNull(detail.errorMessage)
    }

    @Test
    fun computeAvailability_keepsTmdbMetadataOnlyHonestWhileAllowingArchive() {
        val tmdbItem = EntertainmentMediaItem(
            id = "tmdb_movie_550",
            displayTitle = "Fight Club",
            contentType = "movie",
            providerId = "tmdb_metadata_only",
            authorizedPlaybackSource = "",
            trailerUrl = "https://www.youtube.com/watch?v=SUXWAEX2jlg",
            availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
        )
        val archiveItem = EntertainmentMediaItem(
            id = "ia_charade_1963",
            displayTitle = "Charade",
            contentType = "movie",
            providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val localPlayable = EntertainmentMediaItem(
            id = "local_bbb",
            displayTitle = "Big Buck Bunny",
            contentType = "cartoon",
            authorizedPlaybackSource = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )

        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(tmdbItem))
        assertEquals(ContentAvailabilityStatus.AVAILABLE, EntertainmentDomainHelpers.computeAvailability(archiveItem))

        val playableFiltered = EntertainmentDomainHelpers.applyClientFilter(
            listOf(tmdbItem, archiveItem, localPlayable),
            MediaFilter(playableOnly = true)
        )
        assertEquals(setOf("ia_charade_1963", "local_bbb"), playableFiltered.map { it.id }.toSet())
    }

    @Test
    fun buildArchiveQuery_enforcesPublicLicenseAndFamilySafetyExclusions() {
        val movieQuery = InternetArchiveVodService.buildArchiveQuery(
            EntertainmentContentType.MOVIE,
            MediaFilter(searchQuery = "charade")
        )
        assertTrue(movieQuery.contains("collection:feature_films"))
        assertTrue(movieQuery.contains("publicdomain"))
        assertTrue(movieQuery.contains("creativecommons"))
        assertTrue(movieQuery.contains("-title:sex"))
        assertTrue(movieQuery.contains("\"charade\""))

        val cartoonQuery = InternetArchiveVodService.buildArchiveQuery(
            EntertainmentContentType.CARTOON,
            MediaFilter()
        )
        assertTrue(cartoonQuery.contains("collection:animationandcartoons"))
    }
}
