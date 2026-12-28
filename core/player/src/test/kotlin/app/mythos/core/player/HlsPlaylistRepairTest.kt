package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HlsPlaylistRepairTest {

    @Test
    fun leavesAWellFormedPlaylistUntouched() {
        val playlist = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:3")
            appendLine("#EXT-X-TARGETDURATION:10")
            appendLine("#EXTINF:10.0,")
            appendLine("seg1.ts")
            appendLine("#EXTINF:10.0,")
            appendLine("seg2.ts")
            appendLine("#EXT-X-ENDLIST")
        }
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isFalse()
        assertThat(result.playlist).isEqualTo(playlist)
    }

    @Test
    fun addsMissingHeaderAndTargetDuration() {
        val playlist = "#EXTINF:10,\nseg1.ts\n#EXTINF:10,\nseg2.ts\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).isEqualTo(
            "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg1.ts\n#EXTINF:10,\nseg2.ts\n",
        )
    }

    @Test
    fun fixesAnExtinfWithoutADuration() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:,\nseg.ts\n#EXT-X-ENDLIST\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).contains("#EXTINF:10,")
        assertThat(result.playlist).doesNotContain("#EXTINF:,")
    }

    @Test
    fun usesTheTypicalDurationWhenTheFirstIsBroken() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:abc,\nseg1.ts\n#EXTINF:6.0,\nseg2.ts\n#EXT-X-ENDLIST\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).contains("#EXTINF:6,\nseg1.ts")
    }

    @Test
    fun quotesAnUnquotedUriAttribute() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n" +
            "#EXT-X-KEY:METHOD=AES-128,URI=https://k.example/key.bin\n" +
            "#EXTINF:6,\nseg.ts\n#EXT-X-ENDLIST\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).contains("URI=\"https://k.example/key.bin\"")
    }

    @Test
    fun stripsBomAndCarriageReturns() {
        val playlist = "\uFEFF#EXTM3U\r\n#EXT-X-TARGETDURATION:10\r\n#EXTINF:10,\r\nseg.ts\r\n#EXT-X-ENDLIST\r\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).isEqualTo(
            "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg.ts\n#EXT-X-ENDLIST\n",
        )
    }

    @Test
    fun dropsBlankLineBetweenExtinfAndItsSegment() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\n\nseg.ts\n#EXT-X-ENDLIST\n"
        val result = HlsPlaylistRepair.repair(playlist)
        assertThat(result.changed).isTrue()
        assertThat(result.playlist).isEqualTo("#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg.ts\n#EXT-X-ENDLIST\n")
    }

    @Test
    fun leavesAnHtmlErrorBodyAlone() {
        val body = "<html><body>403 Forbidden</body></html>"
        val result = HlsPlaylistRepair.repair(body)
        assertThat(result.changed).isFalse()
        assertThat(result.playlist).isEqualTo(body)
    }

    @Test
    fun leavesAnEmptyBodyAlone() {
        assertThat(HlsPlaylistRepair.repair("").changed).isFalse()
    }
}
