package app.mythos.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.database.WatchProgressEntity
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.InternalPlayerEngine
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlaybackInfoSnapshot
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.SkipInterval
import app.mythos.core.model.SkipIntervalRules
import app.mythos.core.model.SkipSegmentType
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.model.TransportMode
import app.mythos.core.player.ExternalSubtitleInput
import app.mythos.core.player.MythosPlayerController
import app.mythos.core.player.QualityOption
import app.mythos.core.player.TrackOption
import app.mythos.core.player.mpv.MpvPlayerController
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.core.sources.remote.SkipSegmentsClient
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.FallbackStreamCandidate
import app.mythos.data.PlaybackSessionStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: MythosPlayerController,
    val mpvController: MpvPlayerController,
    private val sessionStore: PlaybackSessionStore,
    private val watchProgressDao: WatchProgressDao,
    private val prefsRepo: MythosPreferencesRepository,
    private val skipSegmentsClient: SkipSegmentsClient,
) : ViewModel() {

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _skipIntervals = MutableStateFlow<List<SkipInterval>>(emptyList())
    val skipIntervals: StateFlow<List<SkipInterval>> = _skipIntervals.asStateFlow()
    private var lastSkipFetchKey: String = ""

    private val _enginePreference = MutableStateFlow(InternalPlayerEngine.AUTO)
    val enginePreference: StateFlow<InternalPlayerEngine> = _enginePreference.asStateFlow()

    private val _activeEngine = MutableStateFlow(InternalPlayerEngine.EXOPLAYER)
    val activeEngine: StateFlow<InternalPlayerEngine> = _activeEngine.asStateFlow()

    private var triedOtherEngineForStream: Boolean = false
    private var preBoostMpvSpeed: Float? = null

    /** Key of the episode whose rewatch has already been counted in this session. */
    private var rewatchCountedKey: String? = null
    private var lastPreferredAudioLang: String = "en"
    private var lastSecondaryAudioLang: String = ""
    private var lastPreferredSubLang: String = "en"
    private var lastMpvHwdecMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY
    private var lastVolumeBoostPercent: Int = 100
    private var lastSubtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig()

    val session: ActivePlaybackSession? get() = sessionStore.current

    val playerFlow = controller.playerFlow
    val decoderMode: StateFlow<DecoderMode> = controller.decoderMode
    val seekPrecision: StateFlow<SeekPrecision> = controller.seekPrecision
    val bufferProfile: StateFlow<BufferProfile> = controller.bufferProfile
    val transportMode: StateFlow<TransportMode> = controller.transportMode
    val skipSilence: StateFlow<Boolean> = controller.skipSilence
    val decoderNotice: StateFlow<String?> = controller.decoderNotice
    val animeShadersActive: StateFlow<Pair<Boolean, Boolean>> = controller.animeShadersActive
    val ffmpegAvailable: Boolean get() = controller.ffmpegAvailable
    val ffmpegVersion: String get() = controller.ffmpegVersion

    val playbackInfo: StateFlow<PlaybackInfoSnapshot> = combine(
        _activeEngine,
        controller.playbackInfo,
        mpvController.playbackInfo,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlaybackInfoSnapshot())

    val availableQualities: StateFlow<List<QualityOption>> = controller.availableQualities

    val audioTracks: StateFlow<List<TrackOption>> = combine(
        _activeEngine,
        controller.audioTracks,
        mpvController.audioTracks,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val subtitleTracks: StateFlow<List<TrackOption>> = combine(
        _activeEngine,
        controller.subtitleTracks,
        mpvController.subtitleTracks,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val isBuffering: StateFlow<Boolean> = combine(
        _activeEngine,
        controller.isBuffering,
        mpvController.isBuffering,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val firstFrameRendered: StateFlow<Boolean> = combine(
        _activeEngine,
        controller.firstFrameRendered,
        mpvController.firstFrameRendered,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val errorMessage: StateFlow<String?> = combine(
        _activeEngine,
        controller.errorMessage,
        mpvController.errorMessage,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val endedNaturally: StateFlow<Boolean> = combine(
        _activeEngine,
        controller.endedNaturally,
        mpvController.endedNaturally,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val selectedSpeed: StateFlow<Float> = combine(
        _activeEngine,
        controller.selectedSpeed,
        mpvController.selectedSpeed,
    ) { engine, exo, mpv -> if (engine == InternalPlayerEngine.MPV) mpv else exo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1.0f)

    private var lastEngineOptions: MythosPlayerController.EngineOptions = MythosPlayerController.EngineOptions()

    fun isUsingMpv(): Boolean = _activeEngine.value == InternalPlayerEngine.MPV

    fun startActiveSession(
        initialSpeed: Float,
        preferredAudioLanguage: String,
        secondaryAudioLanguage: String,
        preferredSubtitleLanguage: String,
        decoderMode: DecoderMode,
        seekPrecision: SeekPrecision,
        bufferProfile: BufferProfile,
        transportMode: TransportMode,
        skipSilence: Boolean,
        engineOptions: MythosPlayerController.EngineOptions = MythosPlayerController.EngineOptions(),
        internalPlayerEngine: InternalPlayerEngine = InternalPlayerEngine.AUTO,
        mpvHardwareDecodeMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY,
        volumeBoostPercent: Int = 100,
        subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    ) {
        val s = sessionStore.current ?: return
        lastEngineOptions = engineOptions
        lastPreferredAudioLang = preferredAudioLanguage
        lastSecondaryAudioLang = secondaryAudioLanguage
        lastPreferredSubLang = preferredSubtitleLanguage
        lastMpvHwdecMode = mpvHardwareDecodeMode
        lastVolumeBoostPercent = volumeBoostPercent
        lastSubtitleStyle = subtitleStyle
        _enginePreference.value = internalPlayerEngine
        triedOtherEngineForStream = false

        val resolved = when {
            internalPlayerEngine == InternalPlayerEngine.MPV -> InternalPlayerEngine.MPV
            // `AUTO` keeps ExoPlayer for everything it demuxes well and starts the legacy
            // containers (avi, wmv, flv, mpg, ogv, rmvb...) straight on mpv, which parses them
            // properly; the preference itself is left untouched, so it stays "AUTO".
            internalPlayerEngine == InternalPlayerEngine.AUTO &&
                app.mythos.core.player.StreamPlaybackPolicy.autoEnginePrefersMpv(s.streamUrl) ->
                InternalPlayerEngine.MPV
            else -> InternalPlayerEngine.EXOPLAYER
        }
        launchStreamOnEngine(
            engine = resolved,
            session = s,
            startPositionMs = s.startPositionMs,
            initialSpeed = initialSpeed,
            decoderMode = decoderMode,
            seekPrecision = seekPrecision,
            bufferProfile = bufferProfile,
            transportMode = transportMode,
            skipSilence = skipSilence,
        )
    }

    private fun launchStreamOnEngine(
        engine: InternalPlayerEngine,
        session: ActivePlaybackSession,
        startPositionMs: Long,
        initialSpeed: Float,
        decoderMode: DecoderMode,
        seekPrecision: SeekPrecision,
        bufferProfile: BufferProfile,
        transportMode: TransportMode,
        skipSilence: Boolean,
    ) {
        val actual = if (engine == InternalPlayerEngine.MPV) InternalPlayerEngine.MPV else InternalPlayerEngine.EXOPLAYER
        preBoostMpvSpeed = null
        _activeEngine.value = actual
        if (actual == InternalPlayerEngine.MPV) {
            controller.stopPlayback()
            mpvController.loadStream(
                url = session.streamUrl,
                headers = session.headers,
                startPositionMs = startPositionMs,
                subtitles = session.subtitles,
                initialSpeed = initialSpeed,
                preferredAudioLanguage = lastPreferredAudioLang,
                secondaryAudioLanguage = lastSecondaryAudioLang,
                preferredSubtitleLanguage = lastPreferredSubLang,
                hwdecMode = lastMpvHwdecMode,
                streamHintTitle = session.streamLabel,
                volumeBoostPercent = lastVolumeBoostPercent,
                subtitleStyle = lastSubtitleStyle,
                audioDelayMs = lastEngineOptions.audioDelayMs.toInt(),
                stripSdh = lastEngineOptions.subtitleStripSdh,
            )
        } else {
            mpvController.stopAndRelease()
            controller.loadStream(
                url = session.streamUrl,
                startPositionMs = startPositionMs,
                headers = session.headers,
                subtitles = session.subtitles,
                initialSpeed = initialSpeed,
                preferredAudioLanguage = lastPreferredAudioLang,
                secondaryAudioLanguage = lastSecondaryAudioLang,
                preferredSubtitleLanguage = lastPreferredSubLang,
                decoderMode = decoderMode,
                seekPrecision = seekPrecision,
                bufferProfile = bufferProfile,
                transportMode = transportMode,
                skipSilence = skipSilence,
                engineOptions = lastEngineOptions,
            )
        }
    }

    /**
     * Exact NuvioTV dual-engine startup/runtime failover (`maybeAutoSwitchInternalPlayerOnStartupError`):
     * - Respects explicit `EXOPLAYER` selection (never hijacks into MPV).
     * - Switches `ExoPlayer` -> `MPV` only on genuine codec/container/demuxer/format compatibility errors
     *   (never on HTTP 4xx/5xx, dead hosts, or corrupted png2webp segments where MPV cannot help).
     * - Switches `MPV` -> `ExoPlayer` on any MPV error so ExoPlayer's Fake-Image TS unwrapper, HTTP/2 fallback,
     *   and UA-challenge retries always get a chance.
     */
    fun tryAutoFailoverEngine(resumePositionMs: Long, errorMessage: String? = null): Boolean {
        val s = sessionStore.current ?: return false
        if (triedOtherEngineForStream) return false
        val pref = _enginePreference.value
        val currentlyMpv = _activeEngine.value == InternalPlayerEngine.MPV
        if (!currentlyMpv) {
            if (pref == InternalPlayerEngine.EXOPLAYER || !lastEngineOptions.autoSwitchEngineOnError) {
                return false
            }
            if (!app.mythos.core.player.StreamPlaybackPolicy.shouldAutoFailoverExoToMpv(errorMessage)) {
                return false
            }
        } else if (pref == InternalPlayerEngine.MPV && !lastEngineOptions.autoSwitchEngineOnError) {
            return false
        }
        triedOtherEngineForStream = true
        val target = if (currentlyMpv) {
            InternalPlayerEngine.EXOPLAYER
        } else {
            InternalPlayerEngine.MPV
        }
        launchStreamOnEngine(
            engine = target,
            session = s,
            startPositionMs = resumePositionMs.coerceAtLeast(0L),
            initialSpeed = selectedSpeed.value,
            decoderMode = controller.decoderMode.value,
            seekPrecision = controller.seekPrecision.value,
            bufferProfile = controller.bufferProfile.value,
            transportMode = controller.transportMode.value,
            skipSilence = controller.skipSilence.value,
        )
        return true
    }

    fun switchInternalPlayerEngine(
        engine: InternalPlayerEngine,
        resumePositionMs: Long,
        persist: Boolean = false,
    ) {
        val s = sessionStore.current ?: return
        // `persist = false` is the error card's "just try the other engine" button: it must not
        // rewrite the saved preference, or an explicit ExoPlayer choice silently disappears (and,
        // worse, blocks the automatic engine failover that reads this preference).
        if (persist) {
            _enginePreference.value = engine
            viewModelScope.launch { prefsRepo.setInternalPlayerEngine(engine) }
        }
        val target = if (engine == InternalPlayerEngine.MPV) InternalPlayerEngine.MPV else InternalPlayerEngine.EXOPLAYER
        if (target == _activeEngine.value) return
        triedOtherEngineForStream = false
        launchStreamOnEngine(
            engine = target,
            session = s,
            startPositionMs = resumePositionMs.coerceAtLeast(0L),
            initialSpeed = selectedSpeed.value,
            decoderMode = controller.decoderMode.value,
            seekPrecision = controller.seekPrecision.value,
            bufferProfile = controller.bufferProfile.value,
            transportMode = controller.transportMode.value,
            skipSilence = controller.skipSilence.value,
        )
    }

    fun setAudioDelayMs(delayMs: Long) {
        lastEngineOptions = lastEngineOptions.copy(audioDelayMs = delayMs)
        if (isUsingMpv()) mpvController.setAudioDelayMs(delayMs.toInt()) else controller.setAudioDelayMs(delayMs)
    }

    fun getAudioDelayMs(): Long = lastEngineOptions.audioDelayMs

    fun setStripSdhEnabled(enabled: Boolean) {
        lastEngineOptions = lastEngineOptions.copy(subtitleStripSdh = enabled)
        if (isUsingMpv()) mpvController.applySubtitleStyle(lastSubtitleStyle, enabled) else controller.setStripSdhEnabled(enabled)
    }

    fun setTemporarySubtitlesVisible(visible: Boolean) {
        if (isUsingMpv()) mpvController.setSubtitlesVisible(visible) else controller.setTemporarySubtitlesVisible(visible)
    }

    fun recordAutoPlayedEpisode() {
        sessionStore.consecutiveAutoPlayCount++
    }

    fun resetAutoPlayCount() {
        sessionStore.consecutiveAutoPlayCount = 0
    }

    fun getAutoPlayCount(): Int = sessionStore.consecutiveAutoPlayCount

    fun switchDecoderMode(mode: DecoderMode, persist: Boolean = false) {
        controller.switchDecoderMode(mode)
        if (persist) viewModelScope.launch { prefsRepo.setDecoderMode(mode) }
    }

    fun setSeekPrecision(precision: SeekPrecision, persist: Boolean = false) {
        controller.setSeekPrecision(precision)
        if (persist) viewModelScope.launch { prefsRepo.setSeekPrecision(precision) }
    }

    fun setBufferProfile(profile: BufferProfile, persist: Boolean = false) {
        controller.setBufferProfile(profile)
        if (persist) viewModelScope.launch { prefsRepo.setBufferProfile(profile) }
    }

    fun setTransportMode(mode: TransportMode, persist: Boolean = false) {
        controller.setTransportMode(mode)
        if (persist) viewModelScope.launch { prefsRepo.setTransportMode(mode) }
    }

    fun setSkipSilence(enabled: Boolean, persist: Boolean = false) {
        controller.setSkipSilence(enabled)
        if (persist) viewModelScope.launch { prefsRepo.setSkipSilence(enabled) }
    }

    fun setAnimeShaders(upscale: Boolean, lineSharpen: Boolean, persist: Boolean = false) {
        lastEngineOptions = lastEngineOptions.copy(
            animeUpscaleEnabled = upscale,
            animeLineSharpenEnabled = lineSharpen,
        )
        controller.setAnimeShaders(upscale, lineSharpen)
        if (persist) {
            viewModelScope.launch {
                prefsRepo.updateExtended {
                    it.copy(
                        animeUpscaleEnabled = upscale,
                        animeLineSharpenEnabled = lineSharpen,
                    )
                }
            }
        }
    }

    fun switchHttpTransportFallback() = controller.forceSwitchHttpTransport()

    fun clearDecoderNotice() = controller.clearDecoderNotice()

    fun retry() {
        if (isUsingMpv()) {
            val s = sessionStore.current ?: return
            launchStreamOnEngine(
                engine = InternalPlayerEngine.MPV,
                session = s,
                startPositionMs = mpvController.positionMs.value,
                initialSpeed = selectedSpeed.value,
                decoderMode = controller.decoderMode.value,
                seekPrecision = controller.seekPrecision.value,
                bufferProfile = controller.bufferProfile.value,
                transportMode = controller.transportMode.value,
                skipSilence = controller.skipSilence.value,
            )
        } else {
            controller.retry()
        }
    }
    fun refreshInfo() { if (!isUsingMpv()) controller.refreshPlaybackInfo() }
    fun setVolumeBoost(percent: Int) {
        lastVolumeBoostPercent = percent
        if (isUsingMpv()) mpvController.setVolumeBoostPercent(percent) else controller.setVolumeBoost(percent)
    }
    fun setNightMode(level: NightModeLevel, persist: Boolean = false) {
        controller.setNightMode(level)
        if (persist) viewModelScope.launch { prefsRepo.setNightMode(level) }
    }
    fun saveSubtitleStyle(config: SubtitleStyleConfig) {
        lastSubtitleStyle = config
        if (isUsingMpv()) mpvController.applySubtitleStyle(config, lastEngineOptions.subtitleStripSdh)
        viewModelScope.launch { prefsRepo.updateSubtitleStyle(config) }
    }
    fun setToolbarAlignment(alignment: PlayerBarAlignment) {
        viewModelScope.launch { prefsRepo.setToolbarAlignment(alignment) }
    }
    fun setToolbarLayoutEncoded(encoded: String) {
        viewModelScope.launch { prefsRepo.setToolbarLayoutEncoded(encoded) }
    }
    fun setSeekIncrementSec(sec: Int) = controller.setSeekIncrementSec(sec)

    fun loadSkipSegments(
        enabled: Boolean,
        durationMs: Long = 0L,
        timingOffsetSec: Int = 0,
        animeSkipEnabled: Boolean = false,
        animeSkipClientId: String = "",
        introDbApiKey: String = "",
        preferredAnimeSource: String = "IMDB",
    ) {
        val s = sessionStore.current ?: return
        if (!enabled || s.mediaId.isBlank() || s.mediaType.equals("live", ignoreCase = true)) {
            _skipIntervals.value = emptyList()
            return
        }
        val offsetMs = timingOffsetSec.coerceIn(-15, 15) * 1_000L
        fun shiftInterval(seg: SkipInterval): SkipInterval {
            if (offsetMs == 0L) return seg
            val maxEnd = if (durationMs > 0L) durationMs else Long.MAX_VALUE
            val newStart = (seg.startMs + offsetMs).coerceIn(0L, maxEnd)
            val newEnd = (seg.endMs + offsetMs).coerceIn(newStart, maxEnd)
            return seg.copy(startMs = newStart, endMs = newEnd)
        }
        val embedded = buildList {
            val recapEnd = s.recapEndSec
            val introStart = s.introStartSec
            val introEnd = s.introEndSec
            val outroStart = s.outroStartSec
            if (recapEnd != null && recapEnd > 5) {
                add(SkipInterval(0L, recapEnd * 1_000L, SkipSegmentType.RECAP, "addon"))
            }
            if (introStart != null && introEnd != null && introEnd > introStart) {
                add(SkipInterval(introStart * 1_000L, introEnd * 1_000L, SkipSegmentType.INTRO, "addon"))
            }
            if (outroStart != null && outroStart > 0 && durationMs > outroStart * 1_000L) {
                val type = if (s.mediaType.equals("movie", ignoreCase = true)) SkipSegmentType.MOVIE_CREDITS else SkipSegmentType.OUTRO
                add(SkipInterval(outroStart * 1_000L, durationMs, type, "addon"))
            }
        }
        val durBucket = if (durationMs > 0L) durationMs / 60_000L else 0L
        val key = "${s.mediaId}:${s.mediaType}:${s.seasonNumber ?: -1}:${s.episodeNumber ?: -1}:$durBucket:$timingOffsetSec:$animeSkipEnabled:${animeSkipClientId.take(6)}:${introDbApiKey.take(6)}:$preferredAnimeSource"
        if (key == lastSkipFetchKey) return
        lastSkipFetchKey = key
        if (embedded.isNotEmpty() && _skipIntervals.value.isEmpty()) {
            _skipIntervals.value = embedded.map(::shiftInterval).filter { it.endMs > it.startMs }
        }
        viewModelScope.launch {
            val remote = skipSegmentsClient.fetchSegments(
                mediaId = s.mediaId,
                mediaType = s.mediaType,
                seasonNumber = s.seasonNumber,
                episodeNumber = s.episodeNumber,
                durationMs = durationMs,
                animeSkipEnabled = animeSkipEnabled,
                animeSkipClientId = animeSkipClientId,
                introDbApiKey = introDbApiKey,
                preferredAnimeSource = preferredAnimeSource,
            )
            val merged = SkipIntervalRules.mergeByPriority(
                theIntroDb = remote,
                introDb = embedded,
                aniSkip = emptyList(),
                isMovie = s.mediaType.equals("movie", ignoreCase = true),
            )
            if (lastSkipFetchKey == key) {
                _skipIntervals.value = merged.map(::shiftInterval).filter { it.endMs > it.startMs }
            }
        }
    }

    private var preloadedNextEpKey: String = ""

    fun preloadNextEpisodeSkipSegments(
        nextSeason: Int?,
        nextEpisode: Int?,
        animeSkipEnabled: Boolean,
        animeSkipClientId: String,
        introDbApiKey: String,
        preferredAnimeSource: String,
    ) {
        val s = sessionStore.current ?: return
        val key = "${s.mediaId}:${nextSeason ?: -1}:${nextEpisode ?: -1}"
        if (key == preloadedNextEpKey || s.mediaId.isBlank() || s.mediaType.equals("live", true)) return
        preloadedNextEpKey = key
        viewModelScope.launch {
            skipSegmentsClient.fetchSegments(
                mediaId = s.mediaId,
                mediaType = s.mediaType,
                seasonNumber = nextSeason,
                episodeNumber = nextEpisode,
                durationMs = 0L,
                animeSkipEnabled = animeSkipEnabled,
                animeSkipClientId = animeSkipClientId,
                introDbApiKey = introDbApiKey,
                preferredAnimeSource = preferredAnimeSource,
            )
        }
    }

    fun submitIntroSegment(
        startMs: Long,
        endMs: Long,
        apiKey: String,
        onResult: (Boolean) -> Unit,
    ) {
        val s = sessionStore.current ?: run { onResult(false); return }
        viewModelScope.launch {
            val ok = skipSegmentsClient.submitIntroDbSegment(
                imdbId = s.mediaId.substringBefore(':'),
                season = s.seasonNumber,
                episode = s.episodeNumber,
                segmentType = "intro",
                startSec = startMs.coerceAtLeast(0L) / 1_000.0,
                endSec = endMs.coerceAtLeast(0L) / 1_000.0,
                apiKey = apiKey,
            )
            onResult(ok)
        }
    }

    fun hasNextFallbackSource(): Boolean = sessionStore.current?.fallbackStreams?.isNotEmpty() == true
    fun switchToSource(
        candidate: FallbackStreamCandidate,
        resumePositionMs: Long,
        preferredAudioLanguage: String,
        secondaryAudioLanguage: String,
        preferredSubtitleLanguage: String,
    ) {
        val cur = sessionStore.current ?: return
        val pool = cur.allSources.ifEmpty {
            listOf(
                FallbackStreamCandidate(
                    url = cur.streamUrl,
                    headers = cur.headers,
                    providerName = cur.providerName,
                    streamLabel = cur.streamLabel,
                    subtitles = cur.subtitles,
                ),
            ) + cur.fallbackStreams
        }
        val updated = cur.copy(
            streamUrl = candidate.url,
            headers = candidate.headers,
            subtitles = candidate.subtitles.ifEmpty { cur.subtitles },
            providerName = candidate.providerName,
            streamLabel = candidate.streamLabel,
            startPositionMs = resumePositionMs.coerceAtLeast(0L),
            fallbackStreams = pool.filter { it.url != candidate.url }.take(8),
            allSources = pool,
        )
        sessionStore.current = updated
        lastPreferredAudioLang = preferredAudioLanguage
        lastSecondaryAudioLang = secondaryAudioLanguage
        lastPreferredSubLang = preferredSubtitleLanguage
        triedOtherEngineForStream = false
        launchStreamOnEngine(
            engine = _activeEngine.value,
            session = updated,
            startPositionMs = updated.startPositionMs,
            initialSpeed = selectedSpeed.value,
            decoderMode = controller.decoderMode.value,
            seekPrecision = controller.seekPrecision.value,
            bufferProfile = controller.bufferProfile.value,
            transportMode = controller.transportMode.value,
            skipSilence = controller.skipSilence.value,
        )
    }
    fun switchToNextFallbackSource(
        resumePositionMs: Long,
        preferredAudioLanguage: String,
        secondaryAudioLanguage: String,
        preferredSubtitleLanguage: String,
    ): FallbackStreamCandidate? {
        val cur = sessionStore.current ?: return null
        val next = cur.fallbackStreams.firstOrNull() ?: return null
        val remaining = cur.fallbackStreams.drop(1)
        val pool = cur.allSources.ifEmpty {
            listOf(
                FallbackStreamCandidate(
                    url = cur.streamUrl,
                    headers = cur.headers,
                    providerName = cur.providerName,
                    streamLabel = cur.streamLabel,
                    subtitles = cur.subtitles,
                ),
            ) + cur.fallbackStreams
        }
        val updated = cur.copy(
            streamUrl = next.url,
            headers = next.headers,
            subtitles = next.subtitles.ifEmpty { cur.subtitles },
            providerName = next.providerName,
            streamLabel = next.streamLabel,
            startPositionMs = resumePositionMs.coerceAtLeast(0L),
            fallbackStreams = remaining,
            allSources = pool,
        )
        sessionStore.current = updated
        lastPreferredAudioLang = preferredAudioLanguage
        lastSecondaryAudioLang = secondaryAudioLanguage
        lastPreferredSubLang = preferredSubtitleLanguage
        triedOtherEngineForStream = false
        launchStreamOnEngine(
            engine = _activeEngine.value,
            session = updated,
            startPositionMs = updated.startPositionMs,
            initialSpeed = selectedSpeed.value,
            decoderMode = controller.decoderMode.value,
            seekPrecision = controller.seekPrecision.value,
            bufferProfile = controller.bufferProfile.value,
            transportMode = controller.transportMode.value,
            skipSilence = controller.skipSilence.value,
        )
        return next
    }
    fun selectQuality(option: QualityOption) = controller.selectQuality(option)
    fun selectAudio(option: TrackOption) {
        if (isUsingMpv()) mpvController.selectAudioTrack(option) else controller.selectAudioTrack(option)
    }
    fun selectSubtitle(option: TrackOption) {
        if (isUsingMpv()) mpvController.selectSubtitleTrack(option) else controller.selectSubtitleTrack(option)
    }
    fun setSpeed(speed: Float) {
        if (isUsingMpv()) mpvController.setSpeed(speed) else controller.setPlaybackSpeed(speed)
    }
    fun setTemporaryBoostSpeed(boostSpeed: Float?) {
        if (isUsingMpv()) {
            if (boostSpeed != null) {
                if (preBoostMpvSpeed == null) preBoostMpvSpeed = mpvController.selectedSpeed.value
                mpvController.setSpeed(boostSpeed)
            } else {
                val restore = preBoostMpvSpeed ?: selectedSpeed.value
                preBoostMpvSpeed = null
                mpvController.setSpeed(restore)
            }
        } else {
            controller.setTemporaryBoostSpeed(boostSpeed)
        }
    }

    fun addExternalSubtitle(url: String, label: String = "External") {
        val clean = url.trim()
        if (clean.isBlank()) return
        val input = ExternalSubtitleInput(url = clean, language = "und", label = label.ifBlank { "External" })
        if (isUsingMpv()) {
            mpvController.addExternalSubtitle(input)
        } else {
            controller.addExternalSubtitleAtRuntime(input)
        }
    }

    fun applySubtitleOffset(offsetMs: Long, onResult: (Int) -> Unit) {
        // libmpv applies the offset as a live `sub-delay` property for embedded and external
        // tracks alike. The ExoPlayer path instead rewrites every external subtitle file, so
        // sending the slider there while MPV owns playback downloaded subtitles for nothing and
        // left the offset with no audible or visible effect.
        if (isUsingMpv()) {
            mpvController.setSubtitleDelayMs(offsetMs.toInt())
            onResult(mpvController.subtitleTracks.value.count { !it.isOff })
            return
        }
        viewModelScope.launch {
            val count = controller.applyExternalSubtitleOffset(offsetMs)
            onResult(count)
        }
    }

    fun saveProgress(
        profileId: String,
        positionMs: Long,
        durationMs: Long,
        thresholdPercent: Int,
        ended: Boolean,
        privateViewing: Boolean,
        rewatchMode: app.mythos.core.model.RewatchTrackMode = app.mythos.core.model.RewatchTrackMode.OFF,
        smartDownloadsAutoDelete: Boolean = false,
        smartDownloadsAutoNext: Boolean = false,
        appContext: android.content.Context? = null,
    ) {
        if (privateViewing) return
        val s = sessionStore.current ?: return
        if (s.mediaId.isBlank() || s.mediaType == "live") return
        val watched = controller.shouldMarkWatched(positionMs, durationMs, thresholdPercent, ended, privateViewing)
        val pid = profileId.ifBlank { "default" }
        // Use persistScope so the final resume point survives ViewModel.onCleared() cancelling viewModelScope.
        persistScope.launch {
            try {
                // Single indexed row instead of `observeHistory(pid).first()`: the old call
                // collected the profile's entire watch history on every save.
                val existing = runCatching {
                    watchProgressDao.getEntry(pid, s.mediaId, s.episodeKey)
                }.getOrNull()
                val alreadyCompleted = existing?.isWatched == true
                if (!app.mythos.core.model.NuvioBehaviorPolicies.shouldRecordRewatch(
                        mode = rewatchMode,
                        alreadyCompleted = alreadyCompleted,
                        ended = ended,
                        reachedWatchedThreshold = watched,
                    )
                ) {
                    return@launch
                }
                if (alreadyCompleted && (ended || watched) && appContext != null) {
                    val rwKey = "${pid}_${s.mediaId}_${s.episodeKey}"
                    // Progress is saved every 15 s, so this used to add one rewatch per tick: a
                    // single rewatch could be counted twenty times.
                    if (rewatchCountedKey != rwKey) {
                        rewatchCountedKey = rwKey
                        val rwPrefs = appContext.getSharedPreferences("mythos_rewatches", android.content.Context.MODE_PRIVATE)
                        rwPrefs.edit().putInt(rwKey, rwPrefs.getInt(rwKey, 0) + 1).apply()
                    }
                }
                watchProgressDao.upsert(
                    WatchProgressEntity(
                        profileId = pid,
                        mediaId = s.mediaId,
                        episodeKey = s.episodeKey,
                        positionMs = positionMs.coerceAtLeast(0L),
                        durationMs = durationMs.coerceAtLeast(0L),
                        updatedAtEpochMs = System.currentTimeMillis(),
                        isWatched = watched,
                        lastStreamUrl = s.streamUrl,
                        genreTag = s.mediaType,
                    ),
                )
                if (watched && appContext != null) {
                    if (smartDownloadsAutoDelete) {
                        app.mythos.core.downloads.MythosDownloadManager.removeWatchedDownload(
                            context = appContext,
                            mediaId = s.mediaId,
                            episodeKey = s.episodeKey,
                        )
                    }
                    val nextEp = s.nextEpisode
                    if (smartDownloadsAutoNext && nextEp != null) {
                        val pendingKey = "next_${s.mediaId}_${nextEp.videoId}"
                        appContext.getSharedPreferences("mythos_smart_dl_pending", android.content.Context.MODE_PRIVATE)
                            .edit()
                            .putString(pendingKey, "${nextEp.seasonNumber}:${nextEp.episodeNumber}:${nextEp.title}")
                            .apply()
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Best-effort persistence: never crash the app on transient SQLite errors during exit.
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        controller.stopPlayback()
        controller.stopMediaSessionService()
        mpvController.stopAndRelease()
    }
}
