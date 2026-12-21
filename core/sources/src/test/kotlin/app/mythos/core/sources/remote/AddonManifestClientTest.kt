package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test

class AddonManifestClientTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun allowsHttpManifestAndRejectsNonHttpSchemeInDiagnostics() = runTest {
        val rejected = AddonManifestClient(
            httpClient = HttpClient(),
            manifestUrl = "ftp://bad.example/manifest.json",
        ).runDiagnostics()
        assertThat(rejected).hasSize(1)
        assertThat(rejected.first().step).isEqualTo("HTTP(S) & Sandbox Gate")
        assertThat(rejected.first().passed).isFalse()

        assertThat(AddonManifestClient.isSupportedAddonScheme("http://192.168.1.5:7000/manifest.json")).isTrue()
        assertThat(AddonManifestClient.isSupportedAddonScheme("https://addon.example/manifest.json")).isTrue()
        assertThat(AddonManifestClient.isSupportedAddonScheme("ftp://addon.example/manifest.json")).isFalse()
    }

    @Test
    fun parsesPolymorphicStremioV3ResourcesAndExtras() {
        val raw = """
            {
              "id": "example.addon",
              "name": "Example Addon",
              "version": "1.2.0",
              "types": ["movie", "series"],
              "idPrefixes": ["tt", "ex"],
              "resources": [
                "catalog",
                { "name": "meta", "types": ["series"], "idPrefixes": ["ex"] },
                "stream",
                "subtitles"
              ],
              "catalogs": [
                {
                  "type": "movie",
                  "id": "featured",
                  "name": "Featured",
                  "extra": [
                    { "name": "search", "isRequired": false },
                    { "name": "genre", "isRequired": false, "options": ["Action", "Drama"] }
                  ]
                },
                {
                  "type": "series",
                  "id": "search-only",
                  "name": "Search",
                  "extra": [{ "name": "search", "isRequired": true }]
                }
              ]
            }
        """.trimIndent()

        val manifest = AddonManifestClient.parseManifestJson(raw, json)
        assertThat(manifest.id).isEqualTo("example.addon")
        assertThat(manifest.resources).containsExactly("catalog", "meta", "stream", "subtitles")
        assertThat(manifest.supportsResource("meta", "series", "ex:123")).isTrue()
        assertThat(manifest.supportsResource("meta", "movie", "ex:123")).isFalse()
        assertThat(manifest.supportsResource("meta", "series", "tt999")).isFalse()
        assertThat(manifest.catalogs[0].requiresExtra()).isFalse()
        assertThat(manifest.catalogs[0].supportsSearch()).isTrue()
        assertThat(manifest.catalogs[1].requiresExtra()).isTrue()
    }

    @Test
    fun parsesStreamProxyHeadersDescriptionAndSkipsP2p() {
        val raw = """
            {
              "streams": [
                {
                  "name": "1080p HLS",
                  "description": "CDN Mirror\nEnglish",
                  "url": "https://cdn.example.invalid/master.m3u8",
                  "behaviorHints": {
                    "filename": "movie.1080p.mkv",
                    "proxyHeaders": {
                      "request": { "Referer": "https://cdn.example.invalid/" }
                    }
                  }
                },
                {
                  "name": "Official Link",
                  "title": "Watch",
                  "externalUrl": "https://example.invalid/watch/1"
                },
                {
                  "infoHash": "11ea02584fa6351956f35671962ab46354d99060",
                  "name": "P2P"
                }
              ]
            }
        """.trimIndent()

        val resp = json.decodeFromString<AddonStreamResponse>(raw)
        val bundle = AddonManifestClient.parseStreamBundle(resp, "example", "Example")
        assertThat(bundle.directPlayable).hasSize(1)
        assertThat(bundle.directPlayable.first().headers).containsEntry("Referer", "https://cdn.example.invalid/")
        assertThat(bundle.directPlayable.first().title).contains("CDN Mirror")
        assertThat(bundle.externalLinks).hasSize(1)
        assertThat(bundle.skippedP2pHashes).hasSize(1)
    }

    @Test
    fun normalizesManifestUrlsWithStremioSchemeAndQueryParams() {
        assertThat(AddonManifestClient.normalizeManifestUrl("stremio://addon.example/config"))
            .isEqualTo("https://addon.example/config/manifest.json")
        assertThat(AddonManifestClient.normalizeManifestUrl("nuvio://addon.example/config"))
            .isEqualTo("https://addon.example/config/manifest.json")
        assertThat(AddonManifestClient.normalizeManifestUrl("https://addon.example/manifest.json?key=abc#frag"))
            .isEqualTo("https://addon.example/manifest.json?key=abc")
        assertThat(AddonManifestClient.normalizeManifestUrl("https://addon.example/base/?token=123"))
            .isEqualTo("https://addon.example/base/manifest.json?token=123")
        assertThat(AddonManifestClient.endpointParts("https://addon.example/base/manifest.json?token=123"))
            .isEqualTo("https://addon.example/base" to "token=123")
        assertThat(AddonManifestClient.configureUrl("https://addon.example/base/manifest.json?token=123"))
            .isEqualTo("https://addon.example/base/configure?token=123")
    }

    @Test
    fun parsesBehaviorHintsAndBackgroundUrl() {
        val raw = """
            {
              "id": "org.nuvio.sample",
              "name": "Sample Streamer",
              "version": "2.4.1",
              "background": "https://cdn.example.invalid/banner.jpg",
              "types": ["movie"],
              "resources": ["stream"],
              "behaviorHints": {
                "configurable": true,
                "configurationRequired": false,
                "p2p": true
              }
            }
        """.trimIndent()
        val manifest = AddonManifestClient.parseManifestJson(raw, json)
        assertThat(manifest.background).isEqualTo("https://cdn.example.invalid/banner.jpg")
        assertThat(manifest.configurable).isTrue()
        assertThat(manifest.configurationRequired).isFalse()
        assertThat(manifest.isP2p).isTrue()
    }

    @Test
    fun parsesExtraSupportedExtraRequiredGenresAndCaseInsensitivePrefixes() {
        val raw = """
            {
              "id": "org.meta.aio",
              "name": "AIO Meta",
              "version": "3.0.0",
              "types": ["movie", "series"],
              "idPrefixes": ["TT", "tmdb:"],
              "resources": ["catalog", "meta"],
              "catalogs": [
                {
                  "id": "genre-cat",
                  "type": "series",
                  "name": "By Genre",
                  "extraSupported": ["genre", "skip"],
                  "extraRequired": ["genre"],
                  "genres": ["Drama", "Sci-Fi"]
                }
              ]
            }
        """.trimIndent()
        val manifest = AddonManifestClient.parseManifestJson(raw, json)
        assertThat(manifest.supportsResource("meta", "series", "tt1234567")).isTrue()
        assertThat(manifest.supportsResource("meta", "movie", "TMDB:42")).isTrue()
        val cat = manifest.catalogs.single()
        assertThat(cat.requiresExtra()).isTrue()
        assertThat(cat.requiresGenreOnly()).isTrue()
        assertThat(cat.genreOptions()).containsExactly("Drama", "Sci-Fi")
    }

    @Test
    fun encodeAddonPathSegment_encodesColonsLikeNuvioAndStremioV3() {
        assertThat(AddonManifestClient.encodeAddonPathSegment("tt0903747:1:2"))
            .isEqualTo("tt0903747%3A1%3A2")
        assertThat(AddonManifestClient.encodeAddonPathSegment("kitsu:7442:1"))
            .isEqualTo("kitsu%3A7442%3A1")
        assertThat(AddonManifestClient.encodeAddonPathSegment("tmdb:1003596"))
            .isEqualTo("tmdb%3A1003596")
        assertThat(AddonManifestClient.encodeAddonPathSegment("a b/c~d_e-f.g"))
            .isEqualTo("a%20b%2Fc~d_e-f.g")
    }

    @Test
    fun parseManifestJson_inheritsRootTypesAndIdPrefixesForStringAndMinimalResources() {
        val raw = """
            {
              "id": "stream.addon",
              "name": "Stream Addon",
              "version": "1.0.0",
              "types": ["movie", "series"],
              "idPrefixes": ["tt"],
              "resources": ["stream", { "name": "subtitles" }]
            }
        """.trimIndent()
        val manifest = AddonManifestClient.parseManifestJson(raw, json)
        assertThat(manifest.supportsResource("stream", "movie", "tt1160419")).isTrue()
        assertThat(manifest.supportsResource("stream", "anime", "tt1160419")).isFalse()
        assertThat(manifest.supportsResource("stream", "series", "kitsu:7442:1")).isFalse()
        assertThat(manifest.supportsResource("subtitles", "series", "tt0903747:1:1")).isTrue()
        assertThat(manifest.supportsResource("subtitles", "series", "kitsu:7442:1")).isFalse()

        val legacy = manifest.copy(resourceSpecs = emptyList())
        assertThat(legacy.supportsResource("stream", "movie", "tt1160419")).isTrue()
        assertThat(legacy.supportsResource("stream", "series", "kitsu:7442:1")).isFalse()
        assertThat(legacy.supportsResource("stream", "anime", "tt1160419")).isFalse()
    }

    @Test
    fun parseStreamBundle_usesBehaviorHintsVideoSizeWhenTitleOmitsSize() {
        val raw = """
            {
              "streams": [
                {
                  "name": "1080p",
                  "description": "Direct stream",
                  "url": "https://cdn.example.invalid/video.mkv",
                  "behaviorHints": {
                    "filename": "Movie.2026.1080p.WEB-DL.mkv",
                    "videoSize": 2147483648
                  }
                }
              ]
            }
        """.trimIndent()
        val resp = json.decodeFromString<AddonStreamResponse>(raw)
        val bundle = AddonManifestClient.parseStreamBundle(resp, "ex", "Example")
        assertThat(bundle.directPlayable.single().fileSizeBytes).isEqualTo(2_147_483_648L)
    }

    @Test
    fun parseManifestJson_resolvesRelativeLogoAndBackgroundAgainstManifestUrl() {
        val raw = """
            {
              "id": "rel.addon",
              "name": "Rel",
              "version": "1.0.0",
              "logo": "/assets/logo.png",
              "background": "img/bg.jpg",
              "resources": ["meta"],
              "types": ["movie"]
            }
        """.trimIndent()
        val manifest = AddonManifestClient.parseManifestJson(
            rawJson = raw,
            json = json,
            manifestUrl = "https://addon.example/sub/manifest.json?k=1",
        )
        assertThat(manifest.logo).isEqualTo("https://addon.example/assets/logo.png")
        assertThat(manifest.background).isEqualTo("https://addon.example/sub/img/bg.jpg")
    }

    @Test
    fun parseMetaEnvelope_parsesEmbeddedEpisodeStreamsAndImdbMapping() {
        val raw = """
            {
              "meta": {
                "id": "kitsu:7442",
                "type": "series",
                "name": "Attack on Titan",
                "videos": [
                  {
                    "id": "kitsu:7442:1",
                    "season": 1,
                    "episode": 1,
                    "title": "To You, in 2000 Years",
                    "imdb_id": "tt2560140",
                    "imdbSeason": 1,
                    "imdbEpisode": 1,
                    "streams": [
                      {
                        "name": "Direct",
                        "description": "1080p MP4",
                        "url": "https://cdn.example.invalid/aot_e1.mp4",
                        "behaviorHints": {
                          "proxyHeaders": {
                            "request": { "Referer": "https://cdn.example.invalid/" }
                          }
                        }
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, sourceId = "kitsu", json = json)!!
        val ep = item.seasons.single().episodes.single()
        assertThat(ep.imdbId).isEqualTo("tt2560140")
        assertThat(ep.imdbSeason).isEqualTo(1)
        assertThat(ep.imdbEpisode).isEqualTo(1)
        assertThat(ep.embeddedStreams).hasSize(1)
        assertThat(ep.embeddedStreams.single().url).isEqualTo("https://cdn.example.invalid/aot_e1.mp4")
        assertThat(ep.embeddedStreams.single().headers).containsEntry("Referer", "https://cdn.example.invalid/")
    }

    @Test
    fun parseStreamsJson_survivesMalformedStreamFieldsWithoutDroppingValidStreams() {
        val raw = """
            {
              "streams": [
                {
                  "name": "Broken",
                  "url": "HTTPS://cdn.example.invalid/good.mkv",
                  "fileIdx": "not-an-int",
                  "headers": { "X-Num": 42, "X-Null": null },
                  "behaviorHints": {
                    "videoSize": "1.5GB",
                    "notWebReady": "yes",
                    "proxyHeaders": {
                      "request": { "Referer": "https://ref.example.invalid/", "Bad": null }
                    }
                  },
                  "subtitles": [
                    { "url": null, "lang": "eng" },
                    { "url": "HTTPS://subs.example.invalid/bn.srt", "lang": null, "languageCode": "bn", "name": "Bangla" }
                  ]
                },
                {
                  "name": "MalformedNoUrl",
                  "behaviorHints": { "videoSize": {} }
                },
                {
                  "name": "SecondValid",
                  "description": "1080p 2.4 GB",
                  "url": "https://cdn.example.invalid/two.mp4",
                  "behaviorHints": { "videoSize": 2576980377 }
                }
              ]
            }
        """.trimIndent()
        val bundle = AddonManifestClient.parseStreamsJson(raw, providerId = "ex", addonName = "Example", json = json)
        assertThat(bundle.directPlayable).hasSize(2)
        val first = bundle.directPlayable[0]
        assertThat(first.url).isEqualTo("HTTPS://cdn.example.invalid/good.mkv")
        assertThat(first.headers).containsEntry("Referer", "https://ref.example.invalid/")
        assertThat(first.headers).containsEntry("X-Num", "42")
        assertThat(first.subtitles).hasSize(1)
        assertThat(first.subtitles.single().lang).isEqualTo("bn")
        assertThat(first.subtitles.single().label).isEqualTo("Bangla")
        assertThat(bundle.directPlayable[1].fileSizeBytes).isEqualTo(2_576_980_377L)
    }

    @Test
    fun parseSubtitlesJson_handlesNullsAndLanguageCodeFallbackAndCaseInsensitiveUrls() {
        val raw = """
            {
              "subtitles": [
                { "url": null, "lang": "eng" },
                { "url": "ftp://bad.example.invalid/a.srt", "lang": "eng" },
                { "url": "HTTPS://subs.example.invalid/a.vtt", "lang": null, "locale": "en-US", "name": "English CC" }
              ]
            }
        """.trimIndent()
        val subs = AddonManifestClient.parseSubtitlesJson(raw, json)
        assertThat(subs).hasSize(1)
        assertThat(subs.single().lang).isEqualTo("en-US")
        assertThat(subs.single().label).isEqualTo("English CC")
    }

    @Test
    fun parseManifestJson_survivesNumericAndNullOptionsAndDeduplicatesCatalogs() {
        val raw = """
            {
              "id": "robust.addon",
              "name": "Robust Addon",
              "version": "1.2.3",
              "types": ["movie", null],
              "idPrefixes": ["tt", null],
              "resources": ["stream", { "name": "meta", "types": ["movie", null] }],
              "catalogs": [
                {
                  "id": "by:year",
                  "type": "movie",
                  "name": "By Year",
                  "extra": [{ "name": "genre", "isRequired": false, "options": [2025, 2024, null, "Action"] }]
                },
                {
                  "id": "by:year",
                  "type": "movie",
                  "name": "Duplicate Catalog"
                }
              ]
            }
        """.trimIndent()
        val manifest = AddonManifestClient.parseManifestJson(raw, json)
        assertThat(manifest.catalogs).hasSize(1)
        assertThat(manifest.catalogs.single().genreOptions()).containsExactly("2025", "2024", "Action")
        assertThat(manifest.supportsResource("meta", "movie", "tt1160419")).isTrue()
        assertThat(manifest.supportsResource("subtitles", "movie", "tt1160419")).isFalse()
    }

    @Test
    fun parseMetaEnvelope_supportsTrailerKeyAndDirectUrl() {
        val withKey = """{ "meta": { "id": "tt1", "type": "movie", "name": "A", "trailers": [{ "key": "dQw4w9WgXcQ" }] } }"""
        val withUrl = """{ "meta": { "id": "tt2", "type": "movie", "name": "B", "trailers": [{ "url": "https://youtu.be/abc123" }] } }"""
        assertThat(AddonManifestClient.parseMetaEnvelopeJson(withKey, "s", json = json)?.trailerUrl)
            .isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertThat(AddonManifestClient.parseMetaEnvelopeJson(withUrl, "s", json = json)?.trailerUrl)
            .isEqualTo("https://youtu.be/abc123")
    }

    @Test
    fun normalizeManifestUrl_preservesHttpEncodesPipesAndUpgradesBareHost() {
        assertThat(AddonManifestClient.normalizeManifestUrl("http://192.168.1.5:7000/manifest.json"))
            .isEqualTo("http://192.168.1.5:7000/manifest.json")
        assertThat(AddonManifestClient.normalizeManifestUrl("https://torrentio.strem.fun/sort=qualitysize|qualityfilter=480p/manifest.json"))
            .isEqualTo("https://torrentio.strem.fun/sort=qualitysize%7Cqualityfilter=480p/manifest.json")
        assertThat(AddonManifestClient.normalizeManifestUrl("addon.example/config"))
            .isEqualTo("https://addon.example/config/manifest.json")
        assertThat(AddonManifestClient.normalizeManifestUrl("ftp://addon.example/manifest.json"))
            .isEqualTo("ftp://addon.example/manifest.json")
    }

    @Test
    fun resolveAddonInstanceId_keepsFirstIdAndDisambiguatesDuplicateManifestIds() {
        val urlA = "https://comet.example/cfgA/manifest.json"
        val urlB = "https://comet.example/cfgB/manifest.json"
        val first = AddonManifestClient.resolveAddonInstanceId(
            manifestId = "comet.addon",
            manifestUrl = urlA,
            existingIdByUrl = emptyMap(),
            takenIds = emptySet(),
        )
        assertThat(first).isEqualTo("comet.addon")

        val refreshSame = AddonManifestClient.resolveAddonInstanceId(
            manifestId = "comet.addon",
            manifestUrl = urlA,
            existingIdByUrl = mapOf(urlA to first),
            takenIds = setOf(first),
        )
        assertThat(refreshSame).isEqualTo(first)

        val second = AddonManifestClient.resolveAddonInstanceId(
            manifestId = "comet.addon",
            manifestUrl = urlB,
            existingIdByUrl = mapOf(urlA to first),
            takenIds = setOf(first),
        )
        assertThat(second).startsWith("comet.addon::")
        assertThat(second).isNotEqualTo(first)
    }

    @Test
    fun htmlAndPwaResponsesFailWithClearErrors() {
        val html = "<!doctype html><html><head><title>Deprecated</title></head></html>"
        val manifestErr = runCatching { AddonManifestClient.parseManifestJson(html, json) }.exceptionOrNull()
        assertThat(manifestErr?.message).contains("HTML instead of JSON")

        val streamErr = runCatching { AddonManifestClient.parseStreamsJson(html, "ex", "Ex", json) }.exceptionOrNull()
        assertThat(streamErr?.message).contains("HTML instead of JSON")

        val metaErr = runCatching { AddonManifestClient.parseMetaEnvelopeJson(html, "ex", json = json) }.exceptionOrNull()
        assertThat(metaErr?.message).contains("HTML instead of JSON")

        val pwa = """{"name":"AIOStreams","short_name":"AIO","start_url":".","icons":[]}"""
        val pwaErr = runCatching { AddonManifestClient.parseManifestJson(pwa, json) }.exceptionOrNull()
        assertThat(pwaErr?.message).contains("PWA manifest")
    }

    @Test
    fun parseStreamBundle_resolvesProtocolRelativeUrls() {
        val raw = """
            {
              "streams": [
                {
                  "name": "Direct",
                  "url": "//cdn.example.invalid/movie.mp4",
                  "subtitles": [{ "url": "//subs.example.invalid/en.vtt", "lang": "eng" }]
                }
              ]
            }
        """.trimIndent()
        val bundle = AddonManifestClient.parseStreamsJson(raw, "ex", "Example", json)
        assertThat(bundle.directPlayable.single().url).isEqualTo("https://cdn.example.invalid/movie.mp4")
        assertThat(bundle.directPlayable.single().subtitles.single().url).isEqualTo("https://subs.example.invalid/en.vtt")
    }

    @Test
    fun parseMetaEnvelopeJson_omitsFabricatedDefaultsAndParsesSeasonPosterAndExtrasCertification() {
        val raw = """
            {
              "meta": {
                "id": "kitsu:99999",
                "type": "anime",
                "name": "Example Anime",
                "app_extras": { "certification": "TV-MA" },
                "videos": [
                  {
                    "id": "kitsu:99999:1",
                    "season": 1,
                    "episode": 1,
                    "title": "Pilot",
                    "season_poster_path": "https://cdn.example.invalid/s1.jpg"
                  }
                ]
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, "kitsu", "Anime Kitsu", json)!!
        assertThat(item.year).isEqualTo(0)
        assertThat(item.language).isEmpty()
        assertThat(item.ageRating).isEqualTo("TV-MA")
        assertThat(item.seasons.single().episodes.single().stillUrl).isEqualTo("https://cdn.example.invalid/s1.jpg")
    }

    @Test
    fun parseMetaEnvelopeJson_classifiesKitsuAnimeSeriesAndMovieAndResolvesRelativeImages() {
        val kitsuSeries = """
            {
              "meta": {
                "id": "kitsu:7442",
                "type": "series",
                "animeType": "TV",
                "name": "Attack on Titan",
                "poster": "/img/aot-poster.jpg",
                "background": "img/aot-bg.jpg",
                "videos": [{ "id": "kitsu:7442:1", "season": 1, "episode": 1, "title": "Ep 1", "thumbnail": "/ep/1.jpg" }]
              }
            }
        """.trimIndent()
        val parsedSeries = AddonManifestClient.parseMetaEnvelopeJson(
            rawJson = kitsuSeries,
            sourceId = "kitsu",
            json = json,
            manifestUrl = "https://addon.example.invalid/stremio/manifest.json",
        )!!
        assertThat(parsedSeries.kind).isEqualTo(app.mythos.core.model.MediaKind.ANIME)
        assertThat(parsedSeries.posterUrl).isEqualTo("https://addon.example.invalid/img/aot-poster.jpg")
        assertThat(parsedSeries.backdropUrl).isEqualTo("https://addon.example.invalid/stremio/img/aot-bg.jpg")
        assertThat(parsedSeries.seasons.single().episodes.single().stillUrl).isEqualTo("https://addon.example.invalid/ep/1.jpg")

        val kitsuMovie = """
            {
              "meta": {
                "id": "kitsu:11614",
                "type": "movie",
                "animeType": "movie",
                "name": "Kimi no Na wa."
              }
            }
        """.trimIndent()
        val parsedMovie = AddonManifestClient.parseMetaEnvelopeJson(kitsuMovie, "kitsu", json = json)!!
        assertThat(parsedMovie.kind).isEqualTo(app.mythos.core.model.MediaKind.MOVIE)
    }

    @Test
    fun hasExplicitPrefixMatch_distinguishesPrefixSpecificFromCatchAllAddons() {
        val cinemeta = AddonManifestClient.parseManifestJson(
            """{"id":"com.linvo.cinemeta","name":"Cinemeta","version":"3.0","types":["movie","series"],"idPrefixes":["tt"],"resources":["catalog","meta"]}""",
            json,
        )
        val kitsu = AddonManifestClient.parseManifestJson(
            """{"id":"community.anime.kitsu","name":"Anime Kitsu","version":"0.0.10","types":["anime","movie","series"],"resources":["catalog","meta","subtitles"]}""",
            json,
        )
        assertThat(cinemeta.supportsResource("meta", "movie", "tt1160419")).isTrue()
        assertThat(cinemeta.hasExplicitPrefixMatch("meta", "movie", "tt1160419")).isTrue()
        assertThat(kitsu.supportsResource("meta", "movie", "tt1160419")).isTrue()
        assertThat(kitsu.hasExplicitPrefixMatch("meta", "movie", "tt1160419")).isFalse()
        assertThat(cinemeta.supportsResource("meta", "series", "kitsu:7442")).isFalse()
    }

    @Test
    fun parseMetaEnvelopeJson_rejectsEmptyCinemetaShellStub() {
        val raw = """{"meta":{"id":"tt99999999","type":"movie","behaviorHints":{"hasScheduledVideos":false}}}"""
        assertThat(AddonManifestClient.parseMetaEnvelopeJson(raw, "cinemeta", "Cinemeta", json)).isNull()
    }

    @Test
    fun parseMetaEnvelopeJson_rejectsPortraitSeasonPosterStillAndMergesDuplicateEpisodes() {
        val raw = """
            {
              "meta": {
                "id": "tt7771234",
                "type": "series",
                "name": "Duplicate Test Show",
                "poster": "https://cdn.example/poster/main.jpg",
                "background_image": "https://cdn.example/backdrop/main.jpg",
                "videos": [
                  {
                    "id": "tt7771234:1:1",
                    "season": 1,
                    "episode": 1,
                    "name": "Episode 1",
                    "title": "Pilot Hour",
                    "seasonPoster": "https://cdn.example/poster/season1.jpg",
                    "overview": "Short.",
                    "imdb_id": "tt7771234",
                    "imdbSeason": 1,
                    "imdbEpisode": 1
                  },
                  {
                    "id": "tt7771234:1:1",
                    "season": 1,
                    "episode": 1,
                    "name": "Episode 1",
                    "episode_thumbnail": "https://cdn.example/episodes/1_1.jpg",
                    "description": "Full extended episode description from secondary duplicate.",
                    "voteAverage": 8.4,
                    "runtime": "45 min"
                  }
                ]
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, "custom", "Custom", json)!!
        assertThat(item.backdropUrl).isEqualTo("https://cdn.example/backdrop/main.jpg")
        val ep = item.seasons.single().episodes.single()
        assertThat(ep.title).isEqualTo("Pilot Hour")
        assertThat(ep.stillUrl).isEqualTo("https://cdn.example/episodes/1_1.jpg")
        assertThat(ep.overview).isEqualTo("Full extended episode description from secondary duplicate.")
        assertThat(ep.rating).isEqualTo(8.4f)
        assertThat(ep.runtimeMinutes).isEqualTo(45)
        assertThat(ep.imdbId).isEqualTo("tt7771234")
    }

    @Test
    fun parseStreamBundle_doesNotFabricateReleaseTypeOrAudioWhenUntagged() {
        val resp = AddonStreamResponse(
            streams = listOf(
                AddonStreamDto(
                    name = "My Addon",
                    description = "Sample Video File",
                    url = "https://cdn.example/video.mkv",
                ),
            ),
        )
        val bundle = AddonManifestClient.parseStreamBundle(resp, providerId = "p1", addonName = "My Addon")
        val s = bundle.directPlayable.single()
        assertThat(s.releaseType).isEqualTo(app.mythos.core.model.SourceReleaseType.UNKNOWN)
        assertThat(s.audioLayout).isEmpty()
        assertThat(s.audioLanguages).isEmpty()
    }

    @Test
    fun parseMetaEnvelopeJson_ignoresPortraitCoverAsBackdropAndEmptyCastRole() {
        val raw = """
            {
              "meta": {
                "id": "anilist:101",
                "type": "series",
                "name": "Anime Test",
                "poster": "https://cdn.example/poster.jpg",
                "coverImage": "https://cdn.example/anime-cover-portrait.jpg",
                "cast": ["Actor One"]
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, "anime", "Anime Addon", json)!!
        assertThat(item.backdropUrl).isNull()
        assertThat(item.cast.single().name).isEqualTo("Actor One")
        assertThat(item.cast.single().role).isEmpty()
    }

    @Test
    fun parseMetaEnvelopeJson_handlesXperienceSeriesSchemaAndKeepsMissingEpisodeStillsNull() {
        // Real redacted schema captured live from Xperience addon (series + tvdb: + app_extras.cast + videos[]).
        val seriesRaw = """
            {
              "meta": {
                "id": "tt33043892",
                "imdb_id": "tt33043892",
                "type": "series",
                "name": "Dexter: Resurrection",
                "poster": "https://btttr.cc/poster-g/imdb/poster-default/tt33043892.jpg?tag=none",
                "background": "https://assets.fanart.tv/fanart/dexter-resurrection-6af41c5ba9af0.jpg",
                "logo": "https://assets.fanart.tv/fanart/dexter-resurrection-68a1b3bfa56e0.png",
                "cast": ["Michael C. Hall"],
                "app_extras": {
                  "cast": [
                    {
                      "name": "Michael C. Hall",
                      "character": "Dexter Morgan",
                      "photo": "https://image.tmdb.org/t/p/w276_and_h350_face/7VLHqXS3Vg67rFWN5NThFYvlaau.jpg"
                    }
                  ],
                  "seasonPosters": { "1": "https://cdn.example/poster/season1.jpg" }
                },
                "videos": [
                  {
                    "id": "tt33043892:1:1",
                    "season": 1,
                    "episode": 1,
                    "title": "A Beating Heart...",
                    "overview": "Dexter Morgan awakens from a ten-week coma.",
                    "thumbnail": "https://image.tmdb.org/t/p/w780/cdxZjP0S2K1FGO3NiXbQAM6TqwS.jpg",
                    "released": "2025-07-13T12:00:00.000Z",
                    "runtime": "52 min"
                  }
                ]
              }
            }
        """.trimIndent()
        val series = AddonManifestClient.parseMetaEnvelopeJson(seriesRaw, "xperience", "Xperience", json)!!
        assertThat(series.posterUrl).isEqualTo("https://btttr.cc/poster-g/imdb/poster-default/tt33043892.jpg?tag=none")
        assertThat(series.backdropUrl).isEqualTo("https://assets.fanart.tv/fanart/dexter-resurrection-6af41c5ba9af0.jpg")
        assertThat(series.logoUrl).isEqualTo("https://assets.fanart.tv/fanart/dexter-resurrection-68a1b3bfa56e0.png")
        assertThat(series.cast.single().role).isEqualTo("Dexter Morgan")
        assertThat(series.cast.single().avatarUrl).isEqualTo("https://image.tmdb.org/t/p/w276_and_h350_face/7VLHqXS3Vg67rFWN5NThFYvlaau.jpg")
        val ep1 = series.seasons.single().episodes.single()
        assertThat(ep1.title).isEqualTo("A Beating Heart...")
        assertThat(ep1.stillUrl).isEqualTo("https://image.tmdb.org/t/p/w780/cdxZjP0S2K1FGO3NiXbQAM6TqwS.jpg")
        assertThat(ep1.runtimeMinutes).isEqualTo(52)
        assertThat(ep1.airDate).isEqualTo("2025-07-13")

        val tvdbRaw = """
            {
              "meta": {
                "id": "tvdb:482108",
                "type": "series",
                "name": "MURDER USA",
                "poster": "https://artworks.thetvdb.com/banners/v4/series/482108/posters/6a9ad17504f06.jpg",
                "background": "https://artworks.thetvdb.com/banners/v4/series/482108/backgrounds/6a9ad0e152e61.jpg",
                "videos": [
                  {
                    "id": "tvdb:482108:1:1",
                    "season": 1,
                    "episode": 1,
                    "title": "Fort Worth: The Car Lot Murders",
                    "overview": "A Texas dealership disappearance becomes a shocking triple murder case.",
                    "released": "2026-08-20T12:00:00.000Z",
                    "runtime": "44 min"
                  }
                ]
              }
            }
        """.trimIndent()
        val tvdb = AddonManifestClient.parseMetaEnvelopeJson(tvdbRaw, "xperience", "Xperience", json)!!
        assertThat(tvdb.backdropUrl).isEqualTo("https://artworks.thetvdb.com/banners/v4/series/482108/backgrounds/6a9ad0e152e61.jpg")
        assertThat(tvdb.logoUrl).isNull()
        assertThat(tvdb.seasons.single().episodes.single().stillUrl).isNull()
    }
}
