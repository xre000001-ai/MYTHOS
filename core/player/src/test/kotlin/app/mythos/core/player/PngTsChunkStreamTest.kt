package app.mythos.core.player

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PngTsChunkStreamTest {

    private fun pngChunk(type: String, payload: ByteArray): ByteArray {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val out = ByteBuffer.allocate(8 + payload.size + 4).order(ByteOrder.BIG_ENDIAN)
        out.putInt(payload.size)
        out.put(typeBytes)
        out.put(payload)
        out.putInt(0x12345678) // CRC placeholder (not validated by streaming reader)
        return out.array()
    }

    private fun makeTsPackets(count: Int, seed: Int = 0): ByteArray {
        val bytes = ByteArray(count * 188)
        for (i in 0 until count) {
            val base = i * 188
            bytes[base] = 0x47
            bytes[base + 1] = ((seed + i) and 0x1F).toByte()
            bytes[base + 2] = ((seed + i) and 0xFF).toByte()
            for (j in 3 until 188) {
                bytes[base + j] = ((seed + i + j) and 0xFF).toByte()
            }
        }
        return bytes
    }

    private fun makePngWithChunks(vararg chunks: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        for ((type, payload) in chunks) {
            out.write(pngChunk(type, payload))
        }
        return out.toByteArray()
    }

    private fun drain(
        input: ByteArray,
        maxReadStep: Int = 4096,
        contentLength: Long = input.size.toLong(),
        contentType: String? = "image/png",
        imagexFmt: String? = null,
    ): Pair<Boolean, ByteArray> {
        var pos = 0
        val stream = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                if (pos >= input.size) -1 else {
                    val n = minOf(len, maxReadStep, input.size - pos)
                    System.arraycopy(input, pos, buf, off, n)
                    pos += n
                    n
                }
            },
            contentLength = contentLength,
            contentType = contentType,
            imagexFmt = imagexFmt,
        )
        stream.open()
        val out = ByteArrayOutputStream()
        val tmp = ByteArray(maxReadStep)
        while (true) {
            val n = stream.read(tmp, 0, tmp.size)
            if (n < 0) break
            out.write(tmp, 0, n)
        }
        return stream.unwrappedAny to out.toByteArray()
    }

    @Test
    fun unwrapsSingleTsDaChunkExactly_likeCinejoyPolarisSegment() {
        val ts = makeTsPackets(18, seed = 7)
        val ihdr = ByteArray(13) { 0x01 }
        val idat = ByteArray(11) { 0x02 }
        val png = makePngWithChunks(
            "IHDR" to ihdr,
            "IDAT" to idat,
            "tsDa" to ts,
            "IEND" to ByteArray(0),
        )
        // Verify full drain AND tiny 1-byte chunked upstream reads
        val (unwrapped, extracted) = drain(png)
        assertThat(unwrapped).isTrue()
        assertThat(extracted).isEqualTo(ts)

        val (unwrappedSlow, extractedSlow) = drain(png, maxReadStep = 1)
        assertThat(unwrappedSlow).isTrue()
        assertThat(extractedSlow).isEqualTo(ts)
    }

    @Test
    fun unwrapsAndConcatenatesMultipleTsDaChunksWithoutCrcCorruption() {
        val ts1 = makeTsPackets(5, seed = 1)
        val ts2 = makeTsPackets(7, seed = 50)
        val ts3 = makeTsPackets(3, seed = 99)
        val png = makePngWithChunks(
            "IHDR" to ByteArray(13),
            "tEXt" to "hello".toByteArray(),
            "IDAT" to ByteArray(11),
            "tsDa" to ts1,
            "tsDa" to ts2,
            "tsDa" to ts3,
            "IEND" to ByteArray(0),
        )
        val (unwrapped, extracted) = drain(png, maxReadStep = 17)
        assertThat(unwrapped).isTrue()
        assertThat(extracted).isEqualTo(ts1 + ts2 + ts3)
    }

    @Test
    fun unwrapsPostIendAppendedMpegTsWhenNoTsDaChunkExists() {
        val ts = makeTsPackets(4, seed = 11)
        val padding = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        val pngPrefix = makePngWithChunks(
            "IHDR" to ByteArray(13),
            "IDAT" to ByteArray(11),
            "IEND" to ByteArray(0),
        )
        val combined = pngPrefix + padding + ts
        val (unwrapped, extracted) = drain(combined, maxReadStep = 23)
        assertThat(unwrapped).isTrue()
        assertThat(extracted).isEqualTo(ts)
    }

    @Test
    fun fallsBackToSyncOffsetWhenRawPngMagicPrependedWithoutChunks() {
        val ts = makeTsPackets(4, seed = 3)
        val fakeHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(24) { 0xFF.toByte() }
        val combined = fakeHeader + ts
        val (unwrapped, extracted) = drain(combined, maxReadStep = 13)
        assertThat(unwrapped).isTrue()
        assertThat(extracted).isEqualTo(ts)
    }

    @Test
    fun passesThroughRawMpegTsAndFmp4Untouched() {
        val ts = makeTsPackets(3, seed = 2)
        val (unwrappedTs, outTs) = drain(ts, contentType = "video/mp2t")
        assertThat(unwrappedTs).isFalse()
        assertThat(outTs).isEqualTo(ts)

        val fmp4 = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(64) { 0x5A }
        val (unwrappedMp4, outMp4) = drain(fmp4, contentType = "application/octet-stream")
        assertThat(unwrappedMp4).isFalse()
        assertThat(outMp4).isEqualTo(fmp4)
    }

    @Test
    fun rejectsPoisoned72ByteWebpFromImageXPng2WebpImmediately() {
        val webp = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0x40, 0x00, 0x00, 0x00,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
        ) + ByteArray(60)
        val ex = assertThrows(PngUnwrapException::class.java) {
            drain(webp, contentType = "image/webp", imagexFmt = "png2webp")
        }
        assertThat(ex.isCdnCorruptedWebp).isTrue()
        assertThat(ex.message).contains("png2webp")
        assertThat(PngTsChunkStream.isUnrecoverableImageSegmentError(ex.message)).isTrue()
    }

    @Test
    fun rejectsBarePngWithNoTsDaAndNoTrailingData() {
        val bare = makePngWithChunks(
            "IHDR" to ByteArray(13),
            "IDAT" to ByteArray(11),
            "IEND" to ByteArray(0),
        )
        val ex = assertThrows(PngUnwrapException::class.java) {
            drain(bare)
        }
        assertThat(ex.isCdnCorruptedWebp).isFalse()
        assertThat(PngTsChunkStream.isUnrecoverableImageSegmentError(ex.message)).isTrue()
    }

    @Test
    fun shouldInspectSegment_skipsPlaylistsSubtitlesRangesAndMp4() {
        val ttcdn = "https://p16-oec-general-useast5.ttcdn-us.com/obj/tos-useast5-i-omjb5zjo8w-tx/59c29fd11a55417eabcaadefe93a1812"
        assertThat(PngTsChunkStream.shouldInspectSegment(ttcdn, "image/png", "png2png", 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment(ttcdn, "image/webp", "png2webp", 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment(ttcdn, "application/octet-stream", null, 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment(ttcdn, "image/png", null, 188L)).isFalse()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://erebus.cursed.st/playlists/1080p.m3u8", "application/vnd.apple.mpegurl", null, 0L)).isFalse()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/sub.vtt", "text/vtt", null, 0L)).isFalse()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1.m4s", "video/mp4", null, 0L)).isFalse()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/video.mp4", "video/mp4", null, 0L)).isFalse()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1.ts", "video/mp2t", null, 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1", "image/jpg", null, 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1", "image/avif", null, 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1", "text/plain", null, 0L)).isTrue()
    }

    @Test
    fun unwrapsPaddedPostIendMpegTsWithThreeSyncBytes() {
        val ts = makeTsPackets(4)
        val padding = ByteArray(512) { idx -> if (idx == 250) 0x47.toByte() else 0x11.toByte() }
        val wrapped = makePngWithChunks("IHDR" to ByteArray(13), "IEND" to ByteArray(0)) + padding + ts
        val (unwrapped, out) = drain(wrapped, maxReadStep = 64)
        assertThat(unwrapped).isTrue()
        assertThat(out).isEqualTo(ts)
    }

    @Test
    fun unwrapsLowercaseTsdaAndStopsCleanlyOnTrailingCorruptChunk() {
        val ts = makeTsPackets(2, seed = 7)
        val garbage = byteArrayOf(0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0x01, 0x02, 0x03, 0x04)
        val wrapped = makePngWithChunks(
            "IHDR" to ByteArray(13),
            "tsda" to ts.copyOfRange(0, 188),
            "TSDA" to ts.copyOfRange(188, ts.size),
        ) + garbage
        val (unwrapped, out) = drain(wrapped, maxReadStep = 99)
        assertThat(unwrapped).isTrue()
        assertThat(out).isEqualTo(ts)
    }

    @Test
    fun unwrapsPngWithLarge16KiBPostIendPaddingAndMpegTs() {
        val ts = makeTsPackets(4, seed = 5)
        val pad = ByteArray(16_384) { 0x22 }
        val wrapped = makePngWithChunks("IHDR" to ByteArray(13), "IEND" to ByteArray(0)) + pad + ts
        val (unwrapped, out) = drain(wrapped, maxReadStep = 512)
        assertThat(unwrapped).isTrue()
        assertThat(out).isEqualTo(ts)
    }

    @Test
    fun unwrapsPngWithCorruptChunkHeaderContainingFallbackTs() {
        val ts = makeTsPackets(4, seed = 11)
        val badChunk = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte(), 0x01, 0x02, 0x03, 0x04)
        val wrapped = makePngWithChunks("IHDR" to ByteArray(13)) + badChunk + ts
        val (unwrapped, out) = drain(wrapped, maxReadStep = 128)
        assertThat(unwrapped).isTrue()
        assertThat(out).isEqualTo(ts)
    }

    @Test
    fun unwrapsWebpGifJpegBmpWrappedMpegTs() {
        val ts = makeTsPackets(4, seed = 9)
        val webpHeader = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0x40, 0x00, 0x00, 0x00,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
        ) + ByteArray(60) { 0x33 }
        val (uWebp, oWebp) = drain(webpHeader + ts, contentType = "image/webp", imagexFmt = "png2webp")
        assertThat(uWebp).isTrue()
        assertThat(oWebp).isEqualTo(ts)

        val gifHeader = "GIF89a".toByteArray(Charsets.US_ASCII) + ByteArray(48) { 0x44 }
        val (uGif, oGif) = drain(gifHeader + ts, contentType = "image/gif")
        assertThat(uGif).isTrue()
        assertThat(oGif).isEqualTo(ts)

        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(64) { 0x55 }
        val (uJpg, oJpg) = drain(jpegHeader + ts, contentType = "image/jpeg")
        assertThat(uJpg).isTrue()
        assertThat(oJpg).isEqualTo(ts)

        val bmpHeader = byteArrayOf('B'.code.toByte(), 'M'.code.toByte()) + ByteArray(52) { 0x66 }
        val (uBmp, oBmp) = drain(bmpHeader + ts, contentType = "image/bmp")
        assertThat(uBmp).isTrue()
        assertThat(oBmp).isEqualTo(ts)
    }

    @Test
    fun unwrapsUnknownGarbagePrefixBeforeTripleSyncTsAndPreservesHevcFmp4() {
        val ts = makeTsPackets(4, seed = 13)
        val junk = ByteArray(1024) { idx -> if (idx % 17 == 0) 0x0A else 'X'.code.toByte() }
        val (uJunk, oJunk) = drain(junk + ts, contentType = "application/octet-stream")
        assertThat(uJunk).isTrue()
        assertThat(oJunk).isEqualTo(ts)

        // Ensure real fMP4 with `hevc` brand is NEVER misclassified as a HEIF still image.
        val hevcFmp4 = byteArrayOf(
            0x00, 0x00, 0x00, 0x14,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'h'.code.toByte(), 'e'.code.toByte(), 'v'.code.toByte(), 'c'.code.toByte(),
        ) + ByteArray(64) { 0x7A }
        val (uHevc, oHevc) = drain(hevcFmp4, contentType = "application/octet-stream")
        assertThat(uHevc).isFalse()
        assertThat(oHevc).isEqualTo(hevcFmp4)
    }

    @Test
    fun unwrapsPngWrappedFmp4AndReportsVideoMp4MimeType() {
        val fmp4 = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(),
        ) + ByteArray(128) { 0x42 }
        val wrapped = makePngWithChunks("IHDR" to ByteArray(13), "IEND" to ByteArray(0)) + fmp4
        var pos = 0
        val stream = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                if (pos >= wrapped.size) -1 else {
                    val n = minOf(len, 64, wrapped.size - pos)
                    System.arraycopy(wrapped, pos, buf, off, n)
                    pos += n
                    n
                }
            },
            contentLength = wrapped.size.toLong(),
            contentType = "image/png",
        )
        stream.open()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(128)
        while (true) {
            val n = stream.read(buf, 0, buf.size)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        assertThat(stream.unwrappedAny).isTrue()
        assertThat(stream.detectedMimeType).isEqualTo("video/mp4")
        assertThat(out.toByteArray()).isEqualTo(fmp4)
    }

    @Test
    fun shouldInspectSegment_inspectsDisguisedM4sOnlyWhenImageOrImagexHeaderPresent() {
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1.m4s", "image/png", null, 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1.m4s", "application/octet-stream", "png2png", 0L)).isTrue()
        assertThat(PngTsChunkStream.shouldInspectSegment("https://cdn.example/seg1.m4s", "video/mp4", null, 0L)).isFalse()
    }

    @Test
    fun sniffsDisguisedImageContentTypeForCleanHlsPlaylistAndFmp4Segment() {
        val playlistBytes = (
            "#EXTM3U\n#EXT-X-VERSION:7\n#EXT-X-TARGETDURATION:8\n" +
                "#EXT-X-MAP:URI=\"init.mp4\"\n#EXTINF:4.0,\nplaylist_000.jpg\n#EXT-X-ENDLIST\n"
            ).toByteArray(Charsets.UTF_8)
        var plPos = 0
        val plStream = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                if (plPos >= playlistBytes.size) -1 else {
                    val n = minOf(len, playlistBytes.size - plPos)
                    System.arraycopy(playlistBytes, plPos, buf, off, n)
                    plPos += n
                    n
                }
            },
            contentLength = playlistBytes.size.toLong(),
            contentType = "image/jpeg",
        )
        plStream.open()
        assertThat(plStream.unwrappedAny).isFalse()
        assertThat(plStream.sniffedMediaMimeType).isEqualTo("application/vnd.apple.mpegurl")
        val plOut = ByteArrayOutputStream()
        val plBuf = ByteArray(64)
        while (true) {
            val n = plStream.read(plBuf, 0, plBuf.size)
            if (n <= 0) break
            plOut.write(plBuf, 0, n)
        }
        assertThat(plOut.toByteArray()).isEqualTo(playlistBytes)

        val fmp4Seg = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            's'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 's'.code.toByte(), 'd'.code.toByte(), 'h'.code.toByte(),
            0x00, 0x00, 0x00, 0x00,
        ) + ByteArray(64) { 0x55 }
        var segPos = 0
        val segStream = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                if (segPos >= fmp4Seg.size) -1 else {
                    val n = minOf(len, fmp4Seg.size - segPos)
                    System.arraycopy(fmp4Seg, segPos, buf, off, n)
                    segPos += n
                    n
                }
            },
            contentLength = fmp4Seg.size.toLong(),
            contentType = "image/png",
        )
        segStream.open()
        assertThat(segStream.unwrappedAny).isFalse()
        assertThat(segStream.sniffedMediaMimeType).isEqualTo("video/mp4")
        val segOut = ByteArrayOutputStream()
        val segBuf = ByteArray(64)
        while (true) {
            val n = segStream.read(segBuf, 0, segBuf.size)
            if (n <= 0) break
            segOut.write(segBuf, 0, n)
        }
        assertThat(segOut.toByteArray()).isEqualTo(fmp4Seg)
    }

    @Test
    fun rejectsAnHtmlErrorPageServedAsASegment() {
        val body = "<!DOCTYPE html><html><body>403 Forbidden</body></html>".toByteArray(Charsets.US_ASCII)
        val ex = assertThrows(PngUnwrapException::class.java) { drain(body, contentType = "image/jpeg") }
        assertThat(ex.message).contains("text response")
        assertThat(PngTsChunkStream.isUnrecoverableImageSegmentError(ex.message)).isTrue()
    }

    @Test
    fun doesNotTreatALoneSyncByteInAShortTailAsMpegTs() {
        val tail = ByteArray(200) { 0x33 }
        tail[100] = 0x47
        val wrapped = makePngWithChunks("IHDR" to ByteArray(13), "IEND" to ByteArray(0)) + tail
        // A lone 0x47 that has no room for a following packet is not a transport stream; the old
        // reader returned its offset unverified and handed the garbage tail to the demuxer.
        assertThrows(PngUnwrapException::class.java) { drain(wrapped) }
    }

    @Test
    fun preservesPeekedBytesWhenUnrecognizedPayloadPassesThrough() {
        val raw = "CUSTOM_PAYLOAD_0123456789ABCDEF".toByteArray(Charsets.US_ASCII)
        val (unwrapped, out) = drain(raw, contentType = "application/octet-stream")
        assertThat(unwrapped).isFalse()
        assertThat(out).isEqualTo(raw)

        // Also cover strictHlsSegment = false (must restore initial peek instead of dropping first 16 bytes).
        var pos = 0
        val nonStrict = PngTsChunkStream(
            readUpstream = { buf, off, len ->
                if (pos >= raw.size) -1 else {
                    val n = minOf(len, raw.size - pos)
                    System.arraycopy(raw, pos, buf, off, n)
                    pos += n
                    n
                }
            },
            contentLength = raw.size.toLong(),
            contentType = "application/octet-stream",
            strictHlsSegment = false,
        )
        nonStrict.open()
        val nsOut = ByteArrayOutputStream()
        val tmp = ByteArray(64)
        while (true) {
            val n = nonStrict.read(tmp, 0, tmp.size)
            if (n <= 0) break
            nsOut.write(tmp, 0, n)
        }
        assertThat(nonStrict.unwrappedAny).isFalse()
        assertThat(nsOut.toByteArray()).isEqualTo(raw)
    }
}
