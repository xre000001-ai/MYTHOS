package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SubtitleSyncCalculatorTest {

    @Test
    fun markHeardThenSaw_returnsPositiveOrNegativeDeltaAndResets() {
        val calc = SubtitleSyncCalculator()
        assertThat(calc.markHeard(10_000L)).isNull()
        assertThat(calc.markSaw(11_200L)).isEqualTo(-1_200L)
        // Must reset after producing delta
        assertThat(calc.markSaw(5_000L)).isNull()
    }

    @Test
    fun markSawThenHeard_clampsExtremeDeltaToThirtySeconds() {
        val calc = SubtitleSyncCalculator()
        assertThat(calc.markSaw(1_000L)).isNull()
        assertThat(calc.markHeard(90_000L)).isEqualTo(30_000L)
    }
}
