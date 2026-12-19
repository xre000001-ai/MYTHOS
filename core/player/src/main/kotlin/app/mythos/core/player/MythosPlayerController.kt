package app.mythos.core.player

import android.content.Context
import android.net.TrafficStats
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.ParserException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.FileNotFoundException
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
 * Production Media3 1.7.1 + NextLib FFmpeg ExoPlayer controller:
 * - Bundled FFmpeg video decoders: H.264/Hi10P, HEVC/Main10, MPEG-1/2, VP8, VP9
 *   (AV1 continues to use system MediaCodec HW/SW decoders when available on device)
 * - Bundled FFmpeg audio decoders: AC-3, E-AC-3/JOC, DTS/DTS-HD, TrueHD, FLAC, ALAC,
 *   Opus, Vorbis, AMR-NB/WB, MP3, AAC, PCM u-law/A-law
 * - RTSP & SmoothStreaming + hardened MKV/TS/CBR extractors
 * - Configurable DecoderMode (AUTO HW+FFmpeg / SOFTWARE FFmpeg-first / HARDWARE only)
 * - Automatic runtime HW -> FFmpeg software fallback on decoder crash/unsupported errors
 * - Fresh DefaultTrackSelector per rebuild (preserves API 32+ Spatializer) and deferred release
 * - Real Audio DSP (LoudnessEnhancer >100% + DynamicsProcessing Night Mode)
 */
@OptIn(UnstableApi::class)
@Singleton
class MythosPlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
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
    // Streaming-tuned OkHttpClient (shares DynamicDohResolver & TLS):
    // HTTP/1.1 avoids HTTP/2 RST_STREAM / CANCEL errors during rapid Range seeks on Debrid/CDN/IPTV hosts.
    private val streamingOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .build()

    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES,
        )

    private val loadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy(6) {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            val ex = loadErrorInfo.exception
            if (ex is FileNotFoundException || ex is ParserException) return C.TIME_UNSET
            if (ex is HttpDataSource.InvalidResponseCodeException) {
                val code = ex.responseCode
                if (code !in TRANSIENT_HTTP_CODES) return C.TIME_UNSET
            }
            val idx = (loadErrorInfo.errorCount - 1).coerceIn(0, RETRY_BACKOFF_MS.lastIndex)
            return RETRY_BACKOFF_MS[idx]
        }
    }

    private var exoPlayer: ExoPlayer? = null
    private var pendingFallbackRunnable: Runnable? = null
    private var pendingIoRecoveryRunnable: Runnable? = null
    private var builtForMode: DecoderMode = DecoderMode.AUTO
    private var triedSoftwareFallbackForStream: Boolean = false
    private var useFallbackHttp: Boolean = false
    private var ioRecoveryAttempts: Int = 0
    private var lastUserAgent: String = DEFAULT_STREAM_UA

    private var currentQualityId: String = "auto"
    private var lastUrl: String = ""
    private var lastHeaders: Map<String, String> = emptyMap()
    private var originalSubtitles: List<ExternalSubtitleInput> = emptyList()
    private var activeSubtitles: List<ExternalSubtitleInput> = emptyList()
    private var currentSpeed: Float = 1.0f
    private var lastPreferredAudio: String = "en"
    private var lastPreferredSub: String = ""
    private var lastNightMode: NightModeLevel = NightModeLevel.OFF
    private var lastVolumeBoost: Int = 100
    private var lastRxBytes: Long = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
    private var lastSampleElapsedMs: Long = SystemClock.elapsedRealtime()
    private var smoothedSpeedMbps: Float = 0f
    private var activeVideoDecoderName: String = ""
    private var activeAudioDecoderName: String = ""

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow: StateFlow<ExoPlayer?> = _playerFlow.asStateFlow()

    private val _decoderMode = MutableStateFlow(DecoderMode.AUTO)
    val decoderMode: StateFlow<DecoderMode> = _decoderMode.asStateFlow()

    private val _decoderNotice = MutableStateFlow<String?>(null)
    val decoderNotice: StateFlow<String?> = _decoderNotice.asStateFlow()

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

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _endedNaturally = MutableStateFlow(false)
    val endedNaturally: StateFlow<Boolean> = _endedNaturally.asStateFlow()

    private val _selectedSpeed = MutableStateFlow(1.0f)
    val selectedSpeed: StateFlow<Float> = _selectedSpeed.asStateFlow()

    fun clearDecoderNotice() {
        _decoderNotice.value = null
    }

    private fun buildRenderersFactory(mode: DecoderMode): DefaultRenderersFactory {
        val extMode = when (mode) {
            DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.SOFTWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderMode.HARDWARE -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }
        val factory: DefaultRenderersFactory = if (ffmpegAvailable && mode != DecoderMode.HARDWARE) {
            runCatching {
                NextRenderersFactory(context)
            }.getOrElse {
                DefaultRenderersFactory(context)
            }
        } else {
            DefaultRenderersFactory(context)
        }
        return factory
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(extMode)
    }

    private fun sanitizeStreamHeaders(headers: Map<String, String>): Map<String, String> {
        val cleaned = LinkedHashMap<String, String>()
        lastUserAgent = DEFAULT_STREAM_UA
        for ((rawKey, rawVal) in headers) {
            val k = rawKey.trim()
            val v = rawVal.trim()
            if (k.isBlank() || v.isBlank()) continue
            val lower = k.lowercase()
            // Never allow addon headers to clobber ExoPlayer byte-range seeking, redirects, or identity encoding.
            if (lower in BLOCKED_STREAM_HEADERS) continue
            if (lower == "user-agent") {
                lastUserAgent = v
                continue
            }
            cleaned[k] = v
        }
        return cleaned
    }

    private fun buildMediaSourceFactory(useFallback: Boolean, headers: Map<String, String>): DefaultMediaSourceFactory {
        val safeHeaders = sanitizeStreamHeaders(headers)
        val httpFactory: HttpDataSource.Factory = if (useFallback) {
            DefaultHttpDataSource.Factory()
                .setUserAgent(lastUserAgent)
                .setConnectTimeoutMs(20_000)
                .setReadTimeoutMs(45_000)
                .setAllowCrossProtocolRedirects(true)
                .setKeepPostFor302Redirects(true)
                .setDefaultRequestProperties(safeHeaders)
        } else {
            OkHttpDataSource.Factory(streamingOkHttpClient)
                .setUserAgent(lastUserAgent)
                .setDefaultRequestProperties(safeHeaders)
        }
        return DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory), extractorsFactory)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
    }

    private fun isDecoderError(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED,
        -> true
        in 2000..3999 -> false // Never treat IO/parsing errors as decoder failures.
        else -> {
            val msg = error.cause?.message.orEmpty().lowercase()
            msg.contains("codec") || msg.contains("decoder") || msg.contains("no_exceeds")
        }
    }

    private fun isRecoverableIoError(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> true
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
            val httpEx = findCause<HttpDataSource.InvalidResponseCodeException>(error)
            httpEx == null || httpEx.responseCode in TRANSIENT_HTTP_CODES || httpEx.responseCode == 416
        }
        else -> false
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
        val paramsBuilder = selector.buildUponParameters()
            .clearOverrides()
            .clearVideoSizeConstraints()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, lastPreferredSub.isBlank())
        if (lastPreferredAudio.isNotBlank()) {
            paramsBuilder.setPreferredAudioLanguage(lastPreferredAudio)
        }
        if (lastPreferredSub.isNotBlank()) {
            paramsBuilder.setPreferredTextLanguage(lastPreferredSub)
        }
        selector.setParameters(paramsBuilder)
    }

    private fun cancelPendingFallback() {
        pendingFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingFallbackRunnable = null
        pendingIoRecoveryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingIoRecoveryRunnable = null
    }

    fun getOrCreatePlayer(headers: Map<String, String> = emptyMap()): ExoPlayer {
        if (headers.isNotEmpty()) {
            lastHeaders = headers
        }
        val existing = exoPlayer
        if (existing != null && builtForMode == _decoderMode.value) return existing
        return createPlayerInternal(_decoderMode.value)
    }

    private fun createPlayerInternal(mode: DecoderMode): ExoPlayer {
        cancelPendingFallback()
        dsp.release()
        val oldPlayer = exoPlayer
        builtForMode = mode
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""

        // Fresh TrackSelector per ExoPlayer: release() tears down API 32+ SpatializerWrapperV32.
        val newSelector = DefaultTrackSelector(context)
        applyLanguagePreferences(newSelector)
        trackSelector = newSelector

        val mediaSourceFactory = buildMediaSourceFactory(useFallbackHttp, lastHeaders)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 90_000, 2_000, 4_500)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = runCatching {
            ExoPlayer.Builder(context, buildRenderersFactory(mode))
                .setMediaSourceFactory(mediaSourceFactory)
                .setTrackSelector(newSelector)
                .setLoadControl(loadControl)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .setAudioAttributes(audioAttributes, true)
                .build()
        }.getOrElse {
            // NextRenderersFactory instantiates FFmpeg renderers inside build(); fall back safely.
            builtForMode = DecoderMode.HARDWARE
            ExoPlayer.Builder(context, buildRenderersFactory(DecoderMode.HARDWARE))
                .setMediaSourceFactory(mediaSourceFactory)
                .setTrackSelector(newSelector)
                .setLoadControl(loadControl)
                .setSeekBackIncrementMs(10_000L)
                .setSeekForwardIncrementMs(10_000L)
                .setAudioAttributes(audioAttributes, true)
                .build()
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (exoPlayer !== player) return
                dsp.attachToSession(audioSessionId)
                dsp.applyNightMode(lastNightMode)
                dsp.applyVolumeBoost(lastVolumeBoost)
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
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (exoPlayer !== player) return
                refreshTracks(tracks)
                refreshPlaybackInfo()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (exoPlayer !== player) return

                // Automatic seek/stream IO recovery:
                // Attempt 1: reopen clean HTTP/1.1 range at seek position.
                // Attempt 2: switch transport from OkHttp -> Android DefaultHttpDataSource.
                if (lastUrl.isNotBlank() && isRecoverableIoError(error) && ioRecoveryAttempts < 2) {
                    ioRecoveryAttempts++
                    val attempt = ioRecoveryAttempts
                    val outOfRange = error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                        findCause<HttpDataSource.InvalidResponseCodeException>(error)?.responseCode == 416
                    val rawPos = player.currentPosition.coerceAtLeast(0L)
                    val resumePos = if (outOfRange) (rawPos - 2_000L).coerceAtLeast(0L) else rawPos
                    val wasPlaying = player.playWhenReady
                    _isBuffering.value = true
                    _errorMessage.value = null
                    cancelPendingFallback()
                    val ioRunnable = Runnable {
                        pendingIoRecoveryRunnable = null
                        if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                        if (attempt == 1) {
                            _decoderNotice.value = "Reconnecting stream..."
                            player.setMediaItem(buildMediaItem(lastUrl, activeSubtitles), resumePos)
                            player.playbackParameters = PlaybackParameters(currentSpeed)
                            player.prepare()
                            player.playWhenReady = wasPlaying
                        } else {
                            useFallbackHttp = !useFallbackHttp
                            _decoderNotice.value = if (useFallbackHttp) {
                                "Switched to HTTP fallback"
                            } else {
                                "Retrying OkHttp stream..."
                            }
                            rebuildAndResume(builtForMode, resumePos, wasPlaying = wasPlaying, persistMode = false)
                        }
                    }
                    pendingIoRecoveryRunnable = ioRunnable
                    mainHandler.postDelayed(ioRunnable, if (attempt == 1) 300L else 500L)
                    return
                }

                // Automatic runtime HW -> FFmpeg SW+ fallback on codec failures (posted off callback stack!)
                if (
                    ffmpegAvailable &&
                    builtForMode == DecoderMode.AUTO &&
                    !triedSoftwareFallbackForStream &&
                    isDecoderError(error) &&
                    lastUrl.isNotBlank()
                ) {
                    triedSoftwareFallbackForStream = true
                    val resumePos = player.currentPosition.coerceAtLeast(0L)
                    cancelPendingFallback()
                    val runnable = Runnable {
                        pendingFallbackRunnable = null
                        if (exoPlayer !== player || lastUrl.isBlank()) return@Runnable
                        _decoderNotice.value = "Switched to FFmpeg Software Decoder"
                        // Update in-memory UI mode pill to SW+ without changing DataStore default
                        rebuildAndResume(DecoderMode.SOFTWARE, resumePos, wasPlaying = true, persistMode = true)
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
                if (exoPlayer === player) activeVideoDecoderName = decoderName
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
            ) {
                if (exoPlayer === player) activeAudioDecoderName = decoderName
            }
        })

        // Publish new player BEFORE releasing the old one so MediaSession / PlayerView never see a released instance.
        exoPlayer = player
        _playerFlow.value = player
        if (oldPlayer != null) {
            oldPlayer.playWhenReady = false
            mainHandler.post { runCatching { oldPlayer.release() } }
        }
        return player
    }

    private fun rebuildAndResume(
        targetMode: DecoderMode,
        resumePositionMs: Long,
        wasPlaying: Boolean,
        persistMode: Boolean = true,
    ) {
        if (persistMode) _decoderMode.value = targetMode
        _errorMessage.value = null
        _isBuffering.value = true
        val newPlayer = createPlayerInternal(targetMode)
        if (lastUrl.isNotBlank()) {
            val mediaItem = buildMediaItem(lastUrl, activeSubtitles)
            newPlayer.setMediaItem(mediaItem, resumePositionMs.coerceAtLeast(0L))
            newPlayer.playbackParameters = PlaybackParameters(currentSpeed)
            newPlayer.prepare()
            newPlayer.playWhenReady = wasPlaying
        }
    }

    fun switchDecoderMode(mode: DecoderMode) {
        if (mode == builtForMode && _decoderMode.value == mode && _errorMessage.value == null) return
        val curPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val wasPlaying = exoPlayer?.playWhenReady ?: true
        triedSoftwareFallbackForStream = mode == DecoderMode.SOFTWARE
        ioRecoveryAttempts = 0
        _decoderNotice.value = "Decoder: ${mode.label}"
        rebuildAndResume(mode, curPos, wasPlaying, persistMode = true)
    }

    fun loadStream(
        url: String,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        subtitles: List<ExternalSubtitleInput> = emptyList(),
        initialSpeed: Float = 1.0f,
        preferredAudioLanguage: String = "en",
        preferredSubtitleLanguage: String = "",
        decoderMode: DecoderMode = _decoderMode.value,
    ) {
        val headersChanged = headers != lastHeaders
        val urlChanged = url != lastUrl
        lastUrl = url
        lastHeaders = headers
        originalSubtitles = subtitles
        activeSubtitles = subtitles
        lastPreferredAudio = preferredAudioLanguage
        lastPreferredSub = preferredSubtitleLanguage
        currentQualityId = "auto"
        currentSpeed = initialSpeed.coerceIn(0.25f, 3.0f)
        triedSoftwareFallbackForStream = false
        ioRecoveryAttempts = 0
        if (urlChanged) useFallbackHttp = false
        _decoderMode.value = decoderMode
        _selectedSpeed.value = currentSpeed
        _errorMessage.value = null
        _endedNaturally.value = false
        _isBuffering.value = true
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()

        lastRxBytes = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
        lastSampleElapsedMs = SystemClock.elapsedRealtime()
        smoothedSpeedMbps = 0f
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""

        // Rebuild if decoder mode changed OR headers changed (DefaultMediaSourceFactory snapshots headers cleanly).
        val player = if (exoPlayer != null && builtForMode == decoderMode && !headersChanged && !urlChanged) {
            exoPlayer!!
        } else {
            createPlayerInternal(decoderMode)
        }
        applyLanguagePreferences(trackSelector)
        val mediaItem = buildMediaItem(url, activeSubtitles)

        player.setMediaItem(mediaItem, startPositionMs.coerceAtLeast(0L))
        player.playbackParameters = PlaybackParameters(currentSpeed)
        player.prepare()
        player.playWhenReady = true
    }

    fun addExternalSubtitleAtRuntime(sub: ExternalSubtitleInput) {
        val player = exoPlayer ?: return
        val cleanUrl = sub.url.trim()
        if (!cleanUrl.startsWith("http") && !cleanUrl.startsWith("file://")) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        originalSubtitles = (originalSubtitles + sub).distinctBy { it.url }
        activeSubtitles = (activeSubtitles + sub).distinctBy { it.url }
        player.setMediaItem(buildMediaItem(lastUrl, activeSubtitles), pos)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    suspend fun applyExternalSubtitleOffset(offsetMs: Long): Int = withContext(Dispatchers.IO) {
        if (originalSubtitles.isEmpty()) return@withContext 0
        if (offsetMs == 0L) {
            activeSubtitles = originalSubtitles
        } else {
            val cacheDir = File(context.cacheDir, "mythos_subs").apply { mkdirs() }
            val updated = mutableListOf<ExternalSubtitleInput>()
            var shiftedCount = 0
            for ((idx, sub) in originalSubtitles.withIndex()) {
                if (!sub.url.startsWith("http")) {
                    updated += sub
                    continue
                }
                val result = runCatching {
                    val reqBuilder = Request.Builder().url(sub.url)
                    lastHeaders.forEach { (k, v) ->
                        if (!k.equals("Host", true) && !k.equals("Content-Length", true)) {
                            reqBuilder.header(k, v)
                        }
                    }
                    val body = okHttpClient.newCall(reqBuilder.build()).execute().use { r ->
                        if (!r.isSuccessful) error("HTTP ${r.code}")
                        r.body?.string().orEmpty()
                    }
                    val shifted = SubtitleOffsetHelper.shiftSubtitleText(body, offsetMs)
                    val ext = if (sub.url.contains(".vtt", true)) "vtt" else "srt"
                    val out = File(cacheDir, "sub_${idx}_${offsetMs}.$ext")
                    out.writeText(shifted)
                    shiftedCount++
                    sub.copy(url = Uri.fromFile(out).toString())
                }.getOrElse { sub }
                updated += result
            }
            if (shiftedCount == 0) return@withContext 0
            activeSubtitles = updated
            withContext(Dispatchers.Main) {
                val player = exoPlayer ?: return@withContext
                val pos = player.currentPosition.coerceAtLeast(0L)
                val wasPlaying = player.playWhenReady
                player.setMediaItem(buildMediaItem(lastUrl, activeSubtitles), pos)
                player.prepare()
                player.playWhenReady = wasPlaying
            }
            return@withContext shiftedCount
        }
        withContext(Dispatchers.Main) {
            val player = exoPlayer ?: return@withContext
            val pos = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = player.playWhenReady
            player.setMediaItem(buildMediaItem(lastUrl, activeSubtitles), pos)
            player.prepare()
            player.playWhenReady = wasPlaying
        }
        originalSubtitles.size
    }

    private fun buildMediaItem(url: String, subtitles: List<ExternalSubtitleInput>): MediaItem {
        val subConfigs = subtitles.mapNotNull { sub ->
            if (!sub.url.startsWith("http") && !sub.url.startsWith("file://")) return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(guessSubtitleMime(sub.url))
                .setLanguage(sub.language)
                .setLabel(sub.label.ifBlank { sub.language.uppercase() })
                .build()
        }
        return MediaItem.Builder()
            .setUri(url)
            .setSubtitleConfigurations(subConfigs)
            .build()
    }

    fun retry() {
        if (lastUrl.isBlank()) return
        val pos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        loadStream(lastUrl, pos, lastHeaders, originalSubtitles, currentSpeed, lastPreferredAudio, lastPreferredSub, _decoderMode.value)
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
        exoPlayer?.playbackParameters = PlaybackParameters(currentSpeed)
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
        val nowRx = TrafficStats.getUidRxBytes(Process.myUid()).coerceAtLeast(0L)
        val dtSec = ((nowElapsed - lastSampleElapsedMs) / 1000f).coerceAtLeast(0.1f)
        if (nowRx >= lastRxBytes && dtSec >= 0.4f) {
            val instantMbps = ((nowRx - lastRxBytes) * 8f) / (dtSec * 1_000_000f)
            smoothedSpeedMbps = smoothedSpeedMbps * 0.6f + instantMbps * 0.4f
            lastRxBytes = nowRx
            lastSampleElapsedMs = nowElapsed
        }

        val vFormat = player.videoFormat
        val aFormat = player.audioFormat
        val counters = player.videoDecoderCounters
        val dropped = counters?.droppedBufferCount ?: 0
        val bufferedSec = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)) / 1000f
        val bitrateKbps = (((vFormat?.bitrate ?: 0).coerceAtLeast(0)) + ((aFormat?.bitrate ?: 0).coerceAtLeast(0))) / 1000
        val decLower = activeVideoDecoderName.lowercase()
        val isHw = decLower.isNotBlank() &&
            !decLower.startsWith("c2.android.") &&
            !decLower.startsWith("omx.google.") &&
            !decLower.contains("ffmpeg")
        _playbackInfo.value = PlaybackInfoSnapshot(
            videoCodec = vFormat?.sampleMimeType ?: "—",
            audioCodec = aFormat?.sampleMimeType ?: "—",
            resolution = if (vFormat != null && vFormat.width > 0) "${vFormat.width}×${vFormat.height}" else "—",
            fps = vFormat?.frameRate?.takeIf { it > 0f } ?: 0f,
            bitrateKbps = bitrateKbps,
            droppedFrames = dropped,
            downloadSpeedMbps = smoothedSpeedMbps.coerceAtLeast(0f),
            bufferAheadSec = bufferedSec,
            isHardwareDecoded = isHw,
            videoDecoderName = activeVideoDecoderName.ifBlank { "—" },
            audioDecoderName = activeAudioDecoderName.ifBlank { "—" },
            ffmpegVersion = ffmpegVersion,
        )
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
                    label = heightLabel + if (kbps > 0) " · ${"%.1f".format(kbps / 1000f)} Mbps" else "",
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
                sList += TrackOption(
                    id = "s_${gIdx}_${tIdx}",
                    label = f.label ?: lang.ifBlank { "Subtitle ${sList.size}" },
                    subLabel = listOf(lang, f.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    groupIndex = gIdx,
                    trackIndex = tIdx,
                    isSelected = group.isTrackSelected(tIdx),
                    isSupported = group.isTrackSupported(tIdx),
                )
            }
        }
        _subtitleTracks.value = sList
    }

    private fun guessSubtitleMime(url: String): String = when {
        url.contains(".vtt", true) -> MimeTypes.TEXT_VTT
        url.contains(".ass", true) || url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
        url.contains(".ttml", true) || url.contains(".xml", true) -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

    fun stopPlayback() {
        cancelPendingFallback()
        dsp.release()
        exoPlayer?.apply {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
        currentQualityId = "auto"
        triedSoftwareFallbackForStream = false
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""
        smoothedSpeedMbps = 0f
        _availableQualities.value = emptyList()
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()
        _playbackInfo.value = PlaybackInfoSnapshot(ffmpegVersion = ffmpegVersion)
        _errorMessage.value = null
        _endedNaturally.value = false
        _isBuffering.value = false
    }

    fun release() {
        stopPlayback()
        exoPlayer?.release()
        exoPlayer = null
        _playerFlow.value = null
    }

    companion object {
        private const val DEFAULT_STREAM_UA = "MYTHOS/1.4 (Android; Media3; FFmpeg)"
        private val RETRY_BACKOFF_MS = longArrayOf(400L, 800L, 1_200L, 1_800L, 2_500L, 3_500L)
        private val TRANSIENT_HTTP_CODES = setOf(408, 429, 500, 502, 503, 504)
        private val BLOCKED_STREAM_HEADERS = setOf(
            "range",
            "host",
            "content-length",
            "accept-encoding",
            "connection",
        )
    }
}
