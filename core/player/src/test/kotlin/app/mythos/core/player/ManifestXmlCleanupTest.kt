package app.mythos.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestXmlCleanupTest {

    @Test
    fun cleanManifestIsLeftAlone() {
        val mpd = "<?xml version=\"1.0\"?><MPD mediaPresentationDuration=\"PT10S\"></MPD>"
        assertNull(ManifestXmlCleanup.clean(mpd))
    }

    @Test
    fun utf8BomIsStripped() {
        val body = "\uFEFF<?xml version=\"1.0\"?><MPD></MPD>"
        assertEquals("<?xml version=\"1.0\"?><MPD></MPD>", ManifestXmlCleanup.clean(body))
    }

    @Test
    fun nulPaddingAndLeadingWhitespaceAreStripped() {
        val body = "\u0000\u0000 \n\t<?xml version=\"1.0\"?><MPD></MPD>"
        assertEquals("<?xml version=\"1.0\"?><MPD></MPD>", ManifestXmlCleanup.clean(body))
    }

    @Test
    fun htmlBannerInFrontOfManifestIsCut() {
        val body = "<html><body>gateway</body></html><?xml version=\"1.0\"?><MPD></MPD>"
        assertEquals("<?xml version=\"1.0\"?><MPD></MPD>", ManifestXmlCleanup.clean(body))
    }

    @Test
    fun smoothStreamingRootIsRecognised() {
        val body = "\uFEFF  <SmoothStreamingMedia MajorVersion=\"2\"></SmoothStreamingMedia>"
        assertEquals(
            "<SmoothStreamingMedia MajorVersion=\"2\"></SmoothStreamingMedia>",
            ManifestXmlCleanup.clean(body),
        )
    }

    @Test
    fun plainHtmlIsNotRewritten() {
        assertNull(ManifestXmlCleanup.clean("<html><body>404 not found</body></html>"))
        assertNull(ManifestXmlCleanup.clean("{\"error\":\"expired\"}"))
        assertNull(ManifestXmlCleanup.clean(""))
    }

    @Test
    fun binaryFragmentIsNeverRewritten() {
        // SmoothStreaming `/Fragments(...)` and fMP4 chunks are full of NULs; stripping them would
        // corrupt the payload, so a non-XML body must always come back untouched (null = no change).
        val fragment = "\u0000\u0000\u0001\u0002ftypisom\u0000\u0000\u0000\u0018moov"
        assertNull(ManifestXmlCleanup.clean(fragment))
        assertNull(ManifestXmlCleanup.clean("\u0000\u0000iVBORw0KGgo=\u0000"))
    }

    @Test
    fun xmlCommentBeforeRootIsKept() {
        val body = "<!-- served by edge -->\n<MPD></MPD>"
        assertEquals(body, ManifestXmlCleanup.clean("\uFEFF$body"))
    }

    @Test
    fun detectsManifestUrlsAndContentTypes() {
        assertTrue(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/x/manifest.mpd?t=1", null))
        assertTrue(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/live.ism/manifest", null))
        assertTrue(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/s.isml/QualityLevels(1)", null))
        assertTrue(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/x/abc", "application/dash+xml"))
        assertFalse(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/x.m3u8", "application/vnd.apple.mpegurl"))
        assertFalse(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/movie.mp4", "video/mp4"))
        assertFalse(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/video.mkv", null))
        assertFalse(ManifestXmlCleanup.looksLikeXmlManifest("https://cdn.example/segment.m4s", null))
    }
}
