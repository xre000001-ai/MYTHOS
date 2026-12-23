package app.mythos.core.player

import android.app.ActivityManager
import android.content.Context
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
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleExtractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DownmixChannels
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.TransportMode
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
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
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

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
 * Production Media3 1.11.1 + NextLib 0.19.0 (FFmpeg + dav1d + libass) ExoPlayer controller:
 * - Bundled software video decoders: H.264/Hi10P, HEVC/Main10, VP8, VP9, AV1 (dav1d w/ frame threading)
 * - Bundled software audio decoders: AC-3, E-AC-3/JOC, DTS/DTS-HD, TrueHD (with reset fix),
 *   FLAC, ALAC, Opus, Vorbis, AMR-NB/WB, MP3, AAC, PCM u-law/A-law
 * - Bundled native subtitle decoders: ASS/SSA (libass), PGS, VobSub, DVB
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
    private val dsp = AudioDspEngine()
    val syncCalculator = SubtitleSyncCalculator()

    val ffmpegAvailable: Boolean = runCatching { FfmpegLibrary.isAvailable() }.getOrDefault(false)
    val ffmpegVersion: String = runCatching {
        if (ffmpegAvailable) FfmpegLibrary.getVersion().orEmpty() else ""
    }.getOrDefault("")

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
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .build()

    // Matches Nuvio PlayerPlaybackNetworking:
    // - 15s/25s/15s timeouts (65s read for loopback proxies).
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

    // Streaming-tuned OkHttpClient (shares DynamicDohResolver & TLS):
    // - cache(null) prevents poisoning the 50MB API disk cache with 200 OK .m3u8 / segment / png2webp bodies.
    // - HTTP/1.1 default avoids RST_STREAM seek drops on legacy Debrid/IPTV hosts, while streamingNetworkInterceptor
    //   transparently retries HTTPS 403/426 over HTTP/2 via streamingHttp2Client.
    private val streamingOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .cache(null)
        .protocols(listOf(Protocol.HTTP_1_1))
        .addInterceptor(streamingNetworkInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .build()

    private val subtitleParserFactory = DefaultSubtitleParserFactory()

    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTextTrackTranscodingEnabled(true)
        .setSubtitleParserFactory(subtitleParserFactory)
        .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
        .setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
        )

    private val hlsExtractorFactory = DefaultHlsExtractorFactory(
        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
            DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
        /* exposeCea608WhenMissingDeclarations = */ true,
    ).setSubtitleParserFactory(subtitleParserFactory)
        .experimentalParseSubtitlesDuringExtraction(true)

    private val loadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy(4) {
        override fun getFallbackSelectionFor(
            fallbackOptions: LoadErrorHandlingPolicy.FallbackOptions,
            loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
        ): LoadErrorHandlingPolicy.FallbackSelection? {
            val responseCode = findCause<HttpDataSource.InvalidResponseCodeException>(loadErrorInfo.exception)?.responseCode
            // Nuvio parity: a media-segment 404 belongs to the selected HLS rendition — exclude it first
            // so playback seamlessly switches to another compatible track instead of dying.
            if (
                responseCode == 404 &&
                loadErrorInfo.mediaLoadData.dataType == C.DATA_TYPE_MEDIA &&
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
            if (ex is FileNotFoundException || ex is ParserException) return C.TIME_UNSET
            if (PngTsChunkStream.isUnrecoverableImageSegmentError(ex.message) ||
                PngTsChunkStream.isUnrecoverableImageSegmentError(ex.cause?.message)
            ) {
                return C.TIME_UNSET
            }
            if (ex is HttpDataSource.InvalidResponseCodeException &&
                !StreamPlaybackPolicy.shouldRetryHttpStatus(ex.responseCode)
            ) {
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
    private var triedSoftwareFallbackForStream: Boolean = false
    private var triedManifestSniffForStream: Boolean = false
    private var triedNonChunklessHlsForStream: Boolean = false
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

    private fun activeTransportLabel(): String =
        if (builtWithFallbackHttp) "Android HTTP" else "OkHttp H1"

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

    private fun engineConfigKey(): String =
        "$tunneledPlaybackEnabled|$audioPassthroughEnabled|$dv7ToHevcFallbackEnabled|$audioDownmixEnabled|$audioDownmixChannels|$audioDownmixMaintainVolume|$vodDiskCacheEnabled|$vodDiskCacheAutoSize|$vodDiskCacheSizeMb|$animeUpscaleEnabled|$animeLineSharpenEnabled"

    private fun buildActiveVideoEffects(mode: DecoderMode): List<androidx.media3.common.Effect> =
        if (mode != DecoderMode.SOFTWARE && (animeUpscaleEnabled || animeLineSharpenEnabled)) {
            listOf(
                AnimeShaderEffect(
                    upscaleEnabled = animeUpscaleEnabled,
                    lineSharpenEnabled = animeLineSharpenEnabled,
                ),
            )
        } else {
            emptyList()
        }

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

    private fun isCacheableVodUrl(url: String): Boolean {
        val clean = url.trim().lowercase(Locale.ROOT)
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return false
        if (StreamPlaybackPolicy.looksLikeManifestRelayUrl(url)) return false
        val path = clean.substringBefore('#').substringBefore('?')
        if (path.endsWith(".m3u8") || path.endsWith(".mpd") || path.endsWith(".ism") || path.endsWith(".isml")) return false
        val mime = mimeOverride ?: StreamPlaybackPolicy.guessContainerMimeType(url)
        return mime != "application/x-mpegURL" && mime != "application/dash+xml" && mime != "application/vnd.ms-sstr+xml"
    }

    private fun buildDownmixProcessor(): ChannelMixingAudioProcessor? {
        if (!audioDownmixEnabled) return null
        return runCatching {
            val proc = ChannelMixingAudioProcessor()
            val outCh = if (audioDownmixChannels == DownmixChannels.SURROUND_5_1) 6 else 2
            val inTargets = if (outCh == 2) listOf(1, 4, 6, 8) else listOf(8)
            for (inCh in inTargets) {
                val matrix = runCatching {
                    if (audioDownmixMaintainVolume) {
                        ChannelMixingMatrix.createForConstantPower(inCh, outCh)
                    } else {
                        ChannelMixingMatrix.createForConstantGain(inCh, outCh)
                    }
                }.getOrNull()
                if (matrix != null) proc.putChannelMixingMatrix(matrix)
            }
            proc
        }.getOrNull()
    }

    private fun buildDvSafeCodecSelector(): MediaCodecSelector {
        if (!dv7ToHevcFallbackEnabled) return MediaCodecSelector.DEFAULT
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val primary = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            if (primary.isNotEmpty() || !mimeType.equals("video/dolby-vision", ignoreCase = true)) {
                primary
            } else {
                // Fall back to hardware/software HEVC HDR10 base-layer decoder when DV7 isn't advertised.
                MediaCodecUtil.getDecoderInfos("video/hevc", requiresSecureDecoder, requiresTunnelingDecoder)
            }
        }
    }

    private fun buildRenderersFactory(mode: DecoderMode): DefaultRenderersFactory {
        val extMode = when (mode) {
            DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.SOFTWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderMode.HARDWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }
        val codecSelector = buildDvSafeCodecSelector()
        val sdhCheck: () -> Boolean = { stripSdhEnabled }
        val factory: DefaultRenderersFactory = if (ffmpegAvailable && mode != DecoderMode.HARDWARE) {
            object : NextRenderersFactory(context) {
                override fun createRenderers(
                    eventHandler: Handler,
                    videoRendererEventListener: VideoRendererEventListener,
                    audioRendererEventListener: AudioRendererEventListener,
                    textRendererOutput: TextOutput,
                    metadataRendererOutput: MetadataOutput,
                ): Array<Renderer> = super.createRenderers(
                    eventHandler,
                    videoRendererEventListener,
                    audioRendererEventListener,
                    SdhFilteringTextOutput(textRendererOutput, sdhCheck),
                    metadataRendererOutput,
                )

                override fun buildAudioSink(
                    ctx: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink {
                    val builder = DefaultAudioSink.Builder(ctx)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    if (audioPassthroughEnabled) {
                        runCatching { builder.setAudioCapabilities(AudioCapabilities.getCapabilities(ctx)) }
                    }
                    buildDownmixProcessor()?.let { proc ->
                        builder.setAudioProcessors(arrayOf(proc))
                    }
                    return builder.build()
                }
            }
        } else {
            object : DefaultRenderersFactory(context) {
                override fun createRenderers(
                    eventHandler: Handler,
                    videoRendererEventListener: VideoRendererEventListener,
                    audioRendererEventListener: AudioRendererEventListener,
                    textRendererOutput: TextOutput,
                    metadataRendererOutput: MetadataOutput,
                ): Array<Renderer> = super.createRenderers(
                    eventHandler,
                    videoRendererEventListener,
                    audioRendererEventListener,
                    SdhFilteringTextOutput(textRendererOutput, sdhCheck),
                    metadataRendererOutput,
                )

                override fun buildAudioSink(
                    ctx: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink {
                    val builder = DefaultAudioSink.Builder(ctx)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    if (audioPassthroughEnabled) {
                        runCatching { builder.setAudioCapabilities(AudioCapabilities.getCapabilities(ctx)) }
                    }
                    buildDownmixProcessor()?.let { proc ->
                        builder.setAudioProcessors(arrayOf(proc))
                    }
                    return builder.build()
                }
            }
        }
        return factory
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(codecSelector)
            .setExtensionRendererMode(extMode)
    }

    private fun buildDataSourceFactory(
        useFallback: Boolean,
        headers: Map<String, String>,
        allowCache: Boolean = true,
    ): DataSource.Factory {
        val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headers)
        val effectiveUa = userAgentForHost(lastUrl, sanitized)
        val httpFactory: HttpDataSource.Factory = if (useFallback) {
            val host = runCatching { lastUrl.toUri().host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
            val readTimeoutMs = if (StreamPlaybackPolicy.isLoopbackHost(host)) 65_000 else 25_000
            DefaultHttpDataSource.Factory()
                .setUserAgent(effectiveUa)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(readTimeoutMs)
                .setAllowCrossProtocolRedirects(true)
                .setKeepPostFor302Redirects(true)
                .setDefaultRequestProperties(sanitized.headers)
        } else {
            OkHttpDataSource.Factory(streamingOkHttpClient)
                .setUserAgent(effectiveUa)
                .setDefaultRequestProperties(sanitized.headers)
        }
        val baseFactory: DataSource.Factory = DefaultDataSource.Factory(context, httpFactory)
        val cache = if (allowCache && vodDiskCacheEnabled && isCacheableVodUrl(lastUrl)) obtainVodCache() else null
        return if (cache != null) {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(baseFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        } else {
            baseFactory
        }
    }

    private fun buildMediaSourceFactory(useFallback: Boolean, headers: Map<String, String>): DefaultMediaSourceFactory {
        val finalFactory = buildDataSourceFactory(useFallback, headers)
        return DefaultMediaSourceFactory(finalFactory, extractorsFactory)
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
    }

    private fun buildMediaSource(
        mediaItem: MediaItem,
        useFallback: Boolean,
        headers: Map<String, String>,
    ): MediaSource {
        val local = mediaItem.localConfiguration
        val isHls = local?.mimeType.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true)
        if (!isHls || local == null) {
            return buildMediaSourceFactory(useFallback, headers).createMediaSource(mediaItem)
        }
        val rawDataSourceFactory = buildDataSourceFactory(useFallback, headers, allowCache = false)
        val hlsDataSourceFactory = PngTsUnwrapDataSource.Factory(rawDataSourceFactory)
        val hlsMediaItem = if (local.subtitleConfigurations.isEmpty()) {
            mediaItem
        } else {
            mediaItem.buildUpon().setSubtitleConfigurations(emptyList()).build()
        }
        val hlsSource = HlsMediaSource.Factory(hlsDataSourceFactory)
            .setAllowChunklessPreparation(useChunklessHls)
            .setExtractorFactory(hlsExtractorFactory)
            .setSubtitleParserFactory(subtitleParserFactory)
            .experimentalParseSubtitlesDuringExtraction(true)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            .setTimestampAdjusterInitializationTimeoutMs(5_000L)
            .createMediaSource(hlsMediaItem)
        if (local.subtitleConfigurations.isEmpty()) return hlsSource
        // Media3 1.11+ disables legacy TextRenderer decoding by default: SingleSampleMediaSource emits raw
        // text/vtt samples and crashes with IllegalStateException ("expected application/x-media3-cues").
        // Transcode sidecar subtitles via SubtitleExtractor inside ProgressiveMediaSource, matching DefaultMediaSourceFactory.
        val subSources = ArrayList<MediaSource>(local.subtitleConfigurations.size)
        for (subCfg in local.subtitleConfigurations) {
            val resolvedMime = subCfg.mimeType?.takeIf { it.isNotBlank() } ?: inferSubtitleMime(subCfg.uri)
            val format = Format.Builder()
                .setSampleMimeType(resolvedMime)
                .setLanguage(subCfg.language)
                .setSelectionFlags(subCfg.selectionFlags)
                .setRoleFlags(subCfg.roleFlags)
                .setLabel(subCfg.label)
                .setId(subCfg.id)
                .build()
            if (!subtitleParserFactory.supportsFormat(format)) continue
            val subExtractorFactory = ExtractorsFactory {
                arrayOf(
                    SubtitleExtractor(
                        subtitleParserFactory.create(format),
                        format,
                    ),
                )
            }
            val subMediaItem = MediaItem.Builder()
                .setUri(subCfg.uri)
                .build()
            subSources += ProgressiveMediaSource.Factory(rawDataSourceFactory, subExtractorFactory)
                .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                .createMediaSource(subMediaItem)
        }
        if (subSources.isEmpty()) return hlsSource
        return MergingMediaSource(hlsSource, *subSources.toTypedArray())
    }

    private fun inferSubtitleMime(uri: Uri): String? {
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        return when {
            path.endsWith(".vtt") || path.endsWith(".webvtt") -> MimeTypes.TEXT_VTT
            path.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            path.endsWith(".ass") || path.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            path.endsWith(".ttml") || path.endsWith(".xml") || path.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML
            path.endsWith(".tx3g") -> MimeTypes.APPLICATION_TX3G
            else -> null
        }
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
        val deepCauseMsg = listOfNotNull(error.cause?.message, error.cause?.cause?.message)
            .joinToString(" | ")
            .ifBlank { null }
        if (PngTsChunkStream.isUnrecoverableImageSegmentError(deepCauseMsg)) {
            return "Upstream CDN error: video segment was replaced with an image (png2webp) — no video data. Try another source."
        }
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
        if (audioPassthroughEnabled) {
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

    private fun cancelPendingCallbacks() {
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
            builtWithFallbackHttp == useFallbackHttp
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
        builtEngineConfigKey = engineConfigKey()
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""

        // Fresh TrackSelector + cinema-grade ABR per ExoPlayer:
        // - Starts at 24 Mbps estimate on Wi-Fi/Ethernet (8 Mbps cellular) so streams never start blurry
        // - Climbs to highest resolution in 2.5s and resists premature downshifts during brief TCP blips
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
        val initialEstimateBps = if (isUnmeteredFastNet) 24_000_000L else 8_000_000L
        val bandwidthMeter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateEstimate(initialEstimateBps)
            .build()
        val adaptiveFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 2_500,
            /* maxDurationForQualityDecreaseMs = */ 20_000,
            /* minDurationToRetainAfterDiscardMs = */ 20_000,
            /* bandwidthFraction = */ 0.85f,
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
                .setWakeMode(C.WAKE_MODE_NETWORK)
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
                .setWakeMode(C.WAKE_MODE_NETWORK)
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
                // Fail fast on permanently corrupted CDN image segments (e.g. Polaris png2webp 72 B):
                // never waste time switching decoders, transports, or retrying manifest sniffs.
                val initialCauseMsg = listOfNotNull(error.cause?.message, error.cause?.cause?.message)
                    .joinToString(" | ")
                    .ifBlank { null }
                if (PngTsChunkStream.isUnrecoverableImageSegmentError(initialCauseMsg)) {
                    cancelPendingCallbacks()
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

                val deepCauseMsg = listOfNotNull(error.cause?.message, error.cause?.cause?.message)
                    .joinToString(" | ")
                    .ifBlank { null }
                // Auto-recover if a device/DRM stream cannot run GPU VideoFrameProcessor shaders.
                if (
                    (animeUpscaleEnabled || animeLineSharpenEnabled) && (
                        error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
                            error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                            deepCauseMsg?.contains("VideoSink", ignoreCase = true) == true ||
                            deepCauseMsg?.contains("VideoFrame", ignoreCase = true) == true ||
                            deepCauseMsg?.contains("Anime shader", ignoreCase = true) == true
                        )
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

                // Automatic runtime HW -> FFmpeg SW+ fallback on codec failures (never triggers on IO/parsing!)
                if (
                    autoSwitchEngineOnErrorEnabled &&
                    ffmpegAvailable &&
                    builtForMode == DecoderMode.AUTO &&
                    !triedSoftwareFallbackForStream &&
                    StreamPlaybackPolicy.isDecoderError(error.errorCode, deepCauseMsg) &&
                    lastUrl.isNotBlank()
                ) {
                    triedSoftwareFallbackForStream = true
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    cancelPendingCallbacks()
                    val runnable = Runnable {
                        pendingFallbackRunnable = null
                        if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                        _decoderNotice.value = "Switched to FFmpeg Software Decoder"
                        // Never overwrite the user's saved global decoder preference on a single bad stream.
                        rebuildAndResume(DecoderMode.SOFTWARE, resumePos, wasPlaying = true, persistMode = false)
                    }
                    pendingFallbackRunnable = runnable
                    mainHandler.post(runnable)
                    return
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
        triedManifestSniffForStream = false
        triedNonChunklessHlsForStream = false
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
            hasPendingTrackRestore = false
        }

        val needsRebuild = exoPlayer == null ||
            builtForMode != decoderMode ||
            builtForBufferProfile != bufferProfile ||
            builtWithFallbackHttp != useFallbackHttp ||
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
                    val sameHost = runCatching {
                        val subHost = sub.url.toUri().host?.lowercase(Locale.ROOT).orEmpty()
                        val vidHost = snapshotUrl.toUri().host?.lowercase(Locale.ROOT).orEmpty()
                        subHost.isNotBlank() && subHost == vidHost
                    }.getOrDefault(false)
                    if (sameHost) {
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
                        r.body?.string().orEmpty()
                    }
                    val shifted = SubtitleOffsetHelper.shiftSubtitleText(body, offsetMs)
                    val isVttContent = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("WEBVTT", ignoreCase = true)
                    val ext = if (isVttContent || sub.url.contains(".vtt", true)) "vtt" else "srt"
                    val out = File(cacheDir, "sub_${urlHash}_${idx}_${offsetMs}.$ext")
                    out.writeText(shifted)
                    shiftedCount++
                    sub.copy(url = Uri.fromFile(out).toString())
                }.getOrElse { sub }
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
        val mime = mimeOverride ?: StreamPlaybackPolicy.guessContainerMimeType(url)
        lastContainerMime = mime
        val subConfigs = subtitles.mapNotNull { sub ->
            val clean = sub.url.trim()
            if (!CatalogOrganizer.isHttpUrl(clean) && !clean.startsWith("file://", ignoreCase = true)) return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(clean.toUri())
                .setMimeType(StreamPlaybackPolicy.guessSubtitleMimeType(sub.url, sub.label))
                .setLanguage(sub.language)
                .setLabel(sub.label.ifBlank { sub.language.uppercase(Locale.ROOT) })
                .build()
        }
        return MediaItem.Builder()
            .setUri(url)
            .apply { if (mime != null) setMimeType(mime) }
            .setSubtitleConfigurations(subConfigs)
            .build()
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
        triedManifestSniffForStream = false
        triedNonChunklessHlsForStream = false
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
