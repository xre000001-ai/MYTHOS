package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The SPS/PPS init-segment injection always inserts an `EXT-X-MAP`, which is a protocol version 6
 * tag. These tests pin the version bump that makes a v3 playlist accept it.
 */
class HlsParameterSetInitTest {

    private val initUri = "data:video/mp2t;base64,AA=="

    @Test
    fun raisesVersionThreeToSixBeforeInsertingTheInitSegment() {
        val playlist = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg1.ts\n#EXT-X-ENDLIST\n"
        val result = HlsParameterSetInit.insertInitSegment(playlist, initUri)

        assertThat(result).isNotNull()
        assertThat(result).doesNotContain("#EXT-X-VERSION:3")
        assertThat(result).contains("#EXT-X-VERSION:6\n")
        assertThat(result).contains("#EXT-X-MAP:URI=\"$initUri\"\n#EXTINF:10,")
    }

    @Test
    fun insertsAVersionTagWhenThePlaylistHasNone() {
        val playlist = "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg1.ts\n#EXT-X-ENDLIST\n"
        val result = HlsParameterSetInit.insertInitSegment(playlist, initUri)

        assertThat(result).isNotNull()
        assertThat(result).startsWith("#EXTM3U\n#EXT-X-VERSION:6\n")
        assertThat(result).contains("#EXT-X-MAP:URI=\"$initUri\"")
    }

    @Test
    fun leavesAnAlreadyVersionSixPlaylistAtVersionSix() {
        val playlist = "#EXTM3U\n#EXT-X-VERSION:6\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg1.ts\n#EXT-X-ENDLIST\n"
        val result = HlsParameterSetInit.insertInitSegment(playlist, initUri)

        assertThat(result).contains("#EXT-X-VERSION:6\n")
        assertThat(result).doesNotContain("#EXT-X-VERSION:66")
    }

    @Test
    fun insertsTheMapImmediatelyBeforeTheFirstExtinf() {
        val playlist = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\nseg1.ts\n#EXTINF:10,\nseg2.ts\n#EXT-X-ENDLIST\n"
        val result = HlsParameterSetInit.insertInitSegment(playlist, initUri)

        assertThat(result).isNotNull()
        assertThat(result!!.indexOf("#EXT-X-MAP")).isLessThan(result.indexOf("#EXTINF"))
    }

    @Test
    fun refusesAPlaylistWithoutAnySegment() {
        assertThat(HlsParameterSetInit.insertInitSegment("#EXTM3U\n#EXT-X-ENDLIST\n", initUri)).isNull()
    }

    @Test
    fun rejectsAMasterPlaylistAndAPlaylistWithAnInitSegment() {
        assertThat(HlsParameterSetInit.eligibleSegmentUris("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8\n")).isNull()
        assertThat(
            HlsParameterSetInit.eligibleSegmentUris(
                "#EXTM3U\n#EXT-X-MAP:URI=\"i.mp4\"\n#EXTINF:6,\na.ts\n#EXTINF:6,\nb.ts\n#EXT-X-ENDLIST\n",
            ),
        ).isNull()
    }

    @Test
    fun acceptsAFinishedPlaylistOfTwoPlainSegments() {
        val uris = HlsParameterSetInit.eligibleSegmentUris(
            "#EXTM3U\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\na.ts\n#EXTINF:10,\nb.ts\n#EXT-X-ENDLIST\n",
        )
        assertThat(uris).containsExactly("a.ts", "b.ts").inOrder()
    }
}
