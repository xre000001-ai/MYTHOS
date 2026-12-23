package app.mythos.core.sources

import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.StreamBadgeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancementsV1851Test {

    @Test
    fun inlineCustomBadgeRulesRoundTripAndKeywordMatching() {
        val rules = listOf(
            StreamBadgeRule(id = "a1", label = "REMUX", regex = "remux", colorHex = "#E50914", isRegex = false, enabled = true),
            StreamBadgeRule(id = "a2", label = "HINDI", regex = "\\bhindi\\b", colorHex = "#22C55E", isRegex = true, enabled = true),
            StreamBadgeRule(id = "a3", label = "DISABLED", regex = "2160p", colorHex = "#3B82F6", isRegex = false, enabled = false),
        )
        val encoded = CustomStreamBadgeRules.encodeUserRules(rules)
        assertTrue(encoded.isNotBlank())
        val decoded = CustomStreamBadgeRules.decodeUserRules(encoded)
        assertEquals(3, decoded.size)

        val matched = CustomStreamBadgeRules.matchRules(
            haystack = "Dune.2024.2160p.UHD.REMUX.Hindi.Dual.mkv",
            rules = decoded,
        )
        assertEquals(listOf("REMUX", "HINDI"), matched.map { it.label })
        assertEquals("#E50914", matched[0].colorHex)
        assertEquals("#22C55E", matched[1].colorHex)
    }

    @Test
    fun flexibleRemoteJsonFormatsAndKeywordKeysParseCleanly() {
        val raw = """
            {
              "badges": [
                {"name": "BDRIP", "keyword": "bdrip", "hex": "#A855F7"},
                {"title": "4K-DV", "pattern": "2160p.*dv", "bgColor": "#F59E0B"},
                {"badge": "BAD", "regex": "[broken"}
              ]
            }
        """.trimIndent()
        val parsed = CustomStreamBadgeRules.parseRules(raw)
        assertEquals(2, parsed.size)
        assertFalse(parsed[0].isRegex)
        assertTrue(parsed[1].isRegex)
        assertEquals("#A855F7", parsed[0].colorHex)
        assertEquals("#F59E0B", parsed[1].colorHex)

        val matches = CustomStreamBadgeRules.matchLabels("Movie.2160p.HDR.DV.BDRip.mkv", parsed)
        assertEquals(listOf("BDRIP", "4K-DV"), matches)
    }

    @Test
    fun mergeRulesDeduplicatesAndPrefersInlineRules() {
        val inline = listOf(
            StreamBadgeRule(id = "i1", label = "REMUX", regex = "remux", colorHex = "#E50914", isRegex = false, enabled = true),
            StreamBadgeRule(id = "i2", label = "OFF", regex = "web", colorHex = "#3B82F6", isRegex = false, enabled = false),
        )
        val remote = listOf(
            StreamBadgeRule(id = "r1", label = "remux", regex = "bdremux", colorHex = "#06B6D4", isRegex = false, enabled = true),
            StreamBadgeRule(id = "r2", label = "IMAX", regex = "imax", colorHex = "#22C55E", isRegex = false, enabled = true),
        )
        val merged = CustomStreamBadgeRules.mergeRules(inline, remote)
        assertEquals(listOf("REMUX", "IMAX"), merged.map { it.label })
        assertEquals("#E50914", merged[0].colorHex)
    }

    @Test
    fun isValidPatternRejectsBadRegexAndEmptyValues() {
        assertFalse(CustomStreamBadgeRules.isValidPattern("", isRegex = false))
        assertFalse(CustomStreamBadgeRules.isValidPattern("[unclosed", isRegex = true))
        assertTrue(CustomStreamBadgeRules.isValidPattern("[unclosed", isRegex = false))
        assertTrue(CustomStreamBadgeRules.isValidPattern("2160p|\\b4k\\b", isRegex = true))
    }

    @Test
    fun zeroAutomaticBadgesWhenNoCustomRulesExist() {
        val matched = CustomStreamBadgeRules.matchRules(
            haystack = "Avatar.2022.2160p.BluRay.DV.HDR10+.HEVC.TrueHD.Atmos.7.1.REMUX",
            rules = emptyList(),
        )
        assertTrue(matched.isEmpty())
    }
}
