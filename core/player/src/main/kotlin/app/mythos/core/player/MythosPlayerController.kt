package app.mythos.core.player

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.Uri
import androidx.core.net.toUri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DownmixChannels
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.TransportMode
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.media3.decoder.av1.Gav1Library
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.decoder.iamf.IamfLibrary
import androidx.media3.decoder.mpegh.MpeghLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class QualityOption(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val bitrateKbps: Int = 0,
    val isSupported: Boolean = true,
    val isSelected: Boolean = false,
    val isAuto: Boolean = false,
)

data class TrackOption(
    val id: String,
    val label: String,
    val subLabel: String = "",
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isOff: Boolean = false,
    val isSelected: Boolean = false,
    val isSupported: Boolean = true,
)

data class ExternalSubtitleInput(
    val url: String,
    val language: String,
    val label: String,
)

/**
 * Production NuvioTV Media3 1.8.0 fork + static FFmpeg/AV1/IAMF/MPEG-H/libass ExoPlayer controller
 * (paired with [app.mythos.core.player.mpv.MpvPlayerController] for dual-engine playback):
 * - Bundled software/extension decoders: FFmpeg audio, Google AV1 (libgav1), IAMF & MPEG-H 3D audio
 * - Bundled native ASS/SSA subtitle renderer: Atlas nuvio-libass (libasskt)
 * - Zero-copy FFmpeg surface color fix, rotation metadata & interrupted download retries
 * - Dedicated HTTP/1.1 streaming OkHttpClient + Android DefaultHttpDataSource auto-fallback
 * - DefaultDataSource wrapper supporting HTTP(S), RTSP, SmoothStreaming, file://, content://
 * - Configurable DecoderMode, SeekPrecision (FAST/KEY/EXACT), BufferProfile with Back-Buffer
 *   (instant zero-network rewinds!), TransportMode, and live Skip Silence
 * - Smart MIME hinting, header sanitization, 6-retry LoadErrorHandlingPolicy & 2-step seek recovery
 * - Fresh DefaultTrackSelector per rebuild (preserves API 32+ Spatializer) and deferred release
 * - Real Audio DSP (LoudnessEnhancer >100% + DynamicsProcessing Night Mode)
 */
@OptIn(UnstableApi::class)
@Singleton
class MythosPlayerController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var mediaSessionRequested = false
    private val dsp = AudioDspEngine()
    val syncCalculator = SubtitleSyncCalculator()

    val ffmpegAvailable: Boolean = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
    val ffmpegVersion: String = runCatching {
        if (ffmpegAvailable) FfmpegLibrary.getVersion().orEmpty() else ""
    }.getOrDefault("")
    val gav1Available: Boolean = runCatching { Gav1Library.isAvailable() }.getOrDefault(false)
    val iamfAvailable: Boolean = runCatching { IamfLibrary.isAvailable() }.getOrDefault(false)
    val mpeghAvailable: Boolean = runCatching { MpeghLibrary.isAvailable() }.getOrDefault(false)

    private var trackSelector = DefaultTrackSelector(context)

    // Bounded LRU of hosts that rejected the default Android Chrome UA with 403/428 (matches Nuvio PlayerPlaybackNetworking).
    private val fallbackUaHosts: MutableMap<String, Boolean> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 64
        },
    )

    // Bounded LRU of HTTPS hosts that required HTTP/2 after rejecting HTTP/1.1 with 403/426 (matches NuvioTV #4672 / #5254).
    private val http2Hosts: MutableMap<String, Boolean> = Collections.synchronizedMap(
        object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 64
        },
    )

    private fun userAgentForHost(url: String, sanitized: SanitizedHeaders): String {
        val host = runCatching { url.toUri().host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        return if (
            host.isNotBlank() &&
            fallbackUaHosts[host] == true &&
            sanitized.userAgent == StreamPlaybackPolicy.BROWSER_USER_AGENT
        ) {
            StreamPlaybackPolicy.DEFAULT_USER_AGENT
        } else {
            sanitized.userAgent
        }
    }

    // Paired HTTP/2-enabled, cache-free client used ONLY for single-shot HTTPS 403/426 fallback
    // and cached http2Hosts (never attaches streamingNetworkInterceptor, so zero recursion).
    private val streamingHttp2Client: OkHttpClient = okHttpClient.newBuilder()
        .cache(null)
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host.lowercase(Locale.ROOT)
            val activeChain = if (StreamPlaybackPolicy.isLoopbackHost(host)) {
                chain.withReadTimeout(65, TimeUnit.SECONDS)
            } else {
                chain
            }
            activeChain.proceed(req)
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .build()

    // Matches Nuvio PlayerPlaybackNetworking:
    // - 15s/35s/15s timeouts, callTimeout(0) so continuous streams never abort at 65s (65s read for loopback proxies).
    // - Single-shot HTTPS 426 / 403 fallback over HTTP/2 with identical headers/UA (NuvioTV #4672 / #5254).
    // - Single-shot 403/428 User-Agent retry (Browser UA -> MYTHOS UA) with self-healing host cache (NuvioMobile #2813).
    private val streamingNetworkInterceptor = Interceptor { chain ->
        val original = chain.request()
        val host = original.url.host.lowercase(Locale.ROOT)
        val isHttps = original.url.isHttps
        val activeChain = if (StreamPlaybackPolicy.isLoopbackHost(host)) {
            chain.withReadTimeout(65, TimeUnit.SECONDS)
        } else {
            chain
        }
        val currentUa = original.header("User-Agent")
        val useCachedFallbackUa = fallbackUaHosts[host] == true && currentUa == StreamPlaybackPolicy.BROWSER_USER_AGENT
        val firstReq = if (useCachedFallbackUa) {
            original.newBuilder().header("User-Agent", StreamPlaybackPolicy.DEFAULT_USER_AGENT).build()
        } else {
            original
        }
        val useCachedH2 = isHttps && http2Hosts[host] == true
        val response: Response = if (useCachedH2) {
            streamingHttp2Client.newCall(firstReq).execute()
        } else {
            activeChain.proceed(firstReq)
        }
        val responseHost = response.request.url.host.lowercase(Locale.ROOT)
        val sameHostResponse = responseHost == host

        // 1) Self-heal if a cached fallback-UA host now rejects MYTHOS UA with 403/428.
        if (useCachedFallbackUa && StreamPlaybackPolicy.isUserAgentChallengeStatus(response.code)) {
            fallbackUaHosts.remove(host)
            response.close()
            val healedResp = if (useCachedH2) {
                streamingHttp2Client.newCall(original).execute()
            } else {
                activeChain.proceed(original)
            }
            if (!useCachedH2 && isHttps && (healedResp.code == 403 || healedResp.code == 426)) {
                val healedHost = healedResp.request.url.host.lowercase(Locale.ROOT)
                healedResp.close()
                val h2Resp = streamingHttp2Client.newCall(original).execute()
                if (healedHost == host && h2Resp.code < 400) http2Hosts[host] = true
                return@Interceptor h2Resp
            }
            return@Interceptor healedResp
        }

        // 2) HTTPS 426 Upgrade Required -> retry once over HTTP/2 (cache host only on same-host success).
        if (!useCachedH2 && isHttps && response.code == 426) {
            response.close()
            val h2Resp = streamingHttp2Client.newCall(firstReq).execute()
            if (sameHostResponse && h2Resp.code < 400) http2Hosts[host] = true
            return@Interceptor h2Resp
        }

        // 3) HTTPS 403 Forbidden -> retry once over HTTP/2 with identical headers/UA first (NuvioTV #4672).
        if (!useCachedH2 && isHttps && response.code == 403) {
            response.close()
            val h2Resp = streamingHttp2Client.newCall(firstReq).execute()
            if (h2Resp.code < 400) {
                if (sameHostResponse) http2Hosts[host] = true
                return@Interceptor h2Resp
            }
            if (
                StreamPlaybackPolicy.isUserAgentChallengeStatus(h2Resp.code) &&
                firstReq.header("User-Agent") == StreamPlaybackPolicy.BROWSER_USER_AGENT
            ) {
                h2Resp.close()
                val uaRetryReq = firstReq.newBuilder()
                    .header("User-Agent", StreamPlaybackPolicy.DEFAULT_USER_AGENT)
                    .build()
                val uaH2Resp = streamingHttp2Client.newCall(uaRetryReq).execute()
                if (sameHostResponse && uaH2Resp.code < 400) {
                    http2Hosts[host] = true
                    fallbackUaHosts[host] = true
                }
                return@Interceptor uaH2Resp
            }
            return@Interceptor h2Resp
        }

        // 4) Non-HTTP/2-upgradable 403/428 challenge on Browser UA -> retry once with MYTHOS UA.
        if (
            StreamPlaybackPolicy.isUserAgentChallengeStatus(response.code) &&
            firstReq.header("User-Agent") == StreamPlaybackPolicy.BROWSER_USER_AGENT
        ) {
            response.close()
            val retryReq = firstReq.newBuilder()
                .header("User-Agent", StreamPlaybackPolicy.DEFAULT_USER_AGENT)
                .build()
            val retryResp = if (useCachedH2) {
                streamingHttp2Client.newCall(retryReq).execute()
            } else {
                activeChain.proceed(retryReq)
            }
            if (sameHostResponse && retryResp.code < 400) {
                fallbackUaHosts[host] = true
            }
            retryResp
        } else {
            response
        }
    }

    // Exact NuvioTV trust-all fallback client for self-signed local media servers (WebDAV/Jellyfin/Plex)
    private val trustAllManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
    private val trustAllSslContext: SSLContext by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustAllManager), SecureRandom())
        }
    }
    private val trustAllStreamingClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .cache(null)
            .dns(IPv4FirstDns(okHttpClient.dns))
            .socketFactory(PlaybackSocketFactory)
            .sslSocketFactory(trustAllSslContext.socketFactory, trustAllManager)
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .build()
    }

    // Streaming-tuned OkHttpClient (exact NuvioTV PlayerPlaybackNetworking + MYTHOS DoH):
    // - IPv4FirstDns avoids 60s IPv6 black-hole stalls
    // - cache(null) prevents poisoning API disk cache with .m3u8 / segment bodies
    // - callTimeout(0) so continuous streams / slow ISPs never abort after 65s
    // - HTTP/1.1 default with automatic HTTPS 403/426 HTTP/2 retry
    // - Automatic SSLException fallback to trustAllStreamingClient for self-signed LAN servers
    // png2webp / PNG-in-TS segments cannot be decoded as video. Skipping over one by hand always
    // resumed playback, so the player now does it itself: forward only, bounded, and it gives up
    // with a real error once the budget is spent (a stream made of image segments is broken, not
    // skippable, and an unbounded seek loop would be worse than an error).
    private var imageSegmentSkipsThisStream = 0
    private var pendingImageGraceRunnable: Runnable? = null

    private companion object {
        const val IMAGE_SEGMENT_SKIP_MS = 10_000L
        const val IMAGE_SEGMENT_GRACE_MS = 2_500L
        const val MAX_IMAGE_SEGMENT_SKIPS = 8
    }

    private val streamingOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .cache(null)
        .dns(IPv4FirstDns(okHttpClient.dns))
        .socketFactory(PlaybackSocketFactory)
        .protocols(listOf(Protocol.HTTP_1_1))
        .addInterceptor(streamingNetworkInterceptor)
        .addInterceptor { chain ->
            val request = chain.request()
            try {
                chain.proceed(request)
            } catch (_: SSLException) {
                trustAllStreamingClient.newCall(request).execute()
            }
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectionPool(ConnectionPool(32, 3, TimeUnit.MINUTES))
        .build()

    private val subtitleParserFactory = DefaultSubtitleParserFactory()
    private val extractorsFactory = PlayerMediaSourcePipeline.createExtractorsFactory(subtitleParserFactory, tolerantMalformedMode = false)
    private val tolerantExtractorsFactory = PlayerMediaSourcePipeline.createExtractorsFactory(subtitleParserFactory, tolerantMalformedMode = true)
    private val hlsExtractorFactory = PlayerMediaSourcePipeline.createHlsExtractorFactory(subtitleParserFactory)

    private val loadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy(4) {
        override fun getFallbackSelectionFor(
            fallbackOptions: LoadErrorHandlingPolicy.FallbackOptions,
            loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
        ): LoadErrorHandlingPolicy.FallbackSelection? {
            val responseCode = findCause<HttpDataSource.InvalidResponseCodeException>(loadErrorInfo.exception)?.responseCode
            val deepMsg = findDeepCauseMessage(loadErrorInfo.exception)
            val isUnrecoverableRendition = PngTsChunkStream.isUnrecoverableImageSegmentError(deepMsg)
            // A media-segment or variant-playlist 404/502/503/504 or stripped png2webp segment belongs to the
            // selected HLS rendition — exclude it first if another rendition exists in a master playlist instead of failing playback.
            val isGatewayFailure = responseCode == 502 || responseCode == 503 || responseCode == 504
            if (
                (responseCode == 404 || isGatewayFailure || isUnrecoverableRendition) &&
                (loadErrorInfo.mediaLoadData.dataType == C.DATA_TYPE_MEDIA || loadErrorInfo.mediaLoadData.dataType == C.DATA_TYPE_MANIFEST) &&
                fallbackOptions.isFallbackAvailable(LoadErrorHandlingPolicy.FALLBACK_TYPE_TRACK)
            ) {
                return LoadErrorHandlingPolicy.FallbackSelection(
                    LoadErrorHandlingPolicy.FALLBACK_TYPE_TRACK,
                    DefaultLoadErrorHandlingPolicy.DEFAULT_TRACK_EXCLUSION_MS,
                )
            }
            return super.getFallbackSelectionFor(fallbackOptions, loadErrorInfo)
        }

        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val ex = loadErrorInfo.exception
            if (findCause<FileNotFoundException>(ex) != null || findCause<ParserException>(ex) != null) {
                return C.TIME_UNSET
            }
            if (PngTsChunkStream.isUnrecoverableImageSegmentError(findDeepCauseMessage(ex))) {
                return C.TIME_UNSET
            }
            val httpEx = findCause<HttpDataSource.InvalidResponseCodeException>(ex)
            if (httpEx != null && !StreamPlaybackPolicy.shouldRetryHttpStatus(httpEx.responseCode)) {
                return C.TIME_UNSET
            }
            if (findCause<SocketTimeoutException>(ex) != null) {
                return when (loadErrorInfo.errorCount) {
                    1 -> 750L
                    2 -> 1_500L
                    else -> 3_000L
                }
            }
            return StreamPlaybackPolicy.backoffDelayMs(loadErrorInfo.errorCount)
        }
    }

    private var exoPlayer: ExoPlayer? = null
    private var pendingFallbackRunnable: Runnable? = null
    private var pendingIoRecoveryRunnable: Runnable? = null
    private val probeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mythos-manifest-probe").apply { isDaemon = true }
    }
    @Volatile private var streamGeneration: Long = 0L
    private var builtForMode: DecoderMode = DecoderMode.AUTO
    private var builtForBufferProfile: BufferProfile = BufferProfile.BALANCED
    private var customBufferOverride: CustomBufferOverride? = null

    data class CustomBufferOverride(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val startPlaybackMs: Int,
        val rebufferMs: Int,
        val backBufferMs: Int,
        val targetBufferBytes: Int,
    )

    fun setCustomBufferOverride(override: CustomBufferOverride?) {
        customBufferOverride = override
    }
    private var builtWithFallbackHttp: Boolean = false
    private var builtWithTolerantExtractors: Boolean = false
    private var builtWithFfmpegDemuxer: Boolean = false
    private var triedSoftwareFallbackForStream: Boolean = false
    private var triedHardwareFallbackForStream: Boolean = false
    private var triedManifestSniffForStream: Boolean = false
    private var triedNonChunklessHlsForStream: Boolean = false
    private var triedTolerantExtractorsForStream: Boolean = false
    private var useTolerantExtractors: Boolean = false
    private var triedFfmpegDemuxerForStream: Boolean = false
    private var useFfmpegDemuxer: Boolean = false // when true, forces EXTENSION_RENDERER_MODE_PREFER (NuvioTV FFmpeg/AV1/IAMF/MPEG-H)
    private var useChunklessHls: Boolean = true
    private var triedWithoutExternalSubsForStream: Boolean = false
    private var skipExternalSubsForStream: Boolean = false
    private var mimeOverride: String? = null
    private var useFallbackHttp: Boolean = false
    private var ioRecoveryAttempts: Int = 0
    private var totalRecoveriesThisStream: Int = 0
    private var lastContainerMime: String? = null

    private var currentQualityId: String = "auto"
    @Volatile private var lastUrl: String = ""
    @Volatile private var lastHeaders: Map<String, String> = emptyMap()
    @Volatile private var originalSubtitles: List<ExternalSubtitleInput> = emptyList()
    @Volatile private var activeSubtitles: List<ExternalSubtitleInput> = emptyList()
    private var currentSpeed: Float = 1.0f
    private var seekIncrementMs: Long = 10_000L
    private var lastPreferredAudio: String = "en"
    private var lastSecondaryAudio: String = ""
    private var lastPreferredSub: String = ""
    private var lastSecondarySub: String = ""
    private var lastSubUseForced: Boolean = true
    private var lastSubPreferredOnly: Boolean = false
    @Volatile private var stripSdhEnabled: Boolean = false
    @Volatile private var audioDelayUs: Long = 0L
    private var tunneledPlaybackEnabled: Boolean = false
    private var audioPassthroughEnabled: Boolean = false
    private var dv7ToHevcFallbackEnabled: Boolean = true
    private var autoSwitchEngineOnErrorEnabled: Boolean = true
    private var audioDownmixEnabled: Boolean = false
    private var audioDownmixChannels: DownmixChannels = DownmixChannels.STEREO
    private var audioDownmixMaintainVolume: Boolean = true
    private var vodDiskCacheEnabled: Boolean = false
    private var vodDiskCacheAutoSize: Boolean = true
    private var vodDiskCacheSizeMb: Int = 512
    private var animeUpscaleEnabled: Boolean = false
    private var animeLineSharpenEnabled: Boolean = false
    private var builtEngineConfigKey: String = ""
    private var tempSubtitlesActive: Boolean = false
    private var savedSubDisabledBeforeTemp: Boolean = false
    private var lastNightMode: NightModeLevel = NightModeLevel.OFF
    private var lastVolumeBoost: Int = 100
    private var lastRxBytes: Long = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
    private var lastSampleElapsedMs: Long = SystemClock.elapsedRealtime()
    private var smoothedSpeedMbps: Float = 0f
    private var activeVideoDecoderName: String = ""
    private var activeAudioDecoderName: String = ""
    private var pendingAudioRestore: Triple<String?, String?, Int>? = null
    private var pendingSubRestore: Triple<Boolean, String?, String?>? = null
    private var pendingForcedSubAutoSelect: Boolean = false
    private var hasPendingTrackRestore: Boolean = false

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow: StateFlow<ExoPlayer?> = _playerFlow.asStateFlow()

    private val _decoderMode = MutableStateFlow(DecoderMode.AUTO)
    val decoderMode: StateFlow<DecoderMode> = _decoderMode.asStateFlow()

    private val _seekPrecision = MutableStateFlow(SeekPrecision.FAST)
    val seekPrecision: StateFlow<SeekPrecision> = _seekPrecision.asStateFlow()

    private val _bufferProfile = MutableStateFlow(BufferProfile.BALANCED)
    val bufferProfile: StateFlow<BufferProfile> = _bufferProfile.asStateFlow()

    private val _transportMode = MutableStateFlow(TransportMode.AUTO)
    val transportMode: StateFlow<TransportMode> = _transportMode.asStateFlow()

    private val _skipSilence = MutableStateFlow(false)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    private val _decoderNotice = MutableStateFlow<String?>(null)
    val decoderNotice: StateFlow<String?> = _decoderNotice.asStateFlow()

    private val _animeShadersActive = MutableStateFlow(false to false)
    val animeShadersActive: StateFlow<Pair<Boolean, Boolean>> = _animeShadersActive.asStateFlow()

    private val _playbackInfo = MutableStateFlow(PlaybackInfoSnapshot(ffmpegVersion = ffmpegVersion))
    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = _playbackInfo.asStateFlow()

    private val _availableQualities = MutableStateFlow<List<QualityOption>>(emptyList())
    val availableQualities: StateFlow<List<QualityOption>> = _availableQualities.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks: StateFlow<List<TrackOption>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val subtitleTracks: StateFlow<List<TrackOption>> = _subtitleTracks.asStateFlow()

    private val _isBuffering = MutableStateFlow(true)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _firstFrameRendered = MutableStateFlow(false)
    val firstFrameRendered: StateFlow<Boolean> = _firstFrameRendered.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _endedNaturally = MutableStateFlow(false)
    val endedNaturally: StateFlow<Boolean> = _endedNaturally.asStateFlow()

    private val _selectedSpeed = MutableStateFlow(1.0f)
    val selectedSpeed: StateFlow<Float> = _selectedSpeed.asStateFlow()

    fun clearDecoderNotice() {
        _decoderNotice.value = null
    }

    fun setSeekIncrementSec(sec: Int) {
        seekIncrementMs = sec.coerceIn(5, 60) * 1_000L
    }

    private fun toMedia3SeekParameters(precision: SeekPrecision): SeekParameters = when (precision) {
        SeekPrecision.FAST -> SeekParameters.CLOSEST_SYNC
        SeekPrecision.PREVIOUS -> SeekParameters.PREVIOUS_SYNC
        SeekPrecision.EXACT -> SeekParameters.EXACT
    }

    private fun activeTransportLabel(): String {
        val base = if (builtWithFallbackHttp) "Android HTTP" else "OkHttp H1"
        return when {
            builtWithFfmpegDemuxer -> "$base · libavformat"
            builtWithTolerantExtractors -> "$base · Tolerant"
            else -> base
        }
    }

    data class EngineOptions(
        val tunneledPlayback: Boolean = false,
        val audioPassthrough: Boolean = false,
        val dv7ToHevcFallback: Boolean = true,
        val autoSwitchEngineOnError: Boolean = true,
        val audioDownmixEnabled: Boolean = false,
        val audioDownmixChannels: DownmixChannels = DownmixChannels.STEREO,
        val audioDownmixMaintainVolume: Boolean = true,
        val subtitleStripSdh: Boolean = false,
        val subtitleSecondaryLanguage: String = "",
        val subtitleUseForced: Boolean = true,
        val subtitlePreferredOnly: Boolean = false,
        val vodDiskCacheEnabled: Boolean = false,
        val vodDiskCacheAutoSize: Boolean = true,
        val vodDiskCacheSizeMb: Int = 512,
        val audioDelayMs: Long = 0L,
        val animeUpscaleEnabled: Boolean = false,
        val animeLineSharpenEnabled: Boolean = false,
    )

    private var vodCache: SimpleCache? = null
    private var vodCacheMaxBytes: Long = 0L
    private var vodCacheDbProvider: StandaloneDatabaseProvider? = null
    private val vodCacheLock = Any()

    private fun currentDecoderConfig(): DecoderPipelineConfig = DecoderPipelineConfig(
        tunneledPlayback = tunneledPlaybackEnabled,
        audioPassthrough = audioPassthroughEnabled,
        dv7ToHevcFallback = dv7ToHevcFallbackEnabled,
        audioDownmixEnabled = audioDownmixEnabled,
        audioDownmixChannels = audioDownmixChannels,
        audioDownmixMaintainVolume = audioDownmixMaintainVolume,
        vodDiskCacheEnabled = vodDiskCacheEnabled,
        vodDiskCacheAutoSize = vodDiskCacheAutoSize,
        vodDiskCacheSizeMb = vodDiskCacheSizeMb,
        animeUpscaleEnabled = animeUpscaleEnabled,
        animeLineSharpenEnabled = animeLineSharpenEnabled,
    )

    private fun engineConfigKey(): String = currentDecoderConfig().engineKey()

    private fun buildActiveVideoEffects(mode: DecoderMode): List<androidx.media3.common.Effect> =
        PlayerDecoderPipeline.buildVideoEffects(
            mode = if (useFfmpegDemuxer) DecoderMode.SOFTWARE else mode,
            upscaleEnabled = animeUpscaleEnabled,
            lineSharpenEnabled = animeLineSharpenEnabled,
        )

    fun setAnimeShaders(upscale: Boolean, lineSharpen: Boolean) {
        if (animeUpscaleEnabled == upscale && animeLineSharpenEnabled == lineSharpen &&
            _animeShadersActive.value == (upscale to lineSharpen)
        ) return
        animeUpscaleEnabled = upscale
        animeLineSharpenEnabled = lineSharpen
        val activeAny = upscale || lineSharpen
        // FFmpeg software video renderer bypasses Media3 VideoSink/GlEffect — switch to AUTO/HW so GPU shaders run.
        val targetMode = if (activeAny && builtForMode == DecoderMode.SOFTWARE) DecoderMode.AUTO else builtForMode
        val label = when {
            activeAny && builtForMode == DecoderMode.SOFTWARE ->
                "Anime Shader active (switched to Auto/HW GPU)"
            upscale && lineSharpen -> "Anime Shader: Upscale + Line Sharpen"
            upscale -> "Anime Shader: Upscale (CAS)"
            lineSharpen -> "Anime Shader: Line Sharpen"
            else -> "Anime Shader: Off"
        }
        _decoderNotice.value = label
        _animeShadersActive.value = upscale to lineSharpen
        val existing = exoPlayer ?: return
        // Media3 requires ExoPlayer.setVideoEffects(...) to be configured BEFORE prepare().
        // Rebuild seamlessly at the exact current timestamp so the GLSL shader activates immediately.
        val curPos = currentResumePosition(existing)
        val wasPlaying = existing.playWhenReady
        rebuildAndResume(targetMode, curPos, wasPlaying, persistMode = targetMode != builtForMode)
    }

    fun setAudioDelayMs(delayMs: Long) {
        audioDelayUs = delayMs.coerceIn(-5_000L, 5_000L) * 1_000L
    }

    fun getAudioDelayMs(): Long = audioDelayUs / 1_000L

    fun setStripSdhEnabled(enabled: Boolean) {
        stripSdhEnabled = enabled
    }

    fun setTemporarySubtitlesVisible(visible: Boolean) {
        val player = exoPlayer ?: return
        val params = trackSelector.buildUponParameters()
        if (visible && !tempSubtitlesActive) {
            val anySelected = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
            if (!anySelected && player.currentTracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }) {
                savedSubDisabledBeforeTemp = true
                tempSubtitlesActive = true
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                trackSelector.setParameters(params)
            }
        } else if (!visible && tempSubtitlesActive) {
            tempSubtitlesActive = false
            if (savedSubDisabledBeforeTemp) {
                savedSubDisabledBeforeTemp = false
                params.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                trackSelector.setParameters(params)
            }
        }
    }

    private fun resolveVodCacheMaxBytes(): Long {
        if (!vodDiskCacheAutoSize) {
            return vodDiskCacheSizeMb.coerceIn(128, 8192).toLong() * 1024L * 1024L
        }
        val freeBytes = runCatching { context.cacheDir.usableSpace }.getOrDefault(512L * 1024L * 1024L)
        return (freeBytes / 10L).coerceIn(256L * 1024L * 1024L, 1024L * 1024L * 1024L)
    }

    private fun obtainVodCache(): SimpleCache? = synchronized(vodCacheLock) {
        if (!vodDiskCacheEnabled) return@synchronized null
        val targetBytes = resolveVodCacheMaxBytes()
        val existing = vodCache
        if (existing != null && vodCacheMaxBytes == targetBytes) return@synchronized existing
        runCatching {
            existing?.release()
            val dir = File(context.cacheDir, "mythos_vod_cache").apply { mkdirs() }
            if (SimpleCache.isCacheFolderLocked(dir)) return@synchronized null
            val db = vodCacheDbProvider ?: StandaloneDatabaseProvider(context).also { vodCacheDbProvider = it }
            val created = SimpleCache(dir, LeastRecentlyUsedCacheEvictor(targetBytes), db)
            vodCache = created
            vodCacheMaxBytes = targetBytes
            created
        }.getOrNull()
    }

    private fun releaseVodCache() = synchronized(vodCacheLock) {
        runCatching { vodCache?.release() }
        vodCache = null
        vodCacheMaxBytes = 0L
    }

    private fun isCacheableVodUrl(url: String): Boolean =
        PlayerMediaSourcePipeline.isCacheableVodUrl(url, mimeOverride)

    private fun buildRenderersFactory(
        mode: DecoderMode,
        preferFfmpegRenderers: Boolean = useFfmpegDemuxer,
    ) = PlayerDecoderPipeline.buildRenderersFactory(
        context = context,
        mode = mode,
        ffmpegAvailable = ffmpegAvailable,
        config = currentDecoderConfig(),
        sdhEnabledProvider = { stripSdhEnabled },
        preferFfmpegRenderers = preferFfmpegRenderers,
    )

    private fun buildMediaSourceFactory(useFallback: Boolean, headers: Map<String, String>): DefaultMediaSourceFactory {
        val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headers)
        val effectiveUa = userAgentForHost(lastUrl, sanitized)
        val cache = if (vodDiskCacheEnabled && !useTolerantExtractors && !useFfmpegDemuxer && isCacheableVodUrl(lastUrl)) {
            obtainVodCache()
        } else {
            null
        }
        val dataSourceFactory = PlayerMediaSourcePipeline.buildDataSourceFactory(
            context = context,
            requestUrl = lastUrl,
            userAgent = effectiveUa,
            headers = sanitized.headers,
            useFallbackHttp = useFallback,
            okHttpClient = streamingOkHttpClient,
            cache = cache,
        )
        return PlayerMediaSourcePipeline.buildDefaultMediaSourceFactory(
            dataSourceFactory = dataSourceFactory,
            extractorsFactory = if (useTolerantExtractors) tolerantExtractorsFactory else extractorsFactory,
            subtitleParserFactory = subtitleParserFactory,
            loadErrorHandlingPolicy = loadErrorHandlingPolicy,
        )
    }

    private fun buildMediaSource(
        mediaItem: MediaItem,
        useFallback: Boolean,
        headers: Map<String, String>,
    ): MediaSource {
        val cache = if (vodDiskCacheEnabled && !useTolerantExtractors && !useFfmpegDemuxer && isCacheableVodUrl(lastUrl)) {
            obtainVodCache()
        } else {
            null
        }
        return PlayerMediaSourcePipeline.buildMediaSource(
            context = context,
            mediaItem = mediaItem,
            videoUrl = lastUrl,
            headers = headers,
            userAgentResolver = ::userAgentForHost,
            useFallbackHttp = useFallback,
            okHttpClient = streamingOkHttpClient,
            cache = cache,
            useChunklessHls = useChunklessHls,
            extractorsFactory = if (useTolerantExtractors) tolerantExtractorsFactory else extractorsFactory,
            hlsExtractorFactory = hlsExtractorFactory,
            subtitleParserFactory = subtitleParserFactory,
            loadErrorHandlingPolicy = loadErrorHandlingPolicy,
            useFfmpegDemuxer = useFfmpegDemuxer,
        )
    }

    private fun findDeepCauseMessage(throwable: Throwable?): String? {
        val parts = ArrayList<String>(4)
        var cur = throwable
        var depth = 0
        while (cur != null && depth < 6) {
            cur.message?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
            cur = cur.cause
            depth++
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" | ")
    }

    private inline fun <reified T : Throwable> findCause(throwable: Throwable?): T? {
        var cur = throwable
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is T) return cur
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun formatPlaybackError(error: PlaybackException): String {
        val deepCauseMsg = findDeepCauseMessage(error)
        if (PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg)) {
            return "Upstream CDN error: the video segment was replaced by a 72 B image (png2webp), " +
                "so the source itself is broken — no header or engine change can fix it. Pick another source."
        }
        // A decode failure is a device capability limit, not a transient error: say so instead of
        // letting the user retry the same 4K HEVC/HDR entry forever.
        StreamPlaybackPolicy.decodeCapabilityHint(error.errorCode, deepCauseMsg)?.let { return it }
        val parts = mutableListOf(error.errorCodeName)
        var cur: Throwable? = error.cause
        var depth = 0
        while (cur != null && depth < 3) {
            val label = cur.javaClass.simpleName
            val msg = cur.message?.trim().orEmpty()
            val detail = when {
                cur is HttpDataSource.InvalidResponseCodeException -> "HTTP ${cur.responseCode}"
                msg.isNotBlank() -> "$label: ${msg.take(120)}"
                label.isNotBlank() -> label
                else -> ""
            }
            if (detail.isNotBlank() && parts.none { it.contains(detail) }) {
                parts += detail
            }
            cur = cur.cause
            depth++
        }
        return parts.joinToString(" · ").take(240)
    }

    private fun applyLanguagePreferences(selector: DefaultTrackSelector) {
        val preferredSubList = listOf(lastPreferredSub, lastSecondarySub)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val hasPreferredSub = preferredSubList.isNotEmpty()
        val paramsBuilder = selector.buildUponParameters()
            .clearOverrides()
            .clearVideoSizeConstraints()
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
            .setTunnelingEnabled(tunneledPlaybackEnabled && !animeUpscaleEnabled && !animeLineSharpenEnabled)
            .setSelectUndeterminedTextLanguage(!lastSubPreferredOnly && hasPreferredSub)
            .setIgnoredTextSelectionFlags(if (lastSubUseForced) 0 else C.SELECTION_FLAG_FORCED)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !hasPreferredSub)
        val allowOffload = StreamPlaybackPolicy.shouldEnableAudioOffload(
            passthroughRequested = audioPassthroughEnabled,
            downmixEnabled = audioDownmixEnabled,
            skipSilenceEnabled = _skipSilence.value,
        )
        if (allowOffload) {
            paramsBuilder.setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                    .setIsGaplessSupportRequired(false)
                    .setIsSpeedChangeSupportRequired(false)
                    .build(),
            )
        } else {
            paramsBuilder.setAudioOffloadPreferences(TrackSelectionParameters.AudioOffloadPreferences.DEFAULT)
        }
        val preferredAudioList = listOf(lastPreferredAudio, lastSecondaryAudio)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (preferredAudioList.isNotEmpty()) {
            paramsBuilder.setPreferredAudioLanguages(*preferredAudioList.toTypedArray())
        }
        if (preferredSubList.isNotEmpty()) {
            paramsBuilder.setPreferredTextLanguages(*preferredSubList.toTypedArray())
        }
        selector.setParameters(paramsBuilder)
    }

    /**
     * Keeps playback alive across a placeholder/image segment without showing an error card.
     *
     * The segment cannot be decoded, so "just keep playing" only works if the player moves past it
     * by itself -- which it often does, because the failure is frequently cosmetic (the CDN swapped
     * one segment, the rest of the stream is fine). So stay silent for [IMAGE_SEGMENT_GRACE_MS]:
     * if the position advanced, do nothing at all. If it is still stuck, seek forward once by
     * [IMAGE_SEGMENT_SKIP_MS] and resume. Bounded by [MAX_IMAGE_SEGMENT_SKIPS] so a stream that is
     * nothing but placeholders still ends in a real error instead of an endless seek loop.
     *
     * @return true when playback was kept alive and no error card should be shown.
     */
    private fun recoverFromImageSegment(): Boolean {
        val exo = player as? ExoPlayer ?: return false
        if (exo.currentMediaItem == null) return false
        if (exo.isCurrentMediaItemLive) return false
        val from = exo.currentPosition
        if (from <= 0L) return false
        if (imageSegmentSkipsThisStream >= MAX_IMAGE_SEGMENT_SKIPS) return false

        cancelImageGraceCallback()
        _errorMessage.value = null
        _isBuffering.value = true
        _decoderNotice.value = "Skipped a placeholder segment"
        val runnable = Runnable {
            pendingImageGraceRunnable = null
            if (player !== exo) return@Runnable
            // The player moved on by itself: the failure was cosmetic, nothing to skip.
            if (exo.isPlaying || exo.currentPosition != from) {
                _isBuffering.value = false
                return@Runnable
            }
            imageSegmentSkipsThisStream++
            totalRecoveriesThisStream++
            runCatching {
                exo.seekTo(from + IMAGE_SEGMENT_SKIP_MS)
                exo.prepare()
                exo.playWhenReady = true
            }
            _isBuffering.value = false
            _decoderNotice.value = "Skipped a placeholder segment"
        }
        pendingImageGraceRunnable = runnable
        mainHandler.postDelayed(runnable, IMAGE_SEGMENT_GRACE_MS)
        return true
    }

    private fun cancelImageGraceCallback() {
        pendingImageGraceRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingImageGraceRunnable = null
    }

    private fun cancelPendingCallbacks() {
        cancelImageGraceCallback()
        pendingFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingFallbackRunnable = null
        pendingIoRecoveryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingIoRecoveryRunnable = null
    }

    private fun readHeadUtf8(stream: InputStream, maxBytes: Int = 2048): String {
        val out = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val n = stream.read(out, total, maxBytes - total)
            if (n <= 0) break
            total += n
            // Fast-exit once we already see an unambiguous manifest header
            if (total >= 128) {
                val soFar = String(out, 0, total, Charsets.UTF_8)
                val upper = soFar.uppercase()
                if (upper.contains("<MPD") || upper.contains("#EXTM3U") || upper.contains("<SMOOTHSTREAMINGMEDIA")) {
                    return soFar
                }
            }
        }
        return if (total > 0) String(out, 0, total, Charsets.UTF_8) else ""
    }

    private fun sniffRemoteManifestMime(
        targetUrl: String,
        headersSnap: Map<String, String>,
        timeoutSec: Long = 4L,
    ): String? = runCatching {
        val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headersSnap)
        val reqBuilder = Request.Builder().url(targetUrl)
        sanitized.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        reqBuilder.header("User-Agent", userAgentForHost(targetUrl, sanitized))
        reqBuilder.header("Accept-Encoding", "identity")
        val connectSec = timeoutSec.coerceAtMost(6L)
        val client = streamingOkHttpClient.newBuilder()
            .connectTimeout(connectSec, TimeUnit.SECONDS)
            .callTimeout(timeoutSec + 2L, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .build()
        val rangedReq = reqBuilder.header("Range", "bytes=0-2047").build()
        val rangedResult = client.newCall(rangedReq).execute().use { r ->
            if (r.isSuccessful) {
                val ct = r.header("Content-Type")
                val finalUrl = r.request.url.toString()
                val bodyStream = r.body?.byteStream()
                    ?: return@use true to StreamPlaybackPolicy.sniffManifestMimeType(ct, "", finalUrl)
                val head = readHeadUtf8(bodyStream, 2048)
                true to StreamPlaybackPolicy.sniffManifestMimeType(ct, head, finalUrl)
            } else {
                // Retry without Range header if origin rejects ranged GET (e.g. 400/405/416/501).
                (r.code !in setOf(400, 405, 416, 501)) to null
            }
        }
        if (rangedResult.first) {
            rangedResult.second
        } else {
            val plainReq = reqBuilder.removeHeader("Range").build()
            client.newCall(plainReq).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val ct = r.header("Content-Type")
                val finalUrl = r.request.url.toString()
                val bodyStream = r.body?.byteStream()
                    ?: return@use StreamPlaybackPolicy.sniffManifestMimeType(ct, "", finalUrl)
                val head = readHeadUtf8(bodyStream, 2048)
                StreamPlaybackPolicy.sniffManifestMimeType(ct, head, finalUrl)
            }
        }
    }.getOrNull()

    private fun prepareWithCurrentSource(
        player: ExoPlayer,
        positionMs: Long,
        playWhenReady: Boolean,
    ) {
        if (lastUrl.isBlank()) return
        val effectiveSubs = if (skipExternalSubsForStream) emptyList() else activeSubtitles
        val mediaItem = buildMediaItem(lastUrl, effectiveSubs)
        val rawSource = buildMediaSource(mediaItem, builtWithFallbackHttp, lastHeaders)
        val source = AudioDelayMediaSource(rawSource) { audioDelayUs }
        if (positionMs == C.TIME_UNSET) {
            player.setMediaSource(source)
        } else {
            player.setMediaSource(source, positionMs.coerceAtLeast(0L))
        }
        player.playbackParameters = PlaybackParameters(currentSpeed)
        player.prepare()
        player.playWhenReady = playWhenReady
    }

    fun getOrCreatePlayer(headers: Map<String, String> = emptyMap()): ExoPlayer {
        if (headers.isNotEmpty()) {
            lastHeaders = headers
        }
        val existing = exoPlayer
        if (
            existing != null &&
            builtForMode == _decoderMode.value &&
            builtForBufferProfile == _bufferProfile.value &&
            builtWithFallbackHttp == useFallbackHttp &&
            builtWithFfmpegDemuxer == useFfmpegDemuxer &&
            builtEngineConfigKey == engineConfigKey()
        ) {
            return existing
        }
        return createPlayerInternal(_decoderMode.value)
    }

    private fun createPlayerInternal(mode: DecoderMode): ExoPlayer {
        cancelPendingCallbacks()
        dsp.release()
        val oldPlayer = exoPlayer
        val buf = _bufferProfile.value
        val fallbackHttpNow = useFallbackHttp
        builtForMode = mode
        builtForBufferProfile = buf
        builtWithFallbackHttp = fallbackHttpNow
        builtWithTolerantExtractors = useTolerantExtractors
        builtWithFfmpegDemuxer = useFfmpegDemuxer
        builtEngineConfigKey = engineConfigKey()
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""

        // Fresh TrackSelector + honest adaptive ABR per ExoPlayer:
        // - Starts at 6 Mbps on Wi-Fi/Ethernet (2.5 Mbps cellular) so slow ISPs don't stall on 4K first
        // - Climbs cleanly once real throughput is measured and downshifts promptly (6s) when net drops
        // - Fresh instance per rebuild preserves API 32+ SpatializerWrapperV32.
        val isUnmeteredFastNet = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                )
        }.getOrDefault(true)
        val initialEstimateBps = if (isUnmeteredFastNet) 6_000_000L else 2_500_000L
        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(initialEstimateBps)
            .build()
        val adaptiveFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 4_000,
            /* maxDurationForQualityDecreaseMs = */ 6_000,
            /* minDurationToRetainAfterDiscardMs = */ 10_000,
            /* bandwidthFraction = */ 0.72f,
        )
        val newSelector = DefaultTrackSelector(context, adaptiveFactory)
        applyLanguagePreferences(newSelector)
        trackSelector = newSelector

        val mediaSourceFactory = buildMediaSourceFactory(fallbackHttpNow, lastHeaders)
        val isLowRamDevice = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mem = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mem)
            mem.totalMem in 1L..(4_600L * 1024L * 1024L)
        }.getOrDefault(false)
        // Prioritize time over byte cap so retained back-buffer never starves 4K/HDR remux forward buffering.
        val customBuf = customBufferOverride
        val targetBufferBytes = customBuf?.targetBufferBytes ?: if (isLowRamDevice) 128 * 1024 * 1024 else 256 * 1024 * 1024
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                customBuf?.minBufferMs ?: buf.minBufferMs,
                customBuf?.maxBufferMs ?: buf.maxBufferMs,
                customBuf?.startPlaybackMs ?: buf.startPlaybackMs,
                customBuf?.rebufferMs ?: buf.rebufferMs,
            )
            .setBackBuffer(customBuf?.backBufferMs ?: buf.backBufferMs, true) // Instant zero-network rewinds inside cached window!
            .setTargetBufferBytes(targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val wakeMode = if (context.checkSelfPermission(Manifest.permission.WAKE_LOCK) == PackageManager.PERMISSION_GRANTED) {
            C.WAKE_MODE_NETWORK
        } else {
            C.WAKE_MODE_NONE
        }

        val player = runCatching {
            ExoPlayer.Builder(context, buildRenderersFactory(mode))
                .setMediaSourceFactory(mediaSourceFactory)
                .setTrackSelector(newSelector)
                .setBandwidthMeter(bandwidthMeter)
                .setLoadControl(loadControl)
                .setSeekBackIncrementMs(seekIncrementMs)
                .setSeekForwardIncrementMs(seekIncrementMs)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(wakeMode)
                .build()
        }.getOrElse {
            builtForMode = DecoderMode.HARDWARE
            ExoPlayer.Builder(context, buildRenderersFactory(DecoderMode.HARDWARE))
                .setMediaSourceFactory(mediaSourceFactory)
                .setTrackSelector(newSelector)
                .setBandwidthMeter(bandwidthMeter)
                .setLoadControl(loadControl)
                .setSeekBackIncrementMs(seekIncrementMs)
                .setSeekForwardIncrementMs(seekIncrementMs)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(wakeMode)
                .build()
        }

        player.setSeekParameters(toMedia3SeekParameters(_seekPrecision.value))
        player.skipSilenceEnabled = _skipSilence.value
        val activeEffects = buildActiveVideoEffects(builtForMode)
        if (activeEffects.isNotEmpty()) {
            try {
                player.setVideoEffects(activeEffects)
                _animeShadersActive.value = animeUpscaleEnabled to animeLineSharpenEnabled
            } catch (_: Throwable) {
                animeUpscaleEnabled = false
                animeLineSharpenEnabled = false
                _animeShadersActive.value = false to false
                _decoderNotice.value = "Anime shader unavailable on this device"
            }
        } else {
            _animeShadersActive.value = false to false
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (exoPlayer !== player || audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
                dsp.attachToSession(audioSessionId)
                dsp.applyNightMode(lastNightMode)
                dsp.applyVolumeBoost(lastVolumeBoost)
            }

            override fun onRenderedFirstFrame() {
                if (exoPlayer !== player) return
                _firstFrameRendered.value = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayer !== player) return
                _isBuffering.value = playbackState == Player.STATE_BUFFERING
                _endedNaturally.value = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    _errorMessage.value = null
                    ioRecoveryAttempts = 0
                    dsp.attachToSession(player.audioSessionId)
                    dsp.applyNightMode(lastNightMode)
                    dsp.applyVolumeBoost(lastVolumeBoost)
                    refreshTracks(player.currentTracks)
                    refreshPlaybackInfo()
                    if (player.videoFormat == null && player.audioFormat != null) {
                        _firstFrameRendered.value = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (exoPlayer !== player) return
                if (hasPendingTrackRestore) {
                    applyPendingTrackRestore(tracks)
                }
                refreshTracks(tracks)
                refreshPlaybackInfo()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (exoPlayer !== player) return
                // Permanently corrupted CDN image segments (e.g. Polaris png2webp 72 B): never waste
                // time switching decoders, transports, or retrying manifest sniffs -- but do not give
                // up either. Stay silent for a grace window: if the player advances on its own the
                // failure was cosmetic, and only if it is genuinely stuck do we step past the
                // placeholder and keep playing.
                val deepCauseMsg = findDeepCauseMessage(error)
                if (PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg)) {
                    cancelPendingCallbacks()
                    if (recoverFromImageSegment()) return
                    _isBuffering.value = false
                    _errorMessage.value = formatPlaybackError(error)
                    return
                }
                // Live HLS/DASH streams falling behind the sliding window recover cleanly to the live edge.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && lastUrl.isNotBlank()) {
                    totalRecoveriesThisStream++
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Rejoining live edge..."
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                    return
                }

                val httpStatus = findCause<HttpDataSource.InvalidResponseCodeException>(error)?.responseCode
                val isUpstreamGatewayFailure = httpStatus in setOf(502, 503, 504)
                val canAutoSwitchTransport = _transportMode.value == TransportMode.AUTO &&
                    autoSwitchEngineOnErrorEnabled &&
                    !isUpstreamGatewayFailure
                val maxIoAttempts = if (canAutoSwitchTransport) 2 else if (isUpstreamGatewayFailure) 0 else 1

                // Automatic seek/stream IO recovery:
                // Handle HTTP 403/428 User-Agent challenge on Android DefaultHttpDataSource path
                // (OkHttp path already retries transparently inside streamingNetworkInterceptor).
                val currentSanitized = StreamPlaybackPolicy.sanitizeHeaders(lastHeaders)
                val hostKey = runCatching { lastUrl.toUri().host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
                if (
                    builtWithFallbackHttp &&
                    lastUrl.isNotBlank() &&
                    hostKey.isNotBlank() &&
                    fallbackUaHosts[hostKey] != true &&
                    currentSanitized.userAgent == StreamPlaybackPolicy.BROWSER_USER_AGENT &&
                    StreamPlaybackPolicy.isUserAgentChallengeStatus(httpStatus ?: -1)
                ) {
                    fallbackUaHosts[hostKey] = true
                    totalRecoveriesThisStream++
                    val rawPos = player.currentPosition.coerceAtLeast(0L)
                    val resumePos = if (player.isCurrentMediaItemLive || rawPos == 0L) C.TIME_UNSET else rawPos
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Retrying with player User-Agent..."
                    rebuildAndResume(builtForMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                    return
                }

                // Attempt 1: reopen clean Range request at exact seek position (or C.TIME_UNSET at t=0 / live).
                // Attempt 2 (AUTO only): switch OkHttp H1 <-> Android DefaultHttpDataSource.
                if (
                    lastUrl.isNotBlank() &&
                    StreamPlaybackPolicy.isRecoverableIoError(error.errorCode, httpStatus) &&
                    ioRecoveryAttempts < maxIoAttempts
                ) {
                    ioRecoveryAttempts++
                    totalRecoveriesThisStream++
                    val attempt = ioRecoveryAttempts
                    val isLive = player.isCurrentMediaItemLive
                    val outOfRange = error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                        httpStatus == 416
                    val rawPos = player.currentPosition.coerceAtLeast(0L)
                    val resumePos = when {
                        isLive -> C.TIME_UNSET
                        outOfRange -> {
                            val rewound = (rawPos - 2_000L).coerceAtLeast(0L)
                            if (rewound == 0L) C.TIME_UNSET else rewound
                        }
                        rawPos == 0L -> C.TIME_UNSET
                        else -> rawPos
                    }
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    cancelPendingCallbacks()
                    val ioRunnable = Runnable {
                        pendingIoRecoveryRunnable = null
                        if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                        if (attempt == 1) {
                            _decoderNotice.value = "Reconnecting (${activeTransportLabel()})..."
                            prepareWithCurrentSource(player, resumePos, wasPlaying)
                        } else {
                            useFallbackHttp = !useFallbackHttp
                            _decoderNotice.value = if (useFallbackHttp) {
                                "Switched to Android HTTP"
                            } else {
                                "Switched to OkHttp H1"
                            }
                            rebuildAndResume(builtForMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                        }
                    }
                    pendingIoRecoveryRunnable = ioRunnable
                    mainHandler.postDelayed(ioRunnable, if (attempt == 1) 300L else 500L)
                    return
                }

                // Auto-recover if a device/DRM stream cannot run GPU VideoFrameProcessor shaders.
                if (
                    (animeUpscaleEnabled || animeLineSharpenEnabled) &&
                    StreamPlaybackPolicy.isVideoFrameProcessingError(error.errorCode, deepCauseMsg)
                ) {
                    val resumePos = currentResumePosition(player)
                    val wasPlaying = player.playWhenReady
                    animeUpscaleEnabled = false
                    animeLineSharpenEnabled = false
                    _animeShadersActive.value = false to false
                    _decoderNotice.value = "Anime shader unsupported on this stream — turned off"
                    rebuildAndResume(builtForMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                    return
                }
                // 1) Isolate broken sidecar subtitles so one malformed .vtt/.srt never kills video playback.
                val looksLikeSubtitleFailure = error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK ||
                    deepCauseMsg?.contains("text/vtt", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("x-media3-cues", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("subtitle", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("subrip", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("webvtt", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("legacy decoding", ignoreCase = true) == true
                if (
                    lastUrl.isNotBlank() &&
                    activeSubtitles.isNotEmpty() &&
                    !triedWithoutExternalSubsForStream &&
                    looksLikeSubtitleFailure
                ) {
                    triedWithoutExternalSubsForStream = true
                    skipExternalSubsForStream = true
                    totalRecoveriesThisStream++
                    val resumePos = currentResumePosition(player)
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Skipped malformed external subtitle"
                    prepareWithCurrentSource(player, resumePos, wasPlaying)
                    return
                }

                // 2) For HLS manifests with missing/lying CODECS attributes, disable chunkless prep once
                //    so ExoPlayer inspects actual container bytes instead of trusting broken playlist headers.
                //    Leave MANIFEST_MALFORMED to the manifest format sniffer below first (e.g. DASH XML at .m3u8 URL).
                val isHlsActive = lastContainerMime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
                    lastContainerMime.equals("application/vnd.apple.mpegurl", ignoreCase = true)
                val isDashActive = lastContainerMime.equals(MimeTypes.APPLICATION_MPD, ignoreCase = true)
                val isSsActive = lastContainerMime.equals(MimeTypes.APPLICATION_SS, ignoreCase = true)
                val isContainerParseError = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                if (
                    lastUrl.isNotBlank() &&
                    isHlsActive &&
                    useChunklessHls &&
                    !triedNonChunklessHlsForStream &&
                    isContainerParseError &&
                    !PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg)
                ) {
                    triedNonChunklessHlsForStream = true
                    useChunklessHls = false
                    totalRecoveriesThisStream++
                    val resumePos = currentResumePosition(player)
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Re-probing malformed HLS stream..."
                    prepareWithCurrentSource(player, resumePos, wasPlaying)
                    return
                }

                val isManifestSpecificError = error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
                    isHlsActive || isDashActive || isSsActive ||
                    StreamPlaybackPolicy.looksLikeManifestRelayUrl(lastUrl) ||
                    deepCauseMsg?.contains("extm3u", ignoreCase = true) == true ||
                    deepCauseMsg?.contains("xmlpullparser", ignoreCase = true) == true

                // 3) Malformed/non-standard progressive containers: try tolerant Media3 extractors first
                //    (ignore broken edit lists / TFDT / MKV cues, multi-PMT TS, 564 KB sync scan, always-CBR seek).
                if (
                    lastUrl.isNotBlank() &&
                    PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg) &&
                    imageSegmentSkipsThisStream < MAX_IMAGE_SEGMENT_SKIPS &&
                    !player.isCurrentMediaItemLive &&
                    player.currentPosition > 0L
                ) {
                    imageSegmentSkipsThisStream++
                    totalRecoveriesThisStream++
                    val target = player.currentPosition + IMAGE_SEGMENT_SKIP_MS
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Skipped an image segment"
                    player.seekTo(target)
                    player.playWhenReady = true
                    return
                }

                if (
                    lastUrl.isNotBlank() &&
                    !isManifestSpecificError &&
                    !PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg) &&
                    StreamPlaybackPolicy.shouldTryTolerantExtractors(
                        isDash = isDashActive,
                        isSmoothStreaming = isSsActive,
                        alreadyTriedTolerant = triedTolerantExtractorsForStream,
                        errorCode = error.errorCode,
                        causeMessage = deepCauseMsg,
                    )
                ) {
                    triedTolerantExtractorsForStream = true
                    useTolerantExtractors = true
                    builtWithTolerantExtractors = true
                    totalRecoveriesThisStream++
                    val resumePos = currentResumePosition(player)
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Re-probing malformed container..."
                    prepareWithCurrentSource(player, resumePos, wasPlaying)
                    return
                }

                // 4) Switch to EXTENSION_RENDERER_MODE_PREFER (NuvioTV FFmpeg/AV1/IAMF/MPEG-H decoders +
                //    software path) for exotic progressive containers (AVI, WMV, ASF, FLV, RMVB, MPEG-PS/TS, broken MKV/MP4).
                if (
                    lastUrl.isNotBlank() &&
                    !isManifestSpecificError &&
                    !PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg) &&
                    StreamPlaybackPolicy.shouldTryFfmpegDemuxer(
                        isHls = isHlsActive,
                        isDash = isDashActive,
                        isSmoothStreaming = isSsActive,
                        ffmpegAvailable = ffmpegAvailable,
                        alreadyTriedFfmpegDemuxer = triedFfmpegDemuxerForStream,
                        errorCode = error.errorCode,
                        causeMessage = deepCauseMsg,
                    )
                ) {
                    triedFfmpegDemuxerForStream = true
                    useFfmpegDemuxer = true
                    totalRecoveriesThisStream++
                    val resumePos = currentResumePosition(player)
                    val wasPlaying = player.playWhenReady
                    cancelPendingCallbacks()
                    val runnable = Runnable {
                        pendingFallbackRunnable = null
                        if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                        _isBuffering.value = true
                        _errorMessage.value = null
                        _decoderNotice.value = "Switched to FFmpeg/AV1 Extension Decoders"
                        rebuildAndResume(builtForMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                    }
                    pendingFallbackRunnable = runnable
                    mainHandler.post(runnable)
                    return
                }

                // Transparently sniff real manifest format on parsing mismatch
                // (e.g. Vidy.st Nashville `/vh/<b64>/p.m3u8` serving DASH `<MPD>` XML or extensionless streams).
                if (
                    lastUrl.isNotBlank() &&
                    !triedManifestSniffForStream &&
                    !PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg) &&
                    StreamPlaybackPolicy.isManifestParsingError(error.errorCode, deepCauseMsg)
                ) {
                    triedManifestSniffForStream = true
                    totalRecoveriesThisStream++
                    val gen = streamGeneration
                    val targetUrl = lastUrl
                    val headersSnap = lastHeaders
                    val currentMime = lastContainerMime
                    val errDetail = deepCauseMsg ?: error.errorCodeName
                    val resumePos = if (player.isCurrentMediaItemLive || player.currentPosition <= 0L) {
                        C.TIME_UNSET
                    } else {
                        player.currentPosition
                    }
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    _decoderNotice.value = "Detecting stream format..."
                    probeExecutor.execute {
                        if (gen != streamGeneration) return@execute
                        val sniffed = sniffRemoteManifestMime(targetUrl, headersSnap, timeoutSec = 12L)
                        val nextMime = when {
                            sniffed != null && sniffed != currentMime -> sniffed
                            else -> StreamPlaybackPolicy.alternateManifestMime(currentMime, errDetail)
                        }
                        mainHandler.post {
                            if (gen != streamGeneration || exoPlayer !== player || lastUrl != targetUrl) return@post
                            if (nextMime != null) {
                                mimeOverride = nextMime
                                _decoderNotice.value = when (nextMime) {
                                    "application/dash+xml" -> "Detected DASH stream"
                                    "application/x-mpegURL" -> "Detected HLS stream"
                                    else -> "Retrying with detected format"
                                }
                                prepareWithCurrentSource(player, resumePos, wasPlaying)
                            } else {
                                _isBuffering.value = false
                                _errorMessage.value = formatPlaybackError(error)
                            }
                        }
                    }
                    return
                }

                // Automatic runtime decoder fallback on codec/audio-sink failures (never triggers on IO/parsing!):
                // - AUTO -> SOFTWARE (bundled FFmpeg audio / libgav1 AV1 renderers) only when audio or AV1 fails
                //   (avoids pointless rebuild bouncing for H.264/HEVC video errors where no SW video decoder exists)
                // - SOFTWARE -> HARDWARE (platform MediaCodec) once if software decode fails
                val canTryDecoderFallback = lastUrl.isNotBlank() &&
                    StreamPlaybackPolicy.isDecoderError(error.errorCode, deepCauseMsg) &&
                    (
                        builtForMode != DecoderMode.AUTO ||
                            StreamPlaybackPolicy.shouldEscalateAutoToSoftwareDecoder(error.errorCode, deepCauseMsg)
                        )
                val nextModeName = if (canTryDecoderFallback) {
                    StreamPlaybackPolicy.nextDecoderFallbackMode(
                        builtModeName = builtForMode.name,
                        ffmpegAvailable = ffmpegAvailable,
                        autoSwitchEnabled = autoSwitchEngineOnErrorEnabled,
                        triedSoftware = triedSoftwareFallbackForStream,
                        triedHardware = triedHardwareFallbackForStream,
                    )
                } else {
                    null
                }
                if (nextModeName != null) {
                    val targetMode = runCatching { DecoderMode.valueOf(nextModeName) }.getOrNull()
                    if (targetMode != null) {
                        if (targetMode == DecoderMode.SOFTWARE) {
                            triedSoftwareFallbackForStream = true
                            // AUTO already ran the hardware decoders and failed there, so marking the
                            // hardware rung as spent stops the ladder from bouncing SOFTWARE ->
                            // HARDWARE -> the same failure, which cost a rebuild (2-5 s of black
                            // screen) per error for nothing.
                            if (builtForMode == DecoderMode.AUTO) {
                                triedHardwareFallbackForStream = true
                            }
                        } else if (targetMode == DecoderMode.HARDWARE) {
                            triedHardwareFallbackForStream = true
                        }
                        val resumePos = currentResumePosition(player)
                        val wasPlaying = player.playWhenReady
                        cancelPendingCallbacks()
                        val runnable = Runnable {
                            pendingFallbackRunnable = null
                            if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                            _decoderNotice.value = if (targetMode == DecoderMode.SOFTWARE) {
                                "Switched to FFmpeg Software Decoder"
                            } else {
                                "Switched to Hardware Decoder"
                            }
                            // Never overwrite the user's saved global decoder preference on a single bad stream.
                            rebuildAndResume(targetMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                        }
                        pendingFallbackRunnable = runnable
                        mainHandler.post(runnable)
                        return
                    }
                }

                _isBuffering.value = false
                _errorMessage.value = formatPlaybackError(error)
            }
        })

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                if (exoPlayer === player) {
                    activeVideoDecoderName = decoderName
                    refreshPlaybackInfo()
                }
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                if (exoPlayer === player) {
                    activeAudioDecoderName = decoderName
                    refreshPlaybackInfo()
                }
            }
        })

        // Publish new player BEFORE releasing old one so MediaSession / PlayerView never see a released instance.
        exoPlayer = player
        _playerFlow.value = player
        if (oldPlayer != null) {
            runCatching { oldPlayer.volume = 0f }
            oldPlayer.playWhenReady = false
            mainHandler.post { runCatching { oldPlayer.release() } }
        }
        return player
    }

    private fun captureSelectedTracksForRebuild() {
        val player = exoPlayer ?: return
        val tracks = runCatching { player.currentTracks }.getOrNull() ?: return
        val audioGroup = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
        val audioFmt = audioGroup?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) } }
        pendingAudioRestore = audioFmt?.let { Triple(it.language, it.label, it.channelCount) }

        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val anyTextSelected = textGroups.any { it.isSelected }
        pendingSubRestore = if (textGroups.isEmpty()) {
            null
        } else if (!anyTextSelected) {
            Triple(true, null, null)
        } else {
            val g = textGroups.first { it.isSelected }
            val fmt = (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it) }
            Triple(false, fmt?.language, fmt?.label)
        }
        hasPendingTrackRestore = pendingAudioRestore != null || pendingSubRestore != null
    }

    private fun applyPendingTrackRestore(tracks: Tracks) {
        val builder = trackSelector.buildUponParameters()
        var applied = false

        pendingAudioRestore?.let { (lang, label, channels) ->
            val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            var matched = false
            outer@ for (g in audioGroups) {
                for (i in 0 until g.length) {
                    val f = g.getTrackFormat(i)
                    val sameLabel = !label.isNullOrBlank() && f.label == label
                    val sameLang = !lang.isNullOrBlank() && f.language.equals(lang, ignoreCase = true) && (channels <= 0 || f.channelCount == channels)
                    if (sameLabel || sameLang) {
                        builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                        builder.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                        matched = true
                        applied = true
                        break@outer
                    }
                }
            }
            if (matched || audioGroups.isNotEmpty()) pendingAudioRestore = null
        }

        pendingSubRestore?.let { (disabled, lang, label) ->
            val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            if (disabled) {
                builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                pendingSubRestore = null
                applied = true
            } else if (textGroups.isNotEmpty()) {
                outer@ for (g in textGroups) {
                    for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        val sameLabel = !label.isNullOrBlank() && f.label == label
                        val sameLang = !lang.isNullOrBlank() && f.language.equals(lang, ignoreCase = true)
                        if (sameLabel || sameLang) {
                            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            builder.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
                            applied = true
                            break@outer
                        }
                    }
                }
                pendingSubRestore = null
            }
        }

        if (pendingSubRestore == null && pendingForcedSubAutoSelect) {
            val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            if (textGroups.isNotEmpty()) {
                var forcedTarget: Pair<Tracks.Group, Int>? = null
                var fallbackForced: Pair<Tracks.Group, Int>? = null
                val audioLang = lastPreferredAudio.trim()
                for (g in textGroups) {
                    for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        if ((f.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) {
                            if (fallbackForced == null) fallbackForced = g to i
                            if (audioLang.isNotBlank() && f.language.equals(audioLang, ignoreCase = true)) {
                                forcedTarget = g to i
                                break
                            }
                        }
                    }
                    if (forcedTarget != null) break
                }
                val chosen = forcedTarget ?: fallbackForced
                if (chosen != null) {
                    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    builder.setOverrideForType(TrackSelectionOverride(chosen.first.mediaTrackGroup, chosen.second))
                    applied = true
                }
                pendingForcedSubAutoSelect = false
            }
        }

        if (applied) trackSelector.setParameters(builder)
        hasPendingTrackRestore = pendingAudioRestore != null || pendingSubRestore != null || pendingForcedSubAutoSelect
    }

    private fun rebuildAndResume(
        targetMode: DecoderMode,
        resumePositionMs: Long,
        wasPlaying: Boolean,
        persistMode: Boolean = true,
    ) {
        captureSelectedTracksForRebuild()
        if (persistMode) _decoderMode.value = targetMode
        _errorMessage.value = null
        _isBuffering.value = true
        val newPlayer = createPlayerInternal(targetMode)
        if (lastUrl.isNotBlank()) {
            val safePos = if (resumePositionMs == C.TIME_UNSET) C.TIME_UNSET else resumePositionMs.coerceAtLeast(0L)
            prepareWithCurrentSource(newPlayer, safePos, wasPlaying)
        }
    }

    private fun currentResumePosition(player: ExoPlayer?): Long = when {
        player == null -> C.TIME_UNSET
        player.isCurrentMediaItemLive -> C.TIME_UNSET
        else -> player.currentPosition.coerceAtLeast(0L)
    }

    fun switchDecoderMode(mode: DecoderMode) {
        if (mode == builtForMode && _decoderMode.value == mode && _errorMessage.value == null) return
        val curPos = currentResumePosition(exoPlayer)
        val wasPlaying = exoPlayer?.playWhenReady ?: true
        triedSoftwareFallbackForStream = mode == DecoderMode.SOFTWARE
        triedHardwareFallbackForStream = mode == DecoderMode.HARDWARE
        ioRecoveryAttempts = 0
        _decoderNotice.value = if (mode == DecoderMode.SOFTWARE && (animeUpscaleEnabled || animeLineSharpenEnabled)) {
            "Decoder: SW (GPU Anime shaders paused)"
        } else {
            "Decoder: ${mode.label}"
        }
        rebuildAndResume(mode, curPos, wasPlaying, persistMode = true)
    }

    fun setSeekPrecision(precision: SeekPrecision) {
        _seekPrecision.value = precision
        exoPlayer?.setSeekParameters(toMedia3SeekParameters(precision))
        _decoderNotice.value = "Seek: ${precision.label}"
        refreshPlaybackInfo()
    }

    fun setBufferProfile(profile: BufferProfile) {
        val changed = profile != builtForBufferProfile || _bufferProfile.value != profile
        _bufferProfile.value = profile
        if (!changed) return
        val curPos = currentResumePosition(exoPlayer)
        val wasPlaying = exoPlayer?.playWhenReady ?: true
        _decoderNotice.value = "Buffer: ${profile.label}"
        rebuildAndResume(builtForMode, curPos, wasPlaying, persistMode = false)
    }

    fun setTransportMode(mode: TransportMode) {
        _transportMode.value = mode
        val targetFallback = when (mode) {
            TransportMode.AUTO -> if (_errorMessage.value != null) false else useFallbackHttp
            TransportMode.OKHTTP_H1 -> false
            TransportMode.ANDROID_HTTP -> true
        }
        val needsRebuild = targetFallback != builtWithFallbackHttp || _errorMessage.value != null
        useFallbackHttp = targetFallback
        ioRecoveryAttempts = 0
        _decoderNotice.value = "Transport: ${mode.label}"
        if (needsRebuild && lastUrl.isNotBlank()) {
            val curPos = currentResumePosition(exoPlayer)
            val wasPlaying = exoPlayer?.playWhenReady ?: true
            rebuildAndResume(builtForMode, curPos, wasPlaying, persistMode = false)
        }
    }

    fun forceSwitchHttpTransport() {
        if (lastUrl.isBlank()) return
        useFallbackHttp = !useFallbackHttp
        ioRecoveryAttempts = 0
        val curPos = currentResumePosition(exoPlayer)
        val wasPlaying = exoPlayer?.playWhenReady ?: true
        _decoderNotice.value = "Switched to ${if (useFallbackHttp) "Android HTTP" else "OkHttp H1"}"
        rebuildAndResume(builtForMode, curPos, wasPlaying, persistMode = false)
    }

    fun setSkipSilence(enabled: Boolean) {
        _skipSilence.value = enabled
        exoPlayer?.skipSilenceEnabled = enabled
        _decoderNotice.value = if (enabled) "Skip Silence: ON" else "Skip Silence: OFF"
        refreshPlaybackInfo()
    }

    fun loadStream(
        url: String,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<ExternalSubtitleInput> = emptyList(),
        initialSpeed: Float = 1.0f,
        preferredAudioLanguage: String = "en",
        secondaryAudioLanguage: String = "",
        preferredSubtitleLanguage: String = "",
        decoderMode: DecoderMode = _decoderMode.value,
        seekPrecision: SeekPrecision = _seekPrecision.value,
        bufferProfile: BufferProfile = _bufferProfile.value,
        transportMode: TransportMode = _transportMode.value,
        skipSilence: Boolean = _skipSilence.value,
        engineOptions: EngineOptions = EngineOptions(),
    ) {
        val urlChanged = url != lastUrl
        val gen = ++streamGeneration
        lastUrl = url
        lastHeaders = headers
        originalSubtitles = subtitles
        activeSubtitles = subtitles
        lastPreferredAudio = preferredAudioLanguage
        lastSecondaryAudio = secondaryAudioLanguage
        lastPreferredSub = preferredSubtitleLanguage
        lastSecondarySub = engineOptions.subtitleSecondaryLanguage
        lastSubUseForced = engineOptions.subtitleUseForced
        lastSubPreferredOnly = engineOptions.subtitlePreferredOnly
        stripSdhEnabled = engineOptions.subtitleStripSdh
        tunneledPlaybackEnabled = engineOptions.tunneledPlayback
        audioPassthroughEnabled = engineOptions.audioPassthrough
        dv7ToHevcFallbackEnabled = engineOptions.dv7ToHevcFallback
        autoSwitchEngineOnErrorEnabled = engineOptions.autoSwitchEngineOnError
        audioDownmixEnabled = engineOptions.audioDownmixEnabled
        audioDownmixChannels = engineOptions.audioDownmixChannels
        audioDownmixMaintainVolume = engineOptions.audioDownmixMaintainVolume
        vodDiskCacheEnabled = engineOptions.vodDiskCacheEnabled
        vodDiskCacheAutoSize = engineOptions.vodDiskCacheAutoSize
        vodDiskCacheSizeMb = engineOptions.vodDiskCacheSizeMb
        animeUpscaleEnabled = engineOptions.animeUpscaleEnabled
        animeLineSharpenEnabled = engineOptions.animeLineSharpenEnabled
        audioDelayUs = engineOptions.audioDelayMs.coerceIn(-5_000L, 5_000L) * 1_000L
        tempSubtitlesActive = false
        savedSubDisabledBeforeTemp = false
        pendingForcedSubAutoSelect = preferredSubtitleLanguage.isBlank() &&
            engineOptions.subtitleSecondaryLanguage.isBlank() &&
            engineOptions.subtitleUseForced
        if (pendingForcedSubAutoSelect) {
            hasPendingTrackRestore = true
        }
        currentQualityId = "auto"
        currentSpeed = initialSpeed.coerceIn(0.25f, 3.0f)
        triedSoftwareFallbackForStream = false
        triedHardwareFallbackForStream = false
        triedManifestSniffForStream = false
        triedNonChunklessHlsForStream = false
        triedTolerantExtractorsForStream = false
        useTolerantExtractors = false
        triedFfmpegDemuxerForStream = false
        useFfmpegDemuxer = false
        useChunklessHls = true
        triedWithoutExternalSubsForStream = false
        skipExternalSubsForStream = false
        mimeOverride = null
        ioRecoveryAttempts = 0
        if (urlChanged) {
            totalRecoveriesThisStream = 0
            useFallbackHttp = transportMode == TransportMode.ANDROID_HTTP
        } else {
            when (transportMode) {
                TransportMode.OKHTTP_H1 -> useFallbackHttp = false
                TransportMode.ANDROID_HTTP -> useFallbackHttp = true
                TransportMode.AUTO -> Unit
            }
        }
        _decoderMode.value = decoderMode
        _seekPrecision.value = seekPrecision
        _bufferProfile.value = bufferProfile
        _transportMode.value = transportMode
        _skipSilence.value = skipSilence
        _selectedSpeed.value = currentSpeed
        _errorMessage.value = null
        _endedNaturally.value = false
        _isBuffering.value = true
        _firstFrameRendered.value = false
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()

        lastRxBytes = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
        lastSampleElapsedMs = SystemClock.elapsedRealtime()
        smoothedSpeedMbps = 0f
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""
        if (urlChanged) {
            pendingAudioRestore = null
            pendingSubRestore = null
            // Preserve forced-subtitle auto-selection flag on newly opened URLs.
            hasPendingTrackRestore = pendingForcedSubAutoSelect
        }

        val needsRebuild = exoPlayer == null ||
            builtForMode != decoderMode ||
            builtForBufferProfile != bufferProfile ||
            builtWithFallbackHttp != useFallbackHttp ||
            builtWithFfmpegDemuxer != useFfmpegDemuxer ||
            builtEngineConfigKey != engineConfigKey()

        val existingPlayer = exoPlayer
        val player = if (needsRebuild || existingPlayer == null) createPlayerInternal(decoderMode) else existingPlayer
        player.setSeekParameters(toMedia3SeekParameters(seekPrecision))
        player.skipSilenceEnabled = skipSilence
        applyLanguagePreferences(trackSelector)

        val startPos = if (startPositionMs > 0L) startPositionMs else C.TIME_UNSET
        // Fast-path pre-probe relay URLs (e.g. Vidy `/vh/<b64>/p.m3u8` serving DASH `<MPD>`,
        // Phoenix/Nexa `/t/<tok>`, or extensionless `/proxy/hls/<id>`) so playback starts with
        // the exact real MIME on attempt #1 without a parser error flash or timeout.
        if (StreamPlaybackPolicy.looksLikeManifestRelayUrl(url)) {
            probeExecutor.execute {
                if (gen != streamGeneration) return@execute
                val sniffed = sniffRemoteManifestMime(url, headers, timeoutSec = 10L)
                mainHandler.post {
                    if (gen != streamGeneration || exoPlayer !== player || lastUrl != url) return@post
                    if (sniffed != null) {
                        mimeOverride = sniffed
                        triedManifestSniffForStream = true
                    }
                    prepareWithCurrentSource(player, startPos, playWhenReady = true)
                }
            }
        } else {
            prepareWithCurrentSource(player, startPos, playWhenReady = true)
        }
    }

    fun addExternalSubtitleAtRuntime(sub: ExternalSubtitleInput) {
        val player = exoPlayer ?: return
        if (lastUrl.isBlank()) return
        val cleanUrl = sub.url.trim()
        if (!CatalogOrganizer.isHttpUrl(cleanUrl) && !cleanUrl.startsWith("file://", ignoreCase = true)) return
        val normalized = sub.copy(url = cleanUrl)
        val pos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        originalSubtitles = (originalSubtitles + normalized).distinctBy { it.url }
        activeSubtitles = (activeSubtitles + normalized).distinctBy { it.url }
        prepareWithCurrentSource(player, pos, wasPlaying)
    }

    suspend fun applyExternalSubtitleOffset(offsetMs: Long): Int = withContext(Dispatchers.IO) {
        val gen = streamGeneration
        val snapshotUrl = lastUrl
        val headersSnap = lastHeaders
        if (snapshotUrl.isBlank() || originalSubtitles.isEmpty()) return@withContext 0
        val countToApply: Int
        if (offsetMs == 0L) {
            activeSubtitles = originalSubtitles
            countToApply = originalSubtitles.size
        } else {
            val cacheDir = File(context.cacheDir, "mythos_subs").apply { mkdirs() }
            // Prune shifted subtitle cache files older than 12 hours to avoid disk growth
            val cutoffMs = System.currentTimeMillis() - 12L * 3_600_000L
            cacheDir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoffMs) runCatching { f.delete() }
            }
            val urlHash = snapshotUrl.hashCode().toUInt().toString(16)
            val updated = mutableListOf<ExternalSubtitleInput>()
            var shiftedCount = 0
            for ((idx, sub) in originalSubtitles.withIndex()) {
                val lowerUrl = sub.url.substringBefore('?').lowercase()
                if (!CatalogOrganizer.isHttpUrl(sub.url) || lowerUrl.endsWith(".ass") || lowerUrl.endsWith(".ssa")) {
                    updated += sub
                    continue
                }
                val result = runCatching {
                    val reqBuilder = Request.Builder().url(sub.url)
                    if (StreamPlaybackPolicy.shouldUseVideoHeadersForSubtitle(snapshotUrl, sub.url)) {
                        val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headersSnap)
                        sanitized.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                        reqBuilder.header("User-Agent", userAgentForHost(sub.url, sanitized))
                    } else {
                        reqBuilder.header("User-Agent", StreamPlaybackPolicy.BROWSER_USER_AGENT)
                    }
                    val subClient = streamingOkHttpClient.newBuilder()
                        .connectTimeout(5, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS)
                        .callTimeout(10, TimeUnit.SECONDS)
                        .build()
                    val body = subClient.newCall(reqBuilder.build()).execute().use { r ->
                        if (!r.isSuccessful) error("HTTP ${r.code}")
                        val respBody = r.body ?: return@use ""
                        val maxBytes = 8 * 1024 * 1024
                        respBody.byteStream().use { input ->
                            val outBuf = java.io.ByteArrayOutputStream()
                            val chunk = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = input.read(chunk)
                                if (read == -1) break
                                total += read
                                if (total > maxBytes) error("Subtitle file exceeds 8 MiB limit")
                                outBuf.write(chunk, 0, read)
                            }
                            outBuf.toString(Charsets.UTF_8.name())
                        }
                    }
                    val shifted = SubtitleOffsetHelper.shiftSubtitleText(body, offsetMs)
                    val isVttContent = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("WEBVTT", ignoreCase = true)
                    val ext = if (isVttContent || sub.url.contains(".vtt", true)) "vtt" else "srt"
                    val out = File(cacheDir, "sub_${urlHash}_${idx}_${offsetMs}.$ext")
                    out.writeText(shifted)
                    shiftedCount++
                    sub.copy(url = Uri.fromFile(out).toString())
                }.getOrElse { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    sub
                }
                updated += result
            }
            if (shiftedCount == 0) return@withContext 0
            if (gen != streamGeneration) return@withContext 0
            activeSubtitles = updated
            countToApply = shiftedCount
        }
        withContext(Dispatchers.Main) {
            val player = exoPlayer ?: return@withContext
            if (gen != streamGeneration || lastUrl != snapshotUrl || lastUrl.isBlank()) return@withContext
            val pos = currentResumePosition(player)
            val wasPlaying = player.playWhenReady
            prepareWithCurrentSource(player, pos, wasPlaying)
        }
        countToApply
    }

    private fun buildMediaItem(url: String, subtitles: List<ExternalSubtitleInput>): MediaItem {
        val (item, mime) = PlayerMediaSourcePipeline.buildMediaItem(url, mimeOverride, subtitles)
        lastContainerMime = mime
        return item
    }

    fun retry() {
        if (lastUrl.isBlank()) return
        val pos = if (exoPlayer?.isCurrentMediaItemLive == true) 0L else exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        loadStream(
            url = lastUrl,
            startPositionMs = pos,
            headers = lastHeaders,
            subtitles = originalSubtitles,
            initialSpeed = currentSpeed,
            preferredAudioLanguage = lastPreferredAudio,
            secondaryAudioLanguage = lastSecondaryAudio,
            preferredSubtitleLanguage = lastPreferredSub,
            decoderMode = _decoderMode.value,
            seekPrecision = _seekPrecision.value,
            bufferProfile = _bufferProfile.value,
            transportMode = _transportMode.value,
            skipSilence = _skipSilence.value,
            engineOptions = EngineOptions(
                tunneledPlayback = tunneledPlaybackEnabled,
                audioPassthrough = audioPassthroughEnabled,
                dv7ToHevcFallback = dv7ToHevcFallbackEnabled,
                autoSwitchEngineOnError = autoSwitchEngineOnErrorEnabled,
                audioDownmixEnabled = audioDownmixEnabled,
                audioDownmixChannels = audioDownmixChannels,
                audioDownmixMaintainVolume = audioDownmixMaintainVolume,
                subtitleStripSdh = stripSdhEnabled,
                subtitleSecondaryLanguage = lastSecondarySub,
                subtitleUseForced = lastSubUseForced,
                subtitlePreferredOnly = lastSubPreferredOnly,
                vodDiskCacheEnabled = vodDiskCacheEnabled,
                vodDiskCacheAutoSize = vodDiskCacheAutoSize,
                vodDiskCacheSizeMb = vodDiskCacheSizeMb,
                audioDelayMs = audioDelayUs / 1_000L,
                animeUpscaleEnabled = animeUpscaleEnabled,
                animeLineSharpenEnabled = animeLineSharpenEnabled,
            ),
        )
    }

    fun selectQuality(option: QualityOption) {
        val player = exoPlayer ?: return
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        builder.clearVideoSizeConstraints()

        if (option.isAuto) {
            currentQualityId = "auto"
        } else {
            val videoGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
            val targetGroup = videoGroups.getOrNull(option.groupIndex)
            if (targetGroup != null && option.trackIndex in 0 until targetGroup.length) {
                builder.setOverrideForType(TrackSelectionOverride(targetGroup.mediaTrackGroup, option.trackIndex))
                currentQualityId = option.id
            } else if (option.heightPx > 0) {
                builder.setMaxVideoSize(Int.MAX_VALUE, option.heightPx)
                currentQualityId = option.id
            }
        }
        trackSelector.setParameters(builder)
        _availableQualities.value = _availableQualities.value.map { it.copy(isSelected = it.id == currentQualityId) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        val audioGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val group = audioGroups.getOrNull(option.groupIndex)
        if (group != null && option.trackIndex in 0 until group.length) {
            builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        trackSelector.setParameters(builder)
        _audioTracks.value = _audioTracks.value.map { it.copy(isSelected = it.id == option.id) }
    }

    fun selectSubtitleTrack(option: TrackOption) {
        val player = exoPlayer ?: return
        pendingForcedSubAutoSelect = false
        hasPendingTrackRestore = pendingAudioRestore != null || pendingSubRestore != null
        val builder = trackSelector.buildUponParameters()
        builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option.isOff) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            val group = textGroups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        trackSelector.setParameters(builder)
        _subtitleTracks.value = _subtitleTracks.value.map { it.copy(isSelected = it.id == option.id) }
    }

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 3.0f)
        _selectedSpeed.value = currentSpeed
        exoPlayer?.playbackParameters = PlaybackParameters(currentSpeed, 1.0f)
    }

    /**
     * Applies a temporary playback speed boost (e.g. hold-for-2x) without mutating
     * the user's selected playback speed preference or StateFlow. Pass null to restore.
     */
    fun setTemporaryBoostSpeed(boostSpeed: Float?) {
        val target = (boostSpeed ?: currentSpeed).coerceIn(0.25f, 3.0f)
        exoPlayer?.playbackParameters = PlaybackParameters(target, 1.0f)
    }

    fun setNightMode(level: NightModeLevel) {
        lastNightMode = level
        exoPlayer?.let { dsp.attachToSession(it.audioSessionId) }
        dsp.applyNightMode(level)
    }

    fun setVolumeBoost(percent: Int) {
        lastVolumeBoost = percent.coerceIn(100, 200)
        exoPlayer?.let { dsp.attachToSession(it.audioSessionId) }
        dsp.applyVolumeBoost(lastVolumeBoost)
    }

    fun shouldMarkWatched(
        positionMs: Long,
        durationMs: Long,
        thresholdPercent: Int,
        endedNaturally: Boolean,
        privateViewing: Boolean,
    ): Boolean {
        if (privateViewing) return false
        if (endedNaturally) return true
        if (durationMs <= 0L) return false
        val pct = (positionMs.toFloat() / durationMs.toFloat()) * 100f
        return pct >= thresholdPercent.coerceIn(80, 99)
    }

    fun refreshPlaybackInfo() {
        val player = exoPlayer ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (player.isPlaying || player.isLoading) {
            val dtSec = ((nowElapsed - lastSampleElapsedMs) / 1000f).coerceAtLeast(0.1f)
            if (dtSec >= 0.4f) {
                val nowRx = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
                if (nowRx >= lastRxBytes) {
                    val instantMbps = ((nowRx - lastRxBytes) * 8f) / (dtSec * 1_000_000f)
                    smoothedSpeedMbps = smoothedSpeedMbps * 0.6f + instantMbps * 0.4f
                }
                lastRxBytes = nowRx
                lastSampleElapsedMs = nowElapsed
            }
        } else {
            smoothedSpeedMbps = 0f
            lastSampleElapsedMs = nowElapsed
        }

        val vFormat = player.videoFormat
        val aFormat = player.audioFormat
        val counters = player.videoDecoderCounters
        val dropped = counters?.droppedBufferCount ?: 0
        val bufferedSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000f
        val bitrateKbps = (((vFormat?.bitrate ?: 0).coerceAtLeast(0)) + ((aFormat?.bitrate ?: 0).coerceAtLeast(0))) / 1000
        val transfer = vFormat?.colorInfo?.colorTransfer ?: C.INDEX_UNSET
        val dynRange = StreamPlaybackPolicy.classifyDynamicRange(
            codecs = vFormat?.codecs,
            isPqTransfer = transfer == C.COLOR_TRANSFER_ST2084,
            isHlgTransfer = transfer == C.COLOR_TRANSFER_HLG,
        )
        val snapshot = PlaybackInfoSnapshot(
            videoCodec = vFormat?.sampleMimeType ?: "—",
            audioCodec = aFormat?.sampleMimeType ?: "—",
            resolution = if (vFormat != null && vFormat.width > 0) "${vFormat.width}×${vFormat.height}" else "—",
            fps = vFormat?.frameRate?.takeIf { it > 0f } ?: 0f,
            bitrateKbps = bitrateKbps,
            droppedFrames = dropped,
            downloadSpeedMbps = smoothedSpeedMbps.coerceAtLeast(0f),
            bufferAheadSec = bufferedSec,
            isHardwareDecoded = StreamPlaybackPolicy.isHardwareDecoderName(activeVideoDecoderName),
            videoDecoderName = activeVideoDecoderName.ifBlank { "—" },
            audioDecoderName = activeAudioDecoderName.ifBlank { "—" },
            ffmpegVersion = ffmpegVersion,
            transportEngine = activeTransportLabel(),
            recoveryCount = totalRecoveriesThisStream,
            seekPrecision = _seekPrecision.value.shortLabel,
            bufferProfile = _bufferProfile.value.shortLabel,
            backBufferSec = _bufferProfile.value.backBufferMs / 1000f,
            skipSilence = _skipSilence.value,
            containerMime = lastContainerMime ?: "auto",
            widthPx = vFormat?.width?.coerceAtLeast(0) ?: 0,
            heightPx = vFormat?.height?.coerceAtLeast(0) ?: 0,
            audioChannels = aFormat?.channelCount?.coerceAtLeast(0) ?: 0,
            audioLanguage = aFormat?.language.orEmpty(),
            dynamicRange = dynRange,
        )
        if (snapshot != _playbackInfo.value) {
            _playbackInfo.value = snapshot
        }
    }

    private fun refreshTracks(tracks: Tracks) {
        val videoGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        val qList = mutableListOf(
            QualityOption(
                id = "auto",
                label = "Auto (Adaptive)",
                subLabel = "Best for current network",
                isAuto = true,
                isSelected = currentQualityId == "auto",
            ),
        )
        videoGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val supported = group.isTrackSupported(tIdx)
                val kbps = if (f.bitrate > 0) f.bitrate / 1000 else 0
                val fpsLabel = if (f.frameRate > 0f) " · ${f.frameRate.toInt()}fps" else ""
                val codecShort = f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
                val heightLabel = if (f.height > 0) "${f.height}p" else "Video ${tIdx + 1}"
                val id = "v_${gIdx}_${tIdx}"
                qList += QualityOption(
                    id = id,
                    label = heightLabel + if (kbps > 0) " · ${String.format(Locale.US, "%.1f", kbps / 1000f)} Mbps" else "",
                    subLabel = buildString {
                        if (f.width > 0 && f.height > 0) append("${f.width}×${f.height}")
                        if (codecShort.isNotBlank()) append(" · $codecShort")
                        append(fpsLabel)
                        if (!supported) append(" · Unsupported")
                    }.trimStart(' ', '·'),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    widthPx = f.width,
                    heightPx = f.height,
                    bitrateKbps = kbps,
                    isSupported = supported,
                    isSelected = currentQualityId == id,
                )
            }
        }
        _availableQualities.value = qList.sortedWith(
            compareByDescending<QualityOption> { it.isAuto }
                .thenByDescending { it.heightPx }
                .thenByDescending { it.bitrateKbps },
        )

        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val aList = mutableListOf<TrackOption>()
        audioGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val lang = f.language?.uppercase()?.ifBlank { null } ?: "Track ${aList.size + 1}"
                val ch = if (f.channelCount > 0) "${f.channelCount}ch" else ""
                val codec = f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
                aList += TrackOption(
                    id = "a_${gIdx}_${tIdx}",
                    label = f.label ?: lang,
                    subLabel = listOf(lang, ch, codec).filter { it.isNotBlank() }.joinToString(" · "),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    isSelected = group.isTrackSelected(tIdx),
                    isSupported = group.isTrackSupported(tIdx),
                )
            }
        }
        _audioTracks.value = aList

        val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val anyTextSelected = textGroups.any { it.isSelected }
        val sList = mutableListOf(
            TrackOption(
                id = "sub_off",
                label = "Off",
                subLabel = "Disable subtitles",
                isOff = true,
                isSelected = !anyTextSelected,
            ),
        )
        textGroups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val f = group.getTrackFormat(tIdx)
                val lang = f.language?.uppercase().orEmpty()
                val isForced = (f.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
                val isSdh = (f.roleFlags and C.ROLE_FLAG_SUBTITLE) != 0 &&
                    (f.label?.contains("SDH", ignoreCase = true) == true || f.label?.contains("CC", ignoreCase = true) == true)
                sList += TrackOption(
                    id = "s_${gIdx}_${tIdx}",
                    label = f.label ?: lang.ifBlank { "Subtitle ${sList.size}" },
                    subLabel = listOfNotNull(
                        lang.ifBlank { null },
                        if (isForced) "FORCED" else null,
                        if (isSdh) "SDH" else null,
                        f.sampleMimeType?.substringAfter("/")?.uppercase()?.ifBlank { null },
                    ).joinToString(" · "),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    isSelected = group.isTrackSelected(tIdx),
                    isSupported = group.isTrackSupported(tIdx),
                )
            }
        }
        _subtitleTracks.value = sList
    }

    /**
     * Starts [MythosMediaSessionService] once real playback is running. That service is what puts
     * a media notification on screen and routes lock-screen / Bluetooth transport events; without
     * a running session the player had no controls at all outside the app window.
     *
     * Only called while `isPlaying` is true, so Android never waits on a foreground service that
     * has no notification to show yet.
     */
    fun startMediaSessionService() {
        if (mediaSessionRequested) return
        if (exoPlayer?.isPlaying != true) return
        mediaSessionRequested = true
        runCatching {
            context.startForegroundService(Intent(context, MythosMediaSessionService::class.java))
        }.onFailure {
            // API 31+ refuses a foreground-service start from the background. Let the next playback
            // start try again instead of latching the flag on a request that never happened.
            mediaSessionRequested = false
        }
    }

    /** Tears the session down when the player screen goes away. */
    fun stopMediaSessionService() {
        if (!mediaSessionRequested) return
        mediaSessionRequested = false
        runCatching { context.stopService(Intent(context, MythosMediaSessionService::class.java)) }
    }

    fun stopPlayback() {
        streamGeneration++
        cancelPendingCallbacks()
        dsp.release()
        exoPlayer?.apply {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
        currentQualityId = "auto"
        lastUrl = ""
        lastHeaders = emptyMap()
        originalSubtitles = emptyList()
        activeSubtitles = emptyList()
        triedSoftwareFallbackForStream = false
        triedHardwareFallbackForStream = false
        triedManifestSniffForStream = false
        triedNonChunklessHlsForStream = false
        triedTolerantExtractorsForStream = false
        useTolerantExtractors = false
        triedFfmpegDemuxerForStream = false
        useFfmpegDemuxer = false
        builtWithTolerantExtractors = false
        builtWithFfmpegDemuxer = false
        useChunklessHls = true
        triedWithoutExternalSubsForStream = false
        skipExternalSubsForStream = false
        mimeOverride = null
        ioRecoveryAttempts = 0
        totalRecoveriesThisStream = 0
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""
        lastContainerMime = null
        smoothedSpeedMbps = 0f
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()
        _playbackInfo.value = PlaybackInfoSnapshot(ffmpegVersion = ffmpegVersion)
        _errorMessage.value = null
        _endedNaturally.value = false
        _isBuffering.value = false
        _firstFrameRendered.value = false
    }

    fun release() {
        stopPlayback()
        exoPlayer?.release()
        exoPlayer = null
        _playerFlow.value = null
        releaseVodCache()
    }
}
