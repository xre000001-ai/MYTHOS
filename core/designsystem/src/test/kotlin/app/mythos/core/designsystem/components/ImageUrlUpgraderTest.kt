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
}
