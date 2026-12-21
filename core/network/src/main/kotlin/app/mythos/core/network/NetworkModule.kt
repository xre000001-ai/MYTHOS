package app.mythos.core.network

import android.content.Context
import app.mythos.core.model.DohProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton
import javax.net.SocketFactory
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import java.security.cert.CertificateException

/**
 * Turns off Nagle's algorithm (`TCP_NODELAY`) for API, Coil, and Media3 OkHttp clients so new TLS
 * connections do not stall an extra round trip waiting for socket ACKs (NuvioTV parity).
 */
object MythosNoDelaySocketFactory : SocketFactory() {
    private val delegate: SocketFactory = getDefault()

    override fun createSocket(): Socket = delegate.createSocket().noDelay()

    override fun createSocket(host: String?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = delegate.createSocket(host, port, localHost, localPort).noDelay()

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        delegate.createSocket(host, port).noDelay()

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = delegate.createSocket(address, port, localAddress, localPort).noDelay()

    private fun Socket.noDelay(): Socket = apply { runCatching { tcpNoDelay = true } }
}

/** HTTP status codes that indicate a transient server/CDN/rate-limit hiccup worth retrying. */
fun isRetryableHttpStatus(code: Int): Boolean =
    code == 408 || code == 429 || code in 500..504 || code in 520..524

/**
 * Classifies whether an [IOException] represents a transient transport drop worth retrying
 * (including carrier-NAT/Cloudflare mid-TLS socket resets and EOFs), while failing fast on
 * DNS NXDOMAIN and certificate/pinning verification errors.
 */
fun isTransientTransportFailure(error: Throwable): Boolean {
    if (error !is IOException) return false
    if (error is UnknownHostException || error is SSLPeerUnverifiedException) return false
    if (error is SSLException) {
        var cur: Throwable? = error
        while (cur != null) {
            if (cur is CertificateException || cur is SSLPeerUnverifiedException) return false
            if (cur is SocketException || cur is EOFException || cur is SocketTimeoutException) return true
            cur = cur.cause
        }
        val msg = error.message?.lowercase().orEmpty()
        if ("cert" in msg || "trust" in msg || "verify" in msg || "pin" in msg || "hostname" in msg) {
            return false
        }
        return "reset" in msg ||
            "abort" in msg ||
            "broken pipe" in msg ||
            "closed" in msg ||
            "unexpected end of stream" in msg ||
            "eof" in msg ||
            "timed out" in msg ||
            "timeout" in msg
    }
    return true
}

/**
 * Shared registry of OkHttp [ConnectionPool]s (API JSON pool + isolated Coil image pool) so
 * retries after repeated failures and manual Refresh can evict wedged half-open HTTP/2 sockets
 * cleanly without cross-starving image vs JSON traffic.
 */
object MythosConnectionPools {
    private const val MIN_EVICT_INTERVAL_NS = 5L * 1_000_000_000L
    private val pools = CopyOnWriteArrayList<ConnectionPool>()

    @Volatile
    private var apiPool: ConnectionPool? = null
    private val lastApiEvictNs = AtomicLong(0L)
    private val lastAllEvictNs = AtomicLong(0L)

    fun registerApiPool(pool: ConnectionPool): ConnectionPool {
        apiPool = pool
        if (pool !in pools) pools += pool
        return pool
    }

    fun registerImagePool(pool: ConnectionPool): ConnectionPool {
        imagePool = pool
        if (pool !in pools) pools += pool
        return pool
    }

    @Volatile
    private var imagePool: ConnectionPool? = null
    private val lastImageEvictNs = AtomicLong(0L)

    fun evictImageIfAllowed() {
        val pool = imagePool ?: return
        val now = System.nanoTime()
        val prev = lastImageEvictNs.get()
        if (prev != 0L && now - prev < MIN_EVICT_INTERVAL_NS) return
        if (lastImageEvictNs.compareAndSet(prev, now)) {
            runCatching { pool.evictAll() }
        }
    }

    fun evictApiIfAllowed() {
        val pool = apiPool ?: return
        val now = System.nanoTime()
        val prev = lastApiEvictNs.get()
        if (prev != 0L && now - prev < MIN_EVICT_INTERVAL_NS) return
        if (lastApiEvictNs.compareAndSet(prev, now)) {
            runCatching { pool.evictAll() }
        }
    }

    fun evictAll(force: Boolean = false) {
        val now = System.nanoTime()
        val prev = lastAllEvictNs.get()
        if (!force && prev != 0L && now - prev < MIN_EVICT_INTERVAL_NS) return
        lastAllEvictNs.set(now)
        lastApiEvictNs.set(now)
        pools.forEach { pool ->
            runCatching { pool.evictAll() }
        }
    }
}

/**
 * Transparent OkHttp retry interceptor for Coil image downloads.
 * Retries transient HTTP codes (408, 429, 502-504, Cloudflare 520-524) and transient socket/TLS
 * drops with slice-sleeping so fast scrolling cancels in-flight retries within 50ms.
 * Never retries 400/401/403/404/410, cert errors, or NXDOMAIN.
 */
class TransientRetryInterceptor(
    private val maxRetries: Int = 2,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val baseRequest = chain.request()
        val call = chain.call()
        var attempt = 0
        while (true) {
            val req = if (attempt > 0) {
                baseRequest.newBuilder()
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
            } else {
                baseRequest
            }
            var response: Response? = null
            try {
                response = chain.proceed(req)
                val code = response.code
                val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"))
                val badImageBody = code == 200 && isInvalidImageResponse(response)
                val delayMs = if (attempt < maxRetries && !call.isCanceled()) {
                    if (badImageBody) {
                        jitteredDelay(RETRY_DELAYS_MS.getOrElse(attempt) { RETRY_DELAYS_MS.last() })
                    } else {
                        computeRetryDelay(code, attempt, retryAfterMs)?.let(::jitteredDelay)
                    }
                } else {
                    null
                }
                if (delayMs == null) return response
                response.close()
                if (!sleepInterruptibly(call, delayMs)) {
                    throw IOException("Canceled during retry")
                }
                attempt++
            } catch (e: IOException) {
                response?.close()
                if (call.isCanceled() || attempt >= maxRetries || !isTransientTransportFailure(e)) {
                    throw e
                }
                val delayMs = jitteredDelay(RETRY_DELAYS_MS.getOrElse(attempt) { RETRY_DELAYS_MS.last() })
                if (!sleepInterruptibly(call, delayMs)) {
                    throw e
                }
                attempt++
            }
        }
    }

    private fun isInvalidImageResponse(response: Response): Boolean {
        val contentType = response.header("Content-Type")?.trim()?.lowercase().orEmpty()
        if (contentType.startsWith("text/html") ||
            contentType.startsWith("text/plain") ||
            contentType.startsWith("application/json") ||
            contentType.startsWith("application/xml") ||
            contentType.startsWith("text/xml")
        ) {
            return true
        }
        val contentLength = response.header("Content-Length")?.trim()?.toLongOrNull()
        return contentLength == 0L
    }

    private fun jitteredDelay(baseMs: Long): Long {
        if (baseMs <= 0L) return 0L
        val factor = 0.85 + Math.random() * 0.30
        return (baseMs * factor).toLong().coerceAtLeast(150L)
    }

    private fun sleepInterruptibly(call: okhttp3.Call, delayMs: Long): Boolean {
        var remaining = delayMs
        while (remaining > 0L) {
            if (call.isCanceled()) return false
            val slice = minOf(remaining, 50L)
            try {
                Thread.sleep(slice)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
            remaining -= slice
        }
        return !call.isCanceled()
    }

    private fun parseRetryAfterMs(value: String?): Long? {
        val seconds = value?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull() ?: return null
        if (seconds < 0L) return null
        return (seconds * 1_000L).coerceAtMost(60_000L)
    }

    private fun computeRetryDelay(code: Int, attempt: Int, retryAfterMs: Long?): Long? = when {
        code == 429 -> {
            if (retryAfterMs != null && retryAfterMs > 1_500L) null
            else (retryAfterMs ?: 650L).coerceIn(300L, 1_500L)
        }
        isRetryableHttpStatus(code) ->
            RETRY_DELAYS_MS.getOrElse(attempt) { RETRY_DELAYS_MS.last() }
        else -> null
    }

    companion object {
        private val RETRY_DELAYS_MS = longArrayOf(250L, 600L, 1_200L, 2_200L, 3_500L)
    }
}

/**
 * Runtime-switchable DNS-over-HTTPS router shared by Ktor, Coil, and Media3 ExoPlayer.
 * - Matches NuvioMobile-Enhanced `IPv4FirstDns` so broken dual-stack IPv6 routes never stall connects.
 * - Bypasses DoH for IP literals and `localhost` so LAN/self-hosted addons resolve immediately.
 * - 5-minute thread-safe DNS TTL cache eliminates redundant lookups across rapid poster/API bursts.
 * - Hard-coded bootstrap IPs avoid chicken-and-egg DNS stalls when connecting to DoH providers.
 * - 60-second failure circuit breaker auto-falls back to system DNS when DoH is blocked or slow.
 */
@Singleton
object DynamicDohResolver : Dns {
    private const val DNS_CACHE_TTL_NS = 5L * 60L * 1_000_000_000L
    private const val DOH_COOLDOWN_NS = 60L * 1_000_000_000L
    private const val MAX_CACHE_ENTRIES = 256
    private val ipv4LiteralRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val expiresAtNs: Long)

    @Volatile
    private var activeProvider: DohProvider = DohProvider.SYSTEM

    @Volatile
    private var activeDelegate: Dns = Dns.SYSTEM

    @Volatile
    private var dohBypassUntilNs: Long = 0L

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private fun String.isIpLiteral(): Boolean = contains(':') || ipv4LiteralRegex.matches(this)

    private fun List<InetAddress>.preferIpv4First(): List<InetAddress> =
        if (size <= 1) this else sortedBy { if (it is Inet4Address) 0 else 1 }

    private val bootstrapClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .socketFactory(MythosNoDelaySocketFactory)
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun bootstrapHostsFor(provider: DohProvider): List<InetAddress> = runCatching {
        when (provider) {
            DohProvider.CLOUDFLARE -> listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            DohProvider.QUAD9 -> listOf(InetAddress.getByName("9.9.9.9"), InetAddress.getByName("149.112.112.112"))
            DohProvider.ADGUARD -> listOf(InetAddress.getByName("94.140.14.14"), InetAddress.getByName("94.140.15.15"))
            DohProvider.SYSTEM -> emptyList()
        }
    }.getOrDefault(emptyList())

    fun clearCache() {
        dohBypassUntilNs = 0L
        dnsCache.clear()
    }

    fun setProvider(provider: DohProvider) {
        if (provider == activeProvider) return
        activeProvider = provider
        dohBypassUntilNs = 0L
        dnsCache.clear()
        activeDelegate = if (provider == DohProvider.SYSTEM || provider.endpointUrl.isBlank()) {
            Dns.SYSTEM
        } else {
            runCatching {
                val builder = DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(provider.endpointUrl.toHttpUrl())
                val hosts = bootstrapHostsFor(provider)
                if (hosts.isNotEmpty()) {
                    builder.bootstrapDnsHosts(hosts)
                }
                builder.build()
            }.getOrDefault(Dns.SYSTEM)
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim()
        if (cleanHost.isIpLiteral() || cleanHost.equals("localhost", ignoreCase = true)) {
            return Dns.SYSTEM.lookup(cleanHost).preferIpv4First()
        }
        val now = System.nanoTime()
        val key = cleanHost.lowercase()
        val cachedEntry = dnsCache[key]
        if (cachedEntry != null && cachedEntry.expiresAtNs > now && cachedEntry.addresses.isNotEmpty()) {
            return cachedEntry.addresses
        }
        val staleAddresses = cachedEntry?.addresses?.takeIf { it.isNotEmpty() }
        val delegate = activeDelegate
        val resolved = if (delegate === Dns.SYSTEM || now < dohBypassUntilNs) {
            runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { err ->
                staleAddresses ?: throw err
            }
        } else {
            runCatching { delegate.lookup(cleanHost) }.getOrElse {
                dohBypassUntilNs = System.nanoTime() + DOH_COOLDOWN_NS
                runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { err ->
                    staleAddresses ?: throw err
                }
            }
        }.preferIpv4First()
        if (resolved.isNotEmpty()) {
            if (dnsCache.size > MAX_CACHE_ENTRIES) {
                dnsCache.entries.removeIf { it.value.expiresAtNs <= now }
                if (dnsCache.size > MAX_CACHE_ENTRIES) dnsCache.clear()
            }
            dnsCache[key] = CachedDnsEntry(resolved, System.nanoTime() + DNS_CACHE_TTL_NS)
        }
        return resolved
    }
}

/**
 * Matches official NuvioMobile `NetworkErrorInterceptor`: unwraps RuntimeExceptions that wrap
 * an underlying IOException (seen on some Android OEM/Conscrypt builds) so OkHttp retries,
 * Ktor error handling, and Coil failure callbacks handle them cleanly instead of crashing.
 */
private class NetworkErrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        try {
            chain.proceed(chain.request())
        } catch (error: RuntimeException) {
            throw error.cause as? IOException ?: error
        }
}

/**
 * Ensures `/meta/` JSON responses are NEVER read from or persisted into OkHttp's disk cache,
 * while keeping HTTP caching enabled for catalogs, manifests, subtitles, and other non-meta traffic.
 */
private class MetaNoCacheRequestInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val updated = if (req.url.encodedPath.contains("/meta/", ignoreCase = true)) {
            req.newBuilder().cacheControl(CacheControl.FORCE_NETWORK).build()
        } else {
            req
        }
        return chain.proceed(updated)
    }
}

private class MetaNoCacheResponseInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val resp = chain.proceed(chain.request())
        return if (resp.request.url.encodedPath.contains("/meta/", ignoreCase = true)) {
            resp.newBuilder()
                .header("Cache-Control", "no-store, no-cache")
                .removeHeader("Pragma")
                .build()
        } else {
            resp
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 96
            maxRequestsPerHost = 24
        }
        // Keep HTTP disk cache enabled for non-meta requests while MetaNoCache* strictly bypasses `/meta/`.
        val httpCache = Cache(File(context.cacheDir, "mythos_http_cache"), 40L * 1024L * 1024L)
        val apiPool = MythosConnectionPools.registerApiPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
        return OkHttpClient.Builder()
            .cache(httpCache)
            .dns(DynamicDohResolver)
            .socketFactory(MythosNoDelaySocketFactory)
            .addInterceptor(MetaNoCacheRequestInterceptor())
            .addInterceptor(NetworkErrorInterceptor())
            .addNetworkInterceptor(MetaNoCacheResponseInterceptor())
            .dispatcher(dispatcher)
            .connectionPool(apiPool)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(50, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideHttpClient(okHttpClient: OkHttpClient, json: Json): HttpClient = HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = true
        engine {
            preconfigured = okHttpClient
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 12_000L
            socketTimeoutMillis = 30_000L
            requestTimeoutMillis = 30_000L
        }
        install(ContentNegotiation) {
            json(json)
        }
    }
}
