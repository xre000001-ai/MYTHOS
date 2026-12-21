package app.mythos.core.sources.remote

import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoResolution
import app.mythos.core.network.isRetryableHttpStatus
import app.mythos.core.network.isTransientTransportFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder

/**
 * Self-hosted WebDAV directory scanner using PROPFIND (Depth: 1).
 * Handles root-relative hrefs via URI.resolve(), XML entity-split text nodes,
 * URL-decoded filenames, and optional authentication.
 */
class WebDavClient(
    private val okHttpClient: OkHttpClient,
    private val sourceId: String,
    private val baseUrl: String,
    private val username: String,
    private val password: String,
) {
    private val mediaExtensions = setOf("mp4", "mkv", "mov", "webm", "avi", "m3u8")

    suspend fun listVideoFiles(path: String = "/"): Result<List<StreamCandidate>> = withContext(Dispatchers.IO) {
        try {
            val baseUri = URI(baseUrl.trimEnd('/') + "/")
            val targetUrl = if (path == "/" || path.isBlank()) baseUri.toString() else baseUri.resolve(path.trimStart('/')).toString()
            val body = """
                <?xml version="1.0" encoding="utf-8" ?>
                <d:propfind xmlns:d="DAV:">
                  <d:prop>
                    <d:displayname/>
                    <d:getcontentlength/>
                    <d:resourcetype/>
                  </d:prop>
                </d:propfind>
            """.trimIndent().toRequestBody("application/xml".toMediaType())

            val authHeader = if (username.isNotBlank() || password.isNotBlank()) {
                Credentials.basic(username, password)
            } else {
                null
            }
            val reqBuilder = Request.Builder()
                .url(targetUrl)
                .method("PROPFIND", body)
                .header("Depth", "1")
            if (authHeader != null) reqBuilder.header("Authorization", authHeader)

            val req = reqBuilder.build()
            val backoffMs = longArrayOf(300L, 700L, 1_400L, 2_400L, 3_800L)
            var xmlBody: String? = null
            repeat(6) { attempt ->
                if (xmlBody != null) return@repeat
                var shouldRetry = false
                try {
                    okHttpClient.newCall(req).execute().use { response ->
                        if (response.isSuccessful || response.code == 207) {
                            xmlBody = response.body?.string().orEmpty()
                        } else {
                            val code = response.code
                            if (!isRetryableHttpStatus(code) || attempt == 5) {
                                error("WebDAV HTTP $code")
                            }
                            shouldRetry = true
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    if (attempt == 5 || !isTransientTransportFailure(t)) throw t
                    shouldRetry = true
                }
                if (shouldRetry) {
                    delay(RetryPolicy.jitterDelayMs(backoffMs[attempt]))
                }
            }
            Result.success(parseMultiStatus(xmlBody.orEmpty(), baseUri, authHeader))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parseMultiStatus(xml: String, baseUri: URI, authHeader: String?): List<StreamCandidate> {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(StringReader(xml))

        val results = mutableListOf<StreamCandidate>()
        var event = parser.eventType
        val hrefBuf = StringBuilder()
        val nameBuf = StringBuilder()
        val lenBuf = StringBuilder()
        var currentTag: String? = null
        var inResponse = false
        var inResourceType = false
        var isCollection = false

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    when (parser.name) {
                        "response" -> {
                            inResponse = true
                            inResourceType = false
                            isCollection = false
                            hrefBuf.setLength(0)
                            nameBuf.setLength(0)
                            lenBuf.setLength(0)
                        }
                        "resourcetype" -> if (inResponse) inResourceType = true
                        "collection" -> if (inResponse && inResourceType) isCollection = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inResponse) {
                        val txt = parser.text.orEmpty()
                        when (currentTag) {
                            "href" -> hrefBuf.append(txt)
                            "displayname" -> nameBuf.append(txt)
                            "getcontentlength" -> lenBuf.append(txt)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "resourcetype" -> inResourceType = false
                        "response" -> if (inResponse) {
                            val rawHref = hrefBuf.toString().trim()
                            val cleanHref = rawHref.substringBefore('?').substringBefore('#')
                            val ext = cleanHref.substringAfterLast('.', "").lowercase()
                            if (!isCollection && rawHref.isNotEmpty() && !cleanHref.endsWith("/") && ext in mediaExtensions) {
                                val safeHref = rawHref.replace(" ", "%20")
                                val resolvedUrl = runCatching { baseUri.resolve(safeHref).toString() }
                                    .getOrDefault(safeHref)
                                val rawFileName = cleanHref.substringAfterLast('/')
                                val fallbackName = runCatching {
                                    URLDecoder.decode(rawFileName.replace("+", "%2B"), "UTF-8")
                                }.getOrDefault(rawFileName)
                                val title = nameBuf.toString().trim().ifBlank { fallbackName }
                                results += StreamCandidate(
                                    id = "dav_${resolvedUrl.hashCode()}",
                                    url = resolvedUrl,
                                    title = title,
                                    filename = title,
                                    providerId = sourceId,
                                    providerName = "WebDAV",
                                    resolution = inferResolution(title),
                                    releaseType = SourceReleaseType.LOCAL,
                                    fileSizeBytes = lenBuf.toString().trim().toLongOrNull(),
                                    headers = if (authHeader != null) mapOf("Authorization" to authHeader) else emptyMap(),
                                )
                            }
                            inResponse = false
                            inResourceType = false
                            isCollection = false
                        }
                    }
                    currentTag = null
                }
            }
            event = parser.next()
        }
        return results
    }

    private fun inferResolution(name: String): VideoResolution = when {
        RES_4K_REGEX.containsMatchIn(name) -> VideoResolution.UHD_4K
        RES_1080_REGEX.containsMatchIn(name) -> VideoResolution.FHD_1080
        RES_720_REGEX.containsMatchIn(name) -> VideoResolution.HD_720
        else -> VideoResolution.UNKNOWN
    }

    companion object {
        private val RES_4K_REGEX = Regex("""\b(2160[pi]?|4k)\b""", RegexOption.IGNORE_CASE)
        private val RES_1080_REGEX = Regex("""\b1080[pi]?\b""", RegexOption.IGNORE_CASE)
        private val RES_720_REGEX = Regex("""\b720[pi]?\b""", RegexOption.IGNORE_CASE)
    }
}
