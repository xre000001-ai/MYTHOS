package app.mythos.core.player.mpv

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.player.TrackOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
 * Clean StateFlow controller bridging NuvioTV's exact [MythosMpvSurfaceView] (`libmpv 0.2.2`)
 * into MYTHOS's `PlayerViewModel` and `PlayerScreen` with identical API semantics to
 * `MythosPlayerController` (ExoPlayer).
 */
@OptIn(UnstableApi::class)
@Singleton
class MpvPlayerController @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null
    private var mpvView: MythosMpvSurfaceView? = null

    private var currentUrl: String = ""
    private var currentHeaders: Map<String, String> = emptyMap()
    private var currentStartMs: Long = 0L
    private var currentSubtitles: List<ExternalSubtitleInput> = emptyList()
    private var currentSpeed: Float = 1.0f
    private var currentVolumePercent: Int = 100
    private var currentAudioLangs: List<String> = emptyList()
    private var currentSubLang: String = "en"
    private var currentAudioDelayMs: Int = 0
    private var currentSubDelayMs: Int = 0
    private var currentStripSdh: Boolean = false
    private var currentAspectMode: MpvAspectMode = MpvAspectMode.ORIGINAL
    private var currentHwdecMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY
    private var currentSubStyle: SubtitleStyleConfig = SubtitleStyleConfig()
    private var userPaused: Boolean = false
    private var externalSubsAttached: Boolean = false
    private var eofSeenClear: Boolean = false
    private var lastCacheDurationSec: Double = 0.0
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

    fun attachView(view: MythosMpvSurfaceView?) {
        if (mpvView === view) return
        mpvView?.releasePlayer()
        mpvView = view
        if (view == null) {
            stopPolling()
            return
        }
        if (currentUrl.isNotBlank()) {
            startOnView(view)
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
        currentStripSdh = stripSdh
        userPaused = false
        externalSubsAttached = false
        eofSeenClear = false
        lastCacheDurationSec = 0.0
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

        mpvView?.let { view ->
            view.applyHi10pGnextSoftwareFallback(mpvPlaybackHintsIndicateHi10p(streamHintTitle, url))
            startOnView(view)
        }
    }

    private fun startOnView(view: MythosMpvSurfaceView) {
        runCatching {
            view.ensureInitialized()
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
            view.applySubtitleStyle(currentSubStyle, currentStripSdh)
            view.setAudioDelayMs(currentAudioDelayMs)
            view.setSubtitleDelayMs(currentSubDelayMs)
            view.applyAspectMode(currentAspectMode)
            view.setPaused(userPaused)
            startPolling()
        }.onFailure { err ->
            _isBuffering.value = false
            _errorMessage.value = err.message ?: "libmpv failed to start"
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                val view = mpvView ?: break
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
                }

                if (!_firstFrameRendered.value && !userPaused) {
                    val step = MpvStartupWatchdogPolicy.step(
                        MpvStartupWatchdogPolicy.Input(
                            enabled = true,
                            waitingForSurface = view.isWaitingForSurface(),
                            idleActive = view.isCoreIdleNow(),
                            cacheProgressing = MpvStartupWatchdogPolicy.cacheIsProgressing(lastCacheDurationSec, cacheSec),
                            counters = watchdogCounters,
                        ),
                    )
                    watchdogCounters = step.counters
                    lastCacheDurationSec = cacheSec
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
                _isPlaying.value = playing
                _isBuffering.value = pausedForCache || (!_firstFrameRendered.value && !userPaused)

                val eof = view.isEofReached()
                if (!eof) {
                    eofSeenClear = true
                } else if (eofSeenClear && isFromRequested && dur > 5_000L && pos >= dur - 2_000L) {
                    _isPlaying.value = false
                    _endedNaturally.value = true
                    break
                }

                if (view.hasStaleTracks() || tickCount % 4 == 0) {
                    refreshTracks(view)
                }
                if (tickCount % 3 == 0 && _firstFrameRendered.value) {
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
        mpvView?.setPaused(false)
        _isPlaying.value = true
    }

    fun pause() {
        userPaused = true
        mpvView?.setPaused(true)
        _isPlaying.value = false
    }

    fun togglePlayPause() {
        if (mpvView?.isPlayingNow() == true) pause() else play()
    }

    fun seekTo(positionMs: Long, exact: Boolean = false) {
        val target = positionMs.coerceAtLeast(0L)
        currentStartMs = target
        _positionMs.value = target
        if (exact) {
            mpvView?.seekToMsExact(target)
        } else {
            mpvView?.seekToMs(target)
        }
    }

    fun setSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.25f, 4.0f)
        _selectedSpeed.value = currentSpeed
        mpvView?.setPlaybackSpeed(currentSpeed)
    }

    fun setVolumeBoostPercent(percent: Int) {
        currentVolumePercent = percent.coerceIn(0, 400)
        mpvView?.applyVolumePercent(currentVolumePercent)
    }

    fun setAudioDelayMs(delayMs: Int) {
        currentAudioDelayMs = delayMs
        mpvView?.setAudioDelayMs(delayMs)
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        currentSubDelayMs = delayMs
        mpvView?.setSubtitleDelayMs(delayMs)
    }

    fun setSubtitlesVisible(visible: Boolean) {
        mpvView?.setSubtitlesVisible(visible)
    }

    fun applySubtitleStyle(style: SubtitleStyleConfig, stripSdh: Boolean = currentStripSdh) {
        currentSubStyle = style
        currentStripSdh = stripSdh
        mpvView?.applySubtitleStyle(style, stripSdh)
    }

    fun applyMedia3ResizeMode(resizeMode: Int) {
        currentAspectMode = MpvAspectMode.fromMedia3ResizeMode(resizeMode)
        mpvView?.applyAspectMode(currentAspectMode)
    }

    fun setHardwareDecodeMode(mode: MpvHardwareDecodeMode) {
        currentHwdecMode = mode
        mpvView?.applyHardwareDecodeMode(mode)
    }

    fun selectAudioTrack(option: TrackOption) {
        mpvView?.selectAudioTrackById(option.trackIndex)
    }

    fun selectSubtitleTrack(option: TrackOption) {
        if (option.isOff) {
            mpvView?.disableSubtitles()
        } else {
            mpvView?.selectSubtitleTrackById(option.trackIndex)
        }
    }

    fun addExternalSubtitle(sub: ExternalSubtitleInput) {
        mpvView?.addAndSelectExternalSubtitle(sub.url, sub.label, sub.language)
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun stopAndRelease() {
        stopPolling()
        mpvView?.releasePlayer()
        currentUrl = ""
        _isPlaying.value = false
        _isBuffering.value = false
        _firstFrameRendered.value = false
    }
}
