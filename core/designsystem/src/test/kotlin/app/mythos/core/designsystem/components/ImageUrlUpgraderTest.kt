package app.mythos.core.designsystem.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ImageUrlUpgraderTest {

    @Test
    fun upgrade_upgradesMetahubSmallAndMediumToLarge() {
        assertThat(ImageUrlUpgrader.upgrade("https://images.metahub.space/poster/small/tt1234567/img"))
            .isEqualTo("https://images.metahub.space/poster/large/tt1234567/img")
        assertThat(ImageUrlUpgrader.upgrade("https://images.metahub.space/background/medium/tt1234567/img"))
            .isEqualTo("https://images.metahub.space/background/large/tt1234567/img")
        assertThat(ImageUrlUpgrader.upgrade("https://images.metahub.space/background/large/tt1234567/img"))
            .isEqualTo("https://images.metahub.space/background/large/tt1234567/img")
    }

    @Test
    fun upgrade_upgradesTmdbResolutionForBackdropsAndPosters() {
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w500/abc.jpg", preferHighResBackdrop = true))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/abc.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w342/abc.jpg", preferHighResBackdrop = false))
            .isEqualTo("https://image.tmdb.org/t/p/w780/abc.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/original/abc.jpg", preferHighResBackdrop = true))
            .isEqualTo("https://image.tmdb.org/t/p/original/abc.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w1280/abc.jpg", preferHighResBackdrop = false))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/abc.jpg")
    }

    @Test
    fun upgrade_upgradesMetahubLogosAndAmazonAndOriginalBackdrops() {
        assertThat(ImageUrlUpgrader.upgrade("https://images.metahub.space/logo/medium/tt1234567/img"))
            .isEqualTo("https://images.metahub.space/logo/large/tt1234567/img")
        assertThat(ImageUrlUpgrader.upgrade("https://live.metahub.space/poster/small/tt1234567/img"))
            .isEqualTo("https://live.metahub.space/poster/large/tt1234567/img")
        assertThat(
            ImageUrlUpgrader.upgrade(
                "https://image.tmdb.org/t/p/w1280/hero.jpg",
                preferHighResBackdrop = true,
                preferOriginalBackdrop = true,
            ),
        ).isEqualTo("https://image.tmdb.org/t/p/original/hero.jpg")
        assertThat(
            ImageUrlUpgrader.upgrade("https://m.media-amazon.com/images/M/MV5Babc._V1_SX300.jpg"),
        ).isEqualTo("https://m.media-amazon.com/images/M/MV5Babc._V1_SX960_.jpg")
        assertThat(
            ImageUrlUpgrader.upgrade("https://m.media-amazon.com/images/M/MV5Babc._V1_SX1500.jpg"),
        ).isEqualTo("https://m.media-amazon.com/images/M/MV5Babc._V1_SX1500.jpg")
    }

    @Test
    fun upgrade_upgradesKitsuMalAndTvdbArtwork() {
        assertThat(ImageUrlUpgrader.upgrade("https://media.kitsu.io/anime/poster_images/123/small.jpg"))
            .isEqualTo("https://media.kitsu.io/anime/poster_images/123/large.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://media.kitsu.app/anime/cover_images/456/medium.webp"))
            .isEqualTo("https://media.kitsu.app/anime/cover_images/456/large.webp")
        assertThat(ImageUrlUpgrader.upgrade("https://cdn.myanimelist.net/images/anime/10/47347t.jpg"))
            .isEqualTo("https://cdn.myanimelist.net/images/anime/10/47347l.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://artworks.thetvdb.com/banners/posters/12345_t.jpg"))
            .isEqualTo("https://artworks.thetvdb.com/banners/posters/12345.jpg")
    }

    @Test
    fun upgrade_leavesUnknownCdnsAndNullsUntouched() {
        assertThat(ImageUrlUpgrader.upgrade(null)).isNull()
        assertThat(ImageUrlUpgrader.upgrade("   ")).isNull()
        val signed = "https://cdn.example.com/posters/movie.jpg?sig=abc123"
        assertThat(ImageUrlUpgrader.upgrade(signed, preferHighResBackdrop = true)).isEqualTo(signed)
    }

    @Test
    fun upgradeLogo_keepsMetahubMediumAndUpgradesTmdbToOriginal() {
        assertThat(ImageUrlUpgrader.upgradeLogo("https://images.metahub.space/logo/medium/tt0903747/img"))
            .isEqualTo("https://images.metahub.space/logo/medium/tt0903747/img")
        assertThat(ImageUrlUpgrader.upgradeLogo("https://live.metahub.space/logo/medium/tt0903747/img"))
            .isEqualTo("https://live.metahub.space/logo/medium/tt0903747/img")
        assertThat(ImageUrlUpgrader.upgradeLogo("https://image.tmdb.org/t/p/w500/logo.png"))
            .isEqualTo("https://image.tmdb.org/t/p/original/logo.png")
        assertThat(ImageUrlUpgrader.upgradeLogo("https://image.tmdb.org/t/p/original/logo.png"))
            .isEqualTo("https://image.tmdb.org/t/p/original/logo.png")
        assertThat(ImageUrlUpgrader.upgradeLogo("https://m.media-amazon.com/images/M/MV5Babc._V1_SX300.png"))
            .isEqualTo("https://m.media-amazon.com/images/M/MV5Babc._V1_SX1280_.png")
        assertThat(ImageUrlUpgrader.upgradeLogo(null)).isNull()
    }

    @Test
    fun upgrade_respectsAddonExplicitQualityQueryParamsAndRatingHosts() {
        // Any query parameter or fragment (quality, width, size, signature) is left verbatim.
        val tmdbWithQ = "https://image.tmdb.org/t/p/w342/abc.jpg?quality=high"
        assertThat(ImageUrlUpgrader.upgrade(tmdbWithQ, preferHighResBackdrop = true)).isEqualTo(tmdbWithQ)
        val metahubWithQ = "https://images.metahub.space/poster/small/tt1234567/img?w=600"
        assertThat(ImageUrlUpgrader.upgrade(metahubWithQ)).isEqualTo(metahubWithQ)
        val kitsuWithQ = "https://media.kitsu.io/anime/poster_images/123/small.jpg?updated=1"
        assertThat(ImageUrlUpgrader.upgrade(kitsuWithQ)).isEqualTo(kitsuWithQ)

        // Custom rating-poster addon hosts are never rewritten.
        val rpdb = "https://api.ratingposterdb.com/t0-free-rpdb/imdb/poster-default/tt0903747.jpg"
        assertThat(ImageUrlUpgrader.upgrade(rpdb)).isEqualTo(rpdb)
        val topPosters = "https://api.top-posters.com/tt0903747/poster.jpg"
        assertThat(ImageUrlUpgrader.upgrade(topPosters)).isEqualTo(topPosters)

        // Amazon explicit crop / quality / format flags are never stripped or overwritten.
        val amazonCr = "https://m.media-amazon.com/images/M/MV5Babc._V1_QL75_UX380_CR0,0,380,562_.jpg"
        assertThat(ImageUrlUpgrader.upgrade(amazonCr)).isEqualTo(amazonCr)
        val amazonFm = "https://m.media-amazon.com/images/M/MV5Babc._V1_FMjpg_UX500_.jpg"
        assertThat(ImageUrlUpgrader.upgrade(amazonFm)).isEqualTo(amazonFm)

        // Explicit TMDB poster widths >= w500 are preserved on poster cards (while tiny w342 upgrades & w500 backdrop upgrades).
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w500/poster.jpg", preferHighResBackdrop = false))
            .isEqualTo("https://image.tmdb.org/t/p/w500/poster.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w780/poster.jpg", preferHighResBackdrop = false))
            .isEqualTo("https://image.tmdb.org/t/p/w780/poster.jpg")
        assertThat(ImageUrlUpgrader.upgrade("https://image.tmdb.org/t/p/w500/bg.jpg", preferHighResBackdrop = true))
            .isEqualTo("https://image.tmdb.org/t/p/w1280/bg.jpg")
    }
}
