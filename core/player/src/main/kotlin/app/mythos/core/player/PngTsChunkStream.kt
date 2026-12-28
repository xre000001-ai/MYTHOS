package app.mythos.core.player

import java.io.IOException
import java.util.Locale

/**
 * Thrown when an HLS segment disguised as an image cannot yield MPEG-TS or fMP4 bytes
 * (for example, ByteDance/TikTok ImageX `png2webp` destroying `tsDa` chunks into a 72-byte WebP,
 * or a bare 1x1 PNG/GIF/JPEG/BMP containing zero video payload).
 */
class PngUnwrapException(
    message: String,
    val isCdnCorruptedWebp: Boolean = false,
) : IOException(message)

/**
 * Pure-JVM streaming unwrapper for disguised and malformed media segments:
 *
 * - Valid PNG with custom `tsDa` chunk(s) (case-insensitive, single or multiple): yields
 *   concatenated `tsDa` payloads verbatim while stripping PNG framing and CRCs.
 * - Valid PNG with corrupt/truncated chunk framing after valid `tsDa` payload: closes cleanly at EOF.
 * - Valid PNG with no `tsDa` chunk (even with corrupt framing or up to 64 KiB padding after `IEND`):
 *   scans for verified MPEG-TS sync (`0x47` at +188/+376) or fMP4 box (`ftyp`/`styp`/`moof`).
 * - Fake-image wrappers using WebP (`RIFF...WEBP`), GIF (`GIF87a`/`GIF89a`), JPEG (`FF D8 FF`),
 *   BMP (`BM`), or AVIF/HEIF (`ftypavif`/`ftypheic`/`ftypmif1`): scans up to 64 KiB for appended
 *   MPEG-TS or fMP4 video data and strips the fake image prefix.
 * - Arbitrary garbage/padding/HTML prefix before a stream: peeks up to 16 KiB and strips leading
 *   junk if a verified triple-sync MPEG-TS (`0x47` at `i`, `i+188`, `i+376`) is discovered.
 * - Tiny image-only responses (e.g. 72-byte `png2webp` 1x1 WebP or bare PNG) with zero video bytes:
 *   throws [PngUnwrapException] so players fail over immediately instead of retrying forever.
 * - All valid raw TS, fMP4, MKV/WebM, FLV, WebVTT, ID3, audio, and playlist streams pass through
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

    /** True whenever any wrapper header (PNG, WebP, GIF, JPEG, BMP, AVIF, or junk prefix) was stripped. */
    var unwrappedAny: Boolean = false
        private set

    /** Rewritten MIME type when [unwrappedAny] is true (`video/mp2t` or `video/mp4`). */
    var detectedMimeType: String = "video/mp2t"
        private set

    /**
     * Real MIME type sniffed from a clean passthrough payload served under a disguised image
     * Content-Type (or `imagex-fmt` header), without altering byte length (e.g. `playlist.jpg`
     * holding `#EXTM3U` or `playlist_000.jpg`/`.png`/`.jpeg` holding fMP4 `styp`/`moof` boxes).
     */
    var sniffedMediaMimeType: String? = null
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

        // 1. Real PNG wrapper: parse tsDa chunks or fall back to post-IEND / corrupt-chunk TS/fMP4 scan.
        if (isPngMagic(peek, peekLen)) {
            unwrappedPng = true
            unwrappedAny = true
            detectedMimeType = "video/mp2t"
            if (peekLen > PNG_MAGIC.size) {
                setPushback(peek, PNG_MAGIC.size, peekLen)
            }
            mode = Mode.READ_CHUNK_HEADER
            return
        }

        // 2. WebP wrapper: try recovering trailing MPEG-TS/fMP4 first; only fail fast if zero video bytes exist.
        if (isWebpMagic(peek, peekLen)) {
            val reportedSize = if (contentLength > 0L) contentLength else peekLen.toLong()
            val riffPayloadSize = if (peekLen >= 8) readUint32LE(peek, 4) else -1L
            val riffEnd = if (riffPayloadSize >= 4L) {
                val raw = 8L + riffPayloadSize
                if ((raw and 1L) == 1L) raw + 1L else raw
            } else {
                -1L
            }
            val startSearch = if (riffEnd in 12L..IMAGE_WRAPPER_SCAN_BYTES.toLong()) riffEnd.toInt() else 12
            if (tryStripWrapperOrGarbage(peek, peekLen, minOffset = startSearch, maxScan = IMAGE_WRAPPER_SCAN_BYTES, requireTripleSync = true, allowFmp4 = true)) {
                return
            }
            val isConvertedPng = fmt.contains("png2webp", ignoreCase = true)
            if (strictHlsSegment && (isConvertedPng || reportedSize in 1L..TINY_IMAGE_MAX_BYTES)) {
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

        // 3. Other fake-image wrappers (GIF, JPEG, BMP, AVIF/HEIF): strip wrapper if video payload follows.
        if (isFakeImageMagic(peek, peekLen)) {
            val reportedSize = if (contentLength > 0L) contentLength else peekLen.toLong()
            if (tryStripWrapperOrGarbage(peek, peekLen, minOffset = 4, maxScan = IMAGE_WRAPPER_SCAN_BYTES, requireTripleSync = true, allowFmp4 = true)) {
                return
            }
            if (strictHlsSegment && (reportedSize in 1L..TINY_IMAGE_MAX_BYTES || fmt.isNotBlank() || ct.startsWith("image/"))) {
                val label = fmt.ifBlank { ct.ifBlank { "image" } }
                throw PngUnwrapException(
                    "CDN replaced HLS segment with image ($label, $reportedSize B) — no video data",
                    isCdnCorruptedWebp = true,
                )
            }
            setPushback(peek, 0, peekLen)
            mode = Mode.PASSTHROUGH
            return
        }

        // 3b. A segment that is really an HTML or JSON error page (WAF block, CDN login page,
        // rate-limit body) can never be media. Failing here is what lets the player move on to the
        // next mirror, instead of feeding markup to the extractor and stalling on it.
        if (strictHlsSegment && isTextResponse(peek, peekLen)) {
            throw PngUnwrapException("HLS segment returned a text response (HTML/JSON) instead of media")
        }

        // 4. Known legitimate media/playlist/subtitle payloads pass through untouched at zero cost.
        if (peekLen == 0 || isKnownCleanHeader(peek, peekLen)) {
            if (peekLen > 0) {
                if (ct.startsWith("image/") || fmt.isNotBlank()) {
                    sniffedMediaMimeType = sniffDisguisedCleanMime(peek, peekLen)
                }
                setPushback(peek, 0, peekLen)
            }
            mode = Mode.PASSTHROUGH
            return
        }

        // 5. Unknown/garbage prefix (e.g. random bytes, HTML banner, custom padding before TS):
        //    strip leading junk only when a verified 3-packet MPEG-TS sync sequence is found.
        if (strictHlsSegment) {
            if (tryStripWrapperOrGarbage(peek, peekLen, minOffset = 1, maxScan = GARBAGE_PREFIX_SCAN_BYTES, requireTripleSync = true, allowFmp4 = false)) {
                return
            }
            // tryStripWrapperOrGarbage() already placed probe[0..probeLen] into pushback when returning false.
        } else if (peekLen > 0) {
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
                            if (headerFilled > 0 && tryFallbackToVideoScan(headerBuf, headerFilled)) {
                                headerFilled = 0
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
                        if (emittedTsDaBytes > 0L) {
                            // Some encoders append malformed trailing junk after valid tsDa chunks — stop cleanly.
                            mode = Mode.EOF
                            return -1
                        }
                        if (tryFallbackToVideoScan(headerBuf, headerFilled)) {
                            headerFilled = 0
                            continue
                        }
                        throw PngUnwrapException(
                            if (!sawValidChunk) {
                                "HLS segment starts with PNG header but contains no video data"
                            } else {
                                "Invalid PNG chunk framing in HLS segment (len=$chunkLen)"
                            },
                        )
                    }

                    sawValidChunk = true
                    val isTsDa = isTsDaChunkType(headerBuf, 4)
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
                            // Classic fake-PNG disguise: MPEG-TS or fMP4 appended after IEND (scan up to 64 KiB).
                            val tail = readUpTo(POST_IEND_SCAN_BYTES)
                            if (tail.isEmpty()) {
                                throw PngUnwrapException("HLS segment is a bare PNG image with no video data")
                            }
                            val fmp4Off = findFmp4BoxOffset(tail, tail.size, minOffset = 0)
                            val tsOff = findTsSyncOffset(tail, tail.size, requireTripleSync = false)
                            when {
                                tsOff >= 0 && (fmp4Off < 0 || tsOff <= fmp4Off) -> {
                                    detectedMimeType = "video/mp2t"
                                    setPushback(tail, tsOff, tail.size)
                                    mode = Mode.PASSTHROUGH
                                }
                                fmp4Off >= 0 -> {
                                    detectedMimeType = "video/mp4"
                                    setPushback(tail, fmp4Off, tail.size)
                                    mode = Mode.PASSTHROUGH
                                }
                                else -> {
                                    // Legacy fallback when appended bytes start directly without recognizable padding.
                                    throw PngUnwrapException("HLS segment is a bare PNG image with no video data")
                                }
                            }
                        }

                        else -> {
                            skipBytes(chunkLen + CRC_SIZE.toLong())
                        }
                    }
                }
            }
        }
    }

    /**
     * Scans [initial] plus upstream bytes up to [maxScan] for a verified MPEG-TS or fMP4 payload.
     * On success, strips the prefix, sets [unwrappedAny] / [detectedMimeType], and switches to [Mode.PASSTHROUGH].
     * On failure, preserves all read bytes in pushback so the caller can replay or fail cleanly.
     */
    private fun tryStripWrapperOrGarbage(
        initial: ByteArray,
        initialLen: Int,
        minOffset: Int,
        maxScan: Int,
        requireTripleSync: Boolean,
        allowFmp4: Boolean,
    ): Boolean {
        val probe = ByteArray(maxOf(initialLen, maxScan))
        System.arraycopy(initial, 0, probe, 0, initialLen)
        var probeLen = initialLen
        while (probeLen < probe.size) {
            val n = readUpstream(probe, probeLen, probe.size - probeLen)
            if (n <= 0) break
            probeLen += n
        }
        val tsOff = if (minOffset < probeLen) {
            findTsSyncOffset(probe, probeLen, minOffset = minOffset, requireTripleSync = requireTripleSync)
        } else {
            -1
        }
        val fmp4Off = if (allowFmp4 && minOffset < probeLen) {
            findFmp4BoxOffset(probe, probeLen, minOffset = minOffset)
        } else {
            -1
        }
        return when {
            tsOff >= 0 && (fmp4Off < 0 || tsOff <= fmp4Off) -> {
                unwrappedAny = true
                detectedMimeType = "video/mp2t"
                setPushback(probe, tsOff, probeLen)
                mode = Mode.PASSTHROUGH
                true
            }
            fmp4Off >= 0 -> {
                unwrappedAny = true
                detectedMimeType = "video/mp4"
                setPushback(probe, fmp4Off, probeLen)
                mode = Mode.PASSTHROUGH
                true
            }
            else -> {
                setPushback(probe, 0, probeLen)
                false
            }
        }
    }

    private fun tryFallbackToVideoScan(initial: ByteArray, initialLen: Int): Boolean {
        val probe = ByteArray(maxOf(initialLen, POST_IEND_SCAN_BYTES))
        System.arraycopy(initial, 0, probe, 0, initialLen)
        var probeLen = initialLen
        while (probeLen < probe.size) {
            val n = readInternal(probe, probeLen, probe.size - probeLen)
            if (n <= 0) break
            probeLen += n
        }
        val tsOff = findTsSyncOffset(probe, probeLen, requireTripleSync = true)
        val fmp4Off = findFmp4BoxOffset(probe, probeLen, minOffset = 0)
        return when {
            tsOff >= 0 && (fmp4Off < 0 || tsOff <= fmp4Off) -> {
                detectedMimeType = "video/mp2t"
                setPushback(probe, tsOff, probeLen)
                mode = Mode.PASSTHROUGH
                true
            }
            fmp4Off >= 0 -> {
                detectedMimeType = "video/mp4"
                setPushback(probe, fmp4Off, probeLen)
                mode = Mode.PASSTHROUGH
                true
            }
            else -> false
        }
    }

    private fun readUpTo(maxBytes: Int): ByteArray {
        val buf = ByteArray(maxBytes)
        var filled = 0
        while (filled < maxBytes) {
            val n = readInternal(buf, filled, maxBytes - filled)
            if (n <= 0) break
            filled += n
        }
        return if (filled == maxBytes) buf else buf.copyOf(filled)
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
        private const val PEEK_SIZE = 16
        private const val CRC_SIZE = 4
        private const val TS_PACKET_SIZE = 188
        private const val TINY_IMAGE_MAX_BYTES = 4096L
        private const val MAX_CHUNK_LENGTH = 64L * 1024L * 1024L

        internal const val POST_IEND_SCAN_BYTES = 65_536
        internal const val IMAGE_WRAPPER_SCAN_BYTES = 65_536
        internal const val GARBAGE_PREFIX_SCAN_BYTES = 16_384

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
            ".mkv", ".webm", ".mov", ".avi",
            ".mp3", ".aac", ".flac",
        )

        private val VIDEO_CONTAINER_EXTENSIONS = listOf(".m4s", ".mp4")

        private val IMAGE_FTYP_BRANDS = setOf("avif", "avis", "heic", "heix", "mif1", "msf1")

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

        fun isFakeImageMagic(bytes: ByteArray, length: Int): Boolean {
            // GIF87a / GIF89a
            if (length >= 6 &&
                bytes[0] == 'G'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == '8'.code.toByte() &&
                (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
                bytes[5] == 'a'.code.toByte()
            ) {
                return true
            }
            // JPEG SOI
            if (length >= 3 &&
                (bytes[0].toInt() and 0xFF) == 0xFF &&
                (bytes[1].toInt() and 0xFF) == 0xD8 &&
                (bytes[2].toInt() and 0xFF) == 0xFF
            ) {
                return true
            }
            // BMP header
            if (length >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
                return true
            }
            // HEIF / AVIF image ftyp box
            if (length >= 12 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()
            ) {
                val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
                if (brand in IMAGE_FTYP_BRANDS) return true
            }
            return false
        }

        /** Markup or JSON at the head of a media segment means a CDN error page, not video. */
        private fun isTextResponse(bytes: ByteArray, length: Int): Boolean {
            if (length < 2) return false
            val head = String(bytes, 0, minOf(length, 32), Charsets.US_ASCII).trimStart().lowercase(Locale.ROOT)
            return head.startsWith("<!doctype") ||
                head.startsWith("<html") ||
                head.startsWith("<head") ||
                head.startsWith("<body") ||
                head.startsWith("<div") ||
                head.startsWith("{") ||
                head.startsWith("[")
        }

        private fun isKnownCleanHeader(bytes: ByteArray, length: Int): Boolean {
            val b0 = bytes[0].toInt() and 0xFF
            // Raw MPEG-TS packet
            if (b0 == 0x47) return true
            // Valid non-image ISOBMFF / fMP4 box (`ftyp`, `styp`, `moof`, `mdat`, `moov`, `sidx`)
            if (length >= 8 && isIsoBoxTypeAt(bytes, 4)) return true
            // EBML (MKV/WebM)
            if (length >= 4 && b0 == 0x1A && (bytes[1].toInt() and 0xFF) == 0x45 &&
                (bytes[2].toInt() and 0xFF) == 0xDF && (bytes[3].toInt() and 0xFF) == 0xA3
            ) return true
            // FLV
            if (length >= 3 && bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte()) return true
            // ID3 tag (AAC/MP3/HLS audio)
            if (length >= 3 && bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) return true
            // ADTS AAC sync word: 0xFFF plus a zero layer field.
            if (length >= 2 && b0 == 0xFF && ((bytes[1].toInt() and 0xF6) == 0xF0)) return true
            // Playlists / subtitles / XML / JSON
            val ascii = String(bytes, 0, minOf(length, 16), Charsets.US_ASCII).trimStart()
            return ascii.startsWith("#EXTM3U") ||
                ascii.startsWith("WEBVTT") ||
                ascii.startsWith("<MPD") ||
                ascii.startsWith("<?xml") ||
                ascii.startsWith("{")
        }

        private fun sniffDisguisedCleanMime(bytes: ByteArray, length: Int): String? {
            if (length >= 8 && isIsoBoxTypeAt(bytes, 4)) {
                return "video/mp4"
            }
            val ascii = String(bytes, 0, minOf(length, 16), Charsets.US_ASCII).trimStart()
            return when {
                ascii.startsWith("#EXTM3U") -> "application/vnd.apple.mpegurl"
                ascii.startsWith("<MPD") -> "application/dash+xml"
                else -> null
            }
        }

        private fun isTsDaChunkType(bytes: ByteArray, offset: Int): Boolean {
            val c0 = (bytes[offset].toInt() and 0xFF).toChar().lowercaseChar()
            val c1 = (bytes[offset + 1].toInt() and 0xFF).toChar().lowercaseChar()
            val c2 = (bytes[offset + 2].toInt() and 0xFF).toChar().lowercaseChar()
            val c3 = (bytes[offset + 3].toInt() and 0xFF).toChar().lowercaseChar()
            return c0 == 't' && c1 == 's' && c2 == 'd' && c3 == 'a'
        }

        private fun isIsoBoxTypeAt(bytes: ByteArray, offset: Int): Boolean {
            if (offset + 4 > bytes.size) return false
            val t0 = bytes[offset].toInt().toChar()
            val t1 = bytes[offset + 1].toInt().toChar()
            val t2 = bytes[offset + 2].toInt().toChar()
            val t3 = bytes[offset + 3].toInt().toChar()
            return (t0 == 'f' && t1 == 't' && t2 == 'y' && t3 == 'p') ||
                (t0 == 's' && t1 == 't' && t2 == 'y' && t3 == 'p') ||
                (t0 == 'm' && t1 == 'o' && t2 == 'o' && t3 == 'f') ||
                (t0 == 'm' && t1 == 'o' && t2 == 'o' && t3 == 'v') ||
                (t0 == 'm' && t1 == 'd' && t2 == 'a' && t3 == 't') ||
                (t0 == 's' && t1 == 'i' && t2 == 'd' && t3 == 'x')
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
            val ct = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val looksDisguisedImage = !imagexFmt.isNullOrBlank() || ct.startsWith("image/")
            if (VIDEO_CONTAINER_EXTENSIONS.any { path.endsWith(it) } && !looksDisguisedImage) return false
            if (looksDisguisedImage) return true
            return ct.isBlank() ||
                ct == "text/plain" ||
                ct == "application/octet-stream" ||
                ct == "binary/octet-stream" ||
                ct == "video/mp2t" ||
                ct == "video/mpeg" ||
                ct == "application/x-mpegts"
        }

        fun isUnrecoverableImageSegmentError(message: String?): Boolean {
            val lower = message.orEmpty().lowercase(Locale.ROOT)
            return lower.contains("text response (html/json)") ||
                lower.contains("png2webp") ||
                lower.contains("replaced hls segment with webp") ||
                lower.contains("replaced hls segment with image") ||
                lower.contains("bare png image") ||
                lower.contains("truncated png")
        }

        internal fun findTsSyncOffset(
            bytes: ByteArray,
            length: Int,
            minOffset: Int = 0,
            requireTripleSync: Boolean = false,
        ): Int {
            val limit = minOf(length, POST_IEND_SCAN_BYTES)
            for (i in minOffset until limit) {
                if (bytes[i] != 0x47.toByte()) continue
                if (requireTripleSync) {
                    if (i + TS_PACKET_SIZE * 2 < length &&
                        bytes[i + TS_PACKET_SIZE] == 0x47.toByte() &&
                        bytes[i + TS_PACKET_SIZE * 2] == 0x47.toByte()
                    ) {
                        return i
                    }
                } else if (
                    i + TS_PACKET_SIZE < length &&
                    bytes[i + TS_PACKET_SIZE] == 0x47.toByte()
                ) {
                    // Two packets in a row are enough here, but a lone 0x47 that cannot be
                    // followed by a second one is never accepted: random binary tails contain
                    // one 0x47 every ~256 bytes, and treating that as MPEG-TS turned "fail fast
                    // on a bare image" into "buffer junk forever".
                    return i
                }
            }
            return -1
        }

        internal fun findFmp4BoxOffset(
            bytes: ByteArray,
            length: Int,
            minOffset: Int = 0,
        ): Int {
            val start = maxOf(4, minOffset + 4)
            val limit = minOf(length - 8, POST_IEND_SCAN_BYTES)
            for (i in start..limit) {
                if (i + 4 > length) continue
                if (!isIsoBoxTypeAt(bytes, i)) continue
                val boxStart = i - 4
                val boxSize = readUint32BE(bytes, boxStart)
                if (boxSize in 8L..MAX_CHUNK_LENGTH) {
                    // Confirm brand isn't an image brand (e.g. AVIF/HEIF) if it's an `ftyp` box.
                    if (bytes[i] == 'f'.code.toByte() && i + 8 <= length) {
                        val brand = String(bytes, i + 4, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
                        if (brand in IMAGE_FTYP_BRANDS) continue
                    }
                    return boxStart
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

        private fun readUint32LE(bytes: ByteArray, offset: Int): Long =
            (bytes[offset].toLong() and 0xFFL) or
                ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
                ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
                ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }
}
