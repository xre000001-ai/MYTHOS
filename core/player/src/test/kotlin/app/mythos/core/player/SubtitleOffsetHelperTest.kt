package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SubtitleOffsetHelperTest {

    @Test
    fun shiftSrt_shiftsForwardAndPreservesCommaSeparator() {
        val srt = "1\n00:00:01,500 --> 00:00:04,000\nHello world\n"
        val shifted = SubtitleOffsetHelper.shiftSubtitleText(srt, 2_500L)
        assertThat(shifted).contains("00:00:04,000 --> 00:00:06,500")
    }

    @Test
    fun shiftVttShort_expandsToHhMmSsWithDotSeparator() {
        val vtt = "WEBVTT\n\n01:02.100 --> 01:05.900\nLine one\n"
        val shifted = SubtitleOffsetHelper.shiftSubtitleText(vtt, 1_000L)
        assertThat(shifted).contains("00:01:03.100 --> 00:01:06.900")
    }

    @Test
    fun shiftNegative_clampsStartToZeroAndEnforcesMinDuration() {
        val srt = "1\n00:00:01,000 --> 00:00:01,800\nQuick line\n"
        val shifted = SubtitleOffsetHelper.shiftSubtitleText(srt, -5_000L)
        assertThat(shifted).contains("00:00:00,000 --> 00:00:00,250")
    }

    @Test
    fun shiftZeroOffset_returnsInputUnchanged() {
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nSame\n"
        assertThat(SubtitleOffsetHelper.shiftSubtitleText(srt, 0L)).isEqualTo(srt)
    }

    @Test
    fun shiftVttWithBom_preservesDotSeparator() {
        val vtt = "\uFEFFWEBVTT\n\n00:00:02.000 --> 00:00:05.000\nBOM line\n"
        val shifted = SubtitleOffsetHelper.shiftSubtitleText(vtt, 1_500L)
        assertThat(shifted).contains("00:00:03.500 --> 00:00:06.500")
        assertThat(shifted).doesNotContain("00:00:03,500")
    }
}
