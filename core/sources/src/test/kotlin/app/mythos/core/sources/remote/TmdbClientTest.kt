package app.mythos.core.sources.remote

import app.mythos.core.model.MediaKind
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Test

class TmdbClientTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun detectsBearerTokenVsV3ApiKey() {
        assertThat(TmdbParser.isBearerToken("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4")).isFalse()
        assertThat(
            TmdbParser.isBearerToken("eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NTY3ODkwIn0.signaturevalue123456"),
        ).isTrue()
    }

    @Test
    fun filtersUnreleasedRecommendationsAndParsesMovieDetails() {
        val raw = """
            {
              "id": 693134,
              "imdb_id": "tt15239678",
              "title": "Dune: Part Two",
              "original_title": "Dune: Part Two",
              "tagline": "Long live the fighters.",
              "overview": "Paul Atreides unites with Chani and the Fremen.",
              "release_date": "2024-02-27",
              "runtime": 167,
              "vote_average": 8.2,
              "status": "Released",
              "original_language": "en",
              "poster_path": "/dune2.jpg",
              "backdrop_path": "/dune2_bg.jpg",
              "genres": [{"id": 878, "name": "Science Fiction"}, {"id": 12, "name": "Adventure"}],
              "production_countries": [{"name": "United States of America"}],
              "belongs_to_collection": {"id": 726871, "name": "Dune Collection"},
              "credits": {
                "cast": [{"name": "Timothee Chalamet", "character": "Paul Atreides", "profile_path": "/tc.jpg"}],
                "crew": [
                  {"name": "Denis Villeneuve", "job": "Director"},
                  {"name": "Jon Spaihts", "job": "Screenplay"}
                ]
              },
              "videos": {
                "results": [
                  {"site": "YouTube", "type": "Teaser", "key": "teaser1", "official": false},
                  {"site": "YouTube", "type": "Trailer", "key": "trailer1", "official": true}
                ]
              },
              "images": {
                "logos": [{"iso_639_1": "en", "file_path": "/dune2_logo.png"}]
              },
              "external_ids": {"imdb_id": "tt15239678"},
              "recommendations": {
                "results": [
                  {"id": 438631, "title": "Dune", "release_date": "2021-09-15", "poster_path": "/dune1.jpg", "vote_average": 7.8, "genre_ids": [878]},
                  {"id": 999999, "title": "Future Sequel", "release_date": "2099-12-01", "poster_path": "/future.jpg", "vote_average": 0.0, "genre_ids": [878]}
                ]
              }
            }
        """.trimIndent()

        val obj = json.parseToJsonElement(raw) as JsonObject
        val enriched = TmdbParser.parseDetails(obj, "movie", "tt15239678", todayIso = "2026-12-19")
        assertThat(enriched).isNotNull()
        enriched!!
        assertThat(enriched.tmdbId).isEqualTo(693134L)
        assertThat(enriched.imdbId).isEqualTo("tt15239678")
        assertThat(enriched.collectionId).isEqualTo(726871L)
        assertThat(enriched.collectionTitle).isEqualTo("Dune Collection")
        assertThat(enriched.meta.tagline).isEqualTo("Long live the fighters.")
        assertThat(enriched.meta.runtimeMinutes).isEqualTo(167)
        assertThat(enriched.meta.directors).containsExactly("Denis Villeneuve")
        assertThat(enriched.meta.writers).containsExactly("Jon Spaihts")
        assertThat(enriched.meta.trailerUrl).isEqualTo("https://www.youtube.com/watch?v=trailer1")
        assertThat(enriched.meta.logoUrl).isEqualTo("https://image.tmdb.org/t/p/original/dune2_logo.png")
        assertThat(enriched.meta.cast.first().avatarUrl).isEqualTo("https://image.tmdb.org/t/p/w342/tc.jpg")
        assertThat(enriched.recommendations).hasSize(1)
        assertThat(enriched.recommendations.first().id).isEqualTo("tmdb:438631")
        assertThat(enriched.recommendations.first().genres).containsExactly("Sci-Fi")
        assertThat(enriched.recommendations.first().kind).isEqualTo(MediaKind.MOVIE)
    }

    @Test
    fun parsesCollectionChronologicallyAndFiltersUnreleasedParts() {
        val raw = """
            {
              "id": 726871,
              "name": "Dune Collection",
              "parts": [
                {"id": 693134, "title": "Dune: Part Two", "release_date": "2024-02-27", "poster_path": "/p2.jpg"},
                {"id": 438631, "title": "Dune", "release_date": "2021-09-15", "poster_path": "/p1.jpg"},
                {"id": 888888, "title": "Dune: Messiah", "release_date": "2028-12-18", "poster_path": "/p3.jpg"}
              ]
            }
        """.trimIndent()
        val obj = json.parseToJsonElement(raw) as JsonObject
        val (name, parts) = TmdbParser.parseCollection(obj, todayIso = "2026-12-19")
        assertThat(name).isEqualTo("Dune Collection")
        assertThat(parts.map { it.title }).containsExactly("Dune", "Dune: Part Two").inOrder()
    }

    @Test
    fun parseDetails_setsImdbIdAndPreservesAnimeKind() {
        val raw = """
            {
              "id": 1429,
              "name": "Attack on Titan",
              "first_air_date": "2013-04-07",
              "external_ids": { "imdb_id": "tt2560140" }
            }
        """.trimIndent()
        val obj = json.parseToJsonElement(raw) as JsonObject
        val enriched = TmdbParser.parseDetails(obj, mediaType = "anime", requestedId = "kitsu:7442", todayIso = "2026-12-19")!!
        assertThat(enriched.imdbId).isEqualTo("tt2560140")
        assertThat(enriched.meta.imdbId).isEqualTo("tt2560140")
        assertThat(enriched.meta.kind).isEqualTo(MediaKind.ANIME)
    }
}
