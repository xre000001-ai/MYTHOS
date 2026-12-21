package app.mythos.core.designsystem.components

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ImageUrlUpgraderTest {

    @Test
    fun upgrade_passesAddonUrlsVerbatimWithoutRewriting() {
        val metahubMed = "https://images.metahub.space/background/medium/tt1234567/img"
        val metahubSmall = "https://images.metahub.space/poster/small/tt1234567/img"
        val tmdbW500 = "https://image.tmdb.org/t/p/w500/abc.jpg"
        val kitsuSmall = "https://media.kitsu.io/anime/poster_images/123/small.jpg"
        val malThumb = "https://cdn.myanimelist.net/images/anime/10/47347t.jpg"
        val amazonSmall = "https://m.media-amazon.com/images/M/MV5Babc._V1_SX300.jpg"
        val signed = "https://cdn.example.com/img.jpg?token=abc&sig=123"

        assertThat(ImageUrlUpgrader.upgrade(metahubMed, preferHighResBackdrop = true)).isEqualTo(metahubMed)
        assertThat(ImageUrlUpgrader.upgrade(metahubSmall)).isEqualTo(metahubSmall)
        assertThat(ImageUrlUpgrader.upgrade(tmdbW500, preferHighResBackdrop = true)).isEqualTo(tmdbW500)
        assertThat(ImageUrlUpgrader.upgrade(kitsuSmall)).isEqualTo(kitsuSmall)
        assertThat(ImageUrlUpgrader.upgrade(malThumb)).isEqualTo(malThumb)
        assertThat(ImageUrlUpgrader.upgrade(amazonSmall)).isEqualTo(amazonSmall)
        assertThat(ImageUrlUpgrader.upgrade(signed, preferHighResBackdrop = true)).isEqualTo(signed)
        assertThat(ImageUrlUpgrader.upgrade("  $metahubMed  ")).isEqualTo(metahubMed)
        assertThat(ImageUrlUpgrader.upgrade(null)).isNull()
        assertThat(ImageUrlUpgrader.upgrade("   ")).isNull()
    }
}
