package app.mythos.core.sources.plugin

import app.mythos.core.model.HdrFormat
import app.mythos.core.model.PluginProviderPlayStat
import app.mythos.core.model.ScraperInfo
import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.VideoCodec
import app.mythos.core.model.VideoResolution
import app.mythos.core.model.indexOfPluginBingeMatch
import app.mythos.core.model.jsPluginMediaType
import app.mythos.core.model.orderForPluginPlayback
import app.mythos.core.model.planPluginRun
import app.mythos.core.model.pluginBingeGroup
import app.mythos.core.model.pluginBingeGroupMatches
import app.mythos.core.model.scraperIdFromPluginBingeGroup
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PluginSupportTest {

    @Test
    fun urlAndShortCodeHelpers_matchNuvioParity() {
        assertThat(PluginJsonParser.isShortCode("cspr")).isTrue()
        assertThat(PluginJsonParser.isShortCode("bdix-01")).isTrue()
        assertThat(PluginJsonParser.isShortCode("https://example.com")).isFalse()
        assertThat(PluginJsonParser.isShortCode("example.com/manifest.json")).isFalse()

        assertThat(PluginJsonParser.sanitizeScheme("nuvio://repo.example.com/v1"))
            .isEqualTo("https://repo.example.com/v1")
        assertThat(PluginJsonParser.sanitizeScheme("http://10.16.100.244/plugin"))
            .isEqualTo("http://10.16.100.244/plugin")
        assertThat(PluginJsonParser.canonicalizeManifestUrl("https://repo.example.com/"))
            .isEqualTo("https://repo.example.com/manifest.json")
        assertThat(PluginJsonParser.canonicalizeManifestUrl("https://repo.example.com/manifest.json"))
            .isEqualTo("https://repo.example.com/manifest.json")
        assertThat(
            PluginJsonParser.resolveScraperCodeUrl(
                "https://repo.example.com/plugins/manifest.json",
                "./providers/demo.js",
            )
        ).isEqualTo("https://repo.example.com/plugins/providers/demo.js")
        assertThat(
            PluginJsonParser.resolveScraperCodeUrl(
                "https://repo.example.com/plugins/manifest.json",
                "https://cdn.example.com/demo.js",
            )
        ).isEqualTo("https://cdn.example.com/demo.js")
    }

    @Test
    fun parseManifest_acceptsCommunityManifestsAndDefaults() {
        val raw = """
            {
              "name": "BDIX Community",
              "version": "2.1.0",
              "description": "Local FTP scrapers",
              "scrapers": [
                {
                  "id": "circleftp",
                  "name": "CircleFTP",
                  "filename": "providers/circleftp.js",
                  "supportedTypes": ["movie", "series"],
                  "contentLanguage": "bn",
                  "supportedFormats": ["mp4", "mkv"]
                }
              ]
            }
        """.trimIndent()

        val manifest = PluginJsonParser.parseManifest(raw)
        assertThat(manifest).isNotNull()
        assertThat(manifest!!.name).isEqualTo("BDIX Community")
        assertThat(manifest.scrapers).hasSize(1)
        val s = manifest.scrapers.first()
        assertThat(s.id).isEqualTo("circleftp")
        assertThat(s.enabled).isTrue()
        assertThat(s.contentLanguage).containsExactly("bn")
        assertThat(s.formats).containsExactly("mp4", "mkv")
    }

    @Test
    fun parseResults_preservesSubtitlesHeadersAndBehaviorHints() {
        val raw = """
            [
              {
                "name": "FastMirror",
                "title": "Inception 2010 2160p HDR10 HEVC",
                "url": "https://cdn.example.com/inception.m3u8",
                "quality": "4K",
                "size": "14.5 GB",
                "language": "English",
                "headers": {"Referer": "https://example.com/", "User-Agent": "CustomUA"},
                "subtitles": [
                  {"id": "sub1", "url": "https://subs.example.com/en.vtt", "language": "en", "name": "English CC"}
                ],
                "behaviorHints": {
                  "audioDelayMs": 250,
                  "audioDelayLanguage": "en",
                  "clearKeys": {"kid1": "key1"}
                }
              },
              {
                "title": "Broken",
                "url": "[object Object]"
              },
              {
                "title": "NestedUrl",
                "url": {"url": "http://10.16.100.244/movie.mp4"}
              }
            ]
        """.trimIndent()

        val results = PluginJsonParser.parseResults(raw)
        assertThat(results).hasSize(2)
        val first = results[0]
        assertThat(first.url).isEqualTo("https://cdn.example.com/inception.m3u8")
        assertThat(first.headers).containsEntry("Referer", "https://example.com/")
        assertThat(first.subtitles).hasSize(1)
        assertThat(first.subtitles[0].lang).isEqualTo("en")
        assertThat(first.subtitles[0].label).isEqualTo("English CC")
        assertThat(first.audioDelayMs).isEqualTo(250L)
        assertThat(first.audioDelayLanguage).isEqualTo("en")
        assertThat(first.clearKeys).containsEntry("kid1", "key1")
        assertThat(results[1].url).isEqualTo("http://10.16.100.244/movie.mp4")

        val scraper = ScraperInfo(
            id = "repo1:fastmirror",
            repositoryId = "repo1",
            name = "FastMirror",
            filename = "fast.js",
            supportedTypes = listOf("movie"),
        )
        val cand = PluginJsonParser.toStreamCandidate(
            result = first,
            scraper = scraper,
            repoName = "My Repo",
            groupByRepository = false,
        )
        assertThat(cand.providerId).isEqualTo("plugin:repo1:fastmirror")
        assertThat(cand.bingeGroup).startsWith("local-plugin-repo1:fastmirror|")
        assertThat(cand.resolution).isEqualTo(VideoResolution.UHD_4K)
        assertThat(cand.hdr).isEqualTo(HdrFormat.HDR10)
        assertThat(cand.codec).isEqualTo(VideoCodec.HEVC)
        assertThat(cand.releaseType).isEqualTo(SourceReleaseType.HLS_ADAPTIVE)
        assertThat(cand.fileSizeBytes).isGreaterThan(14L * 1024 * 1024 * 1024)
        assertThat(cand.subtitles).hasSize(1)
        assertThat(cand.headers).containsEntry("Referer", "https://example.com/")

        val grouped = PluginJsonParser.toStreamCandidate(
            result = first,
            scraper = scraper,
            repoName = "My Repo",
            groupByRepository = true,
        )
        assertThat(grouped.providerId).isEqualTo("plugin-repo:repo1")
        assertThat(grouped.providerName).isEqualTo("My Repo")
    }

    @Test
    fun parseSettingsLayout_supportsOnSettingsSchemas() {
        val raw = """
            [
              {"key": "domain", "label": "Mirror Domain", "type": "text", "default": "https://mirror.one"},
              {"id": "useHd", "name": "Prefer HD", "type": "boolean", "defaultValue": true},
              {"key": "server", "label": "Region", "type": "select", "options": [{"label": "Asia", "value": "as"}, "eu"]}
            ]
        """.trimIndent()
        val fields = PluginJsonParser.parseSettingsLayout(raw)
        assertThat(fields).hasSize(3)
        assertThat(fields[0].key).isEqualTo("domain")
        assertThat(fields[0].defaultValue).isEqualTo("https://mirror.one")
        assertThat(fields[1].type).isEqualTo("toggle")
        assertThat(fields[1].defaultValue).isEqualTo("true")
        assertThat(fields[2].options.map { it.value }).containsExactly("as", "eu")
    }

    @Test
    fun bingeGroupAndRunOrdering_matchNuvioLogic() {
        val bg1 = pluginBingeGroup("r:s1", "https://a/ep1_1080p.mkv", "Show", "Ep 1 1080p EN", "en", "1080p")
        val bg2 = pluginBingeGroup("r:s1", "https://a/ep2_1080p.mkv", "Show", "Ep 2 1080p EN", "en", "1080p")
        val bgOther = pluginBingeGroup("r:s2", "https://b/ep2_720p.mkv", "Show", "Ep 2 720p EN", "en", "720p")

        assertThat(scraperIdFromPluginBingeGroup(bg1)).isEqualTo("r:s1")
        assertThat(pluginBingeGroupMatches(bg2, bg1)).isTrue()
        assertThat(indexOfPluginBingeMatch(bg1, listOf(bgOther, bg2))).isEqualTo(1)
        assertThat(jsPluginMediaType("series", listOf("tv"), 1, 2)).isEqualTo("tv")
        assertThat(jsPluginMediaType("anime", listOf("anime"), 1, 1)).isEqualTo("anime")
        assertThat(jsPluginMediaType("movie", listOf("movie"), null, null)).isEqualTo("movie")

        val stats = mapOf("b" to PluginProviderPlayStat(playCount = 5, lastPlayedAtMs = 100L))
        assertThat(listOf("a", "b", "c").orderForPluginPlayback({ it }, null, stats)).containsExactly("b", "a", "c").inOrder()
        val plan = listOf("a", "b", "c").planPluginRun({ it }, bg1.replace("r:s1", "c"), stats, preferredOnly = true)
        assertThat(plan.preferred).isEqualTo("c")
        assertThat(plan.others).containsExactly("b", "a").inOrder()
    }

    @Test
    fun jsBindings_containsAllRequiredNuvioPolyfills() {
        val code = PluginJsBindings.staticPolyfillCode("MYTHOS/1.8.58")
        listOf(
            "globalThis.SCRAPER_ID",
            "globalThis.SCRAPER_SETTINGS",
            "globalThis.TMDB_API_KEY",
            "__plugin_sleep",
            "setTimeout",
            "setInterval",
            "TextEncoder",
            "TextDecoder",
            "AbortController",
            "atob",
            "btoa",
            "__native_fetch",
            "URLSearchParams",
            "cheerio",
            "crypto-js",
            "cheerio-without-node-native",
            "react-native-cheerio",
            "replaceAll",
            "fromEntries",
        ).forEach { token ->
            assertThat(code).contains(token)
        }
        assertThat(PluginJsBindings.staticCallCode).contains("getStreams")
        assertThat(PluginJsBindings.staticSettingsCallCode).contains("onSettings")
    }
}
