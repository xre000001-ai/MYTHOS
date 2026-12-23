package app.mythos.core.sources

import app.mythos.core.sources.remote.CustomStreamBadgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancementsV1852Test {

    @Test
    fun parsesXperienceFusionFiltersSchemaWithImageUrlsAndLookaheads() {
        val sampleJson = """
            {
              "groups": [
                {"id":"source","name":"Source","color":"#00000000","borderColor":"#00000000","isExpanded":true},
                {"id":"resolution","name":"Resolution","color":"#00000000","borderColor":"#00000000","isExpanded":true}
              ],
              "filters": [
                {"type":"filter","id":"remux","name":"REMUX","pattern":"(?i)\\bremux\\b","tagColor":"#00000000","borderColor":"#00000000","textColor":"#00000000","tagStyle":"filled and bordered","imageURL":"https://cdn.xperience-app.com/badges/elite/1.webp","isEnabled":true,"groupId":"source"},
                {"type":"filter","id":"blu-ray-disc","name":"Blu-ray Disc","pattern":"(?i)^(?=.*(?:bluray|blu-ray))(?!.*remux)","tagColor":"#00000000","borderColor":"#00000000","textColor":"#00000000","imageURL":"https://cdn.xperience-app.com/badges/elite/2.webp","isEnabled":true,"groupId":"source"},
                {"type":"filter","id":"4k-ultra-hd","name":"4K Ultra HD","pattern":"(?i)^(?=.*(?:2160[pi]?|4k|uhd|ultra[\\s._-]?hd))(?!.*(?:1080[pi]?|720[pi]?))","tagColor":"#00000000","borderColor":"#00000000","textColor":"#00000000","imageURL":"https://cdn.xperience-app.com/badges/elite/7.webp","isEnabled":true,"groupId":"resolution"},
                {"type":"filter","id":"dolby-vision","name":"Dolby Vision","pattern":"(?i)\\b(?:dv|dovi|dolby[\\s._-]?vision)\\b","tagColor":"#00000000","borderColor":"#00000000","textColor":"#00000000","imageURL":"https://cdn.xperience-app.com/badges/elite/11.webp","isEnabled":true,"groupId":"video-tech"},
                {"type":"filter","id":"hdr10-plus","name":"HDR10+","pattern":"(?i)hdr[\\s._-]?10[\\s._-]?(?:\\+|(?:plus|p)\\b)","tagColor":"#00000000","borderColor":"#00000000","textColor":"#00000000","imageURL":"https://cdn.xperience-app.com/badges/elite/12.webp","isEnabled":true,"groupId":"video-tech"},
                {"type":"filter","id":"disabled-one","name":"Disabled","pattern":"(?i)remux","tagColor":"#00000000","isEnabled":false,"groupId":"source"},
                {"type":"filter","id":"71-audio","name":"7.1 Audio","pattern":"[^0-9][7-8][. ][01](?![0-9])","tagColor":"#22C55E","borderColor":"#00000000","textColor":"#FFFFFF","imageURL":"https://cdn.xperience-app.com/badges/elite/7_1_audio.webp","isEnabled":true,"groupId":"audio-channels"}
              ]
            }
        """.trimIndent()

        val parsed = CustomStreamBadgeRules.parseRules(sampleJson)
        assertEquals(7, parsed.size)
        // Transparent #00000000 must be ignored so fallback tint is used.
        assertEquals("", parsed[0].colorHex)
        assertEquals("https://cdn.xperience-app.com/badges/elite/1.webp", parsed[0].imageUrl)
        assertEquals("#22C55E", parsed[6].colorHex)
        assertEquals("#FFFFFF", parsed[6].textColorHex)
        assertEquals(false, parsed[5].enabled)

        val stream = "Dune.Part.Two.2024.2160p.UHD.BluRay.REMUX.DV.HDR10+.HEVC.TrueHD.7.1.Atmos\n👤 142 💾 64.2 GB"
        val matched = CustomStreamBadgeRules.matchRules(stream, parsed)
        assertEquals(
            listOf("REMUX", "4K Ultra HD", "Dolby Vision", "HDR10+", "7.1 Audio"),
            matched.map { it.label },
        )
        assertTrue(matched.all { it.imageUrl.startsWith("https://cdn.xperience-app.com/badges/") })
    }

    @Test
    fun cleanVisibleColorStripsTransparentHexValues() {
        assertEquals("", CustomStreamBadgeRules.cleanVisibleColor("#00000000"))
        assertEquals("", CustomStreamBadgeRules.cleanVisibleColor("#00FFFFFF"))
        assertEquals("", CustomStreamBadgeRules.cleanVisibleColor("#0000"))
        assertEquals("", CustomStreamBadgeRules.cleanVisibleColor("rgba(0,0,0,0)"))
        assertEquals("", CustomStreamBadgeRules.cleanVisibleColor(""))
        assertEquals("#E50914", CustomStreamBadgeRules.cleanVisibleColor("#E50914"))
        assertEquals("#FF22C55E", CustomStreamBadgeRules.cleanVisibleColor("FF22C55E"))
        assertEquals("#FFFFFF00", CustomStreamBadgeRules.cleanVisibleColor("#FFFFFF00"))
    }
}
