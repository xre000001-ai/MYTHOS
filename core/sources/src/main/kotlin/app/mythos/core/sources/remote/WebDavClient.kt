package app.mythos.core.sources.remote

import app.mythos.core.model.SourceReleaseType
import app.mythos.core.model.StreamCandidate
import app.mythos.core.model.VideoResolution
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Self-hosted WebDAV directory scanner using PROPFIND (Depth: 1).
 * Filters playable media extensions without altering or hosting user content.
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
        runCatching {
            val targetUrl = baseUrl.trimEnd('/') + "/" + path.trimStart('/')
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

            val authHeader = Credentials.basic(username, password)
            val request = Request.Builder()
                .url(targetUrl)
                .method("PROPFIND", body)
                .header("Depth", "1")
                .header("Authorization", authHeader)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                check(response.isSuccessful || response.code == 207) { "WebDAV HTTP ${response.code}" }
                parseMultiStatus(response.body?.string().orEmpty(), authHeader)
            }
        }
    }

    private fun parseMultiStatus(xml: String, authHeader: String): List<StreamCandidate> {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(StringReader(xml))

        val results = mutableListOf<StreamCandidate>()
        var event = parser.eventType
        var href: String? = null
        var displayName: String? = null
        var contentLength: Long? = null
        var currentTag: String? = null

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> currentTag = parser.name
                XmlPullParser.TEXT -> {
                    val value = parser.text?.trim().orEmpty()
                    if (value.isNotEmpty()) {
                        when (currentTag) {
                            "href" -> href = value
                            "displayname" -> displayName = value
                            "getcontentlength" -> contentLength = value.toLongOrNull()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "response" && href != null) {
                        val ext = href.substringAfterLast('.', "").lowercase()
                        if (ext in mediaExtensions) {
                            val title = displayName?.ifBlank { null } ?: href.substringAfterLast('/')
                            val resolvedUrl = if (href.startsWith("http")) href else baseUrl.trimEnd('/') + href
                            results += StreamCandidate(
                                id = "dav_${resolvedUrl.hashCode()}",
                                url = resolvedUrl,
                                title = title,
                                filename = title,
                                providerId = sourceId,
                                providerName = "WebDAV",
                                resolution = inferResolution(title),
                                releaseType = SourceReleaseType.LOCAL,
                                fileSizeBytes = contentLength,
                                headers = mapOf("Authorization" to authHeader),
                            )
                        }
                        href = null
                        displayName = null
                        contentLength = null
                    }
                    currentTag = null
                }
            }
            event = parser.next()
        }
        return results
    }

    private fun inferResolution(name: String): VideoResolution = when {
        name.contains("2160", true) || name.contains("4k", true) -> VideoResolution.UHD_4K
        name.contains("1080", true) -> VideoResolution.FHD_1080
        name.contains("720", true) -> VideoResolution.HD_720
        else -> VideoResolution.UNKNOWN
    }
}
