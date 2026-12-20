package app.mythos.core.sources.livetv

import app.mythos.core.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * Streaming XMLTV pull-parser supporting plain `.xml` and gzip-compressed `.xml.gz` feeds.
 * Buffers TEXT chunks safely so XML entities like `&amp;` never truncate titles,
 * closes its stream cleanly, parses flexible timestamp offsets, and supports optional
 * time-window pruning to avoid high memory usage on huge multi-day EPG feeds.
 */
object XmltvParser {

    fun parse(
        rawStream: InputStream,
        isGzipped: Boolean = false,
        windowStartMs: Long = Long.MIN_VALUE,
        windowEndMs: Long = Long.MAX_VALUE,
    ): List<EpgProgram> {
        val input = BufferedInputStream(rawStream)
        val sourceStream = if (isGzipped) BoundedInputStream(GZIPInputStream(input), MAX_DECOMPRESSED_BYTES) else input
        sourceStream.use { stream ->
            val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
                setInput(stream, "UTF-8")
            }

            val programs = mutableListOf<EpgProgram>()
            var event = parser.eventType
            var channelId: String? = null
            var startMs = 0L
            var endMs = 0L
            val titleBuf = StringBuilder()
            val descBuf = StringBuilder()
            val catBuf = StringBuilder()
            var hasTitle = false
            var hasDesc = false
            var hasCat = false
            var currentTag: String? = null

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        currentTag = parser.name
                        if (parser.name == "programme") {
                            channelId = parser.getAttributeValue(null, "channel")
                            startMs = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                            endMs = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                            titleBuf.setLength(0)
                            descBuf.setLength(0)
                            catBuf.setLength(0)
                            hasTitle = false
                            hasDesc = false
                            hasCat = false
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (channelId != null) {
                            val txt = parser.text.orEmpty()
                            when (currentTag) {
                                "title" -> if (!hasTitle) titleBuf.append(txt)
                                "desc" -> if (!hasDesc) descBuf.append(txt)
                                "category" -> if (!hasCat) catBuf.append(txt)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "title" -> if (titleBuf.isNotBlank()) hasTitle = true
                            "desc" -> if (descBuf.isNotBlank()) hasDesc = true
                            "category" -> if (catBuf.isNotBlank()) hasCat = true
                            "programme" -> {
                                val title = titleBuf.toString().trim()
                                val inWindow = endMs >= windowStartMs && startMs <= windowEndMs
                                if (channelId != null && title.isNotEmpty() && endMs > startMs && inWindow) {
                                    programs += EpgProgram(
                                        channelTvgId = channelId,
                                        title = title,
                                        description = descBuf.toString().trim(),
                                        startEpochMs = startMs,
                                        endEpochMs = endMs,
                                        category = catBuf.toString().trim().ifBlank { null },
                                    )
                                }
                                channelId = null
                            }
                        }
                        currentTag = null
                    }
                }
                event = parser.next()
            }
            return programs
        }
    }

    private const val MAX_DECOMPRESSED_BYTES = 120L * 1024L * 1024L

    private class BoundedInputStream(
        input: InputStream,
        private val maxBytes: Long,
    ) : FilterInputStream(input) {
        private var bytesRead: Long = 0L

        override fun read(): Int {
            val b = super.read()
            if (b != -1) {
                bytesRead++
                if (bytesRead > maxBytes) throw IOException("XMLTV feed exceeded decompressed size limit.")
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                bytesRead += n
                if (bytesRead > maxBytes) throw IOException("XMLTV feed exceeded decompressed size limit.")
            }
            return n
        }
    }

    private val tzOffsetRegex = Regex("""^\d{14}[+-]\d{4}$""")
    private val shortTsRegex = Regex("""^\d{12}(\s?[+-]\d{4})?$""")
    private val utcTimeZone: TimeZone = TimeZone.getTimeZone("UTC")
    private val tzDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
            timeZone = utcTimeZone
        }
    }
    private val plainDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
            timeZone = utcTimeZone
        }
    }

    internal fun parseXmltvTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.trim()
        // Normalize "20261219180000+0600" -> "20261219180000 +0600" and "202612191800(+0600)" -> add "00" secs + space
        val normalized = when {
            tzOffsetRegex.matches(cleaned) ->
                cleaned.substring(0, 14) + " " + cleaned.substring(14)
            shortTsRegex.matches(cleaned) -> {
                val tail = cleaned.substring(12).trim()
                if (tail.isEmpty()) cleaned.substring(0, 12) + "00"
                else cleaned.substring(0, 12) + "00 " + tail
            }
            else -> cleaned
        }
        val fmt = if (normalized.contains(' ')) tzDateFormat.get() else plainDateFormat.get()
        return runCatching {
            fmt?.parse(normalized)?.time ?: 0L
        }.getOrDefault(0L)
    }
}
