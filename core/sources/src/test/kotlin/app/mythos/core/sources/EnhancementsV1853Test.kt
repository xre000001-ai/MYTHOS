package app.mythos.core.sources

import app.mythos.core.sources.remote.CustomStreamBadgeRules
import app.mythos.core.sources.remote.StreamBadgeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancementsV1853Test {

    @Test
    fun parsesNuvioGroupsAndTagStyles() {
        val packJson = """
            {
              "groups": [
                {"id": "res", "name": "Resolution", "color": "#FF2563EB", "borderColor": "#803B82F6", "isExpanded": true},
                {"id": "hdr", "name": "HDR", "color": "#F59E0B", "isExpanded": false}
              ],
              "filters": [
                {"id": "r4k", "groupId": "res", "name": "4K UHD", "pattern": "\\b(2160p|4k)\\b", "tagColor": "#CC1D4ED8", "tagStyle": "filled", "isEnabled": true},
                {"id": "r1080", "groupId": "res", "name": "1080p", "pattern": "\\b1080p\\b", "tagColor": "#334155", "tagStyle": "bordered", "isEnabled": true},
                {"id": "rdv", "groupId": "hdr", "name": "DV", "pattern": "\\bDV\\b", "tagColor": "#A855F7", "tagStyle": "filled and bordered", "isEnabled": true},
                {"id": "rhdr10", "groupId": "hdr", "name": "HDR10+", "pattern": "HDR10\\+", "tagColor": "#F59E0B", "tagStyle": "none", "isEnabled": true},
                {"id": "rhdr", "groupId": "hdr", "name": "HDR", "pattern": "\\bHDR\\b", "tagColor": "#F59E0B", "tagStyle": "outlined", "isEnabled": true}
              ]
            }
        """.trimIndent()

        val pack = CustomStreamBadgeRules.parsePack(packJson)
        assertEquals(2, pack.groups.size)
        assertEquals("Resolution", pack.groups[0].name)
        assertTrue(pack.groups[0].isExpanded)
        assertFalse(pack.groups[1].isExpanded)
        assertEquals("#FF2563EB", pack.groups[0].colorHex)
        assertEquals("#803B82F6", pack.groups[0].borderColorHex)

        assertEquals(5, pack.rules.size)
        assertEquals("filled", pack.rules[0].tagStyle)
        assertEquals("bordered", pack.rules[1].tagStyle)
        assertEquals("filled and bordered", pack.rules[2].tagStyle)
        assertEquals("none", pack.rules[3].tagStyle)
        assertEquals("bordered", pack.rules[4].tagStyle)
    }

    @Test
    fun enforcesGroupExclusivityAndDisabledRemoteIds() {
        val rules = listOf(
            StreamBadgeRule(id = "r1", label = "4K", regex = "2160p|4k", groupId = "res"),
            StreamBadgeRule(id = "r2", label = "1080p", regex = "1080p", groupId = "res"),
            StreamBadgeRule(id = "r3", label = "Dolby Vision", regex = "\\bDV\\b", groupId = "hdr"),
            StreamBadgeRule(id = "r4", label = "HDR10+", regex = "HDR10\\+", groupId = "hdr"),
            StreamBadgeRule(id = "r5", label = "Atmos", regex = "atmos", groupId = "audio"),
        )
        // Exclusive groups ON: first matching badge wins per group!
        val exclusiveMatches = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("Movie.2160p.1080p.DV.HDR10+.Atmos.mkv"),
            rules = rules,
            exclusiveGroups = true,
        )
        assertEquals(listOf("4K", "Dolby Vision", "Atmos"), exclusiveMatches.map { it.label })

        // Disabling first HDR rule promotes HDR10+ cleanly.
        val promoted = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("Movie.2160p.DV.HDR10+.Atmos.mkv"),
            rules = rules,
            exclusiveGroups = true,
            disabledIds = setOf("r3"),
        )
        assertEquals(listOf("4K", "HDR10+", "Atmos"), promoted.map { it.label })

        // Exclusive groups OFF: all matches show.
        val allMatches = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("Movie.2160p.DV.HDR10+.Atmos.mkv"),
            rules = rules,
            exclusiveGroups = false,
        )
        assertEquals(listOf("4K", "Dolby Vision", "HDR10+", "Atmos"), allMatches.map { it.label })
    }

    @Test
    fun deduplicatesIdenticalImageUrls() {
        val rules = listOf(
            StreamBadgeRule(id = "a", label = "4K A", regex = "2160p", imageUrl = "https://cdn.example.com/4k.webp"),
            StreamBadgeRule(id = "b", label = "4K B", regex = "4k", imageUrl = "https://cdn.example.com/4k.webp"),
            StreamBadgeRule(id = "c", label = "DV", regex = "DV", imageUrl = "https://cdn.example.com/dv.webp"),
        )
        val matched = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("Title.2160p.4K.DV"),
            rules = rules,
            exclusiveGroups = true,
        )
        assertEquals(listOf("4K A", "DV"), matched.map { it.label })
    }

    @Test
    fun matchesIndividualFieldsAndJoinedString() {
        val anchoredFilename = StreamBadgeRule(
            id = "fn",
            label = "REMUX",
            regex = "^Dune.*REMUX$",
            isRegex = true,
        )
        val crossField = StreamBadgeRule(
            id = "cf",
            label = "4K RD",
            regex = "2160p.*RealDebrid",
            isRegex = true,
        )
        val matched = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("4K HDR 2160p", "Dune.Part.Two.2024.REMUX", "RealDebrid"),
            rules = listOf(anchoredFilename, crossField),
            exclusiveGroups = true,
        )
        assertEquals(listOf("REMUX", "4K RD"), matched.map { it.label })
    }

    @Test
    fun normalizesGithubBlobUrlsAndCapsAtThreePacks() {
        assertEquals(
            "https://raw.githubusercontent.com/dustincos/nuvio-badges/main/badges.json",
            CustomStreamBadgeRules.normalizePackUrl(
                "https://github.com/dustincos/nuvio-badges/blob/main/badges.json",
            ),
        )
        val urls = CustomStreamBadgeRules.effectivePackUrls(
            legacyPrimary = "https://github.com/a/b/blob/main/1.json",
            packUrls = listOf(
                "https://raw.githubusercontent.com/a/b/main/1.json", // duplicate after normalization
                "https://example.com/2.json",
                "http://insecure.example.com/bad.json", // rejected
                "https://example.com/3.json",
                "https://example.com/4.json", // capped past 3
            ),
        )
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/a/b/main/1.json",
                "https://example.com/2.json",
                "https://example.com/3.json",
            ),
            urls,
        )
    }

    @Test
    fun parsesExactArgbAlphaAndShortHexColors() {
        val exactAlpha = CustomStreamBadgeRules.parseArgb("#8022C55E")
        assertNotNull(exactAlpha)
        assertEquals(0x8022C55EL, exactAlpha!!.first)
        assertTrue(exactAlpha.second)

        val opaque = CustomStreamBadgeRules.parseArgb("#E50914")
        assertNotNull(opaque)
        assertEquals(0xFFE50914L, opaque!!.first)
        assertFalse(opaque.second)

        assertEquals("#FFFFFF", CustomStreamBadgeRules.cleanVisibleColor("#FFF"))
        assertEquals("#FF00AAFF", CustomStreamBadgeRules.cleanVisibleColor("#F0AF"))
        assertNull(CustomStreamBadgeRules.parseArgb("#00000000"))
        assertNull(CustomStreamBadgeRules.parseArgb("#0000"))
    }

    @Test
    fun respectsInlineCaseSensitiveFlagAndRejectsNestedQuantifierReDoS() {
        val sensitive = StreamBadgeRule(id = "cs", label = "MAX", regex = "(?-i)\\bMAX\\b", isRegex = true)
        assertEquals(
            emptyList<String>(),
            CustomStreamBadgeRules.matchLabels("imax.movie.max.rip", listOf(sensitive)),
        )
        assertEquals(
            listOf("MAX"),
            CustomStreamBadgeRules.matchLabels("WEB-DL MAX 2160p", listOf(sensitive)),
        )

        // Nested quantifier ReDoS patterns rejected cleanly, while valid lookaheads remain accepted.
        assertTrue(CustomStreamBadgeRules.hasNestedQuantifierRisk("(a+)+$"))
        assertFalse(CustomStreamBadgeRules.isValidPattern("(a+)+$", isRegex = true))
        assertFalse(CustomStreamBadgeRules.hasNestedQuantifierRisk("(?i)^(?=.*(?:2160p|4k))(?!.*1080p)"))
        assertTrue(CustomStreamBadgeRules.isValidPattern("(?i)^(?=.*(?:2160p|4k))(?!.*1080p)", isRegex = true))

        // Long community Nuvio patterns (>360 chars) are preserved instead of silently dropped.
        val longAlternation = "(?i)\\b(?:" + (1..80).joinToString("|") { "RELGRP$it" } + ")\\b"
        assertTrue(longAlternation.length > 500)
        assertTrue(CustomStreamBadgeRules.isValidPattern(longAlternation, isRegex = true))
    }

    @Test
    fun keepsDistinctImageBadgesWithSameLabelAndRejectsDuplicates() {
        val rules = listOf(
            StreamBadgeRule(id = "a", label = "HDR", regex = "hdr10\\+", imageUrl = "https://cdn.example.com/hdr10p.png"),
            StreamBadgeRule(id = "b", label = "HDR", regex = "\\bhdr\\b", imageUrl = "https://cdn.example.com/hdr.png"),
            StreamBadgeRule(id = "c", label = "HDR dup", regex = "hdr", imageUrl = "https://cdn.example.com/hdr.png"),
        )
        val matched = CustomStreamBadgeRules.matchRulesFields(
            fields = listOf("Movie.2160p.HDR10+.HDR.mkv"),
            rules = rules,
            exclusiveGroups = false,
        )
        assertEquals(
            listOf("https://cdn.example.com/hdr10p.png", "https://cdn.example.com/hdr.png"),
            matched.map { it.imageUrl },
        )
    }

    @Test
    fun roundTripsAdvancedUserRulesAcrossDistinctGroups() {
        val rules = listOf(
            StreamBadgeRule(
                id = "u1",
                label = "PRO",
                regex = "remux",
                colorHex = "#CC111827",
                borderColorHex = "#FF22C55E",
                textColorHex = "#FFF8FAFC",
                isRegex = false,
                enabled = true,
                groupId = "quality",
                tagStyle = "filled and bordered",
                imageUrl = "https://cdn.example.com/pro.webp",
                caseSensitive = true,
            ),
            StreamBadgeRule(
                id = "u2",
                label = "PRO",
                regex = "atmos",
                colorHex = "#3B82F6",
                isRegex = false,
                enabled = true,
                groupId = "audio",
                tagStyle = "filled",
            ),
        )
        val encoded = CustomStreamBadgeRules.encodeUserRules(rules)
        val decoded = CustomStreamBadgeRules.decodeUserRules(encoded)
        assertEquals(2, decoded.size)
        assertEquals("filled and bordered", decoded[0].tagStyle)
        assertEquals("#CC111827", decoded[0].colorHex)
        assertEquals("#FF22C55E", decoded[0].borderColorHex)
        assertEquals("#FFF8FAFC", decoded[0].textColorHex)
        assertEquals("https://cdn.example.com/pro.webp", decoded[0].imageUrl)
        assertTrue(decoded[0].caseSensitive)
        assertEquals("audio", decoded[1].groupId)
        assertEquals("filled", decoded[1].tagStyle)
    }
}
