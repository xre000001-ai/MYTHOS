package app.mythos.core.sources

import app.mythos.core.model.SkipSegmentType
import app.mythos.core.sources.remote.ExternalRatingsClient
import app.mythos.core.sources.remote.SkipSegmentsClient
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalRatingsAndAnimeSkipTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesMdbListRatings() {
        val raw = """{"ratings":[{"source":"imdb","value":8.6},{"source":"tomatoes","value":94},{"source":"metacritic","value":88},{"source":"trakt","value":0}]}"""
        val out = ExternalRatingsClient.parseMdbListRatings(raw, json)
        assertEquals(3, out.size)
        assertEquals("IMDb", out[0].label)
        assertEquals("8.6", out[0].scoreText)
        assertEquals("RT", out[1].label)
        assertEquals("94%", out[1].scoreText)
        assertEquals("MC", out[2].label)
        assertEquals("88", out[2].scoreText)
    }

    @Test
    fun parsesOmdbRatingsAndSkipsNotFound() {
        val ok = """{"Response":"True","imdbRating":"8.2","Ratings":[{"Source":"Rotten Tomatoes","Value":"91%"},{"Source":"Metacritic","Value":"79/100"}]}"""
        val badges = ExternalRatingsClient.parseOmdbRatings(ok, json)
        assertEquals(3, badges.size)
        assertEquals("79", badges.first { it.source == "metacritic" }.scoreText)

        val missing = """{"Response":"False","Error":"Movie not found!"}"""
        assertTrue(ExternalRatingsClient.parseOmdbRatings(missing, json).isEmpty())
    }

    @Test
    fun parsesAnimeSkipGraphQlTimestamps() {
        val raw = """
            {"data":{"findShowsByExternalId":[{"episodes":[{"number":"1","timestamps":[
              {"at":0.0,"type":{"name":"Recap"}},
              {"at":30.0,"type":{"name":"Intro"}},
              {"at":120.0,"type":{"name":"Canon"}},
              {"at":1320.0,"type":{"name":"Credits"}},
              {"at":1410.0,"type":{"name":"Preview"}},
              {"at":1440.0,"type":{"name":"Unknown"}}
            ]}]}]}}
        """.trimIndent()
        val segments = SkipSegmentsClient.parseAnimeSkipGraphQl(raw, 1, json)
        assertEquals(4, segments.size)
        assertEquals(SkipSegmentType.RECAP, segments[0].type)
        assertEquals(SkipSegmentType.INTRO, segments[1].type)
        assertEquals(30_000L, segments[1].startMs)
        assertEquals(120_000L, segments[1].endMs)
        assertEquals(SkipSegmentType.OUTRO, segments[2].type)
        assertEquals(SkipSegmentType.PREVIEW, segments[3].type)
    }
}
