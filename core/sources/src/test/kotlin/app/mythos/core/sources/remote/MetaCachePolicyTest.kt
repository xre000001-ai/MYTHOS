package app.mythos.core.sources.remote

import app.mythos.core.model.Episode
import app.mythos.core.model.MediaItem
import app.mythos.core.model.MediaKind
import app.mythos.core.model.Season
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetaCachePolicyTest {

    private fun richMovie(
        id: String = "tt1160419",
        title: String = "Dune",
        posterUrl: String? = "https://cdn.example/poster/dune.jpg",
        backdropUrl: String? = "https://cdn.example/background/dune.jpg",
        logoUrl: String? = "https://cdn.example/logo/dune.png",
        overview: String = "Paul Atreides unites with Chani and the Fremen.",
    ): MediaItem = MediaItem(
        id = id,
        title = title,
        overview = overview,
        kind = MediaKind.MOVIE,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        logoUrl = logoUrl,
    )

    private fun richSeries(
        seasons: List<Season> = listOf(
            Season(
                number = 1,
                title = "Season 1",
                episodes = listOf(
                    Episode(
                        id = "tt0903747:1:1",
                        seriesId = "tt0903747",
                        seasonNumber = 1,
                        episodeNumber = 1,
                        title = "Pilot",
                        overview = "Walter White begins cooking.",
                        runtimeMinutes = 58,
                        airDate = "2008-01-20",
                    ),
                ),
            ),
        ),
    ): MediaItem = MediaItem(
        id = "tt0903747",
        title = "Breaking Bad",
        overview = "A chemistry teacher diagnosed with cancer.",
        kind = MediaKind.SERIES,
        posterUrl = "https://cdn.example/poster/bb.jpg",
        backdropUrl = "https://cdn.example/background/bb.jpg",
        logoUrl = "https://cdn.example/logo/bb.png",
        seasons = seasons,
    )

    @Test
    fun normalizeRouteMediaType_fixesUppercaseAliasesAndNonMediaTags() {
        assertThat(MetaCachePolicy.normalizeRouteMediaType("MOVIE", "tt1160419")).isEqualTo("movie")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("Series", "tt0903747")).isEqualTo("series")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("TV", "tt0903747")).isEqualTo("series")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("ANIME", "kitsu:7442")).isEqualTo("anime")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("", "kitsu:7442")).isEqualTo("anime")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("Action", "mal:16498")).isEqualTo("anime")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("", "tt0903747:1:2")).isEqualTo("series")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("Drama", "tt0903747", episodeKey = "tt0903747:1:1")).isEqualTo("series")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("", "tt1160419")).isEqualTo("movie")
        assertThat(MetaCachePolicy.normalizeRouteMediaType("film", "tmdb:438631")).isEqualTo("movie")
    }

    @Test
    fun classifyCacheTtlNs_givesCompleteTtlOnlyToErrorFreeRichMetadata() {
        val movie = richMovie()
        assertThat(MetaCachePolicy.isRich("movie", movie)).isTrue()
        assertThat(MetaCachePolicy.isIncomplete("movie", movie)).isFalse()
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", movie, errorCount = 0))
            .isEqualTo(MetaCachePolicy.COMPLETE_TTL_NS)
        assertThat(MetaCachePolicy.shouldServeCached("movie", movie, errorCount = 0)).isTrue()

        val series = richSeries()
        assertThat(MetaCachePolicy.isRich("series", series)).isTrue()
        assertThat(MetaCachePolicy.classifyCacheTtlNs("series", series, errorCount = 0))
            .isEqualTo(MetaCachePolicy.COMPLETE_TTL_NS)
    }

    @Test
    fun classifyCacheTtlNs_refusesToCacheIncompletePosterAsBackdropOrErroredMeta() {
        val noBackdrop = richMovie(backdropUrl = null)
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", noBackdrop, errorCount = 0)).isNull()
        assertThat(MetaCachePolicy.shouldServeCached("movie", noBackdrop, errorCount = 0)).isFalse()

        val posterCloneBg = richMovie(
            posterUrl = "https://image.tmdb.org/t/p/w500/same.jpg",
            backdropUrl = "https://image.tmdb.org/t/p/w1280/same.jpg",
        )
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", posterCloneBg, errorCount = 0)).isNull()

        val stubTitle = richMovie(title = "tt1160419")
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", stubTitle, errorCount = 0)).isNull()

        val noEpisodesSeries = richSeries(seasons = emptyList())
        assertThat(MetaCachePolicy.classifyCacheTtlNs("series", noEpisodesSeries, errorCount = 0)).isNull()

        val missingLogoWithError = richMovie(logoUrl = null)
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", missingLogoWithError, errorCount = 1)).isNull()
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", missingLogoWithError, errorCount = 0))
            .isEqualTo(MetaCachePolicy.PARTIAL_TTL_NS)

        val missingOverviewWithError = richMovie(overview = "")
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", missingOverviewWithError, errorCount = 1)).isNull()
        assertThat(MetaCachePolicy.classifyCacheTtlNs("movie", missingOverviewWithError, errorCount = 0))
            .isEqualTo(MetaCachePolicy.PARTIAL_TTL_NS)
    }

    @Test
    fun isIncomplete_flagsEmptySeasonShellsAndUntitledEpisodes() {
        val emptySeasonShell = richSeries(
            seasons = listOf(
                Season(number = 1, title = "Season 1", episodes = emptyList()),
                Season(
                    number = 2,
                    title = "Season 2",
                    episodes = listOf(
                        Episode(
                            id = "tt0903747:2:1",
                            seriesId = "tt0903747",
                            seasonNumber = 2,
                            episodeNumber = 1,
                            title = "Seven Thirty-Seven",
                            overview = "Walt and Jesse plan their next move.",
                            runtimeMinutes = 47,
                            airDate = "2009-03-08",
                        ),
                    ),
                ),
            ),
        )
        assertThat(MetaCachePolicy.hasRequiredEpisodes("series", emptySeasonShell)).isTrue()
        assertThat(MetaCachePolicy.hasCompleteEpisodeData("series", emptySeasonShell)).isFalse()
        assertThat(MetaCachePolicy.isIncomplete("series", emptySeasonShell)).isTrue()

        val blankEpisodes = richSeries(
            seasons = listOf(
                Season(
                    number = 1,
                    title = "Season 1",
                    episodes = listOf(
                        Episode(
                            id = "tt0903747:1:1",
                            seriesId = "tt0903747",
                            seasonNumber = 1,
                            episodeNumber = 1,
                            title = "",
                            overview = "",
                            runtimeMinutes = 0,
                            airDate = "",
                        ),
                    ),
                ),
            ),
        )
        assertThat(MetaCachePolicy.isIncomplete("series", blankEpisodes)).isTrue()
    }

    @Test
    fun isEmptyStub_rejectsBareIdOnlyShellWithoutDroppingMinimalItems() {
        val stub = MediaItem(id = "tt999", title = "tt999", kind = MediaKind.MOVIE)
        assertThat(MetaCachePolicy.isEmptyStub(stub)).isTrue()

        val minimalWithPoster = stub.copy(posterUrl = "https://cdn.example/p.jpg")
        assertThat(MetaCachePolicy.isEmptyStub(minimalWithPoster)).isFalse()

        val minimalWithTitle = stub.copy(title = "Real Movie")
        assertThat(MetaCachePolicy.isEmptyStub(minimalWithTitle)).isFalse()
    }
}
