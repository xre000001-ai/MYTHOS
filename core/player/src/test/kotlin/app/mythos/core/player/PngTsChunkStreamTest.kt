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
        return stream.unwrappedPng to out.toByteArray()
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
        val png = makePngWithChunks(
            "IHDR" to ByteArray(13),
            "IDAT" to ByteArray(16),
            "IEND" to ByteArray(0),
        ) + padding + ts
        val (unwrapped, out) = drain(png)
        assertThat(unwrapped).isTrue()
        assertThat(out).isEqualTo(ts)
    }
}
