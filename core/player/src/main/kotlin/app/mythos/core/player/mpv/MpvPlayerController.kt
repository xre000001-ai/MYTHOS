package app.mythos.core.player.mpv

import android.net.TrafficStats
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.player.TrackOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zero-ANR StateFlow controller bridging NuvioTV's [MythosMpvSurfaceView] (`libmpv 0.2.2`)
 * into MYTHOS's `PlayerViewModel` and `PlayerScreen`.
 *
 * Every blocking `libmpv` call (`initialize`, `loadfile`, property polling, track scanning,
 * subtitle styling, `close`) runs sequentially on a dedicated single-thread worker dispatcher
 * so the Android UI thread stays 100% responsive even on 3 GB RAM phones.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MpvPlayerController @Inject constructor() {

    private val mpvDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + mpvDispatcher)
    private var pollJob: Job? = null
    private var startJob: Job? = null

    @Volatile private var mpvView: MythosMpvSurfaceView? = null
    @Volatile private var sessionGeneration: Long = 0L

    @Volatile private var currentUrl: String = ""
    @Volatile private var currentHeaders: Map<String, String> = emptyMap()
    @Volatile private var currentStartMs: Long = 0L
    @Volatile private var currentSubtitles: List<ExternalSubtitleInput> = emptyList()
    @Volatile private var currentSpeed: Float = 1.0f
    @Volatile private var currentVolumePercent: Int = 100
    @Volatile private var currentAudioLangs: List<String> = emptyList()
    @Volatile private var currentSubLang: String = "en"
    @Volatile private var currentAudioDelayMs: Int = 0
    @Volatile private var currentSubDelayMs: Int = 0
    @Volatile private var currentStripSdh: Boolean = false
    @Volatile private var currentAspectMode: MpvAspectMode = MpvAspectMode.ORIGINAL
    @Volatile private var currentHwdecMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY
    @Volatile private var currentSubStyle: SubtitleStyleConfig = SubtitleStyleConfig()
    @Volatile private var currentStreamHintTitle: String = ""
    @Volatile private var userPaused: Boolean = false
    @Volatile private var externalSubsAttached: Boolean = false
    @Volatile private var eofSeenClear: Boolean = false
    @Volatile private var lastCacheDurationSec: Double = 0.0
    @Volatile private var lastRxBytes: Long = -1L
    private var watchdogCounters = MpvStartupWatchdogPolicy.Counters()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _bufferedMs = MutableStateFlow(0L)
    val bufferedMs: StateFlow<Long> = _bufferedMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(true)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _firstFrameRendered = MutableStateFlow(false)
    val firstFrameRendered: StateFlow<Boolean> = _firstFrameRendered.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val audioTracks: StateFlow<List<TrackOption>> = _audioTracks.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<TrackOption>>(emptyList())
    val subtitleTracks: StateFlow<List<TrackOption>> = _subtitleTracks.asStateFlow()

    private val _chapters = MutableStateFlow<List<MpvChapter>>(emptyList())
    val chapters: StateFlow<List<MpvChapter>> = _chapters.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _endedNaturally = MutableStateFlow(false)
    val endedNaturally: StateFlow<Boolean> = _endedNaturally.asStateFlow()

    private val _playbackInfo = MutableStateFlow(PlaybackInfoSnapshot(transportEngine = "MPV · libmpv"))
    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = _playbackInfo.asStateFlow()

    private val _selectedSpeed = MutableStateFlow(1.0f)
    val selectedSpeed: StateFlow<Float> = _selectedSpeed.asStateFlow()

    /** Instant & non-blocking on Main: swaps view ref and schedules init/teardown on `mpvDispatcher`. */
    fun attachView(view: MythosMpvSurfaceView?) {
        val previous = mpvView
        if (previous === view) return
        mpvView = view
        stopPolling()
        startJob?.cancel()
        if (previous != null) {
            previous.markClosing()
            scope.launch { previous.releasePlayer() }
        }
        if (view != null && currentUrl.isNotBlank()) {
            scheduleStartOnView(view, sessionGeneration)
        }
    }

    fun loadStream(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        subtitles: List<ExternalSubtitleInput>,
        initialSpeed: Float,
        preferredAudioLanguage: String,
        secondaryAudioLanguage: String,
        preferredSubtitleLanguage: String,
        hwdecMode: MpvHardwareDecodeMode,
        streamHintTitle: String = "",
        volumeBoostPercent: Int = 100,
        subtitleStyle: SubtitleStyleConfig = currentSubStyle,
        audioDelayMs: Int = 0,
        stripSdh: Boolean = false,
    ) {
        val gen = ++sessionGeneration
        currentUrl = url
        currentHeaders = headers
        currentStartMs = startPositionMs.coerceAtLeast(0L)
        currentSubtitles = subtitles
        currentSpeed = initialSpeed.coerceIn(0.25f, 4.0f)
        _selectedSpeed.value = currentSpeed
        currentVolumePercent = volumeBoostPercent.coerceIn(0, 400)
        currentAudioLangs = listOf(preferredAudioLanguage, secondaryAudioLanguage).filter { it.isNotBlank() }
        currentSubLang = preferredSubtitleLanguage
        currentHwdecMode = hwdecMode
        currentSubStyle = subtitleStyle
        currentAudioDelayMs = audioDelayMs
        currentSubDelayMs = 0
        currentStripSdh = stripSdh
        currentStreamHintTitle = streamHintTitle
        userPaused = false
        externalSubsAttached = false
        eofSeenClear = false
        lastCacheDurationSec = 0.0
        lastRxBytes = TrafficStats.getUidRxBytes(Process.myUid())
        watchdogCounters = MpvStartupWatchdogPolicy.Counters()

        _positionMs.value = currentStartMs
        _durationMs.value = 0L
        _bufferedMs.value = 0L
        _isPlaying.value = false
        _isBuffering.value = true
        _firstFrameRendered.value = false
        _errorMessage.value = null
        _endedNaturally.value = false
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()
        _chapters.value = emptyList()

        mpvView?.let { view -> scheduleStartOnView(view, gen) }
    }

    private fun scheduleStartOnView(view: MythosMpvSurfaceView, gen: Long) {
        startJob?.cancel()
        pollJob?.cancel()
        startJob = scope.launch {
            if (gen != sessionGeneration || mpvView !== view || currentUrl.isBlank()) return@launch
            runCatching {
                view.ensureInitialized()
                if (gen != sessionGeneration || mpvView !== view) return@launch
                view.applyHi10pGnextSoftwareFallback(mpvPlaybackHintsIndicateHi10p(currentStreamHintTitle, currentUrl))
                view.applyHardwareDecodeMode(currentHwdecMode)
                view.setMedia(
                    url = currentUrl,
                    headers = currentHeaders,
                    startPositionMs = currentStartMs,
                )
                view.setPlaybackSpeed(currentSpeed)
                view.applyVolumePercent(currentVolumePercent)
                view.applyAudioLanguagePreferences(currentAudioLangs)
                view.applySubtitleLanguagePreferences(currentSubLang)
                view.applySubtitleStyle(currentSubStyle, currentStripSdh, force = true)
                view.setAudioDelayMs(currentAudioDelayMs)
                view.setSubtitleDelayMs(currentSubDelayMs)
                view.applyAspectMode(currentAspectMode)
                view.setPaused(userPaused)
                startPolling(view, gen)
            }.onFailure { err ->
                if (gen == sessionGeneration) {
                    _isBuffering.value = false
                    _errorMessage.value = err.message ?: "libmpv failed to start"
                }
            }
        }
    }

    private fun startPolling(view: MythosMpvSurfaceView, gen: Long) {
        pollJob?.cancel()
        pollJob = scope.launch {
            var tickCount = 0
            while (isActive && gen == sessionGeneration && mpvView === view) {
                val failure = view.consumePlaybackFailure()
                if (failure != null) {
                    _isBuffering.value = false
                    _isPlaying.value = false
                    _errorMessage.value = "MPV: $failure"
                    break
                }

                val isFromRequested = view.isPositionFromRequestedMedia()
                val playing = view.isPlayingNow()
                val cacheSec = view.demuxerCacheDurationSec()
                val pausedForCache = view.isPausedForCacheNow()
                val hasVideo = view.hasVideoTrackSelectedNow()
                val dur = if (isFromRequested) view.durationMs() else 0L
                val pos = if (isFromRequested) view.currentPositionMs() else currentStartMs

                if (isFromRequested && (playing || pos > 0L || dur > 0L) && !_firstFrameRendered.value && hasVideo) {
                    _firstFrameRendered.value = true
                    if (!externalSubsAttached && currentSubtitles.isNotEmpty()) {
                        externalSubsAttached = true
                        currentSubtitles.forEach { sub ->
                            view.addAndSelectExternalSubtitle(sub.url, sub.label, sub.language)
                        }
                    }
                    _chapters.value = view.readChapters()
                    refreshTracks(view)
                }

                if (!_firstFrameRendered.value && !userPaused) {
                    val nowRx = TrafficStats.getUidRxBytes(Process.myUid())
                    val rxProgressing = lastRxBytes >= 0L && nowRx >= lastRxBytes && (nowRx - lastRxBytes) >= 8_192L
                    if (nowRx >= 0L) lastRxBytes = nowRx
                    val cacheGrowing = MpvStartupWatchdogPolicy.cacheIsProgressing(lastCacheDurationSec, cacheSec)
                    if (cacheGrowing || cacheSec < lastCacheDurationSec) {
                        lastCacheDurationSec = cacheSec
                    }
                    val step = MpvStartupWatchdogPolicy.step(
                        MpvStartupWatchdogPolicy.Input(
                            enabled = true,
                            waitingForSurface = view.isWaitingForSurface(),
                            idleActive = view.isCoreIdleNow(),
                            cacheProgressing = cacheGrowing || rxProgressing,
                            counters = watchdogCounters,
                        ),
                    )
                    watchdogCounters = step.counters
                    when (step.action) {
                        MpvStartupWatchdogPolicy.Action.SurfaceTimeout -> {
                            _isBuffering.value = false
                            _errorMessage.value = "MPV surface timed out"
                            break
                        }
                        MpvStartupWatchdogPolicy.Action.IdleError -> {
                            _isBuffering.value = false
                            _errorMessage.value = "MPV stayed idle after loading stream"
                            break
                        }
                        MpvStartupWatchdogPolicy.Action.StallTimeout,
                        MpvStartupWatchdogPolicy.Action.AbsoluteTimeout,
                        -> {
                            _isBuffering.value = false
                            _errorMessage.value = "MPV startup timed out"
                            break
                        }
                        MpvStartupWatchdogPolicy.Action.Continue -> Unit
                    }
                }

                _positionMs.value = pos
                _durationMs.value = dur
                _bufferedMs.value = (pos + (cacheSec * 1000.0).toLong()).coerceAtLeast(pos)
                _isPlaying.value = playing && !userPaused
                _isBuffering.value = pausedForCache || (!_firstFrameRendered.value && !userPaused)

                val eof = view.isEofReached()
                if (!eof) {
                    eofSeenClear = true
                } else if (eofSeenClear && isFromRequested && dur > 5_000L && pos >= dur - 2_000L) {
                    _isPlaying.value = false
                    _endedNaturally.value = true
                    break
                }

                // Refresh tracks only when stale or still empty; refresh telemetry every ~4s.
                if (view.hasStaleTracks() || (tickCount % 6 == 0 && _audioTracks.value.isEmpty())) {
                    refreshTracks(view)
                }
                if (_firstFrameRendered.value && tickCount % 8 == 0) {
                    view.readMediaInfo()?.let { info ->
                        val hwCurrent = info.hwdecCurrent.trim()
                        val isHw = hwCurrent.isNotBlank() && !hwCurrent.equals("no", ignoreCase = true)
                        _playbackInfo.value = PlaybackInfoSnapshot(
                            videoCodec = info.videoCodec,
                            audioCodec = info.audioCodec,
                            resolution = if (info.widthPx > 0 && info.heightPx > 0) "${info.widthPx}×${info.heightPx}" else "—",
                            fps = info.fps,
                            bitrateKbps = info.videoBitrateKbps,
                            isHardwareDecoded = isHw,
                            videoDecoderName = if (isHw) "libmpv ($hwCurrent)" else "libmpv (SW)",
                            audioDecoderName = "libmpv (${info.audioCodec})",
                            transportEngine = "MPV · libmpv",
                            widthPx = info.widthPx,
                            heightPx = info.heightPx,
                            audioChannels = info.audioChannels,
                            audioLanguage = info.audioLanguage,
                        )
                    }
                }
                tickCount += 1
                delay(MpvStartupWatchdogPolicy.POLL_INTERVAL_MS)
            }
        }
    }

    private fun refreshTracks(view: MythosMpvSurfaceView) {
        val snap = view.readTrackSnapshot()
        _audioTracks.value = snap.audioTracks.map { t ->
            TrackOption(
                id = t.id.toString(),
                label = t.name,
                subLabel = listOfNotNull(
                    t.language?.uppercase(),
                    t.codec?.uppercase(),
                    t.channelCount?.let { ch -> "${ch}ch" },
                ).joinToString(" · "),
                groupIndex = t.id,
                trackIndex = t.id,
                isSelected = t.isSelected,
            )
        }
        val offSelected = snap.subtitleTracks.none { it.isSelected }
        _subtitleTracks.value = buildList {
            add(TrackOption(id = "off", label = "Off", isOff = true, isSelected = offSelected))
            snap.subtitleTracks.forEach { t ->
                add(
                    TrackOption(
                        id = t.id.toString(),
                        label = t.name,
                        subLabel = listOfNotNull(
                            t.language?.uppercase(),
                            t.codec?.uppercase(),
                            "Forced".takeIf { t.isForced },
                            "External".takeIf { t.isExternal },
                        ).joinToString(" · "),
                        groupIndex = t.id,
                        trackIndex = t.id,
                        isSelected = t.isSelected,
                    ),
                )
            }
        }
    }

    fun play() {
        userPaused = false
        _isPlaying.value = true
        val view = mpvView ?: return
        scope.launch { view.setPaused(false) }
    }

    fun pause() {
        userPaused = true
        _isPlaying.value = false
        val view = mpvView ?: return
        scope.launch { view.setPaused(true) }
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun seekTo(positionMs: Long, exact: Boolean = false) {
        val target = positionMs.coerceAtLeast(0L)
        currentStartMs = target
        _positionMs.value = target
        val view = mpvView ?: return
        scope.launch {
            if (exact) view.seekToMsExact(target) else view.seekToMs(target)
        }
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 4.0f)
        _selectedSpeed.value = currentSpeed
        val view = mpvView ?: return
        scope.launch { view.setPlaybackSpeed(currentSpeed) }
    }

    fun setVolumeBoostPercent(percent: Int) {
        currentVolumePercent = percent.coerceIn(0, 400)
        val view = mpvView ?: return
        scope.launch { view.applyVolumePercent(currentVolumePercent) }
    }

    fun setAudioDelayMs(delayMs: Int) {
        currentAudioDelayMs = delayMs
        val view = mpvView ?: return
        scope.launch { view.setAudioDelayMs(delayMs) }
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        currentSubDelayMs = delayMs
        val view = mpvView ?: return
        scope.launch { view.setSubtitleDelayMs(delayMs) }
    }

    fun setSubtitlesVisible(visible: Boolean) {
        val view = mpvView ?: return
        scope.launch { view.setSubtitlesVisible(visible) }
    }

    fun applySubtitleStyle(style: SubtitleStyleConfig, stripSdh: Boolean = currentStripSdh) {
        currentSubStyle = style
        currentStripSdh = stripSdh
        val view = mpvView ?: return
        scope.launch { view.applySubtitleStyle(style, stripSdh) }
    }

    fun applyMedia3ResizeMode(resizeMode: Int) {
        val mode = MpvAspectMode.fromMedia3ResizeMode(resizeMode)
        if (currentAspectMode == mode) return
        currentAspectMode = mode
        mpvView?.applyAspectMode(mode)
    }

    fun setHardwareDecodeMode(mode: MpvHardwareDecodeMode) {
        currentHwdecMode = mode
        val view = mpvView ?: return
        scope.launch { view.applyHardwareDecodeMode(mode) }
    }

    fun selectAudioTrack(option: TrackOption) {
        val view = mpvView ?: return
        scope.launch {
            view.selectAudioTrackById(option.trackIndex)
            refreshTracks(view)
        }
    }

    fun selectSubtitleTrack(option: TrackOption) {
        val view = mpvView ?: return
        scope.launch {
            if (option.isOff) {
                view.disableSubtitles()
            } else {
                view.selectSubtitleTrackById(option.trackIndex)
            }
            refreshTracks(view)
        }
    }

    fun addExternalSubtitle(sub: ExternalSubtitleInput) {
        val view = mpvView ?: return
        scope.launch {
            view.addAndSelectExternalSubtitle(sub.url, sub.label, sub.language)
            refreshTracks(view)
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    /** Instant & non-blocking on Main: destroys libmpv cleanly on `mpvDispatcher`. */
    fun stopAndRelease() {
        sessionGeneration++
        stopPolling()
        startJob?.cancel()
        val view = mpvView
        mpvView = null
        currentUrl = ""
        currentSubDelayMs = 0
        currentAudioDelayMs = 0
        userPaused = false
        eofSeenClear = false
        _positionMs.value = 0L
        _durationMs.value = 0L
        _bufferedMs.value = 0L
        _isPlaying.value = false
        _isBuffering.value = false
        _firstFrameRendered.value = false
        _errorMessage.value = null
        _endedNaturally.value = false
        _audioTracks.value = emptyList()
        _subtitleTracks.value = emptyList()
        _chapters.value = emptyList()
        _playbackInfo.value = PlaybackInfoSnapshot(transportEngine = "MPV · libmpv")
        if (view != null) {
            view.markClosing()
            scope.launch { view.releasePlayer() }
        }
    }
}
