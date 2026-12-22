package app.mythos.core.sources.remote

import app.mythos.core.model.CollectionTmdbSourceType
import app.mythos.core.model.MediaKind
import app.mythos.core.model.MythosCollectionTmdbSource
import app.mythos.core.model.TmdbCollectionFilters
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbCollectionSourceTest {

    private fun jsonHeaders() = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun hitsExactTmdbUrlsWithLeadingSlashAndHandlesListPaginationAndPopularitySort() = runBlocking {
        val seenUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            val full = request.url.toString()
            seenUrls += full
            when {
                "/3/list/8504994" in full && request.url.parameters["page"] == "1" -> respond(
                    content = """
                        {
                          "name": "My Oscar Picks",
                          "total_pages": 2,
                          "items": [
                            {"id": 1, "media_type": "movie", "title": "Low Pop", "release_date": "2020-01-01", "poster_path": "/p1.jpg", "popularity": 10.5, "vote_count": 50, "vote_average": 6.0},
                            {"id": 2, "media_type": "tv", "original_name": "Korean Hit", "first_air_date": "2024-05-01", "backdrop_path": "/bd2.jpg", "popularity": 99.0, "vote_count": 500, "vote_average": 8.9},
                            {"id": 3, "media_type": "movie", "title": "Future Film", "release_date": "2099-01-01", "poster_path": "/p3.jpg", "popularity": 50.0, "vote_count": 10, "vote_average": 7.0}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/3/list/8504994" in full && request.url.parameters["page"] == "2" -> respond(
                    content = """
                        {
                          "name": "My Oscar Picks",
                          "total_pages": 2,
                          "items": [
                            {"id": 4, "media_type": "movie", "title": "Page Two Movie", "release_date": "2022-03-01", "poster_path": "/p4.jpg", "popularity": 40.0, "vote_count": 200, "vote_average": 7.5}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("""{"status_message":"not found"}""", HttpStatusCode.NotFound, jsonHeaders())
            }
        }
        val client = TmdbClient(HttpClient(engine))
        val source = MythosCollectionTmdbSource(
            id = "s1",
            type = CollectionTmdbSourceType.PUBLIC_LIST,
            value = "https://www.themoviedb.org/list/8504994-oscar-picks",
            sortBy = "popularity.desc",
        )

        val p1 = client.fetchCollectionSourcePage(source, apiKey = "demo_key", page = 1, hideUnreleased = true)
        assertNull(p1.errorMessage)
        assertEquals("My Oscar Picks", p1.resolvedTitle)
        assertEquals(2, p1.nextPage)
        // Popularity sorted desc + Future Film filtered out + original_name & backdrop fallback kept!
        assertEquals(listOf("Korean Hit", "Low Pop"), p1.items.map { it.title })
        assertEquals(MediaKind.SERIES, p1.items[0].kind)
        assertEquals("https://image.tmdb.org/t/p/w1280/bd2.jpg", p1.items[0].posterUrl)
        assertTrue(seenUrls[0].startsWith("https://api.themoviedb.org/3/list/8504994"))
        assertTrue("api_key missing", "api_key=demo_key" in seenUrls[0])

        val p2 = client.fetchCollectionSourcePage(source, apiKey = "demo_key", page = 2, hideUnreleased = true)
        assertNull(p2.nextPage)
        assertEquals(listOf("Page Two Movie"), p2.items.map { it.title })
        assertTrue(seenUrls[1].startsWith("https://api.themoviedb.org/3/list/8504994"))

        // With hideUnreleased = false, Future Film IS included!
        val p1All = client.fetchCollectionSourcePage(source, apiKey = "demo_key", page = 1, hideUnreleased = false)
        assertEquals(listOf("Korean Hit", "Future Film", "Low Pop"), p1All.items.map { it.title })
    }

    @Test
    fun discoverSendsAllFiltersNetworkForcesTvAndHandlesBearerToken() = runBlocking {
        val requests = mutableListOf<Pair<String, String?>>()
        val engine = MockEngine { req ->
            requests += req.url.toString() to req.headers[HttpHeaders.Authorization]
            respond(
                content = """{"total_pages":3,"results":[{"id":77,"name":"Sci-Fi Show","first_air_date":"2024-01-01","poster_path":"/s.jpg","vote_average":8.5}]}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders(),
            )
        }
        val client = TmdbClient(HttpClient(engine))
        val bearer = "eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NTY3ODkwIn0.signaturevalue123456"

        val discoverSource = MythosCollectionTmdbSource(
            id = "d1",
            type = CollectionTmdbSourceType.CUSTOM,
            value = "",
            mediaType = "tv",
            sortBy = "primary_release_date.desc",
            filters = TmdbCollectionFilters(
                withGenres = "10765",
                withoutGenres = "16",
                voteAverageGte = 7.5,
                voteCountGte = 200,
                withWatchProviders = "8",
                watchRegion = "GB",
                year = 2024,
            ),
        )
        val res = client.fetchCollectionSourcePage(discoverSource, apiKey = bearer, page = 1)
        assertNull(res.errorMessage)
        assertEquals(2, res.nextPage)
        assertEquals(listOf("Sci-Fi Show"), res.items.map { it.title })
        val (url, auth) = requests[0]
        assertTrue("Bad URL: $url", url.startsWith("https://api.themoviedb.org/3/discover/tv"))
        assertEquals("Bearer $bearer", auth)
        assertTrue("sort_by=first_air_date.desc" in url)
        assertTrue("with_genres=10765" in url)
        assertTrue("without_genres=16" in url)
        assertTrue("watch_region=GB" in url)
        assertTrue("with_watch_providers=8" in url)
        assertTrue("first_air_date_year=2024" in url)

        // NETWORK must override movie -> tv
        val netSource = MythosCollectionTmdbSource(
            id = "n1",
            type = CollectionTmdbSourceType.NETWORK,
            value = "https://www.themoviedb.org/network/213-netflix",
            mediaType = "movie",
        )
        client.fetchCollectionSourcePage(netSource, apiKey = "k123", page = 1)
        assertTrue("Network must hit /3/discover/tv: ${requests[1].first}", requests[1].first.startsWith("https://api.themoviedb.org/3/discover/tv"))
        assertTrue("with_networks=213" in requests[1].first)
    }

    @Test
    fun directorCollectionCompanyAndMetadataEndpointsWorkWithProperSlashesAndErrors() = runBlocking {
        val engine = MockEngine { req ->
            val path = req.url.encodedPath
            when (path) {
                "/3/person/525/combined_credits" -> respond(
                    content = """
                        {
                          "cast": [{"id": 999, "media_type": "movie", "title": "Cameo Only", "release_date": "2010-01-01", "poster_path": "/c.jpg", "vote_count": 5}],
                          "crew": [
                            {"id": 100, "media_type": "movie", "job": "Writer", "title": "Written Only", "release_date": "2012-01-01", "poster_path": "/w.jpg", "vote_count": 900},
                            {"id": 101, "media_type": "movie", "job": "Director", "title": "Inception", "release_date": "2010-07-16", "poster_path": "/i.jpg", "vote_count": 35000, "popularity": 120.0},
                            {"id": 102, "media_type": "movie", "job": "Director", "title": "Interstellar", "release_date": "2014-11-05", "poster_path": "/in.jpg", "vote_count": 34000, "popularity": 150.0}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/3/collection/10" -> respond(
                    content = """
                        {
                          "name": "Star Wars Collection",
                          "parts": [
                            {"id": 11, "title": "A New Hope", "release_date": "1977-05-25", "poster_path": "/sw4.jpg", "vote_count": 20000, "popularity": 80.0},
                            {"id": 1891, "title": "Empire Strikes Back", "release_date": "1980-05-20", "poster_path": "/sw5.jpg", "vote_count": 16000, "popularity": 110.0}
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                "/3/company/420" -> respond(
                    content = """{"name":"Marvel Studios","logo_path":"/marvel.png"}""",
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders(),
                )
                else -> respond("""{"status_message":"Unauthorized"}""", HttpStatusCode.Unauthorized, jsonHeaders())
            }
        }
        val client = TmdbClient(HttpClient(engine))

        val dir = client.fetchCollectionSourcePage(
            MythosCollectionTmdbSource("dir", CollectionTmdbSourceType.DIRECTOR, "525", sortBy = "vote_count.desc"),
            apiKey = "k",
        )
        assertEquals(listOf("Inception", "Interstellar"), dir.items.map { it.title })

        val col = client.fetchCollectionSourcePage(
            MythosCollectionTmdbSource("col", CollectionTmdbSourceType.COLLECTION, "10", sortBy = "popularity.desc"),
            apiKey = "k",
        )
        assertEquals("Star Wars Collection", col.resolvedTitle)
        assertEquals(listOf("Empire Strikes Back", "A New Hope"), col.items.map { it.title })

        val meta = client.fetchTmdbSourceMetadata(CollectionTmdbSourceType.PRODUCTION, "420", apiKey = "k")
        assertNotNull(meta)
        assertEquals("Marvel Studios", meta?.title)
        assertEquals("https://image.tmdb.org/t/p/w780/marvel.png", meta?.coverImageUrl)

        val err = client.fetchCollectionSourcePage(
            MythosCollectionTmdbSource("bad", CollectionTmdbSourceType.COLLECTION, "99999"),
            apiKey = "k",
        )
        assertNotNull(err.errorMessage)
        assertTrue(err.items.isEmpty())

        val noKey = client.fetchCollectionSourcePage(
            MythosCollectionTmdbSource("nk", CollectionTmdbSourceType.PUBLIC_LIST, "1"),
            apiKey = "",
        )
        assertNotNull(noKey.errorMessage)
    }
}
