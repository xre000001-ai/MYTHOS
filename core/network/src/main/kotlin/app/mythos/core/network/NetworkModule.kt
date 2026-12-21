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
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton
import javax.net.ssl.SSLException
import javax.net.ssl.SSLPeerUnverifiedException
import java.security.cert.CertificateException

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

    fun registerPlayerPool(pool: ConnectionPool): ConnectionPool {
        playerPool = pool
        if (pool !in pools) pools += pool
        return pool
    }

    @Volatile
    private var imagePool: ConnectionPool? = null
    @Volatile
    private var playerPool: ConnectionPool? = null
    private val lastImageEvictNs = AtomicLong(0L)
    private val lastPlayerEvictNs = AtomicLong(0L)

    fun evictPlayerIfAllowed() {
        val pool = playerPool ?: return
        val now = System.nanoTime()
        val prev = lastPlayerEvictNs.get()
        if (prev != 0L && now - prev < MIN_EVICT_INTERVAL_NS) return
        if (lastPlayerEvictNs.compareAndSet(prev, now)) {
            runCatching { pool.evictAll() }
        }
    }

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
        lastImageEvictNs.set(now)
        lastPlayerEvictNs.set(now)
        pools.forEach { pool ->
            runCatching { pool.evictAll() }
        }
    }
}

/**
 * Runtime-switchable DNS-over-HTTPS router shared by Ktor, Coil, and Media3 ExoPlayer.
 * - Matches NuvioMobile-Enhanced `IPv4FirstDns` so broken dual-stack IPv6 routes never stall connects.
 * - Bypasses DoH for IP literals and `localhost` so LAN/self-hosted addons resolve immediately.
 * - 5-minute thread-safe DNS TTL cache eliminates redundant lookups across rapid poster/API bursts.
 * - Hard-coded bootstrap IPs avoid chicken-and-egg DNS stalls when connecting to DoH providers.
 * - 5-minute failure circuit breaker stops blocked DoH from stalling every lookup repeatedly.
 * - If System DNS fails outright with no stale entry, falls back once to Cloudflare DoH (also circuit-broken).
 */
@Singleton
object DynamicDohResolver : Dns {
    private const val DNS_CACHE_TTL_NS = 5L * 60L * 1_000_000_000L
    private const val STALE_DNS_MAX_AGE_NS = 30L * 60L * 1_000_000_000L
    private const val DOH_COOLDOWN_NS = 5L * 60L * 1_000_000_000L
    private const val MAX_CACHE_ENTRIES = 256
    private val ipv4LiteralRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val expiresAtNs: Long)

    @Volatile
    private var activeProvider: DohProvider = DohProvider.SYSTEM

    @Volatile
    private var activeDelegate: Dns = Dns.SYSTEM

    @Volatile
    private var dohBypassUntilNs: Long = 0L

    @Volatile
    private var systemFallbackBypassUntilNs: Long = 0L

    private val systemFallbackDelegate: Dns? by lazy {
        runCatching {
            val hosts = bootstrapHostsFor(DohProvider.CLOUDFLARE)
            DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url(DohProvider.CLOUDFLARE.endpointUrl.toHttpUrl())
                .apply { if (hosts.isNotEmpty()) bootstrapDnsHosts(hosts) }
                .build()
        }.getOrNull()
    }

    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private val inFlightLookups = ConcurrentHashMap<String, CompletableFuture<List<InetAddress>>>()

    private fun String.isIpLiteral(): Boolean = contains(':') || ipv4LiteralRegex.matches(this)

    private fun List<InetAddress>.preferIpv4First(): List<InetAddress> =
        if (size <= 1) this else sortedBy { if (it is Inet4Address) 0 else 1 }

    private val bootstrapClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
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
        systemFallbackBypassUntilNs = 0L
        dnsCache.clear()
    }

    /** Clears cached IPs without resetting an active DoH failure cooldown across brief blips. */
    fun clearCachePreserveCooldown() {
        dnsCache.clear()
    }

    @Synchronized
    fun setProvider(provider: DohProvider) {
        if (provider == activeProvider) return
        activeProvider = provider
        dohBypassUntilNs = 0L
        systemFallbackBypassUntilNs = 0L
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
        val staleAddresses = cachedEntry?.addresses?.takeIf {
            it.isNotEmpty() && now - cachedEntry.expiresAtNs <= STALE_DNS_MAX_AGE_NS
        }

        // Per-host singleflight prevents 20 concurrent calls to one CDN/addon host from firing 20 DoH lookups.
        val created = CompletableFuture<List<InetAddress>>()
        val existing = inFlightLookups.putIfAbsent(key, created)
        if (existing != null) {
            return try {
                existing.get(5L, TimeUnit.SECONDS)
            } catch (e: Exception) {
                staleAddresses ?: throw UnknownHostException(cleanHost).apply { initCause(e) }
            }
        }
        try {
            val delegate = activeDelegate
            val resolved = if (delegate === Dns.SYSTEM || now < dohBypassUntilNs) {
                runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { sysErr ->
                    staleAddresses ?: run {
                        val fb = if (delegate === Dns.SYSTEM && now >= systemFallbackBypassUntilNs) {
                            systemFallbackDelegate
                        } else {
                            null
                        }
                        if (fb != null) {
                            runCatching { fb.lookup(cleanHost) }.getOrElse {
                                systemFallbackBypassUntilNs = System.nanoTime() + DOH_COOLDOWN_NS
                                throw sysErr
                            }
                        } else {
                            throw sysErr
                        }
                    }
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
                    dnsCache.entries.removeIf { now - it.value.expiresAtNs > STALE_DNS_MAX_AGE_NS }
                    if (dnsCache.size > MAX_CACHE_ENTRIES) dnsCache.clear()
                }
                dnsCache[key] = CachedDnsEntry(resolved, System.nanoTime() + DNS_CACHE_TTL_NS)
            }
            created.complete(resolved)
            return resolved
        } catch (t: Throwable) {
            created.completeExceptionally(t)
            throw t
        } finally {
            inFlightLookups.remove(key, created)
        }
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
            .addInterceptor(MetaNoCacheRequestInterceptor())
            .addInterceptor(NetworkErrorInterceptor())
            .addNetworkInterceptor(MetaNoCacheResponseInterceptor())
            .dispatcher(dispatcher)
            .connectionPool(apiPool)
            .retryOnConnectionFailure(true)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(32, TimeUnit.SECONDS)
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
            connectTimeoutMillis = 10_000L
            socketTimeoutMillis = 20_000L
            requestTimeoutMillis = 22_000L
        }
        install(ContentNegotiation) {
            json(json)
        }
    }
}
