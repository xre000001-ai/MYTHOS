package app.mythos.core.sources

import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.CollectionViewMode
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MythosCollectionAddonSource
import app.mythos.core.model.MythosCollectionFolder
import app.mythos.core.model.MythosCollectionSpec
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.NuvioCollectionCodec
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.TmdbCollectionFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun normalizesGifvAndDetectsAnimatedAndVideoArtwork() {
        assertEquals(
            "https://i.imgur.com/abc123.gif?v=1#top",
            NuvioCollectionCodec.normalizePlayableGifUrl("https://i.imgur.com/abc123.gifv?v=1#top"),
        )
        assertEquals(
            "https://media.giphy.com/media/xyz/giphy.gif",
            NuvioCollectionCodec.normalizePlayableGifUrl("https://media.giphy.com/media/xyz/giphy.gif"),
        )
        assertTrue(NuvioCollectionCodec.isVideoArtworkUrl("https://cdn.example.com/loop.mp4?token=1"))
        assertTrue(NuvioCollectionCodec.isVideoArtworkUrl("https://cdn.example.com/loop.webm"))
        assertTrue(NuvioCollectionCodec.isVideoArtworkUrl("https://cdn.example.com/stream.m3u8"))
        assertFalse(NuvioCollectionCodec.isVideoArtworkUrl("https://cdn.example.com/poster.gif"))

        assertTrue(NuvioCollectionCodec.isAnimatedArtworkUrl("https://i.imgur.com/x.gifv"))
        assertTrue(NuvioCollectionCodec.isAnimatedArtworkUrl("https://media.giphy.com/media/1/source.webp"))
        assertTrue(NuvioCollectionCodec.isAnimatedArtworkUrl("https://media.tenor.com/1/clip.webp"))
        assertTrue(NuvioCollectionCodec.isAnimatedArtworkUrl("https://example.com/anim.apng"))
        assertFalse(NuvioCollectionCodec.isAnimatedArtworkUrl("https://image.tmdb.org/t/p/w780/static.jpg"))
    }

    @Test
    fun resolvesFolderCardAndHeroMediaWithFallbacksAndLogos() {
        val col = MythosCollectionSpec(
            id = "col1",
            name = "Motion Hub",
            coverImageUrl = "https://example.com/col-static.jpg",
            coverGifUrl = "https://i.imgur.com/col.gifv",
            showGifWhenConfigured = true,
            backdropImageUrl = "https://example.com/col-bg.jpg",
        )
        val gifFolder = MythosCollectionFolder(
            id = "f-gif",
            name = "Animated",
            coverImageUrl = "https://example.com/f-static.jpg",
            focusGifUrl = "https://i.imgur.com/folder.gifv",
            focusGifEnabled = true,
            titleLogoUrl = "https://example.com/logo.png",
        )
        val cardMedia = NuvioCollectionCodec.resolveFolderCardMedia(col, gifFolder)
        assertEquals("https://i.imgur.com/folder.gif", cardMedia.imageUrl)
        assertEquals("https://example.com/f-static.jpg", cardMedia.fallbackUrl)
        assertTrue(cardMedia.isAnimated)
        assertNull(cardMedia.videoUrl)
        assertEquals("https://example.com/logo.png", cardMedia.titleLogoUrl)

        val videoFolder = gifFolder.copy(
            id = "f-vid",
            focusGifEnabled = false,
            heroVideoUrl = "https://cdn.example.com/marvel.mp4",
        )
        val colNoGif = col.copy(showGifWhenConfigured = false)
        val heroMedia = NuvioCollectionCodec.resolveFolderHeroMedia(colNoGif, videoFolder)
        assertEquals("https://cdn.example.com/marvel.mp4", heroMedia.videoUrl)
        assertEquals("https://example.com/f-static.jpg", heroMedia.imageUrl)
        assertFalse(heroMedia.isAnimated)
    }

    @Test
    fun resolvesCustomPosterTemplatesForRpdbAndGenericPlaceholders() {
        val rpdbTemplate = "https://api.ratingposterdb.com/KEY/imdb/poster-default/{id}.jpg"
        assertEquals(
            "https://api.ratingposterdb.com/KEY/imdb/poster-default/tt0133093.jpg",
            NuvioCollectionCodec.resolveCustomPosterUrl(rpdbTemplate, "tt0133093", kind = MediaKind.MOVIE),
        )
        assertEquals(
            "https://api.ratingposterdb.com/KEY/imdb/poster-default/movie-603.jpg",
            NuvioCollectionCodec.resolveCustomPosterUrl(rpdbTemplate, "tmdb:603", kind = MediaKind.MOVIE),
        )
        val generic = "https://posters.example.com/{type}/{shape}/{imdb_id}.jpg"
        assertEquals(
            "https://posters.example.com/series/landscape/tt0944947.jpg",
            NuvioCollectionCodec.resolveCustomPosterUrl(generic, "tt0944947", kind = MediaKind.SERIES, isLandscape = true),
        )
        assertNull(
            NuvioCollectionCodec.resolveCustomPosterUrl(generic, "tmdb:1399", kind = MediaKind.SERIES, isLandscape = true),
        )
        assertEquals(
            "https://posters.example.com/movie/square/tt0133093.jpg",
            NuvioCollectionCodec.resolveCustomPosterUrl("https://posters.example.com/{type}/{shape}/{id}.jpg", "tt0133093", isSquare = true),
        )
    }

    @Test
    fun exportsAndReparsesHeroVideoAndCollectionArtworkFields() {
        val col = MythosCollectionSpec(
            id = "c-art",
            name = "Art Pack",
            coverImageUrl = "https://example.com/cover.jpg",
            coverGifUrl = "https://i.imgur.com/cover.gif",
            showGifWhenConfigured = true,
            backdropImageUrl = "https://example.com/bg.jpg",
            folders = listOf(
                MythosCollectionFolder(
                    id = "f-art",
                    name = "Sci-Fi",
                    coverImageUrl = "https://example.com/f.jpg",
                    focusGifUrl = "https://i.imgur.com/f.gif",
                    focusGifEnabled = true,
                    heroBackdropUrl = "https://example.com/hb.jpg",
                    heroVideoUrl = "https://cdn.example.com/hero.mp4",
                    titleLogoUrl = "https://example.com/logo.png",
                ),
            ),
        )
        val json = NuvioCollectionCodec.exportToNuvioJson(listOf(col), pretty = false)
        assertTrue(json.contains("\"coverGifUrl\":\"https://i.imgur.com/cover.gif\""))
        assertTrue(json.contains("\"showGifWhenConfigured\":true"))
        assertTrue(json.contains("\"heroVideoUrl\":\"https://cdn.example.com/hero.mp4\""))
        val reparsed = NuvioCollectionCodec.parse(json).getOrThrow().single()
        assertEquals("https://example.com/cover.jpg", reparsed.coverImageUrl)
        assertEquals("https://i.imgur.com/cover.gif", reparsed.coverGifUrl)
        assertTrue(reparsed.showGifWhenConfigured)
        assertEquals("https://cdn.example.com/hero.mp4", reparsed.folders.single().heroVideoUrl)
        assertEquals("https://example.com/logo.png", reparsed.folders.single().titleLogoUrl)
    }

    @Test
    fun effectivePosterShapeRespectsModeAndLegacyFlags() {
        assertEquals(CollectionTileShape.POSTER, NuvioExtendedSettings().effectivePosterShape(false))
        assertEquals(CollectionTileShape.WIDE, NuvioExtendedSettings().effectivePosterShape(true))
        assertEquals(CollectionTileShape.WIDE, NuvioExtendedSettings(posterLandscapeEnabled = true).effectivePosterShape(false))
        assertEquals(CollectionTileShape.SQUARE, NuvioExtendedSettings(posterShapeMode = CollectionTileShape.SQUARE, posterLandscapeEnabled = true).effectivePosterShape(true))
        assertEquals(CollectionTileShape.WIDE, NuvioExtendedSettings(posterShapeMode = CollectionTileShape.WIDE).effectivePosterShape(false))
    }

    @Test
    fun parsesExactUserNuvioStreamingServicesJsonWithNullFieldsAndFocusGlow() {
        val userJson = """
            [{"id":"2a1b7571-cc17-4880-9f60-bc25d2ad10c3","title":"Streaming Services","folders":[{"id":"0a977e0e-6e76-4b6d-a880-d505e7014f92","title":"Netflix","sources":[{"type":"series","genre":"","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","provider":"addon","catalogId":"snoak_latest_netflix_series","tmdbSourceType":null,"title":null,"tmdbId":null,"traktListId":null,"mediaType":null,"sortBy":null,"sortHow":null,"filters":null},{"type":"movie","genre":"","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","provider":"addon","catalogId":"snoak_latest_netflix_movies","tmdbSourceType":null,"title":null,"tmdbId":null,"traktListId":null,"mediaType":null,"sortBy":null,"sortHow":null,"filters":null}],"hideTitle":false,"tileShape":"LANDSCAPE","coverEmoji":"","focusGifUrl":"https://ultramax.vip/images/streaming_services.netflix.focus.gif","heroVideoUrl":"","titleLogoUrl":"","coverImageUrl":"https://ultramax.vip/images/netflix.jpg","catalogSources":[{"type":"series","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","catalogId":"snoak_latest_netflix_series","genre":null},{"type":"movie","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","catalogId":"snoak_latest_netflix_movies","genre":null}],"focusGifEnabled":true,"heroBackdropUrl":""},{"id":"cd81bcfe-b283-4bdd-be63-f65924ae07a3","title":"Crunchyroll","sources":[{"type":"series","genre":"Action","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","provider":"addon","catalogId":"streaming_crunchyroll_series","tmdbSourceType":null,"title":null,"tmdbId":null,"traktListId":null,"mediaType":null,"sortBy":null,"sortHow":null,"filters":null},{"type":"movie","genre":"","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","provider":"addon","catalogId":"streaming_crunchyroll_movies","tmdbSourceType":null,"title":null,"tmdbId":null,"traktListId":null,"mediaType":null,"sortBy":null,"sortHow":null,"filters":null}],"hideTitle":false,"tileShape":"LANDSCAPE","coverEmoji":"","focusGifUrl":"https://ultramax.vip/images/streaming_services.crunchyroll.focus.gif","heroVideoUrl":"","titleLogoUrl":"","coverImageUrl":"https://ultramax.vip/images/anime.crunchyroll_top50.webp","catalogSources":[{"type":"series","addonId":"app.xperience.055fca1a-5728-4831-ab3b-2c785a09eebb","catalogId":"streaming_crunchyroll_series","genre":null}],"focusGifEnabled":true,"heroBackdropUrl":""},{"id":"29330c3e-58b0-4795-ba45-681ccc058323","title":"Peacock","sources":[],"hideTitle":false,"tileShape":"LANDSCAPE","coverEmoji":"","focusGifUrl":"https://ultramax.vip/images/streaming_services.peacock.focus.gif","heroVideoUrl":"","titleLogoUrl":"","coverImageUrl":"https://ultramax.vip/images/Peacock.jpg","catalogSources":[],"focusGifEnabled":true,"heroBackdropUrl":""}],"pinToTop":true,"viewMode":"ROWS","showAllTab":true,"backdropImageUrl":"","focusGlowEnabled":true}]
        """.trimIndent()

        val result = NuvioCollectionCodec.parseWithStats(userJson).getOrThrow()
        assertEquals(0, result.skippedTraktCount)
        assertEquals(1, result.collections.size)
        val col = result.collections.single()
        assertEquals("Streaming Services", col.name)
        assertTrue(col.pinAboveCatalogs)
        assertTrue(col.showAllTab)
        assertTrue(col.focusGlowEnabled)
        assertEquals(CollectionViewMode.ROWS, col.viewMode)
        assertEquals(3, col.folders.size)

        val netflix = col.folders[0]
        assertEquals(CollectionTileShape.WIDE, netflix.tileShape)
        assertEquals(2, netflix.resolvedAddonSources().size)
        val netflixMedia = NuvioCollectionCodec.resolveFolderCardMedia(col, netflix)
        assertEquals("https://ultramax.vip/images/streaming_services.netflix.focus.gif", netflixMedia.imageUrl)
        assertEquals("https://ultramax.vip/images/netflix.jpg", netflixMedia.fallbackUrl)
        assertTrue(netflixMedia.isAnimated)

        // Clicking into the folder MUST show static coverImageUrl ("netflix.jpg") on top, NOT focusGifUrl!
        val netflixHero = NuvioCollectionCodec.resolveFolderHeroMedia(col, netflix)
        assertEquals("https://ultramax.vip/images/netflix.jpg", netflixHero.imageUrl)
        assertFalse(netflixHero.isAnimated)
        assertNull(netflixHero.videoUrl)

        // Explicit heroBackdropUrl overrides coverImageUrl
        val withHero = netflix.copy(heroBackdropUrl = "https://ultramax.vip/images/netflix-banner.jpg")
        assertEquals("https://ultramax.vip/images/netflix-banner.jpg", NuvioCollectionCodec.resolveFolderHeroMedia(col, withHero).imageUrl)

        // Genre from `sources` must be preserved even when duplicate `catalogSources` entry has genre: null
        val crunchy = col.folders[1]
        assertEquals(2, crunchy.resolvedAddonSources().size)
        assertEquals("Action", crunchy.resolvedAddonSources().first { it.catalogId == "streaming_crunchyroll_series" }.genre)

        // Peacock stays intact with 0 sources
        assertEquals(0, col.folders[2].resolvedAddonSources().size)

        val exported = NuvioCollectionCodec.exportToNuvioJson(result.collections, pretty = false)
        assertTrue(exported.contains("\"focusGlowEnabled\":true"))
        val reparsed = NuvioCollectionCodec.parseWithStats(exported).getOrThrow()
        assertEquals(0, reparsed.skippedTraktCount)
        assertEquals(4, reparsed.sourceCount)
    }

    @Test
    fun folderWithoutTileShapeInheritsCollectionShapeAndExtendedSettingsRoundTrip() {
        val raw = """[{"id":"c1","title":"Hub","tileShape":"SQUARE","folders":[{"id":"f1","title":"NoShape","sources":[]},{"id":"f2","title":"WideFolder","tileShape":"LANDSCAPE","sources":[]}]}]"""
        val col = NuvioCollectionCodec.parse(raw).getOrThrow().single()
        assertEquals(CollectionTileShape.SQUARE, col.tileShape)
        assertEquals(CollectionTileShape.SQUARE, col.folders[0].tileShape)
        assertEquals(CollectionTileShape.WIDE, col.folders[1].tileShape)

        val extSquare = NuvioExtendedSettings(
            globalPosterShapeMode = app.mythos.core.model.GlobalPosterShapeMode.SQUARE,
            posterShapeMode = CollectionTileShape.SQUARE,
            posterLandscapeEnabled = false,
            keepHomeFocused = true,
        )
        val encoded = app.mythos.core.model.NuvioExtendedSettingsCodec.encode(extSquare)
        val decoded = app.mythos.core.model.NuvioExtendedSettingsCodec.decode(encoded)
        assertEquals(CollectionTileShape.SQUARE, decoded.effectivePosterShape(false))
        assertTrue(decoded.keepHomeFocused)
    }

    @Test
    fun globalPosterShapeAutoPreservesAddonDeclaredShapesWhileExplicitModesOverride() {
        val autoMode = NuvioExtendedSettings()
        assertEquals(
            app.mythos.core.model.GlobalPosterShapeMode.AUTO,
            autoMode.effectiveGlobalPosterShape(legacyLandscapeGrid = false),
        )
        assertEquals(
            CollectionTileShape.POSTER,
            autoMode.resolveCardShape(app.mythos.core.model.PosterShape.POSTER),
        )
        assertEquals(
            CollectionTileShape.SQUARE,
            autoMode.resolveCardShape(app.mythos.core.model.PosterShape.SQUARE),
        )
        assertEquals(
            CollectionTileShape.WIDE,
            autoMode.resolveCardShape(app.mythos.core.model.PosterShape.LANDSCAPE),
        )

        val forcedPoster = NuvioExtendedSettings(
            globalPosterShapeMode = app.mythos.core.model.GlobalPosterShapeMode.POSTER,
        )
        assertEquals(
            CollectionTileShape.POSTER,
            forcedPoster.resolveCardShape(app.mythos.core.model.PosterShape.LANDSCAPE),
        )

        val forcedSquare = NuvioExtendedSettings(
            globalPosterShapeMode = app.mythos.core.model.GlobalPosterShapeMode.SQUARE,
        )
        assertEquals(
            CollectionTileShape.SQUARE,
            forcedSquare.resolveCardShape(app.mythos.core.model.PosterShape.POSTER),
        )

        val forcedWide = NuvioExtendedSettings(
            globalPosterShapeMode = app.mythos.core.model.GlobalPosterShapeMode.WIDE,
        )
        assertEquals(
            CollectionTileShape.WIDE,
            forcedWide.resolveCardShape(app.mythos.core.model.PosterShape.POSTER),
        )

        // Legacy Landscape flag still promotes AUTO -> WIDE for older backups
        assertEquals(
            app.mythos.core.model.GlobalPosterShapeMode.WIDE,
            autoMode.effectiveGlobalPosterShape(legacyLandscapeGrid = true),
        )
    }
}
