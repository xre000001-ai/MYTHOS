package app.mythos.core.sources

import app.mythos.core.model.AddonCatalogExtra
import app.mythos.core.model.AddonCatalogSpec
import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.ReleaseUpdateChecker
import app.mythos.core.sources.remote.TmdbParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancementsV1850Test {

    @Test
    fun tmdbParserExtractsStudiosNetworksArtworkAndSeasonPosters() {
        val raw = """
            {
              "id": 1396,
              "name": "Breaking Bad",
              "original_name": "Breaking Bad",
              "first_air_date": "2008-01-20",
              "overview": "Chemistry teacher.",
              "vote_average": 9.5,
              "poster_path": "/poster.jpg",
              "backdrop_path": "/backdrop.jpg",
              "production_companies": [
                {"id": 2605, "name": "High Bridge Productions", "logo_path": "/hb.png", "origin_country": "US"},
                {"id": 11073, "name": "Sony Pictures Television", "logo_path": null, "origin_country": "US"},
                {"name": "  "}
              ],
              "networks": [
                {"id": 174, "name": "AMC", "logo_path": "/amc.png", "origin_country": "US"},
                {"id": 174, "name": "AMC", "logo_path": "/amc.png", "origin_country": "US"}
              ],
              "images": {
                "backdrops": [
                  {"file_path": "/art1.jpg"},
                  {"file_path": "/art2.jpg"},
                  {"file_path": "/art1.jpg"}
                ]
              },
              "seasons": [
                {"season_number": 0, "poster_path": "/special.jpg"},
                {"season_number": 2, "poster_path": "/s2.jpg"},
                {"season_number": 1, "poster_path": "/s1.jpg"}
              ]
            }
        """.trimIndent()
        val obj = Json.parseToJsonElement(raw).jsonObject
        val parsed = TmdbParser.parseDetails(obj, "series", "tmdb:1396", "2026-12-19")
        assertNotNull(parsed)
        assertEquals(listOf("High Bridge Productions", "Sony Pictures Television"), parsed!!.studios)
        assertEquals(listOf("AMC"), parsed.networks)
        assertEquals(2, parsed.studioBadges.size)
        assertEquals("https://image.tmdb.org/t/p/w500/hb.png", parsed.studioBadges[0].logoUrl)
        assertNull(parsed.studioBadges[1].logoUrl)
        assertEquals(1, parsed.networkBadges.size)
        assertEquals("https://image.tmdb.org/t/p/w500/amc.png", parsed.networkBadges[0].logoUrl)
        assertEquals(2, parsed.artworkUrls.size)
        assertTrue(parsed.artworkUrls[0].endsWith("/art1.jpg"))
        assertEquals(3, parsed.seasonPosters.size)
        assertEquals(1, parsed.seasonPosters[0].first)
        assertTrue(parsed.seasonPosters[0].second.endsWith("/s1.jpg"))
        assertEquals(2, parsed.seasonPosters[1].first)
        assertEquals(0, parsed.seasonPosters[2].first)
        assertTrue(parsed.seasonPosters[2].second.endsWith("/special.jpg"))
    }

    @Test
    fun customStreamBadgeRulesValidatesAndMatchesSafely() {
        assertFalse(CustomStreamBadgeRules.isSafeRuleUrl("http://example.com/rules.json"))
        assertTrue(CustomStreamBadgeRules.isSafeRuleUrl("https://example.com/rules.json"))

        val rulesJson = """
            {"rules": [
              {"label": "REMUX", "regex": "remux"},
              {"label": "DV", "regex": "dolby.?vision|\\bdv\\b"},
              {"label": "BAD", "regex": "[unclosed"}
            ]}
        """.trimIndent()
        val rules = CustomStreamBadgeRules.parseRules(rulesJson)
        assertEquals(2, rules.size)
        val matched = CustomStreamBadgeRules.matchLabels("Movie.2024.2160p.REMUX.DV.mkv", rules)
        assertEquals(listOf("REMUX", "DV"), matched)
        assertTrue(CustomStreamBadgeRules.parseRules("not json").isEmpty())
    }

    @Test
    fun releaseUpdateCheckerHonorsChannelAndSemver() {
        assertTrue(ReleaseUpdateChecker.compareVersions("v1.8.50", "1.8.49") > 0)
        assertEquals(0, ReleaseUpdateChecker.compareVersions("v1.8.50", "1.8.50"))
        assertTrue(ReleaseUpdateChecker.compareVersions("v1.8.50-beta.1", "1.8.50") < 0)

        val apiJson = """
            [
              {"tag_name": "v1.9.0-beta.1", "html_url": "https://example.com/beta", "prerelease": true, "draft": false},
              {"tag_name": "v1.8.51", "html_url": "https://example.com/stable", "prerelease": false, "draft": false},
              {"tag_name": "v2.0.0", "html_url": "https://example.com/draft", "prerelease": false, "draft": true}
            ]
        """.trimIndent()
        val stable = ReleaseUpdateChecker.pickLatestRelease(apiJson, "1.8.50", includePrereleases = false)
        assertNotNull(stable)
        assertEquals("v1.8.51", stable!!.tagName)
        assertTrue(stable.isNewer)

        val beta = ReleaseUpdateChecker.pickLatestRelease(apiJson, "1.8.50", includePrereleases = true)
        assertNotNull(beta)
        assertEquals("v1.9.0-beta.1", beta!!.tagName)
        assertTrue(beta.isPrerelease)

        val upToDate = ReleaseUpdateChecker.pickLatestRelease(apiJson, "1.8.51", includePrereleases = false)
        assertNotNull(upToDate)
        assertFalse(upToDate!!.isNewer)
    }

    @Test
    fun profileModelsRequiredExtraDefaultsIsNullSafe() {
        val spec = AddonCatalogSpec(
            type = "movie",
            id = "top",
            name = "Top",
            extra = listOf(
                AddonCatalogExtra(name = "genre", isRequired = true, defaultValue = " Action "),
                AddonCatalogExtra(name = "region", isRequired = true, defaultValue = null),
                AddonCatalogExtra(name = "search", isRequired = true, defaultValue = "test"),
            ),
        )
        assertEquals(mapOf("genre" to "Action"), spec.requiredExtraDefaults())
        assertNull(spec.requiredExtraDefaults()["region"])
    }
}
