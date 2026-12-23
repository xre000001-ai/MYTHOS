package app.mythos.core.sources.plugin

import android.util.Log
import app.mythos.core.model.LocalScraperResult
import app.mythos.core.model.ScraperSettingField
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.define
import com.dokar.quickjs.binding.function
import com.dokar.quickjs.quickJs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.util.Base64
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "MythosPluginRuntime"
private const val PLUGIN_TIMEOUT_MS = 60_000L
private const val SETTINGS_TIMEOUT_MS = 12_000L
private const val MAX_FETCH_RESPONSE_BYTES = 1 * 1024 * 1024 // 1 MB
private const val MAX_FETCH_BODY_CHARS = 1 * 1024 * 1024 // 1 MB
private const val MAX_ACTIVE_DOCUMENTS = 8
internal const val PLUGIN_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36 Nuvio/1.0 MYTHOS/1.8.58"

/**
 * Exact NuvioTV IPv4-preferred DNS to avoid broken IPv6 routes on mobile/residential ISPs.
 */
internal object IPv4FirstDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = Dns.SYSTEM.lookup(hostname)
        return addresses.sortedBy { if (it is Inet4Address) 0 else 1 }
    }
}

/**
 * Sandboxed QuickJS runtime for Nuvio JS scrapers.
 * - Combines official `NuvioTV/core/plugin/PluginRuntime.kt` (bytecode-cached QuickJS, Jsoup
 *   Cheerio, real WebJar `crypto-js:4.2.0`, `IPv4FirstDns`, `NO_PROXY`, exact `Content-Type`
 *   preservation for HMAC-signed APIs, 1 MB bounded gzip/deflate reads, parsed `subtitles`)
 * - With `NuvioMobile`'s non-blocking coroutine timers (`__plugin_sleep`), `TextEncoder`/
 *   `TextDecoder`, `onSettings()` schema inspection, real `SCRAPER_SETTINGS` & `TMDB_API_KEY`
 *   injection, and cancellable `asyncFunction("__native_fetch")`.
 */
@Singleton
class PluginRuntime @Inject constructor() {

    private val containsRegex = Regex(""":contains\(["']([^"']*)["']\)""")

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(IPv4FirstDns)
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val bytecodeMutex = Mutex()

    @Volatile
    private var cachedQuickJsVersion: String? = null

    @Volatile
    private var cachedPolyfillBytecode: ByteArray? = null

    @Volatile
    private var cachedCryptoJsBytecode: ByteArray? = null

    @Volatile
    private var cryptoJsLoadAttempted: Boolean = false

    @Volatile
    private var cachedCallBytecode: ByteArray? = null

    @Volatile
    private var cachedSettingsCallBytecode: ByteArray? = null

    @Volatile
    private var cachedCryptoJsSource: String? = null

    suspend fun executePlugin(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        scraperId: String,
        scraperSettings: Map<String, String> = emptyMap(),
        tmdbApiKey: String = "",
    ): List<LocalScraperResult> = withTimeout(PLUGIN_TIMEOUT_MS) {
        val callArgsJson = buildJsonObject {
            put("tmdbId", JsonPrimitive(tmdbId))
            put("mediaType", JsonPrimitive(mediaType))
            put("season", season?.let(::JsonPrimitive) ?: JsonNull)
            put("episode", episode?.let(::JsonPrimitive) ?: JsonNull)
        }.toString()

        val resultJson = runInSandbox(
            code = code,
            scraperId = scraperId,
            scraperSettings = scraperSettings,
            tmdbApiKey = tmdbApiKey,
            callArgsJson = callArgsJson,
            isSettingsMode = false,
        )
        PluginJsonParser.parseResults(resultJson)
    }

    suspend fun inspectSettingsSchema(
        code: String,
        scraperId: String,
        scraperSettings: Map<String, String> = emptyMap(),
        tmdbApiKey: String = "",
    ): List<ScraperSettingField> = withTimeout(SETTINGS_TIMEOUT_MS) {
        val resultJson = runInSandbox(
            code = code,
            scraperId = scraperId,
            scraperSettings = scraperSettings,
            tmdbApiKey = tmdbApiKey,
            callArgsJson = "{}",
            isSettingsMode = true,
        )
        PluginJsonParser.parseSettingsLayout(resultJson)
    }

    private suspend fun runInSandbox(
        code: String,
        scraperId: String,
        scraperSettings: Map<String, String>,
        tmdbApiKey: String,
        callArgsJson: String,
        isSettingsMode: Boolean,
    ): String {
        val documentCache = ConcurrentHashMap<String, Document>()
        val loadedDocIds = Collections.synchronizedList(mutableListOf<String>())
        val elementCache = ConcurrentHashMap<String, Element>()
        val inFlightCalls = ConcurrentHashMap.newKeySet<Call>()

        val job = coroutineContext[kotlinx.coroutines.Job]
        val cancelHandle = job?.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                inFlightCalls.forEach { runCatching { it.cancel() } }
            }
        }

        val parentDispatcher: CoroutineDispatcher =
            (coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher) ?: Dispatchers.IO

        var resultJson = "[]"

        try {
            quickJs(parentDispatcher) {
                memoryLimit = 64L * 1024L * 1024L // 64 MB safety cap per scraper

                define("console") {
                    function("log") { args ->
                        Log.d("Plugin:$scraperId", args.joinToString(" ") { it?.toString() ?: "null" })
                        null
                    }
                    function("error") { args ->
                        Log.e("Plugin:$scraperId", args.joinToString(" ") { it?.toString() ?: "null" })
                        null
                    }
                    function("warn") { args ->
                        Log.w("Plugin:$scraperId", args.joinToString(" ") { it?.toString() ?: "null" })
                        null
                    }
                    function("info") { args ->
                        Log.i("Plugin:$scraperId", args.joinToString(" ") { it?.toString() ?: "null" })
                        null
                    }
                    function("debug") { args ->
                        Log.d("Plugin:$scraperId", args.joinToString(" ") { it?.toString() ?: "null" })
                        null
                    }
                }

                asyncFunction("__plugin_sleep") { args ->
                    val raw = (args.getOrNull(0) as? Number)?.toLong() ?: 0L
                    delay(raw.coerceIn(0L, 60_000L))
                    null
                }

                asyncFunction("__native_fetch") { args ->
                    val url = args.getOrNull(0)?.toString().orEmpty()
                    val method = args.getOrNull(1)?.toString() ?: "GET"
                    val headersJson = args.getOrNull(2)?.toString() ?: "{}"
                    val bodyKind = args.getOrNull(3)?.toString() ?: "none"
                    val body = args.getOrNull(4)?.toString().orEmpty()
                    val followRedirects = args.getOrNull(5)?.toString()?.let {
                        !it.equals("false", ignoreCase = true)
                    } ?: true
                    try {
                        performNativeFetch(
                            url = url,
                            method = method,
                            headersJson = headersJson,
                            bodyKind = bodyKind,
                            body = body,
                            followRedirects = followRedirects,
                            inFlightCalls = inFlightCalls,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Log.w(TAG, "Fetch bridge error for $method $url: ${t.message}")
                        buildFetchErrorJson(url, t.message ?: "Fetch failed")
                    }
                }

                function("__parse_url") { args ->
                    PluginJsonParser.parseUrlJson(args.getOrNull(0)?.toString().orEmpty())
                }

                function("__cheerio_load") { args ->
                    val html = args.getOrNull(0)?.toString().orEmpty()
                    val docId = UUID.randomUUID().toString()
                    documentCache[docId] = Jsoup.parse(html)
                    loadedDocIds.add(docId)
                    if (loadedDocIds.size > MAX_ACTIVE_DOCUMENTS) {
                        val evicted = synchronized(loadedDocIds) {
                            if (loadedDocIds.size > MAX_ACTIVE_DOCUMENTS) loadedDocIds.removeAt(0) else null
                        }
                        if (evicted != null) {
                            documentCache.remove(evicted)
                            elementCache.keys.filter { it.startsWith("$evicted:") }.forEach {
                                elementCache.remove(it)
                            }
                        }
                    }
                    docId
                }

                function("__cheerio_select") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    var selector = args.getOrNull(1)?.toString().orEmpty()
                    val doc = documentCache[docId] ?: return@function "[]"
                    try {
                        selector = selector.replace(containsRegex, ":contains($1)")
                        val elements = if (selector.isBlank()) Elements() else doc.select(selector)
                        val ids = elements.mapIndexed { idx, el ->
                            val elId = "$docId:$idx:${System.identityHashCode(el)}"
                            elementCache[elId] = el
                            elId
                        }
                        toJsonStringArray(ids)
                    } catch (_: Exception) {
                        "[]"
                    }
                }

                function("__cheerio_find") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    var selector = args.getOrNull(2)?.toString().orEmpty()
                    val el = elementCache[elId] ?: return@function "[]"
                    try {
                        selector = selector.replace(containsRegex, ":contains($1)")
                        val elements = if (selector.isBlank()) Elements() else el.select(selector)
                        val ids = elements.mapIndexed { idx, child ->
                            val childId = "$docId:f:$idx:${System.identityHashCode(child)}"
                            elementCache[childId] = child
                            childId
                        }
                        toJsonStringArray(ids)
                    } catch (_: Exception) {
                        "[]"
                    }
                }

                function("__cheerio_text") { args ->
                    val rawIds = args.getOrNull(1)?.toString().orEmpty()
                    rawIds.split(',')
                        .filter { it.isNotEmpty() }
                        .mapNotNull { elementCache[it]?.text() }
                        .joinToString(" ")
                }

                function("__cheerio_html") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    if (elId.isEmpty()) documentCache[docId]?.html().orEmpty()
                    else elementCache[elId]?.outerHtml().orEmpty()
                }

                function("__cheerio_inner_html") { args ->
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    elementCache[elId]?.html().orEmpty()
                }

                function("__cheerio_attr") { args ->
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    val name = args.getOrNull(2)?.toString().orEmpty()
                    val el = elementCache[elId] ?: return@function "__UNDEFINED__"
                    if (!el.hasAttr(name)) "__UNDEFINED__" else el.attr(name)
                }

                function("__cheerio_next") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    val next = elementCache[elId]?.nextElementSibling() ?: return@function "__NONE__"
                    val nextId = "$docId:n:${System.identityHashCode(next)}"
                    elementCache[nextId] = next
                    nextId
                }

                function("__cheerio_prev") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    val prev = elementCache[elId]?.previousElementSibling() ?: return@function "__NONE__"
                    val prevId = "$docId:p:${System.identityHashCode(prev)}"
                    elementCache[prevId] = prev
                    prevId
                }

                function("__cheerio_parent") { args ->
                    val docId = args.getOrNull(0)?.toString().orEmpty()
                    val elId = args.getOrNull(1)?.toString().orEmpty()
                    val parent = elementCache[elId]?.parent() ?: return@function "__NONE__"
                    val parentId = "$docId:par:${System.identityHashCode(parent)}"
                    elementCache[parentId] = parent
                    parentId
                }

                function("__capture_result") { args ->
                    resultJson = args.getOrNull(0)?.toString() ?: "[]"
                    null
                }

                val settingsJson = JsonObject(
                    scraperSettings.mapValues { (_, v) ->
                        when {
                            v.equals("true", ignoreCase = true) -> JsonPrimitive(true)
                            v.equals("false", ignoreCase = true) -> JsonPrimitive(false)
                            else -> JsonPrimitive(v)
                        }
                    }
                ).toString()

                function("__get_scraper_id") { scraperId }
                function("__get_scraper_settings") { settingsJson }
                function("__get_tmdb_api_key") { tmdbApiKey }
                function("__get_call_args") { callArgsJson }

                evaluate<Any?>(getPolyfillBytecode(this))
                getCryptoJsBytecode(this)?.let { evaluate<Any?>(it) }

                val wrappedCode = """
                    var module = { exports: {} };
                    var exports = module.exports;
                    (function() {
                        $code
                    })();
                """.trimIndent()
                evaluate<Any?>(wrappedCode)

                if (isSettingsMode) {
                    evaluate<Any?>(getSettingsCallBytecode(this))
                } else {
                    evaluate<Any?>(getCallBytecode(this))
                }
            }
            return resultJson
        } finally {
            cancelHandle?.dispose()
            documentCache.clear()
            elementCache.clear()
            inFlightCalls.forEach { runCatching { it.cancel() } }
            inFlightCalls.clear()
        }
    }

    private suspend fun getPolyfillBytecode(qjs: QuickJs): ByteArray {
        ensureCacheVersion(qjs.version)
        cachedPolyfillBytecode?.let { return it }
        return bytecodeMutex.withLock {
            ensureCacheVersionLocked(qjs.version)
            cachedPolyfillBytecode ?: qjs.compile(
                PluginJsBindings.staticPolyfillCode(PLUGIN_USER_AGENT),
                "mythos_polyfills.js",
                false,
            ).also { cachedPolyfillBytecode = it }
        }
    }

    private suspend fun getCallBytecode(qjs: QuickJs): ByteArray {
        ensureCacheVersion(qjs.version)
        cachedCallBytecode?.let { return it }
        return bytecodeMutex.withLock {
            ensureCacheVersionLocked(qjs.version)
            cachedCallBytecode ?: qjs.compile(
                PluginJsBindings.staticCallCode,
                "mythos_call.js",
                false,
            ).also { cachedCallBytecode = it }
        }
    }

    private suspend fun getSettingsCallBytecode(qjs: QuickJs): ByteArray {
        ensureCacheVersion(qjs.version)
        cachedSettingsCallBytecode?.let { return it }
        return bytecodeMutex.withLock {
            ensureCacheVersionLocked(qjs.version)
            cachedSettingsCallBytecode ?: qjs.compile(
                PluginJsBindings.staticSettingsCallCode,
                "mythos_settings_call.js",
                false,
            ).also { cachedSettingsCallBytecode = it }
        }
    }

    private suspend fun getCryptoJsBytecode(qjs: QuickJs): ByteArray? {
        ensureCacheVersion(qjs.version)
        cachedCryptoJsBytecode?.let { return it }
        if (cryptoJsLoadAttempted) return null
        return bytecodeMutex.withLock {
            ensureCacheVersionLocked(qjs.version)
            cachedCryptoJsBytecode?.let { return@withLock it }
            if (cryptoJsLoadAttempted) return@withLock null
            cryptoJsLoadAttempted = true
            val source = cachedCryptoJsSource ?: loadCryptoJsSource().also { cachedCryptoJsSource = it }
            if (source.isNullOrBlank()) {
                Log.w(TAG, "WebJar crypto-js resource not found")
                return@withLock null
            }
            val wrapped = """
                (function() {
                    var module = { exports: {} };
                    var exports = module.exports;
                    $source
                    if (typeof globalThis.CryptoJS === 'undefined' && module.exports) {
                        globalThis.CryptoJS = module.exports;
                    }
                })();
            """.trimIndent()
            runCatching {
                qjs.compile(wrapped, "crypto-js.js", false)
            }.onFailure { err ->
                Log.w(TAG, "Failed to compile crypto-js bytecode: ${err.message}")
            }.getOrNull()?.also { cachedCryptoJsBytecode = it }
        }
    }

    private fun ensureCacheVersion(version: String) {
        if (cachedQuickJsVersion == version) return
        cachedPolyfillBytecode = null
        cachedCryptoJsBytecode = null
        cryptoJsLoadAttempted = false
        cachedCallBytecode = null
        cachedSettingsCallBytecode = null
        cachedQuickJsVersion = version
    }

    private fun ensureCacheVersionLocked(version: String) {
        ensureCacheVersion(version)
    }

    private fun loadCryptoJsSource(): String? {
        val candidates = listOf(
            "META-INF/resources/webjars/crypto-js/4.2.0/crypto-js.js",
            "META-INF/resources/webjars/crypto-js/4.2.0/crypto-js.min.js",
        )
        val loader = PluginRuntime::class.java.classLoader ?: return null
        for (path in candidates) {
            runCatching {
                loader.getResourceAsStream(path)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    private suspend fun performNativeFetch(
        url: String,
        method: String,
        headersJson: String,
        bodyKind: String,
        body: String,
        followRedirects: Boolean,
        inFlightCalls: MutableSet<Call>,
    ): String = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext buildFetchErrorJson(url, "Unsupported URL scheme")
        }

        val requestBytes = when (bodyKind) {
            "base64" -> runCatching { Base64.getMimeDecoder().decode(body) }.getOrDefault(ByteArray(0))
            "text" -> body.toByteArray(Charsets.UTF_8)
            else -> ByteArray(0)
        }

        val parsedHeaders = PluginJsonParser.parseHeadersMap(headersJson).toMutableMap()
        if (parsedHeaders.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
            parsedHeaders["User-Agent"] = PLUGIN_USER_AGENT
        }

        val headerBuilder = Headers.Builder()
        parsedHeaders.forEach { (k, v) ->
            runCatching { headerBuilder.add(k, v) }
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .headers(headerBuilder.build())

        val upperMethod = method.uppercase()
        when (upperMethod) {
            "POST" -> {
                val ct = parsedHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: "application/x-www-form-urlencoded"
                requestBuilder.post(requestBytes.toRequestBody(ct.toMediaTypeOrNull()))
            }
            "PUT" -> {
                val ct = parsedHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: "application/json"
                requestBuilder.put(requestBytes.toRequestBody(ct.toMediaTypeOrNull()))
            }
            "PATCH" -> {
                val ct = parsedHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                    ?: "application/json"
                requestBuilder.patch(requestBytes.toRequestBody(ct.toMediaTypeOrNull()))
            }
            "DELETE" -> {
                if (bodyKind == "none") requestBuilder.delete()
                else {
                    val ct = parsedHeaders.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value
                        ?: "application/json"
                    requestBuilder.delete(requestBytes.toRequestBody(ct.toMediaTypeOrNull()))
                }
            }
            "HEAD" -> requestBuilder.head()
            else -> requestBuilder.get()
        }

        val client = if (followRedirects) {
            httpClient
        } else {
            httpClient.newBuilder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        val call = client.newCall(requestBuilder.build())
        inFlightCalls.add(call)
        try {
            val response = call.awaitResponse()
            response.use { httpResponse ->
                val bodyContentType = httpResponse.body?.contentType()
                val contentEncoding = httpResponse.header("Content-Encoding")?.lowercase()?.trim()
                val decoded = try {
                    val rawStream = httpResponse.body?.byteStream()
                    if (rawStream == null) {
                        BoundedBytes(ByteArray(0), false)
                    } else {
                        val stream: InputStream = when (contentEncoding) {
                            "gzip" -> GZIPInputStream(rawStream)
                            "deflate" -> InflaterInputStream(rawStream)
                            else -> rawStream
                        }
                        stream.use { readAtMostBytes(it, MAX_FETCH_RESPONSE_BYTES) }
                    }
                } catch (_: Exception) {
                    BoundedBytes(ByteArray(0), false)
                }

                val charset = bodyContentType?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                val rawText = try {
                    String(decoded.bytes, charset)
                } catch (_: Exception) {
                    String(decoded.bytes, Charsets.UTF_8)
                }
                val safeBody = if (rawText.length > MAX_FETCH_BODY_CHARS) {
                    rawText.substring(0, MAX_FETCH_BODY_CHARS)
                } else {
                    rawText
                }

                val responseHeaders = JsonObject(
                    buildMap {
                        for (i in 0 until httpResponse.headers.size) {
                            val name = httpResponse.headers.name(i).lowercase()
                            val value = httpResponse.headers.value(i)
                            val prev = get(name)?.let { (it as JsonPrimitive).content }
                            put(name, JsonPrimitive(if (prev != null) "$prev, $value" else value))
                        }
                    }
                )

                buildJsonObject {
                    put("ok", JsonPrimitive(httpResponse.isSuccessful))
                    put("status", JsonPrimitive(httpResponse.code))
                    put("statusText", JsonPrimitive(httpResponse.message))
                    put("url", JsonPrimitive(httpResponse.request.url.toString()))
                    put("body", JsonPrimitive(safeBody))
                    put("bodyBase64", JsonPrimitive(Base64.getEncoder().encodeToString(decoded.bytes)))
                    put("headers", responseHeaders)
                    put("truncated", JsonPrimitive(decoded.truncated))
                }.toString()
            }
        } finally {
            inFlightCalls.remove(call)
        }
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { runCatching { cancel() } }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    private data class BoundedBytes(val bytes: ByteArray, val truncated: Boolean)

    private fun readAtMostBytes(stream: InputStream, maxBytes: Int): BoundedBytes {
        val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
        val buffer = ByteArray(8 * 1024)
        var remaining = maxBytes
        var truncated = false
        while (remaining > 0) {
            val read = stream.read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        if (remaining == 0) {
            truncated = runCatching { stream.read() != -1 }.getOrDefault(false)
        }
        return BoundedBytes(out.toByteArray(), truncated)
    }

    private fun buildFetchErrorJson(url: String, message: String): String = buildJsonObject {
        put("ok", JsonPrimitive(false))
        put("status", JsonPrimitive(0))
        put("statusText", JsonPrimitive(message))
        put("url", JsonPrimitive(url))
        put("body", JsonPrimitive(""))
        put("bodyBase64", JsonPrimitive(""))
        put("headers", JsonObject(emptyMap()))
    }.toString()

    private fun toJsonStringArray(ids: List<String>): String =
        "[" + ids.joinToString(",") { raw ->
            "\"" + raw.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        } + "]"
}
