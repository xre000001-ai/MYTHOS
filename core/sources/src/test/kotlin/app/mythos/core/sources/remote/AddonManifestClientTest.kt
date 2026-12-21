package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test
import java.io.BufferedReader
import java.io.EOFException
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.concurrent.thread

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
    fun parseStreamBundle_resolvesRelativeUrlsAgainstManifestUrl() {
        val raw = """
            {
              "streams": [
                {
                  "name": "Relative Direct",
                  "url": "/media/1080p.m3u8",
                  "subtitles": [{ "url": "subs/en.vtt", "lang": "en" }]
                },
                {
                  "name": "Relative External",
                  "externalUrl": "/watch/item-1"
                }
              ]
            }
        """.trimIndent()
        val bundle = AddonManifestClient.parseStreamsJson(
            rawJson = raw,
            providerId = "ex",
            addonName = "Example",
            json = json,
            manifestUrl = "https://addon.example.invalid/v1/manifest.json",
        )
        assertThat(bundle.directPlayable.single().url).isEqualTo("https://addon.example.invalid/media/1080p.m3u8")
        assertThat(bundle.directPlayable.single().subtitles.single().url).isEqualTo("https://addon.example.invalid/v1/subs/en.vtt")
        assertThat(bundle.externalLinks.single().externalUrl).isEqualTo("https://addon.example.invalid/watch/item-1")
    }

    @Test
    fun parseSubtitlesJson_resolvesRelativeUrlsAgainstManifestUrl() {
        val raw = """
            {
              "subtitles": [
                { "url": "/subs/en.vtt", "lang": "eng" },
                { "url": "tracks/bn.srt", "lang": "ben" }
              ]
            }
        """.trimIndent()
        val subs = AddonManifestClient.parseSubtitlesJson(
            rawJson = raw,
            json = json,
            manifestUrl = "https://addon.example.invalid/v1/manifest.json",
        )
        assertThat(subs.map { it.url }).containsExactly(
            "https://addon.example.invalid/subs/en.vtt",
            "https://addon.example.invalid/v1/tracks/bn.srt",
        ).inOrder()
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
    fun parseMetaEnvelopeJson_matchesNuvioMetaDetailsParserFields() {
        val raw = """
            {
              "meta": {
                "id": "tt33043892",
                "type": "series",
                "name": "Sample Series",
                "poster": "https://cdn.example/poster.jpg",
                "background": "https://cdn.example/bg.jpg",
                "app_extras": {
                  "certificationLocal": "TV-14",
                  "directors": ["Dir Extra"],
                  "writers": ["Writer Extra"],
                  "cast": [{ "name": "Lead Actor", "character": "Hero", "photo": "https://cdn.example/lead.jpg" }]
                },
                "links": [
                  { "name": "Screenplay Person", "category": "screenplay", "url": "stremio:///search" },
                  { "name": "Guest Actor", "category": "actor", "url": "stremio:///search" }
                ]
              }
            }
        """.trimIndent()
        val item = AddonManifestClient.parseMetaEnvelopeJson(raw, "xp", "Xperience", json)!!
        assertThat(item.ageRating).isEqualTo("TV-14")
        assertThat(item.directors).containsExactly("Dir Extra")
        assertThat(item.writers).containsExactly("Writer Extra", "Screenplay Person").inOrder()
        assertThat(item.cast.map { it.name }).containsExactly("Lead Actor", "Guest Actor").inOrder()
        assertThat(item.cast[0].role).isEqualTo("Hero")
        assertThat(item.cast[1].role).isEmpty()
    }

    @Test
    fun retryHelpers_handleRetryAfterAndTransientCodesCorrectly() {
        assertThat(AddonManifestClient.DEFAULT_USER_AGENT).isNotEmpty()
        assertThat(AddonManifestClient.parseRetryAfterMs(null)).isNull()
        assertThat(AddonManifestClient.parseRetryAfterMs("   ")).isNull()
        assertThat(AddonManifestClient.parseRetryAfterMs("-5")).isNull()
        assertThat(AddonManifestClient.parseRetryAfterMs("Wed, 21 Oct 2026 07:28:00 GMT")).isNull()
        assertThat(AddonManifestClient.parseRetryAfterMs("0")).isEqualTo(0L)
        assertThat(AddonManifestClient.parseRetryAfterMs("2")).isEqualTo(2_000L)
        assertThat(AddonManifestClient.parseRetryAfterMs("120")).isEqualTo(60_000L)

        assertThat(AddonManifestClient.isRetryableHttpStatus(408)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(429)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(502)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(503)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(504)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(520)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(521)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(522)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(523)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(524)).isTrue()
        assertThat(AddonManifestClient.isRetryableHttpStatus(400)).isFalse()
        assertThat(AddonManifestClient.isRetryableHttpStatus(403)).isFalse()
        assertThat(AddonManifestClient.isRetryableHttpStatus(404)).isFalse()
        assertThat(AddonManifestClient.isRetryableHttpStatus(500)).isFalse()

        assertThat(AddonManifestClient.computeRetryDelayMs(429, null)).isEqualTo(800L)
        assertThat(AddonManifestClient.computeRetryDelayMs(429, 0L)).isEqualTo(300L)
        assertThat(AddonManifestClient.computeRetryDelayMs(429, 1_500L)).isEqualTo(1_500L)
        assertThat(AddonManifestClient.computeRetryDelayMs(429, 2_000L)).isNull()
        assertThat(AddonManifestClient.computeRetryDelayMs(429, 20_000L)).isNull()
        assertThat(AddonManifestClient.computeRetryDelayMs(503, null)).isEqualTo(250L)
        assertThat(AddonManifestClient.computeRetryDelayMs(522, null)).isEqualTo(250L)
        assertThat(AddonManifestClient.computeRetryDelayMs(404, null)).isNull()
        assertThat(AddonManifestClient.computeRetryDelayMs(403, null)).isNull()

        assertThat(AddonManifestClient.isRetryableIoFailure(SocketTimeoutException("timeout"))).isTrue()
        assertThat(AddonManifestClient.isRetryableIoFailure(IOException("reset"))).isTrue()
        assertThat(AddonManifestClient.isRetryableIoFailure(SSLException("Connection reset by peer"))).isTrue()
        assertThat(AddonManifestClient.isRetryableIoFailure(SSLException("read failed", EOFException("eof")))).isTrue()
        assertThat(AddonManifestClient.isRetryableIoFailure(UnknownHostException("nxdomain"))).isFalse()
        assertThat(AddonManifestClient.isRetryableIoFailure(SSLException("cert error"))).isFalse()
        assertThat(AddonManifestClient.isRetryableIoFailure(SSLPeerUnverifiedException("bad host"))).isFalse()
        assertThat(AddonManifestClient.isRetryableIoFailure(IllegalStateException("bad json"))).isFalse()
    }

    private data class MiniHttpResponse(
        val statusCode: Int,
        val reason: String,
        val body: String,
        val headers: Map<String, String> = emptyMap(),
    )

    private fun withMiniHttpServer(
        handler: (path: String, headers: Map<String, String>) -> MiniHttpResponse,
        block: suspend (port: Int) -> Unit,
    ) = runBlocking {
        val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val acceptThread = thread(isDaemon = true, name = "mini-http-server") {
            while (!serverSocket.isClosed) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: SocketException) {
                    break
                }
                thread(isDaemon = true, name = "mini-http-conn") {
                    socket.use { s ->
                        val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                        val requestLine = reader.readLine() ?: return@use
                        val path = requestLine.split(" ").getOrNull(1).orEmpty()
                        val reqHeaders = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            val colon = line.indexOf(':')
                            if (colon > 0) {
                                reqHeaders[line.substring(0, colon).trim().lowercase()] =
                                    line.substring(colon + 1).trim()
                            }
                        }
                        val resp = handler(path, reqHeaders)
                        val bodyBytes = resp.body.toByteArray(Charsets.UTF_8)
                        val headerText = buildString {
                            append("HTTP/1.1 ").append(resp.statusCode).append(' ').append(resp.reason).append("\r\n")
                            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
                            append("Connection: close\r\n")
                            resp.headers.forEach { (k, v) -> append(k).append(": ").append(v).append("\r\n") }
                            append("\r\n")
                        }
                        val out = s.getOutputStream()
                        out.write(headerText.toByteArray(Charsets.UTF_8))
                        out.write(bodyBytes)
                        out.flush()
                    }
                }
            }
        }
        try {
            block(serverSocket.localPort)
        } finally {
            serverSocket.close()
            acceptThread.join(1_000L)
        }
    }

    @Test
    fun fetchMeta_sendsUserAgent_andRetriesOnceOnTransient503() {
        val attempts = AtomicInteger(0)
        val seenUa = AtomicReference<String?>()
        val seenCacheControl = AtomicReference<String?>()
        withMiniHttpServer(
            handler = { _, headers ->
                seenUa.set(headers["user-agent"])
                seenCacheControl.set(headers["cache-control"])
                if (attempts.incrementAndGet() == 1) {
                    MiniHttpResponse(503, "Service Unavailable", "temporarily unavailable")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"tt1234567","type":"movie","name":"Retry Success"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val result = client.fetchMeta("movie", "tt1234567", sourceId = "srv", sourceName = "Srv", forceRefresh = true)
                assertThat(result.isSuccess).isTrue()
                assertThat(result.getOrThrow().title).isEqualTo("Retry Success")
                assertThat(attempts.get()).isEqualTo(2)
                assertThat(seenUa.get()).isEqualTo(AddonManifestClient.DEFAULT_USER_AGENT)
                assertThat(seenCacheControl.get()).isEqualTo("no-cache")
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_failsFastOnLongRetryAfter429_andDoesNotRetry403Html() {
        val attempts429 = AtomicInteger(0)
        val attempts403 = AtomicInteger(0)
        withMiniHttpServer(
            handler = { path, _ ->
                if (path.contains("tt429")) {
                    attempts429.incrementAndGet()
                    MiniHttpResponse(
                        statusCode = 429,
                        reason = "Too Many Requests",
                        body = """{"error":"rate limited"}""",
                        headers = mapOf("Retry-After" to "20", "Content-Type" to "application/json"),
                    )
                } else {
                    attempts403.incrementAndGet()
                    MiniHttpResponse(
                        statusCode = 403,
                        reason = "Forbidden",
                        body = "<html><body>Cloudflare challenge</body></html>",
                        headers = mapOf("Content-Type" to "text/html"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res429 = client.fetchMeta("movie", "tt429")
                assertThat(res429.isFailure).isTrue()
                val err429 = res429.exceptionOrNull() as AddonHttpException
                assertThat(err429.statusCode).isEqualTo(429)
                assertThat(err429.retryAfterMs).isEqualTo(20_000L)
                assertThat(attempts429.get()).isEqualTo(1)

                val res403 = client.fetchMeta("movie", "tt403")
                assertThat(res403.isFailure).isTrue()
                val err403 = res403.exceptionOrNull() as AddonHttpException
                assertThat(err403.statusCode).isEqualTo(403)
                assertThat(attempts403.get()).isEqualTo(1)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_retriesOnceOnShortRetryAfter429() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() == 1) {
                    MiniHttpResponse(
                        statusCode = 429,
                        reason = "Too Many Requests",
                        body = """{"error":"slow down"}""",
                        headers = mapOf("Retry-After" to "1", "Content-Type" to "application/json"),
                    )
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"ttshort429","type":"movie","name":"Recovered"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("movie", "ttshort429")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().title).isEqualTo("Recovered")
                assertThat(attempts.get()).isEqualTo(2)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_recoversOnThirdAttemptAfterTwoTransient503s() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() <= 2) {
                    MiniHttpResponse(503, "Service Unavailable", "temporarily unavailable")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"ttretry3","type":"movie","name":"Recovered On 3rd"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("movie", "ttretry3")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().title).isEqualTo("Recovered On 3rd")
                assertThat(attempts.get()).isEqualTo(3)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_recoversOnFifthAttemptAfterFourTransient503s() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() <= 4) {
                    MiniHttpResponse(503, "Service Unavailable", "temporarily unavailable")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"ttretry5","type":"movie","name":"Recovered On 5th"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("movie", "ttretry5")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().title).isEqualTo("Recovered On 5th")
                assertThat(attempts.get()).isEqualTo(5)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_recoversOnSeventhAttemptAfterSixTransient503s() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() <= 6) {
                    MiniHttpResponse(503, "Service Unavailable", "temporarily unavailable")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"ttretry7","type":"movie","name":"Recovered On 7th"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("movie", "ttretry7")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().title).isEqualTo("Recovered On 7th")
                assertThat(attempts.get()).isEqualTo(7)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchCatalog_recoversAfterCloudflare522() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() <= 2) {
                    MiniHttpResponse(522, "Origin Connection Time-out", "cf 522")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"metas":[{"id":"ttcf522","type":"movie","name":"CF Recovered"}]}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchCatalog("movie", "top")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().first().title).isEqualTo("CF Recovered")
                assertThat(attempts.get()).isEqualTo(3)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchStreamBundle_retriesOnTransient502AndRecovers() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() == 1) {
                    MiniHttpResponse(502, "Bad Gateway", "bad gateway")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"streams":[{"name":"Test","title":"1080p","url":"https://example.com/v.mp4"}]}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchStreamBundle("movie", "ttstream502", "TestAddon")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().directPlayable).hasSize(1)
                assertThat(attempts.get()).isEqualTo(2)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun parseMetaEnvelopeJson_acceptsCommonAddonBackdropAliasesAndRejectsPosterUrls() {
        val rawLandscape = """
            {"meta":{"id":"tt1111111","type":"movie","name":"Alias Film","poster":"https://cdn.example.com/poster/p.jpg","landscape":"https://cdn.example.com/art/wide.jpg"}}
        """.trimIndent()
        val parsedLandscape = AddonManifestClient.parseMetaEnvelopeJson(rawLandscape, "srv", "Srv", json)
        assertThat(parsedLandscape?.backdropUrl).isEqualTo("https://cdn.example.com/art/wide.jpg")

        val rawBackdropUrl = """
            {"meta":{"id":"tt2222222","type":"movie","name":"Alias Film 2","poster":"https://cdn.example.com/poster/p.jpg","backdropUrl":"https://cdn.example.com/backdrop/hero.jpg"}}
        """.trimIndent()
        val parsedBackdropUrl = AddonManifestClient.parseMetaEnvelopeJson(rawBackdropUrl, "srv", "Srv", json)
        assertThat(parsedBackdropUrl?.backdropUrl).isEqualTo("https://cdn.example.com/backdrop/hero.jpg")

        val rawBanner = """
            {"meta":{"id":"kitsu:42","type":"series","name":"Anime Show","poster":"https://cdn.example.com/poster/p.jpg","bannerImage":"https://cdn.example.com/banner/show.jpg"}}
        """.trimIndent()
        val parsedBanner = AddonManifestClient.parseMetaEnvelopeJson(rawBanner, "kitsu", "Kitsu", json)
        assertThat(parsedBanner?.backdropUrl).isEqualTo("https://cdn.example.com/banner/show.jpg")

        val rawPosterDup = """
            {"meta":{"id":"tt3333333","type":"movie","name":"Dup Film","poster":"https://image.tmdb.org/t/p/w500/same.jpg","background_image":"https://image.tmdb.org/t/p/w1280/same.jpg"}}
        """.trimIndent()
        val parsedPosterDup = AddonManifestClient.parseMetaEnvelopeJson(rawPosterDup, "srv", "Srv", json)
        assertThat(parsedPosterDup?.backdropUrl).isNull()
    }

    @Test
    fun fetchMeta_recoversOnNinthAttemptAfterEightTransient503s() {
        val attempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { _, _ ->
                if (attempts.incrementAndGet() <= 8) {
                    MiniHttpResponse(503, "Service Unavailable", "temporarily unavailable")
                } else {
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"meta":{"id":"ttretry9","type":"movie","name":"Recovered On 9th"}}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("movie", "ttretry9")
                assertThat(res.isSuccess).isTrue()
                assertThat(res.getOrThrow().title).isEqualTo("Recovered On 9th")
                assertThat(attempts.get()).isEqualTo(9)
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun fetchMeta_normalizesUppercaseTypeTrimsIdAndSendsNoCache() {
        val capturedPath = AtomicReference("")
        val capturedCacheControl = AtomicReference<String?>()
        withMiniHttpServer(
            handler = { path, headers ->
                capturedPath.set(path)
                capturedCacheControl.set(headers["cache-control"])
                MiniHttpResponse(
                    statusCode = 200,
                    reason = "OK",
                    body = """{"meta":{"id":"tt12345","type":"series","name":"Normalized Series"}}""",
                    headers = mapOf("Content-Type" to "application/json"),
                )
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val res = client.fetchMeta("SERIES", "  tt12345  ", forceRefresh = false)
                assertThat(res.isSuccess).isTrue()
                assertThat(capturedPath.get()).isEqualTo("/meta/series/tt12345.json")
                assertThat(capturedCacheControl.get()).isEqualTo("no-cache")
            } finally {
                http.close()
            }
        }
    }

    @Test
    fun parseMetaEnvelopeJson_rejectsShellStubWhereNameEqualsId() {
        val raw = """{"meta":{"id":"tt99999999","type":"movie","name":"tt99999999"}}"""
        assertThat(AddonManifestClient.parseMetaEnvelopeJson(raw, "srv", "Srv", json)).isNull()

        val rawBlankName = """{"meta":{"id":"tt88888888","type":"series","title":"   "}}"""
        assertThat(AddonManifestClient.parseMetaEnvelopeJson(rawBlankName, "srv", "Srv", json)).isNull()
    }

    @Test
    fun fetchMeta_retriesTransientHttp200ErrorEnvelopeAndFailsFastOnPermanentErrorEnvelope() {
        val transientAttempts = AtomicInteger(0)
        val permanentAttempts = AtomicInteger(0)
        withMiniHttpServer(
            handler = { path, _ ->
                if (path.contains("ttenvok")) {
                    if (transientAttempts.incrementAndGet() <= 2) {
                        MiniHttpResponse(
                            statusCode = 200,
                            reason = "OK",
                            body = """{"error":"upstream timeout, try again"}""",
                            headers = mapOf("Content-Type" to "application/json"),
                        )
                    } else {
                        MiniHttpResponse(
                            statusCode = 200,
                            reason = "OK",
                            body = """{"meta":{"id":"ttenvok","type":"movie","name":"Recovered From Envelope"}}""",
                            headers = mapOf("Content-Type" to "application/json"),
                        )
                    }
                } else {
                    permanentAttempts.incrementAndGet()
                    MiniHttpResponse(
                        statusCode = 200,
                        reason = "OK",
                        body = """{"error":"invalid license key"}""",
                        headers = mapOf("Content-Type" to "application/json"),
                    )
                }
            },
        ) { port ->
            val http = HttpClient(OkHttp)
            try {
                val client = AddonManifestClient(
                    httpClient = http,
                    manifestUrl = "http://127.0.0.1:$port/manifest.json",
                    json = json,
                )
                val recovered = client.fetchMeta("movie", "ttenvok")
                assertThat(recovered.isSuccess).isTrue()
                assertThat(recovered.getOrThrow().title).isEqualTo("Recovered From Envelope")
                assertThat(transientAttempts.get()).isEqualTo(3)

                val permanent = client.fetchMeta("movie", "ttenvbad")
                assertThat(permanent.isFailure).isTrue()
                assertThat(permanent.exceptionOrNull()?.message).contains("invalid license key")
                assertThat(permanentAttempts.get()).isEqualTo(1)
            } finally {
                http.close()
            }
        }
    }
}
