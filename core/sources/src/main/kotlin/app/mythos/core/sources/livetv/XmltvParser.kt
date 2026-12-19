package app.mythos.core.sources.livetv

import app.mythos.core.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * Streaming XMLTV pull-parser supporting plain `.xml` and gzip-compressed `.xml.gz` feeds.
 */
object XmltvParser {

    fun parse(rawStream: InputStream, isGzipped: Boolean = false): List<EpgProgram> {
        val input = BufferedInputStream(rawStream)
        val sourceStream = if (isGzipped) GZIPInputStream(input) else input
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(sourceStream, "UTF-8")
        }

        val programs = mutableListOf<EpgProgram>()
        var event = parser.eventType
        var channelId: String? = null
        var startMs = 0L
        var endMs = 0L
        var title = ""
        var desc = ""
        var category: String? = null
        var currentTag: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (parser.name == "programme") {
                        channelId = parser.getAttributeValue(null, "channel")
                        startMs = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                        endMs = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                        title = ""
                        desc = ""
                        category = null
                    }
                }
                XmlPullParser.TEXT -> {
                    if (channelId != null) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = txt
                                "desc" -> if (desc.isEmpty()) desc = txt
                                "category" -> if (category == null) category = txt
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "programme" && channelId != null && title.isNotEmpty() && endMs > startMs) {
                        programs += EpgProgram(
                            channelTvgId = channelId,
                            title = title,
                            description = desc,
                            startEpochMs = startMs,
                            endEpochMs = endMs,
                            category = category,
                        )
                        channelId = null
                    }
                    currentTag = null
                }
            }
            event = parser.next()
        }
        return programs
    }

    internal fun parseXmltvTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.trim()
        val pattern = if (cleaned.contains(' ')) "yyyyMMddHHmmss Z" else "yyyyMMddHHmmss"
        return runCatching {
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(cleaned)?.time ?: 0L
        }.getOrDefault(0L)
    }
}
