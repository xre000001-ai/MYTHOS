package app.mythos.core.player.mpv

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.player.StreamPlaybackPolicy
import `is`.xyz.mpv.MPV
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.Utils
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

internal const val MPV_TRACK_LIST_PROPERTY = "track-list"
internal const val MPV_CHAPTER_LIST_PROPERTY = "chapter-list"
internal const val MPV_SID_PROPERTY = "sid"
internal const val MPV_SUB_TEXT_PROPERTY = "sub-text"

enum class MpvAspectMode {
    ORIGINAL,
    FULL_SCREEN,
    STRETCH,
    SLIGHT_ZOOM,
    CINEMA_ZOOM,
    VERTICAL_STRETCH,
    HORIZONTAL_STRETCH;

    companion object {
        fun fromMedia3ResizeMode(resizeMode: Int): MpvAspectMode = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> FULL_SCREEN
            AspectRatioFrameLayout.RESIZE_MODE_FILL -> STRETCH
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT -> VERTICAL_STRETCH
            AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH -> HORIZONTAL_STRETCH
            else -> ORIGINAL
        }
    }
}

data class MpvChapter(
    val startMs: Long,
    val title: String? = null,
)

data class MpvMediaInfo(
    val videoCodec: String,
    val audioCodec: String,
    val widthPx: Int,
    val heightPx: Int,
    val fps: Float,
    val audioChannels: Int,
    val audioLanguage: String,
    val hwdecCurrent: String,
    val videoBitrateKbps: Int,
)

/**
 * Direct port of NuvioTV's NuvioMpvSurfaceView (GPL-3.0) backed by
 * `io.github.abdallahmehiz:mpv-android-lib:0.2.2` (`is.xyz.mpv.MPV`).
 */
@OptIn(UnstableApi::class)
class MythosMpvSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : MythosBaseMpvView(context, attrs) {

    private var initialized = false
    private val playbackFailure = AtomicReference<String?>(null)
    private val trackRefreshGate = MpvTrackRefreshGate()
    private val failureObserver = object : MPV.EventObserver {
        override fun event(eventId: Int, data: MPVNode) {
            if (eventId == MPV.mpvEvent.MPV_EVENT_END_FILE) {
                mpvPlaybackFailure(data)?.let(playbackFailure::set)
            }
        }
        override fun eventProperty(property: String) {
            if (property == MPV_TRACK_LIST_PROPERTY || property == MPV_SID_PROPERTY) {
                trackRefreshGate.markStale()
            }
        }
        override fun eventProperty(property: String, value: Long) = Unit
        override fun eventProperty(property: String, value: Boolean) = Unit
        override fun eventProperty(property: String, value: String) {
            if (property == MPV_SID_PROPERTY) {
                trackRefreshGate.markStale()
            }
        }
        override fun eventProperty(property: String, value: Double) = Unit
        override fun eventProperty(property: String, value: MPVNode) {
            if (property == MPV_TRACK_LIST_PROPERTY) {
                trackRefreshGate.markStale()
            }
        }
    }

    fun consumePlaybackFailure(): String? = playbackFailure.getAndSet(null)
    fun hasStaleTracks(): Boolean = trackRefreshGate.isStale

    private var hasQueuedInitialMedia = false
    private var lastMediaRequestKey: String? = null
    private var pendingInitialMediaUrl: String? = null
    private var pendingInitialStartOption: String? = null
    private var deferredLoadUntilSurface: Boolean = false
    private var requestedMediaUrl: String? = null
    private var pathAtMediaRequest: String? = null
    private var hardwareDecodeMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY
    private var hi10pGnextSoftwareFallbackActive = false
    private var appliedHi10pGnextSoftwareFallback: Boolean? = null
    private var cachedTrackList: MpvTrackListCache? = null
    private var currentAspectMode: MpvAspectMode = MpvAspectMode.ORIGINAL
    private var pendingAspectRetryCount = 0
    private var lastAppliedSubtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig()
    private val aspectReapplyRunnable = Runnable {
        applyAspectModeInternal(currentAspectMode, allowRetry = true)
    }

    fun ensureInitialized() {
        if (initialized) return
        Utils.copyAssets(context)
        initialize(
            configDir = context.filesDir.path,
            cacheDir = context.cacheDir.path,
        )
        initialized = true
        mpv.addObserver(failureObserver)
    }

    fun setMedia(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long = 0L,
        startPercent: Float? = null,
    ) {
        playbackFailure.set(null)
        ensureInitialized()
        val percentStart = startPercent?.takeIf { startPositionMs <= 0L && it > 0f && it < 100f }
        val requestKey = buildMediaRequestKey(url = url, headers = headers) +
            "#start=${startPositionMs.coerceAtLeast(0L)}" +
            (percentStart?.let { "#startPercent=$it" } ?: "")
        if (hasQueuedInitialMedia && requestKey == lastMediaRequestKey) {
            return
        }
        applyHeaders(headers)
        markMediaRequested(url)
        val startValue = when {
            startPositionMs > 0L -> String.format(Locale.US, "+%.3f", startPositionMs / 1000.0)
            percentStart != null -> String.format(Locale.US, "%.4f%%", percentStart)
            else -> null
        }
        val startOption = startValue?.let {
            buildList {
                add("start=$it")
                // Avoid decoding forward from a distant keyframe before showing resumed Hi10P video.
                if (hi10pGnextSoftwareFallbackActive) add("hr-seek=no")
            }.joinToString(",")
        }
        if (startOption != null && holder.surface?.isValid == true) {
            ensureSurfaceAttachedIfAlreadyAvailable()
            loadFileWithOptions(url, startOption)
            hasQueuedInitialMedia = true
            pendingInitialMediaUrl = null
            pendingInitialStartOption = null
            deferredLoadUntilSurface = false
        } else if (startOption != null) {
            pendingInitialMediaUrl = url
            pendingInitialStartOption = startOption
            deferredLoadUntilSurface = true
            hasQueuedInitialMedia = true
        } else if (hasQueuedInitialMedia) {
            pendingInitialMediaUrl = null
            pendingInitialStartOption = null
            if (holder.surface?.isValid == true) {
                ensureSurfaceAttachedIfAlreadyAvailable()
                mpv.command("loadfile", url, "replace")
                deferredLoadUntilSurface = false
            } else {
                playFile(url)
                deferredLoadUntilSurface = true
            }
        } else {
            pendingInitialMediaUrl = null
            pendingInitialStartOption = null
            playFile(url)
            ensureSurfaceAttachedIfAlreadyAvailable()
            deferredLoadUntilSurface = holder.surface?.isValid != true
            hasQueuedInitialMedia = true
        }
        lastMediaRequestKey = requestKey
        trackRefreshGate.markStale()
        applyDefaultTrackSelectionForNewLoad()
        scheduleAspectModeRefresh(resetRetryCount = true)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        super.surfaceCreated(holder)
        deferredLoadUntilSurface = false
        val url = pendingInitialMediaUrl ?: return
        val startOption = pendingInitialStartOption
        pendingInitialMediaUrl = null
        pendingInitialStartOption = null
        if (startOption != null) {
            loadFileWithOptions(url, startOption)
        } else {
            mpv.command("loadfile", url, "replace")
        }
    }

    private fun loadFileWithOptions(url: String, options: String) {
        mpv.command("loadfile", url, "replace", LOADFILE_DEFAULT_INDEX, options)
    }

    private fun ensureSurfaceAttachedIfAlreadyAvailable() {
        val surface = holder.surface
        if (surface?.isValid == true) {
            mpv.attachSurface(surface)
            mpv.setOptionString("force-window", "yes")
            val w = width
            val h = height
            if (w > 0 && h > 0) {
                mpv.setPropertyString("android-surface-size", "${w}x$h")
            }
        }
    }

    private fun applyDefaultTrackSelectionForNewLoad() {
        if (!initialized) return
        runCatching {
            mpv.setPropertyString("vid", "auto")
            mpv.setPropertyString("aid", "auto")
        }
    }

    fun setPaused(paused: Boolean) {
        if (!initialized) return
        runCatching { mpv.setPropertyBoolean("pause", paused) }
    }

    fun isPlayingNow(): Boolean {
        if (!initialized) return false
        return runCatching {
            mpv.getPropertyBoolean("pause") == false &&
                mpv.getPropertyBoolean("idle-active") != true &&
                mpv.getPropertyBoolean("eof-reached") != true
        }.getOrDefault(false)
    }

    fun isPausedForCacheNow(): Boolean {
        if (!initialized) return false
        return runCatching { mpv.getPropertyBoolean("paused-for-cache") == true }.getOrDefault(false)
    }

    fun demuxerCacheDurationSec(): Double {
        if (!initialized) return 0.0
        return runCatching { mpv.getPropertyDouble("demuxer-cache-duration") ?: 0.0 }.getOrDefault(0.0)
    }

    fun isCoreIdleNow(): Boolean {
        if (!initialized) return false
        return runCatching { mpv.getPropertyBoolean("idle-active") == true }.getOrDefault(false)
    }

    fun isWaitingForSurface(): Boolean = pendingInitialMediaUrl != null || deferredLoadUntilSurface

    fun markMediaRequested(url: String) {
        val currentPath = if (initialized) runCatching { mpv.getPropertyString("path") }.getOrNull() else null
        pathAtMediaRequest = mpvPathBaselineForRequest(
            url = url,
            requestedUrl = requestedMediaUrl,
            pathAtRequest = pathAtMediaRequest,
            currentPath = currentPath,
        )
        requestedMediaUrl = url
        cachedTrackList = null
    }

    fun isPositionFromRequestedMedia(): Boolean {
        if (!initialized) return false
        return isMpvPositionFromMediaRequest(
            requestedUrl = requestedMediaUrl,
            pathAtRequest = pathAtMediaRequest,
            currentPath = runCatching { mpv.getPropertyString("path") }.getOrNull(),
        )
    }

    fun isEofReached(): Boolean {
        if (!initialized) return false
        return runCatching { mpv.getPropertyBoolean("eof-reached") == true }.getOrDefault(false)
    }

    fun seekToMs(positionMs: Long) {
        if (!initialized) return
        val seconds = positionMs.coerceAtLeast(0L) / 1000.0
        runCatching { mpv.setPropertyDouble("time-pos", seconds) }
    }

    fun seekToMsExact(positionMs: Long) {
        if (!initialized) return
        val seconds = String.format(Locale.US, "%.3f", positionMs.coerceAtLeast(0L) / 1000.0)
        runCatching { mpv.command("seek", seconds, "absolute+exact") }
            .onFailure { Log.w(TAG, "Exact seek failed: ${it.message}") }
    }

    fun currentPositionMs(): Long {
        if (!initialized) return 0L
        return runCatching {
            val timePos = mpv.getPropertyDouble("time-pos/full")
                ?: mpv.getPropertyDouble("time-pos")
                ?: 0.0
            val seconds = mpvPlaybackPositionSec(
                timePosSec = timePos,
                audioPtsSec = mpv.getPropertyDouble("audio-pts"),
                seeking = mpv.getPropertyBoolean("seeking") == true,
                audioDelaySec = mpv.getPropertyDouble("audio-delay") ?: 0.0,
            )
            (seconds * 1000.0).roundToLong().coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun durationMs(): Long {
        if (!initialized) return 0L
        return runCatching {
            val seconds = mpv.getPropertyDouble("duration/full") ?: 0.0
            (seconds * 1000.0).roundToLong().coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun isLiveStreamNow(): Boolean {
        if (!initialized) return false
        return runCatching { mpv.getPropertyBoolean("seekable") == false }.getOrDefault(false)
    }

    fun hasVideoTrackSelectedNow(): Boolean {
        if (!initialized) return false
        val vid = runCatching { mpv.getPropertyString("vid")?.trim() }.getOrNull()
        return !vid.isNullOrBlank() && !vid.equals("no", ignoreCase = true)
    }

    fun setPlaybackSpeed(speed: Float) {
        if (!initialized) return
        runCatching { mpv.setPropertyDouble("speed", speed.coerceIn(0.25f, 4.0f).toDouble()) }
    }

    fun applyVolumePercent(percent: Int) {
        if (!initialized) return
        runCatching {
            mpv.setPropertyDouble("volume", percent.toDouble().coerceIn(0.0, MPV_MAX_VOLUME_PERCENT))
        }
    }

    fun applyAudioAmplificationDb(db: Int) {
        if (!initialized) return
        val clampedDb = db.coerceIn(-12, 12)
        val linearScale = 10.0.pow(clampedDb / 20.0)
        val targetVolumePercent = (100.0 * linearScale).coerceIn(0.0, MPV_MAX_VOLUME_PERCENT)
        runCatching { mpv.setPropertyDouble("volume", targetVolumePercent) }
    }

    fun applyAudioLanguagePreferences(languages: List<String>) {
        if (!initialized) return
        val normalized = languages.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct()
        runCatching {
            mpv.setPropertyString("alang", normalized.joinToString(","))
            mpv.setPropertyString("aid", "auto")
        }
    }

    fun applyHardwareDecodeMode(mode: MpvHardwareDecodeMode) {
        hardwareDecodeMode = mode
        if (!initialized || hi10pGnextSoftwareFallbackActive) return
        runCatching { mpv.setPropertyString("hwdec", mode.toMpvHwdecValue()) }
    }

    fun applyHi10pGnextSoftwareFallback(active: Boolean) {
        hi10pGnextSoftwareFallbackActive = active
        if (!initialized || appliedHi10pGnextSoftwareFallback == active) return
        runCatching {
            val videoOutput = if (active) MPV_VIDEO_OUTPUT_GPU_NEXT else MPV_VIDEO_OUTPUT_GPU
            val hardwareDecoder = if (active) MPV_HWDEC_DISABLED else hardwareDecodeMode.toMpvHwdecValue()
            setVo(videoOutput)
            mpv.setPropertyString("vo", videoOutput)
            mpv.setPropertyString("hwdec", hardwareDecoder)
            appliedHi10pGnextSoftwareFallback = active
        }
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        if (!initialized) return
        runCatching { mpv.setPropertyDouble("sub-delay", delayMs / 1000.0) }
    }

    fun setAudioDelayMs(delayMs: Int) {
        if (!initialized) return
        runCatching { mpv.setPropertyDouble("audio-delay", delayMs / 1000.0) }
    }

    fun setSubtitlesVisible(visible: Boolean) {
        if (!initialized) return
        runCatching { mpv.setPropertyBoolean("sub-visibility", visible) }
    }

    fun applyAspectMode(mode: MpvAspectMode) {
        currentAspectMode = mode
        pendingAspectRetryCount = 0
        removeCallbacks(aspectReapplyRunnable)
        applyAspectModeInternal(mode, allowRetry = true)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == oldw && h == oldh) return
        pendingAspectRetryCount = 0
        removeCallbacks(aspectReapplyRunnable)
        post { applyAspectModeInternal(currentAspectMode, allowRetry = true) }
    }

    private fun applyAspectModeInternal(mode: MpvAspectMode, allowRetry: Boolean) {
        val viewAspect = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0f
        val videoAspect = readVideoAspectRatio()
        val (sx, sy) = resolveAspectScale(mode = mode, viewAspect = viewAspect, videoAspect = videoAspect)
        scaleX = sx
        scaleY = sy
        if (
            allowRetry &&
            (mode == MpvAspectMode.FULL_SCREEN || mode == MpvAspectMode.STRETCH ||
                mode == MpvAspectMode.VERTICAL_STRETCH || mode == MpvAspectMode.HORIZONTAL_STRETCH) &&
            (viewAspect <= 0f || videoAspect == null || videoAspect <= 0f)
        ) {
            scheduleAspectModeRefresh(resetRetryCount = false)
        }
    }

    private fun scheduleAspectModeRefresh(resetRetryCount: Boolean) {
        if (resetRetryCount) pendingAspectRetryCount = 0
        removeCallbacks(aspectReapplyRunnable)
        if (pendingAspectRetryCount >= MAX_ASPECT_RETRY_COUNT) return
        val delayMs = if (pendingAspectRetryCount == 0) 0L else ASPECT_RETRY_DELAY_MS
        pendingAspectRetryCount += 1
        postDelayed(aspectReapplyRunnable, delayMs)
    }

    fun applySubtitleStyle(style: SubtitleStyleConfig, stripSdh: Boolean = false) {
        lastAppliedSubtitleStyle = style
        if (!initialized) return
        runCatching {
            val codec = mpv.getPropertyString("current-tracks/sub/codec")?.lowercase(Locale.US)
            val isAss = codec == "ass" || codec == "ssa"
            val scale = (style.fontSizeSp / 22.0).coerceIn(0.5, 3.0)
            val bgAlpha = (style.backgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
            val bgArgb = (bgAlpha shl 24) or 0x000000
            val fgAlpha = (style.textOpacity.coerceIn(0.2f, 1f) * 255).toInt()
            val fgRgb = style.textColorArgb.toInt() and 0x00FFFFFF
            val fgArgb = (fgAlpha shl 24) or fgRgb
            mpv.setPropertyDouble("sub-scale", scale)
            mpv.setPropertyString("sub-color", toMpvColor(fgArgb))
            mpv.setPropertyString("sub-back-color", toMpvColor(bgArgb))
            mpv.setPropertyString("sub-border-style", if (bgAlpha > 0) "background-box" else "outline-and-shadow")
            mpv.setPropertyDouble("sub-shadow-offset", if (bgAlpha > 0) 4.0 else 0.0)
            mpv.setPropertyDouble("sub-pos", (100.0 - style.bottomPaddingFraction * 100.0).coerceIn(60.0, 100.0))
            mpv.setPropertyBoolean("sub-filter-sdh", stripSdh)
            mpv.setPropertyBoolean("sub-filter-sdh-harder", stripSdh)
            if (isAss && style.textColorArgb == 0xFFFFFFFFL && style.backgroundOpacity <= 0.50f) {
                mpv.setPropertyString("sub-ass-override", "no")
            } else if (isAss) {
                mpv.setPropertyString("sub-ass-override", "scale")
            }
        }
    }

    fun readMediaInfo(): MpvMediaInfo? {
        if (!initialized) return null
        return runCatching {
            val vCodec = mpv.getPropertyString("video-codec")?.trim().orEmpty()
                .ifBlank { mpv.getPropertyString("current-tracks/video/codec")?.trim().orEmpty() }
            val aCodec = mpv.getPropertyString("audio-codec-name")?.trim().orEmpty()
                .ifBlank { mpv.getPropertyString("current-tracks/audio/codec")?.trim().orEmpty() }
            val w = mpv.getPropertyInt("video-params/w") ?: mpv.getPropertyInt("video-out-params/dw") ?: 0
            val h = mpv.getPropertyInt("video-params/h") ?: mpv.getPropertyInt("video-out-params/dh") ?: 0
            val fps = (mpv.getPropertyDouble("estimated-vf-fps")
                ?: mpv.getPropertyDouble("container-fps")
                ?: 0.0).toFloat()
            val channels = mpv.getPropertyInt("current-tracks/audio/demux-channel-count")
                ?: mpv.getPropertyInt("audio-params/channel-count")
                ?: 0
            val aLang = mpv.getPropertyString("current-tracks/audio/lang")?.trim().orEmpty()
            val hwdec = mpv.getPropertyString("hwdec-current")?.trim().orEmpty()
            val bitrateBps = mpv.getPropertyDouble("video-bitrate") ?: 0.0
            MpvMediaInfo(
                videoCodec = vCodec.ifBlank { "—" },
                audioCodec = aCodec.ifBlank { "—" },
                widthPx = w,
                heightPx = h,
                fps = fps,
                audioChannels = channels,
                audioLanguage = aLang,
                hwdecCurrent = hwdec,
                videoBitrateKbps = (bitrateBps / 1000.0).toInt().coerceAtLeast(0),
            )
        }.getOrNull()
    }

    fun selectAudioTrackById(trackId: Int): Boolean {
        if (!initialized) return false
        return runCatching {
            mpv.setPropertyInt("aid", trackId)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun selectSubtitleTrackById(trackId: Int): Boolean {
        if (!initialized) return false
        return runCatching {
            mpv.setPropertyBoolean("sub-visibility", true)
            mpv.setPropertyInt("sid", trackId)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun disableSubtitles(): Boolean {
        if (!initialized) return false
        return runCatching {
            mpv.setPropertyString("sid", "no")
            mpv.setPropertyBoolean("sub-visibility", false)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun addAndSelectExternalSubtitle(
        url: String,
        title: String? = null,
        language: String? = null,
    ): Boolean {
        if (!initialized || url.isBlank()) return false
        return runCatching {
            val safeTitle = title?.takeIf { it.isNotBlank() }
            val safeLanguage = language?.takeIf { it.isNotBlank() }
            when {
                safeTitle != null && safeLanguage != null ->
                    mpv.command("sub-add", url, "select", safeTitle, safeLanguage)
                safeTitle != null ->
                    mpv.command("sub-add", url, "select", safeTitle)
                else ->
                    mpv.command("sub-add", url, "select")
            }
            mpv.setPropertyBoolean("sub-visibility", true)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun applySubtitleLanguagePreferences(preferred: String, secondary: String? = null) {
        if (!initialized) return
        val languages = listOfNotNull(
            preferred.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
            secondary?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
        )
        if (languages.isEmpty()) {
            disableSubtitles()
            return
        }
        runCatching { mpv.setPropertyString("slang", languages.joinToString(",")) }
    }

    fun readTrackSnapshot(): MpvTrackSnapshot {
        if (!initialized) return MpvTrackSnapshot(emptyList(), emptyList())
        trackRefreshGate.onRefreshStarted()
        val trackCount = runCatching { mpv.getPropertyInt("track-list/count") ?: 0 }.getOrDefault(0)
        if (trackCount <= 0) return MpvTrackSnapshot(emptyList(), emptyList())

        val path = runCatching { mpv.getPropertyString("path") }.getOrNull()
        val cached = cachedTrackList?.takeIf { it.path == path && it.count == trackCount }
        val tracks = if (cached != null && !cached.awaitsChannelCount()) {
            cached.tracks
        } else {
            readTrackList(trackCount).also {
                cachedTrackList = MpvTrackListCache(
                    path = path,
                    count = trackCount,
                    tracks = it,
                    channelCountRetriesLeft = cached?.let { prev -> prev.channelCountRetriesLeft - 1 }
                        ?: TRACK_CHANNEL_COUNT_RETRIES,
                )
            }
        }
        val selectedAudioId = runCatching {
            mpv.getPropertyString("aid")?.toIntOrNull() ?: mpv.getPropertyInt("current-tracks/audio/id")
        }.getOrNull()
        val selectedSubId = runCatching {
            mpv.getPropertyString("sid")?.toIntOrNull() ?: mpv.getPropertyInt("current-tracks/sub/id")
        }.getOrNull()
        return MpvTrackSnapshot(
            audioTracks = tracks.filter { it.type == "audio" }
                .map { it.copy(isSelected = it.id == selectedAudioId) },
            subtitleTracks = tracks.filter { it.type == "sub" }
                .map { it.copy(isSelected = it.id == selectedSubId) },
        )
    }

    private fun readTrackList(trackCount: Int): List<MpvTrack> {
        val tracks = mutableListOf<MpvTrack>()
        for (i in 0 until trackCount) {
            val type = runCatching { mpv.getPropertyString("track-list/$i/type")?.lowercase() }.getOrNull() ?: continue
            if (type != "audio" && type != "sub") continue
            val id = runCatching { mpv.getPropertyInt("track-list/$i/id") }.getOrNull() ?: continue
            val language = runCatching { mpv.getPropertyString("track-list/$i/lang")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val title = runCatching { mpv.getPropertyString("track-list/$i/title")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val codec = runCatching { mpv.getPropertyString("track-list/$i/codec")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val external = runCatching { mpv.getPropertyBoolean("track-list/$i/external") == true }.getOrDefault(false)
            if (type == "audio") {
                val ch = runCatching {
                    mpv.getPropertyInt("track-list/$i/demux-channel-count")
                        ?: mpv.getPropertyInt("track-list/$i/audio-channels")
                        ?: mpv.getPropertyInt("track-list/$i/channels")
                }.getOrNull()
                tracks += MpvTrack(
                    id = id,
                    type = type,
                    name = title ?: language ?: "Audio $id",
                    language = language,
                    codec = codec,
                    channelCount = ch,
                    isSelected = false,
                    isForced = false,
                    isExternal = external,
                )
            } else {
                val forced = runCatching { mpv.getPropertyBoolean("track-list/$i/forced") == true }.getOrDefault(false) ||
                    listOfNotNull(title, language).any { it.contains("forced", ignoreCase = true) }
                tracks += MpvTrack(
                    id = id,
                    type = type,
                    name = title ?: language ?: "Subtitle $id",
                    language = language,
                    codec = codec,
                    channelCount = null,
                    isSelected = false,
                    isForced = forced,
                    isExternal = external,
                )
            }
        }
        return tracks
    }

    fun readChapters(): List<MpvChapter> {
        if (!initialized) return emptyList()
        val count = runCatching { mpv.getPropertyInt("chapter-list/count") ?: 0 }.getOrDefault(0)
        if (count <= 0) return emptyList()
        return (0 until count).mapNotNull { i ->
            val seconds = runCatching { mpv.getPropertyDouble("chapter-list/$i/time") }.getOrNull() ?: return@mapNotNull null
            MpvChapter(
                startMs = (seconds * 1000.0).roundToLong(),
                title = runCatching { mpv.getPropertyString("chapter-list/$i/title")?.trim()?.takeIf(String::isNotBlank) }.getOrNull(),
            )
        }
    }

    fun releasePlayer() {
        if (!initialized) return
        mpv.removeObserver(failureObserver)
        playbackFailure.set(null)
        removeCallbacks(aspectReapplyRunnable)
        runCatching { destroy() }
            .onFailure { Log.w(TAG, "Failed to destroy libmpv view cleanly: ${it.message}") }
        initialized = false
        hasQueuedInitialMedia = false
        lastMediaRequestKey = null
        pendingInitialMediaUrl = null
        pendingInitialStartOption = null
        deferredLoadUntilSurface = false
        requestedMediaUrl = null
        pathAtMediaRequest = null
        appliedHi10pGnextSoftwareFallback = null
        cachedTrackList = null
    }

    override fun initOptions() {
        mpv.command("apply-profile", "fast")
        mpv.setOptionString("msg-level", "ffmpeg=warn,vd=warn,ad=warn,vo=warn,ao=warn,demux=warn,lavf=warn,cplayer=warn,autoconvert=warn,hwupload=warn")
        setVo(if (hi10pGnextSoftwareFallbackActive) MPV_VIDEO_OUTPUT_GPU_NEXT else MPV_VIDEO_OUTPUT_GPU)
        mpv.setOptionString("gpu-context", "android")
        mpv.setOptionString("opengl-es", "yes")
        mpv.setOptionString("user-agent", StreamPlaybackPolicy.DEFAULT_USER_AGENT)
        mpv.setOptionString("sub-ass-override", "no")
        mpv.setOptionString("sub-codepage", "auto:utf-8")
        mpv.setOptionString("sub-font", "Roboto")
        mpv.setOptionString("sub-use-margins", "yes")
        mpv.setOptionString("sub-ass-force-margins", "yes")
        mpv.setOptionString(
            "hwdec",
            if (hi10pGnextSoftwareFallbackActive) MPV_HWDEC_DISABLED else hardwareDecodeMode.toMpvHwdecValue(),
        )
        appliedHi10pGnextSoftwareFallback = hi10pGnextSoftwareFallbackActive
        mpv.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
        mpv.setOptionString("ao", "audiotrack,opensles")
        mpv.setOptionString("audio-set-media-role", "yes")
        mpv.setOptionString("tls-verify", "yes")
        mpv.setOptionString("tls-ca-file", "${context.filesDir.path}/cacert.pem")
        mpv.setOptionString("input-default-bindings", "yes")
        mpv.setOptionString("demuxer-max-bytes", "${64 * 1024 * 1024}")
        mpv.setOptionString("cache-on-disk", "no")
        mpv.setOptionString("demuxer-max-back-bytes", "${64 * 1024 * 1024}")
        mpv.setOptionString("keep-open", "yes")
        mpv.setOptionString("softvol", "yes")
        mpv.setOptionString("volume-max", MPV_MAX_VOLUME_PERCENT.toInt().toString())
    }

    override fun postInitOptions() {
        mpv.setOptionString("save-position-on-quit", "no")
    }

    override fun observeProperties() {
        mpv.observeProperty(MPV_TRACK_LIST_PROPERTY, MPV.mpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty(MPV_CHAPTER_LIST_PROPERTY, MPV.mpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty(MPV_SID_PROPERTY, MPV.mpvFormat.MPV_FORMAT_STRING)
        mpv.observeProperty(MPV_SUB_TEXT_PROPERTY, MPV.mpvFormat.MPV_FORMAT_STRING)
    }

    fun applyClearKeys(clearKeys: String?) {
        ensureInitialized()
        mpv.setPropertyString("demuxer-lavf-o", clearKeys?.let(::clearKeyLavfOptions).orEmpty())
    }

    private fun applyHeaders(headers: Map<String, String>) {
        val (userAgent, otherHeaders) = extractMpvUserAgentAndHeaders(headers)
        mpv.setPropertyString("user-agent", userAgent)
        if (otherHeaders.isEmpty()) {
            mpv.setPropertyString("http-header-fields", "")
            return
        }
        val raw = otherHeaders.entries
            .sortedWith(compareBy({ it.key.lowercase(Locale.ROOT) }, { it.value }))
            .joinToString(separator = ",") { (key, value) ->
                "$key: $value"
                    .replace("\\", "\\\\")
                    .replace(",", "\\,")
            }
        mpv.setPropertyString("http-header-fields", raw)
    }

    private fun buildMediaRequestKey(url: String, headers: Map<String, String>): String {
        val normalizedHeaders = headers.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .sortedWith(compareBy({ it.key.lowercase(Locale.ROOT) }, { it.value }))
            .joinToString(separator = "|") { "${it.key.trim()}:${it.value.trim()}" }
        return "$url#$normalizedHeaders"
    }

    private fun MpvHardwareDecodeMode.toMpvHwdecValue(): String = when (this) {
        MpvHardwareDecodeMode.LEGACY_DIRECT_COPY -> "mediacodec,mediacodec-copy"
        MpvHardwareDecodeMode.AUTO_SAFE -> "auto-safe"
        MpvHardwareDecodeMode.HARDWARE_COPY -> "mediacodec-copy"
        MpvHardwareDecodeMode.HARDWARE_DIRECT -> "mediacodec"
        MpvHardwareDecodeMode.DISABLED -> "no"
    }

    private fun toMpvColor(color: Int): String = String.format(Locale.US, "#%08X", color)

    private fun resolveAspectScale(mode: MpvAspectMode, viewAspect: Float, videoAspect: Float?): Pair<Float, Float> {
        if (viewAspect <= 0f) return 1.0f to 1.0f
        return when (mode) {
            MpvAspectMode.ORIGINAL -> 1.0f to 1.0f
            MpvAspectMode.FULL_SCREEN -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                val s = if (va > viewAspect) va / viewAspect else viewAspect / va
                s to s
            }
            MpvAspectMode.STRETCH -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                if (va > viewAspect) 1.0f to (va / viewAspect) else (viewAspect / va) to 1.0f
            }
            MpvAspectMode.SLIGHT_ZOOM -> 1.15f to 1.15f
            MpvAspectMode.CINEMA_ZOOM -> 1.33f to 1.33f
            MpvAspectMode.VERTICAL_STRETCH -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                if (va > viewAspect) {
                    val s = va / viewAspect
                    s to s
                } else {
                    1.0f to 1.0f
                }
            }
            MpvAspectMode.HORIZONTAL_STRETCH -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                if (va < viewAspect) {
                    val s = viewAspect / va
                    s to s
                } else {
                    1.0f to 1.0f
                }
            }
        }
    }

    private fun readVideoAspectRatio(): Float? {
        if (!initialized) return null
        val directAspect = runCatching {
            mpv.getPropertyDouble("video-out-params/aspect")
                ?: mpv.getPropertyDouble("video-params/aspect")
        }.getOrNull()
        if (directAspect != null && directAspect > 0.0) return directAspect.toFloat()
        val w = runCatching { mpv.getPropertyInt("video-out-params/dw") ?: mpv.getPropertyInt("video-params/w") }.getOrNull() ?: return null
        val h = runCatching { mpv.getPropertyInt("video-out-params/dh") ?: mpv.getPropertyInt("video-params/h") }.getOrNull() ?: return null
        return if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
    }

    companion object {
        private const val TAG = "MythosMpvSurfaceView"
        private const val MPV_VIDEO_OUTPUT_GPU = "gpu"
        private const val MPV_VIDEO_OUTPUT_GPU_NEXT = "gpu-next"
        private const val MPV_HWDEC_DISABLED = "no"
        private const val LOADFILE_DEFAULT_INDEX = "-1"
        private const val MPV_MAX_VOLUME_PERCENT = 400.0
        private const val ASPECT_RETRY_DELAY_MS = 120L
        private const val MAX_ASPECT_RETRY_COUNT = 10
        private const val TRACK_CHANNEL_COUNT_RETRIES = 10
    }
}

private class MpvTrackListCache(
    val path: String?,
    val count: Int,
    val tracks: List<MpvTrack>,
    val channelCountRetriesLeft: Int,
) {
    fun awaitsChannelCount(): Boolean =
        channelCountRetriesLeft > 0 && tracks.any { it.type == "audio" && it.channelCount == null }
}

data class MpvTrackSnapshot(
    val audioTracks: List<MpvTrack>,
    val subtitleTracks: List<MpvTrack>,
)

data class MpvTrack(
    val id: Int,
    val type: String,
    val name: String,
    val language: String?,
    val codec: String?,
    val channelCount: Int?,
    val isSelected: Boolean,
    val isForced: Boolean,
    val isExternal: Boolean,
)

internal fun mpvPathBaselineForRequest(
    url: String,
    requestedUrl: String?,
    pathAtRequest: String?,
    currentPath: String?,
): String? {
    if (url != requestedUrl) return currentPath?.takeIf { it.isNotEmpty() }
    return if (isMpvPositionFromMediaRequest(url, pathAtRequest, currentPath)) null else pathAtRequest
}

internal fun isMpvPositionFromMediaRequest(
    requestedUrl: String?,
    pathAtRequest: String?,
    currentPath: String?,
): Boolean {
    if (requestedUrl == null) return true
    if (currentPath.isNullOrEmpty()) return false
    return currentPath == requestedUrl || currentPath != pathAtRequest
}

internal const val MPV_VIDEO_PTS_GLITCH_MIN_SEC = 10.0

internal fun mpvPlaybackPositionSec(
    timePosSec: Double,
    audioPtsSec: Double?,
    seeking: Boolean,
    audioDelaySec: Double,
): Double {
    if (audioPtsSec == null || seeking) return timePosSec
    val glitchMinSec = MPV_VIDEO_PTS_GLITCH_MIN_SEC + abs(audioDelaySec)
    return if (audioPtsSec - timePosSec > glitchMinSec) audioPtsSec else timePosSec
}

internal fun clearKeyLavfOptions(clearKeys: String): String {
    val keys = clearKeys.split(',').joinToString(":") { it.replace(':', '=') }
    return "cenc_decryption_keys=%${keys.length}%$keys,decryption_keys=%${keys.length}%$keys"
}

internal fun extractMpvUserAgentAndHeaders(
    headers: Map<String, String>,
): Pair<String, Map<String, String>> {
    var userAgent: String? = null
    val otherHeaders = LinkedHashMap<String, String>(headers.size)
    headers.forEach { (rawKey, rawValue) ->
        val key = rawKey.trim()
        val value = rawValue.trim()
        if (key.isEmpty() || value.isEmpty()) return@forEach
        if (key.equals("User-Agent", ignoreCase = true)) {
            userAgent = value
        } else {
            otherHeaders[key] = value
        }
    }
    return (userAgent ?: StreamPlaybackPolicy.DEFAULT_USER_AGENT) to otherHeaders
}
