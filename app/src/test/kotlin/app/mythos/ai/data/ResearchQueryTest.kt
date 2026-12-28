package app.mythos.ai.data

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * How a question becomes a search query.
 *
 * This is not cosmetic. The questions this app receives are written the way people write them —
 * "Dune Part Three 2026 niye latest info ki? kobe release" — and both IMDb and Wikipedia answered
 * that sentence with **nothing**. The title has to be dug out of the sentence before anything is
 * asked, which is what these cases pin.
 */
class ResearchQueryTest {

    @Test
    fun aMixedLanguageQuestionStillYieldsTheTitle() {
        val asked = "Dune Part Three 2026 niye latest info ki? kobe release, cast ke ke, rating kemon?"
        val candidates = WebResearch.candidateQueries(asked)

        // Tried as written first, then as the first words of the Latin script — which is exactly
        // "Dune Part Three 2026", the shape IMDb's suggestion endpoint does answer.
        assertThat(candidates.first()).isEqualTo(asked)
        assertThat(candidates).contains("Dune Part Three 2026")
        assertThat(candidates).contains("Dune Part Three")
    }

    @Test
    fun anEnglishQuestionIsNotRewrittenBeforeItIsTried() {
        val asked = "demon slayer infinity castle release date"
        assertThat(WebResearch.candidateQueries(asked).first()).isEqualTo(asked)
    }

    @Test
    fun aQuestionWithNoLatinTitleHasNothingToNarrow() {
        // A question in Bangla script: there is no Latin title to dig out, so it is asked as
        // written and the candidate list invents nothing.
        val asked = "এই ছবিটির রিভিউ কী"
        assertThat(WebResearch.candidateQueries(asked)).containsExactly(asked)
    }

    @Test
    fun questionWordsAreDroppedFromTheFallbackQuery() {
        assertThat(WebResearch.refinedQuery("Is Doomsday 2026 worth watching?"))
            .isEqualTo("Doomsday 2026 worth watching")
    }

    @Test
    fun aQuestionWithNothingLeftToStripHasNoFallback() {
        assertThat(WebResearch.refinedQuery("hi")).isNull()
    }
}
