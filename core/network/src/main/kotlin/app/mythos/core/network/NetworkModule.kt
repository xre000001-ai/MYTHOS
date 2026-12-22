package app.mythos.core.network

import android.content.Context
import android.util.Log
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
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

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
    private const val FORCE_DOH_TTL_NS = 10L * 60L * 1_000_000_000L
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
    // Hosts that hit SSLPeerUnverifiedException / SSLHandshakeException on system DNS (e.g. ISP DNS poisoning).
    // While active, bypasses Dns.SYSTEM and resolves via verified encrypted DoH endpoints (1.1.1.1 / 8.8.8.8 / 9.9.9.9).
    private val forceDohHosts = ConcurrentHashMap<String, Long>()

    private fun String.isIpLiteral(): Boolean = contains(':') || ipv4LiteralRegex.matches(this)

    private fun List<InetAddress>.preferIpv4First(): List<InetAddress> {
        if (size <= 1) return this
        val ipv4Only = filterIsInstance<Inet4Address>()
        return if (ipv4Only.isNotEmpty()) ipv4Only else this
    }

    private val bootstrapClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(4, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val fallbackDohDelegates: List<Dns> by lazy {
        listOf(
            "https://1.1.1.1/dns-query" to listOf("1.1.1.1", "1.0.0.1"),
            "https://8.8.8.8/dns-query" to listOf("8.8.8.8", "8.8.4.4"),
            "https://9.9.9.9/dns-query" to listOf("9.9.9.9", "149.112.112.112"),
            "https://dns.adguard-dns.com/dns-query" to listOf("94.140.14.14", "94.140.15.15"),
        ).mapNotNull { (url, bootstraps) ->
            runCatching {
                val builder = DnsOverHttps.Builder()
                    .client(bootstrapClient)
                    .url(url.toHttpUrl())
                val hosts = bootstraps.mapNotNull { ip -> runCatching { InetAddress.getByName(ip) }.getOrNull() }
                if (hosts.isNotEmpty()) builder.bootstrapDnsHosts(hosts)
                builder.build()
            }.getOrNull()
        }
    }

    private fun bootstrapHostsFor(provider: DohProvider): List<InetAddress> = runCatching {
        when (provider) {
            DohProvider.CLOUDFLARE -> listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))
            DohProvider.GOOGLE -> listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))
            DohProvider.QUAD9 -> listOf(InetAddress.getByName("9.9.9.9"), InetAddress.getByName("149.112.112.112"))
            DohProvider.ADGUARD -> listOf(InetAddress.getByName("94.140.14.14"), InetAddress.getByName("94.140.15.15"))
            DohProvider.SYSTEM -> emptyList()
        }
    }.getOrDefault(emptyList())

    fun clearCache() {
        dohBypassUntilNs = 0L
        dnsCache.clear()
    }

    /**
     * Evicts [hostname] from cache and pins it to encrypted DoH fallback for 10 minutes
     * after a TLS peer/hostname verification failure (keeps strict TLS verification intact).
     */
    fun markHostNeedsDoh(hostname: String) {
        val clean = hostname.trim()
        if (clean.isEmpty() || clean.isIpLiteral() || clean.equals("localhost", ignoreCase = true)) return
        val key = clean.lowercase()
        dnsCache.remove(key)
        forceDohHosts[key] = System.nanoTime() + FORCE_DOH_TTL_NS
    }

    fun isLocalOrIpHost(hostname: String): Boolean {
        val clean = hostname.trim()
        return clean.isEmpty() || clean.isIpLiteral() || clean.equals("localhost", ignoreCase = true)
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

    private fun resolveViaFallbackDoh(hostname: String): List<InetAddress>? {
        for (doh in fallbackDohDelegates) {
            val addrs = runCatching { doh.lookup(hostname) }.getOrNull()
            if (!addrs.isNullOrEmpty()) return addrs.preferIpv4First()
        }
        return null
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
        val forceDohUntil = forceDohHosts[key]
        val mustUseDoh = forceDohUntil != null && forceDohUntil > now
        if (forceDohUntil != null && forceDohUntil <= now) {
            forceDohHosts.remove(key)
        }
        val delegate = activeDelegate
        val resolved = when {
            mustUseDoh -> {
                val fromActive = if (delegate !== Dns.SYSTEM) {
                    runCatching { delegate.lookup(cleanHost) }.getOrNull()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                fromActive ?: resolveViaFallbackDoh(cleanHost) ?: runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { err ->
                    staleAddresses ?: throw err
                }
            }
            delegate === Dns.SYSTEM || now < dohBypassUntilNs -> {
                runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { err ->
                    staleAddresses ?: throw err
                }
            }
            else -> {
                runCatching { delegate.lookup(cleanHost) }.getOrElse {
                    dohBypassUntilNs = System.nanoTime() + DOH_COOLDOWN_NS
                    resolveViaFallbackDoh(cleanHost) ?: runCatching { Dns.SYSTEM.lookup(cleanHost) }.getOrElse { err ->
                        staleAddresses ?: throw err
                    }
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
 * Recovers from DNS-poisoned / sinkholed TLS failures (`SSLPeerUnverifiedException` or
 * `SSLHandshakeException` caused by ISP/proxy returning the wrong IP & certificate) by pinning
 * that host to encrypted DoH (`1.1.1.1` / `8.8.8.8` / `9.9.9.9` / AdGuard) and retrying ONCE
 * with 100% strict TLS certificate & hostname verification preserved.
 */
private class SslHostRecoveryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return try {
            chain.proceed(request)
        } catch (err: SSLPeerUnverifiedException) {
            retryViaDoh(chain, request, err)
        } catch (err: SSLHandshakeException) {
            retryViaDoh(chain, request, err)
        }
    }

    private fun retryViaDoh(
        chain: Interceptor.Chain,
        request: okhttp3.Request,
        err: IOException,
    ): Response {
        val host = request.url.host
        if (DynamicDohResolver.isLocalOrIpHost(host)) throw err
        runCatching {
            Log.w("MythosTls", "TLS failure on $host (${err.javaClass.simpleName}: ${err.message}); retrying via DoH")
        }
        DynamicDohResolver.markHostNeedsDoh(host)
        return chain.proceed(request)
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

    private fun buildAcceptLanguageHeader(): String {
        val tag = Locale.getDefault().toLanguageTag()
            .takeIf { it.isNotBlank() && it != "und" }
            ?: "en"
        return if (tag.equals("en", ignoreCase = true) || tag.startsWith("en-", ignoreCase = true)) {
            tag
        } else {
            "$tag,en;q=0.7"
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(@ApplicationContext context: Context): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 96
            maxRequestsPerHost = 24
        }
        // Aligned with official NuvioTV NetworkModule: 50MB disk cache + 30s/60s timeouts + block caching 4xx/5xx.
        val httpCache = Cache(File(context.cacheDir, "mythos_http_cache"), 50L * 1024L * 1024L)
        return OkHttpClient.Builder()
            .cache(httpCache)
            .dns(DynamicDohResolver)
            .addInterceptor { chain ->
                val req = chain.request()
                val updated = if (req.header("Accept-Language") == null) {
                    req.newBuilder().header("Accept-Language", buildAcceptLanguageHeader()).build()
                } else {
                    req
                }
                chain.proceed(updated)
            }
            .addInterceptor(SslHostRecoveryInterceptor())
            .addInterceptor(NetworkErrorInterceptor())
            // Official NuvioTV guard: never persist 4xx/5xx error bodies into OkHttp's disk cache.
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (response.code in 400..599) {
                    response.newBuilder()
                        .header("Cache-Control", "no-store")
                        .build()
                } else {
                    response
                }
            }
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(20, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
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
            connectTimeoutMillis = 30_000L
            socketTimeoutMillis = 60_000L
            requestTimeoutMillis = 65_000L
        }
        install(ContentNegotiation) {
            json(json)
        }
    }
}
