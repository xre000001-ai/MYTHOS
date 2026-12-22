package app.mythos.core.sources

import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MythosCollectionAddonSource
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.TmdbCollectionFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NuvioCollectionCodecTest {

    @Test
    fun parsesExactNuvioMobileEnhancedJsonIncludingDiscoverWithoutIdAndFiltersAndAddonGenre() {
        val sample = """
            [
              {
                "id": "streaming-1",
                "title": "Streaming & Studios",
                "backdropImageUrl": "https://image.tmdb.org/t/p/w1280/bg.jpg",
                "pinToTop": true,
                "viewMode": "TABBED_GRID",
                "showAllTab": true,
                "folders": [
                  {
                    "id": "f1",
                    "title": "Action Sci-Fi",
                    "tileShape": "landscape",
                    "hideTitle": true,
                    "coverEmoji": "🚀",
                    "coverImageUrl": "https://example.com/cover.jpg",
                    "focusGifUrl": "https://example.com/focus.gif",
                    "focusGifEnabled": true,
                    "sources": [
                      {
                        "provider": "addon",
                        "addonId": "com.linvo.cinemeta",
                        "type": "movie",
                        "catalogId": "top",
                        "genre": "Action"
                      },
                      {
                        "provider": "tmdb",
                        "tmdbSourceType": "DISCOVER",
                        "title": "High Rated Sci-Fi",
                        "mediaType": "movie",
                        "sortBy": "vote_average.desc",
                        "filters": {
                          "withGenres": "878,28",
                          "voteAverageGte": 7.5,
                          "voteCountGte": 500,
                          "year": 2024,
                          "withWatchProviders": "8",
                          "watchRegion": "US"
                        }
                      },
                      {
                        "provider": "tmdb",
                        "tmdbSourceType": "LIST",
                        "title": "Oscar Picks",
                        "tmdbId": 8504994
                      },
                      {
                        "provider": "trakt",
                        "traktListId": 12345
                      }
                    ]
                  }
                ]
              },
              {
                "id": "follow-2",
                "title": "Follow Layout Col",
                "viewMode": "FOLLOW_LAYOUT",
                "folders": [
                  {
                    "id": "f2",
                    "title": "Pixar",
                    "tileShape": "square",
                    "catalogSources": [
                      {
                        "addonId": "org.stremio.example",
                        "type": "series",
                        "catalogId": "popular,extra",
                        "genre": "Animation"
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val result = NuvioCollectionCodec.parseWithStats(sample).getOrThrow()
        assertEquals(2, result.collections.size)
        assertEquals(1, result.skippedTraktCount)
        assertEquals(2, result.folderCount)
        assertEquals(4, result.sourceCount)

        val first = result.collections[0]
        assertEquals("Streaming & Studios", first.name)
        assertTrue(first.pinAboveCatalogs)
        assertEquals(CollectionViewMode.TABS, first.viewMode)
        assertEquals("https://image.tmdb.org/t/p/w1280/bg.jpg", first.backdropImageUrl)

        val f1 = first.folders.single()
        assertEquals(CollectionTileShape.WIDE, f1.tileShape)
        assertTrue(f1.hideTitle)
        assertEquals(1, f1.addonSources.size)
        assertEquals("Action", f1.addonSources[0].genre)
        assertEquals(2, f1.tmdbSources.size)

        val discover = f1.tmdbSources[0]
        assertEquals(CollectionTmdbSourceType.CUSTOM, discover.type)
        assertEquals("movie", discover.mediaType)
        assertEquals("vote_average.desc", discover.sortBy)
        assertEquals("878,28", discover.filters?.withGenres)
        assertEquals(7.5, discover.filters?.voteAverageGte ?: 0.0, 0.001)
        assertEquals(500, discover.filters?.voteCountGte)
        assertEquals(2024, discover.filters?.year)

        val second = result.collections[1]
        assertEquals(CollectionViewMode.FOLLOW_LAYOUT, second.viewMode)
        assertEquals(CollectionTileShape.SQUARE, second.folders.single().tileShape)
        assertEquals("Animation", second.folders.single().addonSources.single().genre)

        // Round-trip export -> re-parse must preserve every key field
        val exported = NuvioCollectionCodec.exportToNuvioJson(result.collections, pretty = false)
        assertTrue(exported.contains("\"pinToTop\":true"))
        assertTrue(exported.contains("\"TABBED_GRID\""))
        assertTrue(exported.contains("\"FOLLOW_LAYOUT\""))
        assertTrue(exported.contains("\"DISCOVER\""))
        assertTrue(exported.contains("\"landscape\""))
        val reparsed = NuvioCollectionCodec.parse(exported).getOrThrow()
        assertEquals(2, reparsed.size)
        assertEquals("878,28", reparsed[0].folders[0].tmdbSources[0].filters?.withGenres)
        assertEquals("Action", reparsed[0].folders[0].addonSources[0].genre)
    }

    @Test
    fun parsesWrappedAndLegacyMythosJson() {
        val wrapped = """
            {"collections":[{"id":"c1","name":"Legacy","pinAboveCatalogs":true,"viewMode":"ROWS","folders":[{"id":"f1","name":"Movies","catalogKeys":["a1::movie::top"],"tmdbSources":[{"id":"t1","type":"PUBLIC_LIST","value":"https://www.themoviedb.org/list/98765-test"}]}]}]}
        """.trimIndent()
        val parsed = NuvioCollectionCodec.parse(wrapped).getOrThrow()
        assertEquals(1, parsed.size)
        assertTrue(parsed[0].pinAboveCatalogs)
        assertEquals(CollectionViewMode.ROWS, parsed[0].viewMode)
        assertEquals("a1", parsed[0].folders[0].resolvedAddonSources()[0].addonId)
        assertEquals("top", parsed[0].folders[0].resolvedAddonSources()[0].catalogId)
    }

    @Test
    fun parseTmdbIdSupportsRawIdsAndUrls() {
        assertEquals(8504994, NuvioCollectionCodec.parseTmdbId("8504994"))
        assertEquals(420, NuvioCollectionCodec.parseTmdbId("https://www.themoviedb.org/company/420-marvel-studios"))
        assertEquals(213, NuvioCollectionCodec.parseTmdbId("https://www.themoviedb.org/network/213-netflix"))
        assertEquals(10, NuvioCollectionCodec.parseTmdbId("https://www.themoviedb.org/collection/10-star-wars-collection"))
        assertEquals(525, NuvioCollectionCodec.parseTmdbId("https://www.themoviedb.org/person/525-christopher-nolan"))
        assertEquals(777, NuvioCollectionCodec.parseTmdbId("https://example.com/list?id=777"))
        assertNull(NuvioCollectionCodec.parseTmdbId("not-an-id"))
    }

    @Test
    fun matchCatalogRefPrefersManifestIdOverInstanceId() {
        val refs = listOf(
            CatalogRef(
                key = "inst_hash_2::movie::top",
                addonId = "inst_hash_2",
                addonName = "Cinemeta",
                catalogId = "top",
                type = "movie",
                originalName = "Popular",
                manifestId = "com.linvo.cinemeta",
            ),
            CatalogRef(
                key = "inst_other::series::popular",
                addonId = "inst_other",
                addonName = "Other",
                catalogId = "popular",
                type = "series",
                originalName = "Popular TV",
                manifestId = "org.other",
            ),
        )
        val matched = NuvioCollectionCodec.matchCatalogRef(
            MythosCollectionAddonSource("com.linvo.cinemeta", "movie", "top", genre = "Action"),
            refs,
        )
        assertNotNull(matched)
        assertEquals("inst_hash_2", matched?.addonId)

        val commaMatched = NuvioCollectionCodec.matchCatalogRef(
            MythosCollectionAddonSource("org.other", "series", "popular,foo"),
            refs,
        )
        assertEquals("inst_other", commaMatched?.addonId)
    }

    @Test
    fun buildDiscoverParamsMapsAllFiltersForMovieAndTv() {
        val src = MythosCollectionTmdbSource(
            id = "d1",
            type = CollectionTmdbSourceType.CUSTOM,
            mediaType = "tv",
            sortBy = "primary_release_date.desc",
            filters = TmdbCollectionFilters(
                withGenres = "10765",
                withoutGenres = "16",
                releaseDateGte = "2022-01-01",
                releaseDateLte = "2026-12-31",
                voteAverageGte = 7.0,
                voteAverageLte = 9.5,
                voteCountGte = 100,
                withOriginalLanguage = "en",
                withOriginCountry = "US",
                withKeywords = "9951",
                withoutKeywords = "123",
                withCompanies = "420",
                withoutCompanies = "99",
                withNetworks = "213",
                year = 2024,
                watchRegion = "GB",
                withWatchProviders = "8",
                withoutWatchProviders = "337",
            ),
        )
        val params = NuvioCollectionCodec.buildDiscoverParams(src, "tv", "en-US", page = 2)
        assertEquals("2", params["page"])
        assertEquals("first_air_date.desc", params["sort_by"])
        assertEquals("10765", params["with_genres"])
        assertEquals("16", params["without_genres"])
        assertEquals("2022-01-01", params["first_air_date.gte"])
        assertEquals("2026-12-31", params["first_air_date.lte"])
        assertEquals("2024", params["first_air_date_year"])
        assertEquals("GB", params["watch_region"])
        assertEquals("8", params["with_watch_providers"])
        assertEquals("337", params["without_watch_providers"])
        assertEquals("flatrate|free|ads|rent|buy", params["with_watch_monetization_types"])
        assertEquals("213", params["with_networks"])
        assertEquals("420", params["with_companies"])
    }

    @Test
    fun tmdbPresetsMatchAllElevenOfficialNuvioEntries() {
        val presets = NuvioCollectionCodec.tmdbPresets()
        assertEquals(11, presets.size)
        assertTrue(presets.any { it.label == "Netflix" && it.source.value == "213" })
        assertTrue(presets.any { it.label == "Marvel Studios" && it.source.value == "420" })
        val starter = NuvioCollectionCodec.buildStarterPresetCollection()
        assertEquals(11, starter.folders.size)
        assertTrue(starter.pinAboveCatalogs)
    }

    @Test
    fun rejectsEmptyOrInvalidJson() {
        assertTrue(NuvioCollectionCodec.parse("").isFailure)
        assertTrue(NuvioCollectionCodec.parse("{not valid").isFailure)
        assertTrue(NuvioCollectionCodec.parse("[]").isFailure)
    }
}
