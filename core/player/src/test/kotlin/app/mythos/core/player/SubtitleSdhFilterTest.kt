package app.mythos.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleSdhFilterTest {
    @Test
    fun stripsSquareAndRoundAnnotationsAndChevrons() {
        assertEquals("Wait here.", SubtitleSdhFilter.filterPlainText("[door slams] Wait here."))
        assertEquals("Hello", SubtitleSdhFilter.filterPlainText(">> JOHN: Hello (laughs)"))
        assertEquals("Come in", SubtitleSdhFilter.filterPlainText("Come in （sighs）"))
    }

    @Test
    fun returnsNullForPureSoundCue() {
        assertNull(SubtitleSdhFilter.filterPlainText("[suspenseful music playing]"))
        assertNull(SubtitleSdhFilter.filterPlainText("(panting)"))
        assertNull(SubtitleSdhFilter.filterPlainText("- [groans]"))
    }

    @Test
    fun preservesNormalSentenceWithColon() {
        assertEquals("He said:", SubtitleSdhFilter.filterPlainText("He said:"))
        assertEquals("Watch out for the car.", SubtitleSdhFilter.filterPlainText("Watch out for the car."))
    }

    @Test
    fun stripsNormalCaseMultiWordSpeakerLabelWhenDialogueFollows() {
        assertEquals("Let's go.", SubtitleSdhFilter.filterPlainText("Agent Mulder: Let's go."))
    }
}
