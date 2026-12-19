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
    fun upgrade_leavesUnknownCdnsAndNullsUntouched() {
        assertThat(ImageUrlUpgrader.upgrade(null)).isNull()
        assertThat(ImageUrlUpgrader.upgrade("   ")).isNull()
        val signed = "https://cdn.example.com/posters/movie.jpg?sig=abc123"
        assertThat(ImageUrlUpgrader.upgrade(signed, preferHighResBackdrop = true)).isEqualTo(signed)
    }

    @Test
    fun shouldFitInsteadOfCrop_flagsPortraitInLandscapeAndExtremeRatio() {
        // 2:3 portrait poster inside 16:9 card -> MUST fit (avoids 2.67x zoom & top chop!)
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(1000, 1500, 1600, 900)).isTrue()
        // 2:3 portrait poster inside 915x360 short phone landscape hero -> MUST fit (avoids 3.8x zoom!)
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(600, 900, 915, 360)).isTrue()
        // Normal 16:9 backdrop inside 16:9 or 1280x560 tablet hero -> Crop cleanly!
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(1920, 1080, 1280, 720)).isFalse()
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(1920, 1080, 1280, 560)).isFalse()
        // Extreme 2.85:1 phone landscape hero with 1.5:1 photo -> borderline (1.90 <= 2.0) Crop; 1.2:1 -> Fit
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(1200, 1000, 915, 320)).isTrue()
        // Unknown dims -> don't force fit
        assertThat(ImageUrlUpgrader.shouldFitInsteadOfCrop(0, 0, 1000, 500)).isFalse()
    }

    @Test
    fun looksLikePosterUrl_detectsMetahubPosterPaths() {
        assertThat(ImageUrlUpgrader.looksLikePosterUrl("https://images.metahub.space/poster/large/tt123/img")).isTrue()
        assertThat(ImageUrlUpgrader.looksLikePosterUrl("https://images.metahub.space/background/large/tt123/img")).isFalse()
        assertThat(ImageUrlUpgrader.looksLikePosterUrl(null)).isFalse()
    }
}
