package app.mythos.core.sources.remote

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class MetaMergerTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun parseMetaDto_handlesRealWorldTmdbAndCinemetaVariants() {
        val raw = """
            {
              "meta": {
                "id": "tt1375666",
                "type": "series",
                "name": "Inception Series",
                "originalTitle": "Inception Orig",
                "tagline": "Your mind is the scene of the crime.",
                "description": "Short description.",
                "poster": "https://images.example/poster.jpg",
                "background": "",
                "logo": "https://images.example/logo.png",
                "releaseInfo": "2010–2014",
                "runtime": "2h 28m",
                "certification": "PG-13",
                "status": "Ended",
                "country": "USA",
                "awards": "Won 4 Oscars",
                "genre": ["Sci-Fi", "Thriller"],
                "director": "Christopher Nolan",
                "writer": ["Christopher Nolan"],
                "trailerStreams": [{ "title": "Trailer", "ytId": "YoHD9XEInc0" }],
                "app_extras": {
                  "cast": [
                    { "name": "Leonardo DiCaprio", "character": "Dom Cobb", "profile_path": "/abc.jpg" }
                  ]
                },
                "cast": ["Leonardo DiCaprio", "Joseph Gordon-Levitt"],
                "videos": [
                  { "id": "tt1375666:0:1", "season": 0, "episode": 1, "name": "Behind the Scenes", "runtime": 18, "rating": 7.9 },
                  { "id": "tt1375666:1:1", "season": 1, "episode": 1, "title": "Pilot", "overview": "First ep", "firstAired": "2010-07-16T00:00:00Z", "runtime": "52 min" }
                ]
              }
            }
        """.trimIndent()

        val env = json.decodeFromString<AddonMetaEnvelope>(raw)
        val item = AddonManifestClient.parseMetaDto(env.meta!!, sourceId = "tmdb", sourceName = "TMDB Addon")

        assertThat(item.runtimeMinutes).isEqualTo(148)
        assertThat(item.backdropUrl).isEqualTo("https://images.example/poster.jpg") // blank "" never wins
        assertThat(item.logoUrl).isEqualTo("https://images.example/logo.png")
        assertThat(item.tagline).isEqualTo("Your mind is the scene of the crime.")
        assertThat(item.ageRating).isEqualTo("PG-13")
        assertThat(item.status).isEqualTo("Ended")
        assertThat(item.country).isEqualTo("USA")
        assertThat(item.awards).isEqualTo("Won 4 Oscars")
        assertThat(item.genres).containsExactly("Sci-Fi", "Thriller")
        assertThat(item.directors).containsExactly("Christopher Nolan")
        assertThat(item.writers).containsExactly("Christopher Nolan")
        assertThat(item.trailerUrl).isEqualTo("https://www.youtube.com/watch?v=YoHD9XEInc0")
        assertThat(item.cast.first().avatarUrl).isEqualTo("https://image.tmdb.org/t/p/w185/abc.jpg")
        assertThat(item.cast.first().role).isEqualTo("Dom Cobb")
        assertThat(item.seasons.map { it.title }).containsExactly("Season 1", "Specials").inOrder()
        assertThat(item.seasons.first().episodes.first().runtimeMinutes).isEqualTo(52)
        assertThat(item.seasons.last().episodes.first().rating).isWithin(0.01f).of(7.9f)
    }

    @Test
    fun mergeAll_combinesSparseCinemetaWithRichTmdbWithoutLosingData() {
        val sparse = AddonManifestClient.parseMetaDto(
            json.decodeFromString(
                """
                {
                  "id": "tt0944947",
                  "type": "series",
                  "name": "Example Show",
                  "description": "A longer richer synopsis from Cinemeta that beats the short stub.",
                  "poster": "https://img/p.jpg",
                  "cast": ["Actor One", "Actor Two"],
                  "videos": [
                    { "id": "tt0944947:1:1", "season": 1, "episode": 1, "title": "Winter", "overview": "Ep 1 full plot" },
                    { "id": "tt0944947:1:2", "season": 1, "episode": 2, "title": "Road" }
                  ]
                }
                """.trimIndent(),
            ),
            sourceId = "cinemeta",
            sourceName = "Cinemeta",
        )
        val rich = AddonManifestClient.parseMetaDto(
            json.decodeFromString(
                """
                {
                  "id": "tt0944947",
                  "type": "series",
                  "name": "Example Show",
                  "tagline": "Winter is coming.",
                  "description": "Short stub.",
                  "poster": "https://img/p2.jpg",
                  "background": "https://img/bg.jpg",
                  "logo": "https://img/logo.png",
                  "certification": "TV-MA",
                  "app_extras": {
                    "cast": [{ "name": "Actor One", "character": "Hero", "photo": "https://img/a1.jpg" }]
                  },
                  "videos": [
                    { "id": "tt0944947:1:1", "season": 1, "episode": 1, "thumbnail": "https://img/s1e1.jpg" }
                  ]
                }
                """.trimIndent(),
            ),
            sourceId = "tmdb",
            sourceName = "TMDB",
        )

        val merged = MetaMerger.mergeAll(listOf(sparse, rich))!!
        assertThat(merged.backdropUrl).isEqualTo("https://img/bg.jpg")
        assertThat(merged.logoUrl).isEqualTo("https://img/logo.png")
        assertThat(merged.tagline).isEqualTo("Winter is coming.")
        assertThat(merged.ageRating).isEqualTo("TV-MA")
        assertThat(merged.overview).contains("longer richer synopsis")
        assertThat(merged.cast.first { it.name == "Actor One" }.avatarUrl).isEqualTo("https://img/a1.jpg")
        assertThat(merged.cast.first { it.name == "Actor One" }.role).isEqualTo("Hero")
        assertThat(merged.cast.map { it.name }).contains("Actor Two")
        assertThat(merged.seasons.first().episodes).hasSize(2)
        assertThat(merged.seasons.first().episodes.first().stillUrl).isEqualTo("https://img/s1e1.jpg")
        assertThat(merged.seasons.first().episodes.first().overview).isEqualTo("Ep 1 full plot")
        assertThat(merged.sourceName).contains("TMDB")
        assertThat(merged.sourceName).contains("Cinemeta")
    }

    @Test
    fun parseStreamBundle_preservesPerStreamSubtitlesAndProxyHeaders() {
        val raw = """
            {
              "streams": [
                {
                  "name": "Vidy · Miami",
                  "title": "1080p HLS fMP4",
                  "url": "https://moon.goldenkite.top/stream/master.m3u8",
                  "behaviorHints": {
                    "proxyHeaders": {
                      "request": {
                        "Referer": "https://www.vidy.st/"
                      }
                    }
                  },
                  "subtitles": [
                    { "lang": "en", "language": "English", "url": "https://moon.goldenkite.top/subs/en.vtt" },
                    { "lang": "en", "language": "English", "url": "https://moon.goldenkite.top/subs/en.vtt" },
                    { "lang": "und", "language": "Korean", "url": "https://vidapi.cloud/subs/ko.srt" },
                    { "lang": "bad", "url": "ftp://ignored.example/sub.srt" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val resp = json.decodeFromString<AddonStreamResponse>(raw)
        val bundle = AddonManifestClient.parseStreamBundle(resp, providerId = "vidy", addonName = "Vidy")

        assertThat(bundle.directPlayable).hasSize(1)
        val stream = bundle.directPlayable.first()
        assertThat(stream.headers["Referer"]).isEqualTo("https://www.vidy.st/")
        assertThat(stream.subtitles).hasSize(2)
        assertThat(stream.subtitles[0].url).isEqualTo("https://moon.goldenkite.top/subs/en.vtt")
        assertThat(stream.subtitles[0].lang).isEqualTo("en")
        assertThat(stream.subtitles[0].label).isEqualTo("English")
        assertThat(stream.subtitles[1].lang).isEqualTo("Korean")
        assertThat(stream.subtitles[1].label).isEqualTo("Korean")
    }
}
