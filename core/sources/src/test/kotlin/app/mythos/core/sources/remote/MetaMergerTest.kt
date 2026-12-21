package app.mythos.core.sources.remote

import app.mythos.core.model.CastMember
import app.mythos.core.model.Episode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.Season
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class MetaMergerTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun parseMetaDto_handlesRealWorldTmdbAndCinemetaVariants() {
        val raw = """
            {
              "meta": {
                "id": "tt1375666",
                "type": "series",
                "name": "Inception Series",
                "originalTitle": "Inception Orig",
                "tagline": "Your mind is the scene of the crime.",
                "description": "Short description.",
                "poster": "https://images.example/poster.jpg",
                "background": "",
                "logo": "https://images.example/logo.png",
                "releaseInfo": "2010–2014",
                "runtime": "2h 28m",
                "certification": "PG-13",
                "status": "Ended",
                "country": "USA",
                "awards": "Won 4 Oscars",
                "genre": ["Sci-Fi", "Thriller"],
                "director": "Christopher Nolan",
                "writer": ["Christopher Nolan"],
                "trailerStreams": [{ "title": "Trailer", "ytId": "YoHD9XEInc0" }],
                "app_extras": {
                  "cast": [
                    { "name": "Leonardo DiCaprio", "character": "Dom Cobb", "profile_path": "/abc.jpg" }
                  ]
                },
                "cast": ["Leonardo DiCaprio", "Joseph Gordon-Levitt"],
                "videos": [
                  { "id": "tt1375666:0:1", "season": 0, "episode": 1, "name": "Behind the Scenes", "runtime": 18, "rating": 7.9 },
                  { "id": "tt1375666:1:1", "season": 1, "episode": 1, "title": "Pilot", "overview": "First ep", "firstAired": "2010-07-16T00:00:00Z", "runtime": "52 min" }
                ]
              }
            }
        """.trimIndent()

        val env = json.decodeFromString<AddonMetaEnvelope>(raw)
        val item = AddonManifestClient.parseMetaDto(env.meta!!, sourceId = "tmdb", sourceName = "TMDB Addon")

        assertThat(item.runtimeMinutes).isEqualTo(148)
        assertThat(item.posterUrl).isEqualTo("https://images.example/poster.jpg")
        assertThat(item.backdropUrl).isNull() // blank "" never leaks poster into backdropUrl
        assertThat(item.logoUrl).isEqualTo("https://images.example/logo.png")
        assertThat(item.tagline).isEqualTo("Your mind is the scene of the crime.")
        assertThat(item.ageRating).isEqualTo("PG-13")
        assertThat(item.status).isEqualTo("Ended")
        assertThat(item.country).isEqualTo("USA")
        assertThat(item.awards).isEqualTo("Won 4 Oscars")
        assertThat(item.genres).containsExactly("Sci-Fi", "Thriller")
        assertThat(item.directors).containsExactly("Christopher Nolan")
        assertThat(item.writers).containsExactly("Christopher Nolan")
        assertThat(item.trailerUrl).isEqualTo("https://www.youtube.com/watch?v=YoHD9XEInc0")
        assertThat(item.cast.first().avatarUrl).isEqualTo("https://image.tmdb.org/t/p/w342/abc.jpg")
        assertThat(item.cast.first().role).isEqualTo("Dom Cobb")
        assertThat(item.seasons.map { it.title }).containsExactly("Season 1", "Specials").inOrder()
        assertThat(item.seasons.first().episodes.first().runtimeMinutes).isEqualTo(52)
        assertThat(item.seasons.last().episodes.first().rating).isWithin(0.01f).of(7.9f)
    }

    @Test
    fun mergeAll_combinesSparseCinemetaWithRichTmdbWithoutLosingData() {
        val sparse = AddonManifestClient.parseMetaDto(
            json.decodeFromString(
                """
                {
                  "id": "tt0944947",
                  "type": "series",
                  "name": "Example Show",
                  "description": "A longer richer synopsis from Cinemeta that beats the short stub.",
                  "poster": "https://img/p.jpg",
                  "cast": ["Actor One", "Actor Two"],
                  "videos": [
                    { "id": "tt0944947:1:1", "season": 1, "episode": 1, "title": "Winter", "overview": "Ep 1 full plot" },
                    { "id": "tt0944947:1:2", "season": 1, "episode": 2, "title": "Road" }
                  ]
                }
                """.trimIndent(),
            ),
            sourceId = "cinemeta",
            sourceName = "Cinemeta",
        )
        val rich = AddonManifestClient.parseMetaDto(
            json.decodeFromString(
                """
                {
                  "id": "tt0944947",
                  "type": "series",
                  "name": "Example Show",
                  "tagline": "Winter is coming.",
                  "description": "Short stub.",
                  "poster": "https://img/p2.jpg",
                  "background": "https://img/bg.jpg",
                  "logo": "https://img/logo.png",
                  "certification": "TV-MA",
                  "app_extras": {
                    "cast": [{ "name": "Actor One", "character": "Hero", "photo": "https://img/a1.jpg" }]
                  },
                  "videos": [
                    { "id": "tt0944947:1:1", "season": 1, "episode": 1, "thumbnail": "https://img/s1e1.jpg" }
                  ]
                }
                """.trimIndent(),
            ),
            sourceId = "tmdb",
            sourceName = "TMDB",
        )

        val merged = MetaMerger.mergeAll(listOf(sparse, rich))!!
        assertThat(merged.backdropUrl).isEqualTo("https://img/bg.jpg")
        assertThat(merged.logoUrl).isEqualTo("https://img/logo.png")
        assertThat(merged.tagline).isEqualTo("Winter is coming.")
        assertThat(merged.ageRating).isEqualTo("TV-MA")
        assertThat(merged.overview).contains("longer richer synopsis")
        assertThat(merged.cast.first { it.name == "Actor One" }.avatarUrl).isEqualTo("https://img/a1.jpg")
        assertThat(merged.cast.first { it.name == "Actor One" }.role).isEqualTo("Hero")
        assertThat(merged.cast.map { it.name }).contains("Actor Two")
        assertThat(merged.seasons.first().episodes).hasSize(2)
        assertThat(merged.seasons.first().episodes.first().stillUrl).isEqualTo("https://img/s1e1.jpg")
        assertThat(merged.seasons.first().episodes.first().overview).isEqualTo("Ep 1 full plot")
        assertThat(merged.sourceName).contains("TMDB")
        assertThat(merged.sourceName).contains("Cinemeta")
    }

    @Test
    fun parseStreamBundle_preservesPerStreamSubtitlesAndProxyHeaders() {
        val raw = """
            {
              "streams": [
                {
                  "name": "Vidy · Miami",
                  "title": "1080p HLS fMP4",
                  "url": "https://moon.goldenkite.top/stream/master.m3u8",
                  "behaviorHints": {
                    "proxyHeaders": {
                      "request": {
                        "Referer": "https://www.vidy.st/"
                      }
                    }
                  },
                  "subtitles": [
                    { "lang": "en", "language": "English", "url": "https://moon.goldenkite.top/subs/en.vtt" },
                    { "lang": "en", "language": "English", "url": "https://moon.goldenkite.top/subs/en.vtt" },
                    { "lang": "und", "language": "Korean", "url": "https://vidapi.cloud/subs/ko.srt" },
                    { "lang": "bad", "url": "ftp://ignored.example/sub.srt" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val resp = json.decodeFromString<AddonStreamResponse>(raw)
        val bundle = AddonManifestClient.parseStreamBundle(resp, providerId = "vidy", addonName = "Vidy")

        assertThat(bundle.directPlayable).hasSize(1)
        val stream = bundle.directPlayable.first()
        assertThat(stream.headers["Referer"]).isEqualTo("https://www.vidy.st/")
        assertThat(stream.subtitles).hasSize(2)
        assertThat(stream.subtitles[0].url).isEqualTo("https://moon.goldenkite.top/subs/en.vtt")
        assertThat(stream.subtitles[0].lang).isEqualTo("en")
        assertThat(stream.subtitles[0].label).isEqualTo("English")
        assertThat(stream.subtitles[1].lang).isEqualTo("Korean")
        assertThat(stream.subtitles[1].label).isEqualTo("Korean")
    }

    @Test
    fun parseMetaEnvelopeJson_survivesMalformedFieldsAndKeepsBackdropAndEpisodes() {
        val raw = """
            {
              "meta": {
                "id": "tt9990001",
                "type": "series",
                "name": "Edge Case Show",
                "description": null,
                "overview": "Real series overview.",
                "poster": "https://images.metahub.space/poster/small/tt9990001/img",
                "background": "https://images.metahub.space/poster/medium/tt9990001/img",
                "backdrop_path": "/realBg.jpg",
                "logo": "//cdn.example/logo.png",
                "genres": "Sci-Fi, Mystery",
                "runtime": ["48 min", "52 min"],
                "links": [{ "name": null, "category": "cast" }, { "name": "Drama", "category": "genres" }],
                "trailers": ["YoHD9XEInc0"],
                "videos": [
                  { "id": null, "thumbnail": false, "overview": false },
                  { "id": "tt9990001:2:5", "title": "The Fifth", "plot": "Recovered from id", "still_path": "/ep25.jpg", "air_date": "2025-04-11T00:00:00Z", "vote_average": 8.6 },
                  { "id": "kitsu:42:3", "name": "Anime Ep", "image": "https://cdn.example/ep3.jpg", "duration": "24 min" }
                ]
              }
            }
        """.trimIndent()

        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, sourceId = "aio", sourceName = "AIOMetadata")!!
        assertThat(item.overview).isEqualTo("Real series overview.")
        // Poster URL in `background` MUST be ignored in favor of real `backdrop_path`!
        assertThat(item.backdropUrl).isEqualTo("https://image.tmdb.org/t/p/w1280/realBg.jpg")
        assertThat(item.logoUrl).isEqualTo("https://cdn.example/logo.png")
        assertThat(item.genres).containsAtLeast("Sci-Fi", "Mystery", "Drama")
        assertThat(item.runtimeMinutes).isEqualTo(48)
        assertThat(item.trailerUrl).isEqualTo("https://www.youtube.com/watch?v=YoHD9XEInc0")
        assertThat(item.seasons).hasSize(2)
        val s1Ep = item.seasons.first { it.number == 1 }.episodes.single()
        assertThat(s1Ep.episodeNumber).isEqualTo(3)
        assertThat(s1Ep.runtimeMinutes).isEqualTo(24)
        assertThat(s1Ep.stillUrl).isEqualTo("https://cdn.example/ep3.jpg")
        val s2Ep = item.seasons.first { it.number == 2 }.episodes.single()
        assertThat(s2Ep.episodeNumber).isEqualTo(5)
        assertThat(s2Ep.title).isEqualTo("The Fifth")
        assertThat(s2Ep.overview).isEqualTo("Recovered from id")
        assertThat(s2Ep.stillUrl).isEqualTo("https://image.tmdb.org/t/p/w1280/ep25.jpg")
        assertThat(s2Ep.airDate).isEqualTo("2025-04-11")
        assertThat(s2Ep.rating).isWithin(0.01f).of(8.6f)
    }

    @Test
    fun parseCatalogJson_skipsMalformedItemWithoutDroppingPage() {
        val raw = """
            {
              "metas": [
                { "id": null, "name": "Broken" },
                { "id": "tt111", "type": "movie", "name": "Good One", "poster": "https://img/p1.jpg", "backdrop": "https://img/b1.jpg", "genres": "Action" }
              ]
            }
        """.trimIndent()
        val items = AddonManifestClient.parseCatalogJson(raw, sourceId = "cat", sourceName = "Catalog")
        assertThat(items).hasSize(1)
        assertThat(items.single().id).isEqualTo("tt111")
        assertThat(items.single().backdropUrl).isEqualTo("https://img/b1.jpg")
    }

    @Test
    fun scoreRichness_prefersRealBackdropOverMetahubPosterInBackground() {
        val fakeBg = AddonManifestClient.parseMetaEnvelopeJson(
            """
            {
              "meta": {
                "id": "tt777",
                "type": "movie",
                "name": "Test",
                "poster": "https://images.metahub.space/poster/small/tt777/img",
                "background": "https://images.metahub.space/poster/medium/tt777/img"
              }
            }
            """.trimIndent(),
            sourceId = "a",
        )!!
        val realBg = AddonManifestClient.parseMetaEnvelopeJson(
            """
            {
              "meta": {
                "id": "tt777",
                "type": "movie",
                "name": "Test",
                "poster": "https://images.metahub.space/poster/small/tt777/img",
                "background": "https://images.metahub.space/background/medium/tt777/img"
              }
            }
            """.trimIndent(),
            sourceId = "b",
        )!!
        assertThat(MetaMerger.scoreRichness(realBg)).isGreaterThan(MetaMerger.scoreRichness(fakeBg))
    }

    @Test
    fun parseMetaEnvelopeJson_unwrapsDataMetaAndUsesLandscapePosterAsBackdrop() {
        val raw = """
            {
              "data": {
                "meta": {
                  "id": "tt5551234",
                  "type": "series",
                  "name": "Wrapped Show",
                  "poster": "https://cdn.example/poster.jpg",
                  "landscapePoster": "https://cdn.example/landscape.jpg"
                }
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, sourceId = "nuvio", sourceName = "Wrapped")!!
        assertThat(item.id).isEqualTo("tt5551234")
        assertThat(item.backdropUrl).isEqualTo("https://cdn.example/landscape.jpg")
        assertThat(item.posterUrl).isEqualTo("https://cdn.example/poster.jpg")
    }

    @Test
    fun parseCatalogJson_neverSubstitutesPosterAsBackdropWhenBackgroundMissing() {
        val raw = """
            {
              "metas": [
                {
                  "id": "tt0903747",
                  "type": "series",
                  "name": "Breaking Bad",
                  "poster": "https://images.metahub.space/poster/small/tt0903747/img"
                }
              ]
            }
        """.trimIndent()
        val item = AddonManifestClient.parseCatalogJson(raw, sourceId = "cat", sourceName = "Catalog").single()
        assertThat(item.posterUrl).isEqualTo("https://images.metahub.space/poster/small/tt0903747/img")
        assertThat(item.backdropUrl).isNull()
    }

    @Test
    fun artworkPolicy_rejectsPosterLikeAndBrokenRpdbFreeBackdropsAndMergesRealBackdrop() {
        val poster = "https://api.ratingposterdb.com/t0-free-rpdb/imdb/poster-default/tt1160419.jpg"
        val rpdb403 = "https://api.ratingposterdb.com/t0-free-rpdb/imdb/backdrop-default/tt1160419.jpg"
        val kitsuPoster = "https://media.kitsu.io/anime/poster_images/123/large.jpg"
        val realBg = "https://images.metahub.space/background/medium/tt1160419/img"

        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(rpdb403, poster)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(kitsuPoster, poster)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(poster, poster)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(realBg, poster)).isTrue()

        val badAddon = AddonManifestClient.parseMetaEnvelopeJson(
            """{ "meta": { "id": "tt1160419", "type": "movie", "name": "Dune", "poster": "$poster", "background": "$rpdb403" } }""",
            sourceId = "rpdb",
        )!!
        val goodAddon = AddonManifestClient.parseMetaEnvelopeJson(
            """{ "meta": { "id": "tt1160419", "type": "movie", "name": "Dune", "poster": "$poster", "background": "$realBg" } }""",
            sourceId = "cine",
        )!!
        assertThat(badAddon.backdropUrl).isNull()
        assertThat(MetaMerger.scoreRichness(goodAddon)).isGreaterThan(MetaMerger.scoreRichness(badAddon))
        assertThat(MetaMerger.mergeAll(listOf(badAddon, goodAddon))!!.backdropUrl).isEqualTo(realBg)
    }

    @Test
    fun artworkPolicy_detectsCrossSizePosterClonesAndGenericPosterPaths() {
        val tmdbPoster = "https://image.tmdb.org/t/p/w500/abc123.jpg"
        val tmdbSameClone = "https://image.tmdb.org/t/p/w1280/abc123.jpg"
        val tmdbRealBg = "https://image.tmdb.org/t/p/w1280/realLandscape999.jpg"
        val amznPoster = "https://m.media-amazon.com/images/M/MV5Bxyz._V1_SX300.jpg"
        val amznSameClone = "https://m.media-amazon.com/images/M/MV5Bxyz._V1_SX1280.jpg"
        val amznRealBg = "https://m.media-amazon.com/images/M/MV5Bother._V1_SX1280.jpg"

        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(tmdbSameClone, tmdbPoster)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(tmdbRealBg, tmdbPoster)).isTrue()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(amznSameClone, amznPoster)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop(amznRealBg, amznPoster)).isTrue()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop("https://cdn.example/123/poster.jpg", null)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.hasRealBackdrop("https://cdn.example/123_poster.webp", null)).isFalse()
        assertThat(app.mythos.core.model.ArtworkPolicy.isLikelyBackdropUrl("https://assets.fanart.tv/fanart/moviebackground/1.jpg")).isTrue()
        assertThat(app.mythos.core.model.ArtworkPolicy.isMetahubMediumBackdrop("https://images.metahub.space/background/medium/tt1160419/img")).isTrue()
        assertThat(app.mythos.core.model.ArtworkPolicy.isMetahubMediumBackdrop("https://images.metahub.space/background/large/tt1160419/img")).isFalse()
    }

    @Test
    fun parseMetaEnvelopeAndMetaMerger_neverLeakPosterIntoBackdropAndRecoverEpisodeStill() {
        val metaRaw = """
            {
              "meta": {
                "id": "tmdb:42",
                "type": "series",
                "name": "Clone Bg Show",
                "poster": "https://image.tmdb.org/t/p/w500/same.jpg",
                "background": "https://image.tmdb.org/t/p/w1280/same.jpg",
                "videos": [
                  {
                    "id": "tmdb:42:1:1",
                    "season": 1,
                    "episode": 1,
                    "title": "Pilot",
                    "thumbnail": "https://api.ratingposterdb.com/t0-free-rpdb/imdb/backdrop-default/tt1111111.jpg",
                    "still_path": "/realStill.jpg"
                  }
                ]
              }
            }
        """.trimIndent()
        val parsed = AddonManifestClient.parseMetaEnvelopeJson(metaRaw, sourceId = "tmdb-addon")!!
        assertThat(parsed.backdropUrl).isNull()
        assertThat(parsed.seasons.single().episodes.single().stillUrl)
            .isEqualTo("https://image.tmdb.org/t/p/w1280/realStill.jpg")

        val metaArrayBg = AddonManifestClient.parseMetaEnvelopeJson(
            """
            {
              "meta": {
                "id": "tmdb:99",
                "type": "movie",
                "name": "Array Bg Movie",
                "poster": "https://image.tmdb.org/t/p/w500/p.jpg",
                "backdrops": [{ "file_path": "/fromArray.jpg" }]
              }
            }
            """.trimIndent(),
            sourceId = "arr",
        )!!
        assertThat(metaArrayBg.backdropUrl).isEqualTo("https://image.tmdb.org/t/p/w1280/fromArray.jpg")

        val honestNoBg = parsed.copy(sourceId = "s2", overview = "Detailed overview text here.")
        val merged = MetaMerger.mergeAll(listOf(parsed, honestNoBg))!!
        assertThat(merged.backdropUrl).isNull()
        assertThat(merged.posterUrl).isEqualTo("https://image.tmdb.org/t/p/w500/same.jpg")

        val fakePosterInBg = honestNoBg.copy(backdropUrl = "https://image.tmdb.org/t/p/w1280/same.jpg")
        assertThat(MetaMerger.scoreRichness(fakePosterInBg)).isEqualTo(MetaMerger.scoreRichness(honestNoBg))
    }

    @Test
    fun parseMetaEnvelope_preservesImdbIdAndDefaultVideoId_forTmdbAddonItems() {
        val raw = """
            {
              "meta": {
                "id": "tmdb:1003596",
                "imdb_id": "tt21357150",
                "type": "movie",
                "name": "Example Movie",
                "behaviorHints": {
                  "defaultVideoId": "tt21357150"
                },
                "poster": "https://image.tmdb.org/t/p/w500/p.jpg",
                "background": "https://image.tmdb.org/t/p/original/bg.jpg"
              }
            }
        """.trimIndent()
        val parsed = AddonManifestClient.parseMetaEnvelopeJson(raw, sourceId = "tmdb-addon", sourceName = "TMDB")!!
        assertThat(parsed.id).isEqualTo("tmdb:1003596")
        assertThat(parsed.imdbId).isEqualTo("tt21357150")
        assertThat(parsed.defaultVideoId).isEqualTo("tt21357150")
    }

    @Test
    fun mergePreservePrimary_keepsAddonFieldsWhileFillingGapsAndCastPhotos() {
        val addonPrimary = MediaItem(
            id = "tt1160419",
            imdbId = "tt1160419",
            defaultVideoId = "tt1160419",
            title = "Addon Title",
            overview = "Addon overview.",
            posterUrl = "https://addon.example/poster.jpg",
            backdropUrl = "https://addon.example/backdrop.jpg",
            sourceName = "Cinemeta",
            cast = listOf(CastMember(name = "Timothée Chalamet", role = "")),
        )
        val tmdbSecondary = MediaItem(
            id = "tmdb:438631",
            imdbId = "tt1160419",
            title = "TMDB Title",
            tagline = "Beyond fear, destiny awaits.",
            overview = "Much longer TMDB overview that must NOT overwrite the user's primary addon overview.",
            posterUrl = "https://image.tmdb.org/t/p/w500/tmdbPoster.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/tmdbBackdrop.jpg",
            logoUrl = "https://image.tmdb.org/t/p/w500/logo.png",
            runtimeMinutes = 155,
            directors = listOf("Denis Villeneuve"),
            sourceName = "TMDB",
            cast = listOf(
                CastMember(name = "Timothée Chalamet", role = "Paul Atreides", avatarUrl = "https://image.tmdb.org/t/p/w185/tim.jpg"),
                CastMember(name = "Rebecca Ferguson", role = "Lady Jessica", avatarUrl = "https://image.tmdb.org/t/p/w185/reb.jpg"),
            ),
        )
        val merged = MetaMerger.mergePreservePrimary(addonPrimary, tmdbSecondary)
        assertThat(merged.title).isEqualTo("Addon Title")
        assertThat(merged.overview).isEqualTo("Addon overview.")
        assertThat(merged.posterUrl).isEqualTo("https://addon.example/poster.jpg")
        assertThat(merged.backdropUrl).isEqualTo("https://addon.example/backdrop.jpg")
        assertThat(merged.tagline).isEqualTo("Beyond fear, destiny awaits.")
        assertThat(merged.logoUrl).isEqualTo("https://image.tmdb.org/t/p/w500/logo.png")
        assertThat(merged.runtimeMinutes).isEqualTo(155)
        assertThat(merged.directors).containsExactly("Denis Villeneuve")
        assertThat(merged.cast.first().name).isEqualTo("Timothée Chalamet")
        assertThat(merged.cast.first().role).isEqualTo("Paul Atreides")
        assertThat(merged.cast.first().avatarUrl).isEqualTo("https://image.tmdb.org/t/p/w185/tim.jpg")
        assertThat(merged.cast).hasSize(2)
    }

    @Test
    fun mergePreservePrimary_enrichesSparseEpisodeFieldsAndPreservesImdbIdsAndRealBackdrop() {
        val primary = MediaItem(
            id = "kitsu:7442",
            title = "Attack on Titan",
            kind = MediaKind.ANIME,
            posterUrl = "https://cdn.example/poster.jpg",
            backdropUrl = "https://assets.fanart.tv/fanart/tv/267440/showbackground/aot.jpg",
            seasons = listOf(
                Season(
                    number = 1,
                    title = "Season 1",
                    episodes = listOf(
                        Episode(
                            id = "kitsu:7442:1",
                            seriesId = "kitsu:7442",
                            seasonNumber = 1,
                            episodeNumber = 1,
                            title = "Episode 1",
                            overview = "",
                            runtimeMinutes = 0,
                            airDate = "",
                            rating = 0f,
                            stillUrl = null,
                        ),
                    ),
                ),
            ),
        )
        // Buggy secondary copies primary's backdrop into its posterUrl AND supplies full episode info + IMDb mapping
        val secondary = MediaItem(
            id = "kitsu:7442",
            title = "Attack on Titan",
            kind = MediaKind.SERIES,
            posterUrl = "https://assets.fanart.tv/fanart/tv/267440/showbackground/aot.jpg",
            backdropUrl = null,
            seasons = listOf(
                Season(
                    number = 1,
                    title = "Season 1",
                    episodes = listOf(
                        Episode(
                            id = "tt2560140:1:1",
                            seriesId = "kitsu:7442",
                            seasonNumber = 1,
                            episodeNumber = 1,
                            title = "To You, in 2000 Years",
                            overview = "Humanity lives behind giant walls.",
                            runtimeMinutes = 24,
                            airDate = "2013-04-07",
                            rating = 9.1f,
                            stillUrl = "https://episodes.metahub.space/tt2560140/1/1/w780.jpg",
                            imdbId = "tt2560140",
                            imdbSeason = 1,
                            imdbEpisode = 1,
                        ),
                    ),
                ),
            ),
        )
        val merged = MetaMerger.mergePreservePrimary(primary, secondary)
        // Primary's genuine fanart backdrop MUST survive despite secondary's buggy posterUrl!
        assertThat(merged.backdropUrl).isEqualTo("https://assets.fanart.tv/fanart/tv/267440/showbackground/aot.jpg")
        val ep = merged.seasons.single().episodes.single()
        assertThat(ep.id).isEqualTo("kitsu:7442:1")
        assertThat(ep.title).isEqualTo("To You, in 2000 Years")
        assertThat(ep.overview).isEqualTo("Humanity lives behind giant walls.")
        assertThat(ep.runtimeMinutes).isEqualTo(24)
        assertThat(ep.airDate).isEqualTo("2013-04-07")
        assertThat(ep.rating).isEqualTo(9.1f)
        assertThat(ep.stillUrl).isEqualTo("https://episodes.metahub.space/tt2560140/1/1/w780.jpg")
        assertThat(ep.imdbId).isEqualTo("tt2560140")
        assertThat(ep.imdbSeason).isEqualTo(1)
        assertThat(ep.imdbEpisode).isEqualTo(1)
        assertThat(MetaMerger.needsEnrichment(primary, isSeriesLike = true)).isTrue()
    }
}
