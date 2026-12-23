package app.mythos.core.player

import java.io.IOException
import java.util.Locale

/**
 * Thrown when an HLS segment disguised as an image cannot yield MPEG-TS bytes
 * (for example, ByteDance/TikTok ImageX `png2webp` destroying `tsDa` chunks into a 72-byte WebP,
 * or a bare 1x1 PNG containing no `tsDa` chunks and no trailing transport stream).
 */
class PngUnwrapException(
    message: String,
    val isCdnCorruptedWebp: Boolean = false,
) : IOException(message)

/**
 * Pure-JVM streaming unwrapper for PNG-disguised MPEG-TS HLS segments (e.g. Cinejoy Polaris,
 * Vidzee Peak, Vidrock Nova on `ttcdn-us.com` / similar CDNs):
 *
 * - Valid PNG with custom `tsDa` chunk(s) (single or multiple): yields concatenated `tsDa` payloads
 *   verbatim while stripping PNG magic, `IHDR`, `IDAT`, ancillary chunks, CRC32s, and `IEND`.
 * - Valid PNG with no `tsDa` chunk but bytes appended after `IEND`: yields the trailing stream
 *   starting at the first `0x47` MPEG-TS sync byte (when found in the first 188 bytes).
 * - Bare PNG (no `tsDa`, nothing after `IEND`) or truncated PNG header: throws [PngUnwrapException].
 * - Tiny WebP image (`imagex-fmt: png2webp` or `<= 256 B` in HLS context): throws [PngUnwrapException]
 *   with [PngUnwrapException.isCdnCorruptedWebp] = true so players fail over immediately.
 * - Any non-image payload (raw TS, fMP4, WebVTT, ID3, etc.): replays peeked bytes and passes through
 *   untouched with zero extra copying.
 */
class PngTsChunkStream(
    private val readUpstream: (buffer: ByteArray, offset: Int, length: Int) -> Int,
    private val contentLength: Long = -1L,
    private val contentType: String? = null,
    private val imagexFmt: String? = null,
    private val strictHlsSegment: Boolean = true,
) {
    private enum class Mode {
        PASSTHROUGH,
        READ_CHUNK_HEADER,
        READ_TSDA_PAYLOAD,
        EOF,
    }

    private var mode: Mode = Mode.PASSTHROUGH
    var unwrappedPng: Boolean = false
        private set

    private var pushback: ByteArray = ByteArray(0)
    private var pushbackPos: Int = 0
    private var pushbackEnd: Int = 0

    private val headerBuf = ByteArray(8)
    private var headerFilled = 0
    private val skipScratch = ByteArray(4096)

    private var chunkRemaining = 0L
    private var emittedTsDaBytes = 0L
    private var sawValidChunk = false
    private var initialized = false

    fun open() {
        if (initialized) return
        initialized = true

        val peek = ByteArray(PEEK_SIZE)
        var peekLen = 0
        while (peekLen < PEEK_SIZE) {
            val n = readUpstream(peek, peekLen, PEEK_SIZE - peekLen)
            if (n <= 0) break
            peekLen += n
        }

        val fmt = imagexFmt?.trim().orEmpty()
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()

        if (isWebpMagic(peek, peekLen)) {
            val reportedSize = if (contentLength > 0L) contentLength else peekLen.toLong()
            val isConvertedPng = fmt.contains("png2webp", ignoreCase = true)
            if (strictHlsSegment && (isConvertedPng || reportedSize in 1L..TINY_WEBP_MAX_BYTES)) {
                val label = fmt.ifBlank { ct.ifBlank { "image/webp" } }
                throw PngUnwrapException(
                    "CDN replaced HLS segment with WebP image ($label, $reportedSize B) — no video data",
                    isCdnCorruptedWebp = true,
                )
            }
            setPushback(peek, 0, peekLen)
            mode = Mode.PASSTHROUGH
            return
        }

        if (isPngMagic(peek, peekLen)) {
            unwrappedPng = true
            // Preserve bytes after the 8-byte PNG signature so chunk parsing starts seamlessly.
            if (peekLen > PNG_MAGIC.size) {
                setPushback(peek, PNG_MAGIC.size, peekLen)
            }
            mode = Mode.READ_CHUNK_HEADER
            return
        }

        if (peekLen > 0) {
            setPushback(peek, 0, peekLen)
        }
        mode = Mode.PASSTHROUGH
    }

    fun read(target: ByteArray, offset: Int, length: Int): Int {
        check(initialized) { "open() must be called before read()" }
        if (length == 0) return 0

        while (true) {
            when (mode) {
                Mode.EOF -> return -1

                Mode.PASSTHROUGH -> {
                    if (pushbackPos < pushbackEnd) {
                        val avail = pushbackEnd - pushbackPos
                        val toCopy = minOf(avail, length)
                        System.arraycopy(pushback, pushbackPos, target, offset, toCopy)
                        pushbackPos += toCopy
                        return toCopy
                    }
                    return readUpstream(target, offset, length)
                }

                Mode.READ_TSDA_PAYLOAD -> {
                    val toRead = minOf(length.toLong(), chunkRemaining).toInt()
                    val n = readInternal(target, offset, toRead)
                    if (n <= 0) {
                        mode = Mode.EOF
                        return if (emittedTsDaBytes > 0L) -1 else {
                            throw PngUnwrapException("HLS segment ended mid-tsDa chunk")
                        }
                    }
                    chunkRemaining -= n.toLong()
                    emittedTsDaBytes += n.toLong()
                    if (chunkRemaining == 0L) {
                        skipBytes(CRC_SIZE.toLong())
                        mode = Mode.READ_CHUNK_HEADER
                    }
                    return n
                }

                Mode.READ_CHUNK_HEADER -> {
                    while (headerFilled < headerBuf.size) {
                        val n = readInternal(headerBuf, headerFilled, headerBuf.size - headerFilled)
                        if (n <= 0) {
                            if (emittedTsDaBytes > 0L) {
                                mode = Mode.EOF
                                return -1
                            }
                            if (!sawValidChunk && headerFilled > 0) {
                                // Fallback for non-standard PNG-magic prefix without chunk framing.
                                fallbackToSyncPassthrough(headerBuf, headerFilled)
                                break
                            }
                            throw PngUnwrapException("HLS segment is a truncated PNG with no video data")
                        }
                        headerFilled += n
                    }
                    if (mode != Mode.READ_CHUNK_HEADER) continue

                    val chunkLen = readUint32BE(headerBuf, 0)
                    val validType = isAsciiLetters(headerBuf, 4, 4)
                    val validLen = chunkLen in 0L..MAX_CHUNK_LENGTH
                    if (!validType || !validLen) {
                        if (!sawValidChunk) {
                            fallbackToSyncPassthrough(headerBuf, headerFilled)
                            headerFilled = 0
                            continue
                        }
                        throw PngUnwrapException("Invalid PNG chunk framing in HLS segment (len=$chunkLen)")
                    }

                    sawValidChunk = true
                    val isTsDa = headerBuf[4] == 't'.code.toByte() &&
                        headerBuf[5] == 's'.code.toByte() &&
                        headerBuf[6] == 'D'.code.toByte() &&
                        headerBuf[7] == 'a'.code.toByte()
                    val isIend = headerBuf[4] == 'I'.code.toByte() &&
                        headerBuf[5] == 'E'.code.toByte() &&
                        headerBuf[6] == 'N'.code.toByte() &&
                        headerBuf[7] == 'D'.code.toByte()
                    headerFilled = 0

                    when {
                        isTsDa -> {
                            if (chunkLen == 0L) {
                                skipBytes(CRC_SIZE.toLong())
                            } else {
                                chunkRemaining = chunkLen
                                mode = Mode.READ_TSDA_PAYLOAD
                            }
                        }

                        isIend -> {
                            skipBytes(chunkLen + CRC_SIZE.toLong())
                            if (emittedTsDaBytes > 0L) {
                                mode = Mode.EOF
                                return -1
                            }
                            // Classic fake-PNG disguise: MPEG-TS bytes appended after IEND (scan up to 4 KiB for padded tails).
                            val tail = ByteArray(POST_IEND_SCAN_BYTES)
                            var tailLen = 0
                            while (tailLen < tail.size) {
                                val n = readInternal(tail, tailLen, tail.size - tailLen)
                                if (n <= 0) break
                                tailLen += n
                            }
                            if (tailLen == 0) {
                                throw PngUnwrapException("HLS segment is a bare PNG image with no video data")
                            }
                            val syncOffset = findTsSyncOffset(tail, tailLen)
                            val start = if (syncOffset >= 0) syncOffset else 0
                            setPushback(tail, start, tailLen)
                            mode = Mode.PASSTHROUGH
                        }

                        else -> {
                            skipBytes(chunkLen + CRC_SIZE.toLong())
                        }
                    }
                }
            }
        }
    }

    private fun fallbackToSyncPassthrough(initial: ByteArray, initialLen: Int) {
        val probe = ByteArray(maxOf(initialLen, TS_PACKET_SIZE * 4))
        System.arraycopy(initial, 0, probe, 0, initialLen)
        var probeLen = initialLen
        while (probeLen < probe.size) {
            val n = readInternal(probe, probeLen, probe.size - probeLen)
            if (n <= 0) break
            probeLen += n
        }
        val syncOffset = findTsSyncOffset(probe, probeLen)
        if (syncOffset >= 0) {
            setPushback(probe, syncOffset, probeLen)
            mode = Mode.PASSTHROUGH
        } else {
            throw PngUnwrapException("HLS segment starts with PNG header but contains no MPEG-TS sync")
        }
    }

    private fun readInternal(target: ByteArray, offset: Int, length: Int): Int {
        if (pushbackPos < pushbackEnd) {
            val avail = pushbackEnd - pushbackPos
            val toCopy = minOf(avail, length)
            System.arraycopy(pushback, pushbackPos, target, offset, toCopy)
            pushbackPos += toCopy
            return toCopy
        }
        return readUpstream(target, offset, length)
    }

    private fun skipBytes(count: Long) {
        var remaining = count
        while (remaining > 0L) {
            val toRead = minOf(remaining, skipScratch.size.toLong()).toInt()
            val n = readInternal(skipScratch, 0, toRead)
            if (n <= 0) return
            remaining -= n.toLong()
        }
    }

    private fun setPushback(src: ByteArray, start: Int, end: Int) {
        val size = end - start
        if (size <= 0) {
            pushback = ByteArray(0)
            pushbackPos = 0
            pushbackEnd = 0
            return
        }
        val copy = ByteArray(size)
        System.arraycopy(src, start, copy, 0, size)
        pushback = copy
        pushbackPos = 0
        pushbackEnd = size
    }

    companion object {
        private const val PEEK_SIZE = 12
        private const val CRC_SIZE = 4
        private const val TS_PACKET_SIZE = 188
        private const val TINY_WEBP_MAX_BYTES = 256L
        private const val MAX_CHUNK_LENGTH = 64L * 1024L * 1024L

        private val PNG_MAGIC = byteArrayOf(
            0x89.toByte(),
            0x50,
            0x4E,
            0x47,
            0x0D,
            0x0A,
            0x1A,
            0x0A,
        )

        private val NON_SEGMENT_EXTENSIONS = listOf(
            ".m3u8", ".mpd", ".ism", ".isml",
            ".vtt", ".srt", ".ass", ".ssa", ".ttml", ".xml", ".json",
            ".m4s", ".mp4", ".mkv", ".webm", ".mov", ".avi",
            ".mp3", ".aac", ".flac",
        )

        fun isPngMagic(bytes: ByteArray, length: Int): Boolean {
            if (length < PNG_MAGIC.size) return false
            for (i in PNG_MAGIC.indices) {
                if (bytes[i] != PNG_MAGIC[i]) return false
            }
            return true
        }

        fun isWebpMagic(bytes: ByteArray, length: Int): Boolean {
            if (length < 12) return false
            return bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
        }

        fun shouldInspectSegment(
            url: String,
            contentType: String?,
            imagexFmt: String?,
            position: Long,
        ): Boolean {
            if (position != 0L) return false
            val lower = url.trim().lowercase(Locale.ROOT)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val path = lower.substringBefore('#').substringBefore('?')
            if (NON_SEGMENT_EXTENSIONS.any { path.endsWith(it) }) return false
            if (!imagexFmt.isNullOrBlank()) return true
            val ct = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return ct.isBlank() ||
                ct.startsWith("image/png") ||
                ct.startsWith("image/webp") ||
                ct.startsWith("image/gif") ||
                ct.startsWith("image/jpeg") ||
                ct.startsWith("image/jpg") ||
                ct.startsWith("image/avif") ||
                ct.startsWith("image/bmp") ||
                ct == "text/plain" ||
                ct == "application/octet-stream" ||
                ct == "binary/octet-stream" ||
                ct == "video/mp2t" ||
                ct == "video/mpeg" ||
                ct == "application/x-mpegts"
        }

        fun isUnrecoverableImageSegmentError(message: String?): Boolean {
            val lower = message.orEmpty().lowercase(Locale.ROOT)
            return lower.contains("png2webp") ||
                lower.contains("replaced hls segment with webp") ||
                lower.contains("bare png image") ||
                lower.contains("truncated png")
        }

        internal const val POST_IEND_SCAN_BYTES = 4096

        internal fun findTsSyncOffset(bytes: ByteArray, length: Int): Int {
            val limit = minOf(length, POST_IEND_SCAN_BYTES)
            for (i in 0 until limit) {
                if (bytes[i] != 0x47.toByte()) continue
                if (i < TS_PACKET_SIZE) {
                    if (i + TS_PACKET_SIZE < length) {
                        if (bytes[i + TS_PACKET_SIZE] == 0x47.toByte()) return i
                    } else {
                        return i
                    }
                } else if (
                    i + TS_PACKET_SIZE * 2 < length &&
                    bytes[i + TS_PACKET_SIZE] == 0x47.toByte() &&
                    bytes[i + TS_PACKET_SIZE * 2] == 0x47.toByte()
                ) {
                    return i
                }
            }
            return -1
        }

        private fun isAsciiLetters(bytes: ByteArray, offset: Int, count: Int): Boolean {
            for (i in offset until offset + count) {
                val c = bytes[i].toInt() and 0xFF
                val isUpper = c in 'A'.code..'Z'.code
                val isLower = c in 'a'.code..'z'.code
                if (!isUpper && !isLower) return false
            }
            return true
        }

        private fun readUint32BE(bytes: ByteArray, offset: Int): Long =
            ((bytes[offset].toLong() and 0xFFL) shl 24) or
                ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
                ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
                (bytes[offset + 3].toLong() and 0xFFL)
    }
}
