package app.mythos.core.sources.livetv

import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.LiveChannel
import app.mythos.core.model.ParsedPlaylist
import java.security.MessageDigest

/**
 * Neutral EXTM3U / M3U8 playlist parser supporting:
 * - #EXTM3U header attributes (url-tvg / x-tvg-url)
 * - #EXTINF attributes (tvg-id, tvg-name, tvg-logo, group-title)
 * - #EXTVLCOPT user-agent / referrer hints
 * Intentionally ignores proprietary DRM key-bypass directives.
 */
object M3uParser {

    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val headerEpgRegex = Regex("""(?:url-tvg|x-tvg-url)="([^"]+)"""", RegexOption.IGNORE_CASE)

    fun parse(content: String, sourceId: String): ParsedPlaylist {
        val epgUrls = mutableSetOf<String>()
        val channels = mutableListOf<LiveChannel>()
        val digest = MessageDigest.getInstance("SHA-256")

        var pendingName: String? = null
        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null
        var channelNumber = 1

        for (rawLine in content.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    headerEpgRegex.findAll(line).forEach { match ->
                        match.groupValues[1].split(',').map(String::trim).filter(String::isNotEmpty)
                            .forEach(epgUrls::add)
                    }
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val commaIndex = findCommaOutsideQuotes(line)
                    val metaPart = if (commaIndex >= 0) line.substring(0, commaIndex) else line
                    pendingName = if (commaIndex >= 0) line.substring(commaIndex + 1).trim() else ""
                    pendingAttrs = attrRegex.findAll(metaPart).associate {
                        it.groupValues[1].lowercase() to it.groupValues[2].trim()
                    }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val kv = line.substringAfter(':', "")
                    when {
                        kv.startsWith("http-user-agent=", ignoreCase = true) ->
                            pendingUserAgent = kv.substringAfter('=')
                        kv.startsWith("http-referrer=", ignoreCase = true) ->
                            pendingReferrer = kv.substringAfter('=')
                    }
                }

                line.startsWith("#") -> Unit

                pendingName != null || isStreamUrl(line) -> {
                    val displayName = pendingName?.takeIf { it.isNotBlank() }
                        ?: pendingAttrs["tvg-name"]?.takeIf { it.isNotBlank() }
                        ?: line.substringAfterLast('/').substringBefore('?').ifBlank { "Channel $channelNumber" }
                    val group = pendingAttrs["group-title"].orEmpty().ifBlank { "General" }
                    val id = stableId(digest, sourceId, pendingAttrs["tvg-id"], displayName, line)

                    channels += LiveChannel(
                        id = id,
                        name = displayName,
                        streamUrl = line,
                        logoUrl = pendingAttrs["tvg-logo"]?.takeIf { CatalogOrganizer.isHttpUrl(it) },
                        groupTitle = group,
                        tvgId = pendingAttrs["tvg-id"]?.takeIf { it.isNotBlank() },
                        tvgName = pendingAttrs["tvg-name"]?.takeIf { it.isNotBlank() },
                        userAgent = pendingUserAgent,
                        referrer = pendingReferrer,
                        sourceId = sourceId,
                        number = channelNumber++,
                    )

                    pendingName = null
                    pendingAttrs = emptyMap()
                    pendingUserAgent = null
                    pendingReferrer = null
                }
            }
        }

        return ParsedPlaylist(
            channels = channels,
            epgUrls = epgUrls.toList(),
        )
    }

    private fun findCommaOutsideQuotes(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun isStreamUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("rtsp://", ignoreCase = true)

    private val hexChars = "0123456789abcdef".toCharArray()

    private fun stableId(digest: MessageDigest, sourceId: String, tvgId: String?, name: String, url: String): String {
        val raw = "$sourceId|${tvgId.orEmpty()}|$name|$url"
        digest.reset()
        val bytes = digest.digest(raw.toByteArray())
        val out = CharArray(16)
        for (i in 0 until 8) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
