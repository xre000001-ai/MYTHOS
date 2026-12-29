package app.mythos.core.player.mpv

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.player.StreamPlaybackPolicy
import `is`.xyz.mpv.MPV
import `is`.xyz.mpv.MPVNode
import `is`.xyz.mpv.Utils
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

internal const val MPV_TRACK_LIST_PROPERTY = "track-list"
internal const val MPV_CHAPTER_LIST_PROPERTY = "chapter-list"
internal const val MPV_SID_PROPERTY = "sid"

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
 * Low-latency, zero-ANR port of NuvioTV's NuvioMpvSurfaceView (GPL-3.0) backed by
 * `io.github.abdallahmehiz:mpv-android-lib:0.2.2` (`is.xyz.mpv.MPV`).
 *
 * Phone-tuned for smooth playback on 3–4 GB RAM / MediaTek / PowerVR devices:
 * - Adaptive RAM demuxer cache (24 MB / 12 MB on <=4.5 GB RAM vs 48 MB / 24 MB otherwise)
 * - `framedrop=vo` + `video-sync=audio` + bilinear scaling + fast lavc decoding on low-RAM phones
 * - Cached video aspect ratio so `applyAspectMode` / `onSizeChanged` never touch JNI on Main
 * - Deduplicated subtitle style & aspect pushes so recompositions cause zero JNI calls
 * - Synchronized `ensureInitialized()` + single-shot `cacert.pem` copy check
 */
@OptIn(UnstableApi::class)
class MythosMpvSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : MythosBaseMpvView(context, attrs) {

    @Volatile
    private var initialized = false
    private val initLock = Any()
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

    @Volatile private var hasQueuedInitialMedia = false
    @Volatile private var lastMediaRequestKey: String? = null
    @Volatile private var pendingInitialMediaUrl: String? = null
    @Volatile private var pendingInitialStartOption: String? = null
    @Volatile private var deferredLoadUntilSurface: Boolean = false
    @Volatile private var requestedMediaUrl: String? = null
    @Volatile private var pathAtMediaRequest: String? = null
    @Volatile private var hardwareDecodeMode: MpvHardwareDecodeMode = MpvHardwareDecodeMode.LEGACY_DIRECT_COPY
    @Volatile private var hi10pGnextSoftwareFallbackActive = false
    @Volatile private var appliedHi10pGnextSoftwareFallback: Boolean? = null
    @Volatile private var cachedTrackList: MpvTrackListCache? = null
    @Volatile private var cachedVideoAspect: Float? = null
    @Volatile private var currentAspectMode: MpvAspectMode = MpvAspectMode.ORIGINAL
    @Volatile private var lastAppliedSubStyleKey: String? = null
    @Volatile private var lastAppliedSubStyle: SubtitleStyleConfig = SubtitleStyleConfig()
    @Volatile private var desiredVolumePercent: Double = 100.0
    @Volatile private var desiredAmplificationDb: Double = 0.0

    private val isLowRamDevice: Boolean by lazy {
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(info) }
        // The platform flag is authoritative. The total-memory fallback covers devices that never
        // set it, at 3 GB: a 4 GB mid-range phone is not low-RAM, and treating it as one forced
        // mediacodec-copy (one extra full-frame copy per frame at 1080p) and the bilinear chain.
        am?.isLowRamDevice == true || info.totalMem in 1L..(3_000L * 1024L * 1024L)
    }

    /** Must be called from a background thread (never blocks Android Main). */
    fun ensureInitialized() {
        if (initialized || isClosing) return
        synchronized(initLock) {
            if (initialized || isClosing) return
            val caFile = File(context.applicationContext.filesDir, "cacert.pem")
            if (!caFile.exists() || caFile.length() == 0L) {
                runCatching { Utils.copyAssets(context.applicationContext) }
            }
            initialize(
                configDir = context.applicationContext.filesDir.path,
                cacheDir = context.applicationContext.cacheDir.path,
            )
            if (!isClosing) {
                activeMpvOrNull()?.addObserver(failureObserver)
                initialized = true
            }
        }
    }

    /** Must be called from a background thread. */
    fun setMedia(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long = 0L,
        startPercent: Float? = null,
    ) {
        if (isClosing) return
        playbackFailure.set(null)
        ensureInitialized()
        if (isClosing) return
        val instance = activeMpvOrNull() ?: return
        val percentStart = startPercent?.takeIf { startPositionMs <= 0L && it > 0f && it < 100f }
        val requestKey = buildMediaRequestKey(url = url, headers = headers) +
            "#start=${startPositionMs.coerceAtLeast(0L)}" +
            (percentStart?.let { "#startPercent=$it" } ?: "")
        if (hasQueuedInitialMedia && requestKey == lastMediaRequestKey) {
            // Same URL, headers and start position as the load already queued: do not reload (mpv
            // keeps the playback it has). But this path is also what a retry or a re-entered screen
            // hits after a failed load, and returning bare left the failed attempt's header fields
            // and stale aspect scale in place. Re-pushing them is idempotent and cheap; the track
            // list is deliberately not re-selected here so a manual track choice survives, the
            // refresh gate picks up a genuinely empty list on its own.
            applyHeaders(headers)
            trackRefreshGate.markStale()
            postAspectScaleUpdate()
            return
        }
        applyHeaders(headers)
        markMediaRequested(url)
        cachedVideoAspect = null
        val startValue = when {
            startPositionMs > 0L -> String.format(Locale.US, "+%.3f", startPositionMs / 1000.0)
            percentStart != null -> String.format(Locale.US, "%.4f%%", percentStart)
            else -> null
        }
        val startOption = startValue?.let {
            buildList {
                add("start=$it")
                if (hi10pGnextSoftwareFallbackActive) add("hr-seek=no")
            }.joinToString(",")
        }
        val validSurface = holder.surface?.takeIf { it.isValid }
        if (validSurface != null) {
            attachSurfaceSafely(validSurface, width, height)
        }
        val loadImmediately = synchronized(mpvLock) {
            val attached = attachedValidSurfaceLocked()
            if (attached != null) {
                pendingInitialMediaUrl = null
                pendingInitialStartOption = null
                deferredLoadUntilSurface = false
                hasQueuedInitialMedia = true
                true
            } else {
                // No attached Surface yet: defer load until `onSurfaceAttachedAsync` consumes it under mpvLock.
                pendingInitialMediaUrl = url
                pendingInitialStartOption = startOption
                deferredLoadUntilSurface = true
                hasQueuedInitialMedia = true
                false
            }
        }
        if (loadImmediately) {
            if (startOption != null) {
                loadFileWithOptions(instance, url, startOption)
            } else {
                runCatching { instance.command("loadfile", url, "replace") }
            }
        }
        lastMediaRequestKey = requestKey
        trackRefreshGate.markStale()
        applyDefaultTrackSelectionForNewLoad()
        postAspectScaleUpdate()
    }

    override fun onSurfaceAttachedAsync(surface: Surface) {
        val instance = activeMpvOrNull() ?: return
        val pending: Pair<String, String?>? = synchronized(mpvLock) {
            val url = pendingInitialMediaUrl
            if (url == null) {
                deferredLoadUntilSurface = false
                null
            } else {
                val opt = pendingInitialStartOption
                pendingInitialMediaUrl = null
                pendingInitialStartOption = null
                deferredLoadUntilSurface = false
                url to opt
            }
        }
        val (url, startOption) = pending ?: return
        if (startOption != null) {
            loadFileWithOptions(instance, url, startOption)
        } else {
            runCatching { instance.command("loadfile", url, "replace") }
        }
    }

    private fun loadFileWithOptions(instance: MPV, url: String, options: String) {
        runCatching { instance.command("loadfile", url, "replace", LOADFILE_DEFAULT_INDEX, options) }
    }

    private fun applyDefaultTrackSelectionForNewLoad() {
        val instance = activeMpvOrNull() ?: return
        runCatching {
            instance.setPropertyString("vid", "auto")
            instance.setPropertyString("aid", "auto")
        }
    }

    fun setPaused(paused: Boolean) {
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyBoolean("pause", paused) }
    }

    fun isPlayingNow(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching {
            instance.getPropertyBoolean("pause") == false &&
                instance.getPropertyBoolean("idle-active") != true &&
                instance.getPropertyBoolean("eof-reached") != true
        }.getOrDefault(false)
    }

    fun isPausedForCacheNow(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching { instance.getPropertyBoolean("paused-for-cache") == true }.getOrDefault(false)
    }

    fun demuxerCacheDurationSec(): Double {
        val instance = activeMpvOrNull() ?: return 0.0
        return runCatching { instance.getPropertyDouble("demuxer-cache-duration") ?: 0.0 }.getOrDefault(0.0)
    }

    fun isCoreIdleNow(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching { instance.getPropertyBoolean("idle-active") == true }.getOrDefault(false)
    }

    fun isWaitingForSurface(): Boolean = pendingInitialMediaUrl != null || deferredLoadUntilSurface

    fun markMediaRequested(url: String) {
        val currentPath = activeMpvOrNull()?.let { runCatching { it.getPropertyString("path") }.getOrNull() }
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
        val instance = activeMpvOrNull() ?: return false
        return isMpvPositionFromMediaRequest(
            requestedUrl = requestedMediaUrl,
            pathAtRequest = pathAtMediaRequest,
            currentPath = runCatching { instance.getPropertyString("path") }.getOrNull(),
        )
    }

    fun isEofReached(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching { instance.getPropertyBoolean("eof-reached") == true }.getOrDefault(false)
    }

    fun seekToMs(positionMs: Long) {
        val instance = activeMpvOrNull() ?: return
        val seconds = positionMs.coerceAtLeast(0L) / 1000.0
        runCatching { instance.setPropertyDouble("time-pos", seconds) }
    }

    fun seekToMsExact(positionMs: Long) {
        val instance = activeMpvOrNull() ?: return
        val seconds = String.format(Locale.US, "%.3f", positionMs.coerceAtLeast(0L) / 1000.0)
        runCatching { instance.command("seek", seconds, "absolute+exact") }
            .onFailure { Log.w(TAG, "Exact seek failed: ${it.message}") }
    }

    fun currentPositionMs(): Long {
        val instance = activeMpvOrNull() ?: return 0L
        return runCatching {
            val timePos = instance.getPropertyDouble("time-pos/full")
                ?: instance.getPropertyDouble("time-pos")
                ?: 0.0
            val seconds = mpvPlaybackPositionSec(
                timePosSec = timePos,
                audioPtsSec = instance.getPropertyDouble("audio-pts"),
                seeking = instance.getPropertyBoolean("seeking") == true,
                audioDelaySec = instance.getPropertyDouble("audio-delay") ?: 0.0,
            )
            (seconds * 1000.0).roundToLong().coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun durationMs(): Long {
        val instance = activeMpvOrNull() ?: return 0L
        return runCatching {
            val seconds = instance.getPropertyDouble("duration/full") ?: 0.0
            (seconds * 1000.0).roundToLong().coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun hasVideoTrackSelectedNow(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        val vid = runCatching { instance.getPropertyString("vid")?.trim() }.getOrNull()
        return !vid.isNullOrBlank() && !vid.equals("no", ignoreCase = true)
    }

    fun setPlaybackSpeed(speed: Float) {
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyDouble("speed", speed.coerceIn(0.25f, 4.0f).toDouble()) }
    }

    /**
     * `volume` is a single mpv property, so the user's volume and the amplification offset are
     * combined in one place. Previously each setter wrote `volume` on its own, which meant turning
     * amplification on reset the user's volume and touching the volume gesture discarded the
     * amplification.
     */
    fun applyVolumePercent(percent: Int) {
        desiredVolumePercent = percent.toDouble().coerceIn(0.0, MPV_MAX_VOLUME_PERCENT)
        pushCombinedVolume()
    }

    fun applyAudioAmplificationDb(db: Int) {
        desiredAmplificationDb = db.coerceIn(-12, 12).toDouble()
        pushCombinedVolume()
    }

    /** Re-applies the last known volume/amplification pair, e.g. after a reload. */
    fun reapplyVolume() {
        pushCombinedVolume()
    }

    private fun pushCombinedVolume() {
        val instance = activeMpvOrNull() ?: return
        val linearScale = 10.0.pow(desiredAmplificationDb / 20.0)
        val target = (desiredVolumePercent * linearScale).coerceIn(0.0, MPV_MAX_VOLUME_PERCENT)
        runCatching { instance.setPropertyDouble("volume", target) }
    }

    fun applyAudioLanguagePreferences(languages: List<String>) {
        val instance = activeMpvOrNull() ?: return
        val normalized = languages.mapNotNull { it.trim().takeIf(String::isNotBlank) }.distinct()
        runCatching {
            instance.setPropertyString("alang", normalized.joinToString(","))
            instance.setPropertyString("aid", "auto")
        }
    }

    fun applyHardwareDecodeMode(mode: MpvHardwareDecodeMode) {
        hardwareDecodeMode = mode
        if (hi10pGnextSoftwareFallbackActive) return
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyString("hwdec", mode.toMpvHwdecValue()) }
    }

    fun applyHi10pGnextSoftwareFallback(active: Boolean) {
        hi10pGnextSoftwareFallbackActive = active
        if (appliedHi10pGnextSoftwareFallback == active) return
        val instance = activeMpvOrNull() ?: return
        runCatching {
            // `gpu-next` often black-screens on budget OpenGL ES GPUs (e.g. PowerVR/MediaTek),
            // so keep `vo=gpu` + software decoding (`hwdec=no`) on low-RAM devices.
            val videoOutput = if (active && !isLowRamDevice) MPV_VIDEO_OUTPUT_GPU_NEXT else MPV_VIDEO_OUTPUT_GPU
            val hardwareDecoder = if (active) MPV_HWDEC_DISABLED else hardwareDecodeMode.toMpvHwdecValue()
            setVo(videoOutput)
            instance.setPropertyString("hwdec", hardwareDecoder)
            appliedHi10pGnextSoftwareFallback = active
        }
    }

    fun setSubtitleDelayMs(delayMs: Int) {
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyDouble("sub-delay", delayMs / 1000.0) }
    }

    fun setAudioDelayMs(delayMs: Int) {
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyDouble("audio-delay", delayMs / 1000.0) }
    }

    fun setSubtitlesVisible(visible: Boolean) {
        val instance = activeMpvOrNull() ?: return
        runCatching { instance.setPropertyBoolean("sub-visibility", visible) }
    }

    /** Zero-JNI Main-thread safe: uses `cachedVideoAspect` updated on the background poller. */
    fun applyAspectMode(mode: MpvAspectMode) {
        currentAspectMode = mode
        postAspectScaleUpdate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == oldw && h == oldh) return
        postAspectScaleUpdate()
    }

    private fun postAspectScaleUpdate() {
        post {
            if (isClosing) return@post
            val viewAspect = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0f
            val (sx, sy) = resolveAspectScale(
                mode = currentAspectMode,
                viewAspect = viewAspect,
                videoAspect = cachedVideoAspect,
            )
            if (scaleX != sx) scaleX = sx
            if (scaleY != sy) scaleY = sy
        }
    }

    /** Background-thread safe & deduplicated so unchanged styles trigger zero JNI calls. */
    fun applySubtitleStyle(style: SubtitleStyleConfig, stripSdh: Boolean = false, force: Boolean = false) {
        val key = "${style.fontSizeSp}|${style.backgroundOpacity}|${style.textOpacity}|${style.textColorArgb}|${style.bottomPaddingFraction}|$stripSdh"
        if (!force && key == lastAppliedSubStyleKey) return
        lastAppliedSubStyle = style
        val instance = activeMpvOrNull() ?: return
        lastAppliedSubStyleKey = key
        runCatching {
            val codec = instance.getPropertyString("current-tracks/sub/codec")?.lowercase(Locale.US)
            val isAss = codec == "ass" || codec == "ssa"
            val scale = (style.fontSizeSp / 22.0).coerceIn(0.5, 3.0)
            val bgAlpha = (style.backgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
            val bgArgb = (bgAlpha shl 24) or 0x000000
            val fgAlpha = (style.textOpacity.coerceIn(0.2f, 1f) * 255).toInt()
            val fgRgb = style.textColorArgb.toInt() and 0x00FFFFFF
            val fgArgb = (fgAlpha shl 24) or fgRgb
            instance.setPropertyDouble("sub-scale", scale)
            instance.setPropertyString("sub-color", toMpvColor(fgArgb))
            instance.setPropertyString("sub-back-color", toMpvColor(bgArgb))
            instance.setPropertyString("sub-border-style", if (bgAlpha > 0) "background-box" else "outline-and-shadow")
            instance.setPropertyDouble("sub-shadow-offset", if (bgAlpha > 0) 4.0 else 0.0)
            instance.setPropertyDouble("sub-pos", (100.0 - style.bottomPaddingFraction * 100.0).coerceIn(60.0, 100.0))
            instance.setPropertyBoolean("sub-filter-sdh", stripSdh)
            instance.setPropertyBoolean("sub-filter-sdh-harder", stripSdh)
            if (isAss && style.textColorArgb == 0xFFFFFFFFL && style.backgroundOpacity <= 0.50f) {
                instance.setPropertyString("sub-ass-override", "no")
            } else if (isAss) {
                instance.setPropertyString("sub-ass-override", "scale")
            }
        }
    }

    /** Background-thread only: reads media telemetry and refreshes `cachedVideoAspect`. */
    fun readMediaInfo(): MpvMediaInfo? {
        val instance = activeMpvOrNull() ?: return null
        return runCatching {
            val vCodec = instance.getPropertyString("video-codec")?.trim().orEmpty()
                .ifBlank { instance.getPropertyString("current-tracks/video/codec")?.trim().orEmpty() }
            val aCodec = instance.getPropertyString("audio-codec-name")?.trim().orEmpty()
                .ifBlank { instance.getPropertyString("current-tracks/audio/codec")?.trim().orEmpty() }
            val w = instance.getPropertyInt("video-out-params/dw")
                ?: instance.getPropertyInt("video-params/w")
                ?: 0
            val h = instance.getPropertyInt("video-out-params/dh")
                ?: instance.getPropertyInt("video-params/h")
                ?: 0
            val directAspect = instance.getPropertyDouble("video-out-params/aspect")
                ?: instance.getPropertyDouble("video-params/aspect")
            val newAspect = when {
                directAspect != null && directAspect > 0.0 -> directAspect.toFloat()
                w > 0 && h > 0 -> w.toFloat() / h.toFloat()
                else -> null
            }
            if (newAspect != null && newAspect != cachedVideoAspect) {
                cachedVideoAspect = newAspect
                postAspectScaleUpdate()
            }
            val fps = (instance.getPropertyDouble("estimated-vf-fps")
                ?: instance.getPropertyDouble("container-fps")
                ?: 0.0).toFloat()
            val channels = instance.getPropertyInt("current-tracks/audio/demux-channel-count")
                ?: instance.getPropertyInt("audio-params/channel-count")
                ?: 0
            val aLang = instance.getPropertyString("current-tracks/audio/lang")?.trim().orEmpty()
            val hwdec = instance.getPropertyString("hwdec-current")?.trim().orEmpty()
            val bitrateBps = instance.getPropertyDouble("video-bitrate") ?: 0.0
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
        val instance = activeMpvOrNull() ?: return false
        return runCatching {
            instance.setPropertyInt("aid", trackId)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun selectSubtitleTrackById(trackId: Int): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching {
            instance.setPropertyBoolean("sub-visibility", true)
            instance.setPropertyInt("sid", trackId)
            lastAppliedSubStyleKey = null
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun disableSubtitles(): Boolean {
        val instance = activeMpvOrNull() ?: return false
        return runCatching {
            instance.setPropertyString("sid", "no")
            instance.setPropertyBoolean("sub-visibility", false)
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun addAndSelectExternalSubtitle(
        url: String,
        title: String? = null,
        language: String? = null,
    ): Boolean {
        val instance = activeMpvOrNull() ?: return false
        if (url.isBlank()) return false
        return runCatching {
            val safeTitle = title?.takeIf { it.isNotBlank() }
            val safeLanguage = language?.takeIf { it.isNotBlank() }
            when {
                safeTitle != null && safeLanguage != null ->
                    instance.command("sub-add", url, "select", safeTitle, safeLanguage)
                safeTitle != null ->
                    instance.command("sub-add", url, "select", safeTitle)
                else ->
                    instance.command("sub-add", url, "select")
            }
            instance.setPropertyBoolean("sub-visibility", true)
            lastAppliedSubStyleKey = null
            trackRefreshGate.markStale()
            true
        }.getOrDefault(false)
    }

    fun applySubtitleLanguagePreferences(preferred: String, secondary: String? = null) {
        val instance = activeMpvOrNull() ?: return
        val languages = listOfNotNull(
            preferred.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
            secondary?.takeIf { it.isNotBlank() && !it.equals("none", ignoreCase = true) },
        )
        if (languages.isEmpty()) {
            disableSubtitles()
            return
        }
        runCatching { instance.setPropertyString("slang", languages.joinToString(",")) }
    }

    /** Background-thread only. */
    fun readTrackSnapshot(): MpvTrackSnapshot {
        val instance = activeMpvOrNull() ?: return MpvTrackSnapshot(emptyList(), emptyList())
        trackRefreshGate.onRefreshStarted()
        val trackCount = runCatching { instance.getPropertyInt("track-list/count") ?: 0 }.getOrDefault(0)
        if (trackCount <= 0) return MpvTrackSnapshot(emptyList(), emptyList())

        val path = runCatching { instance.getPropertyString("path") }.getOrNull()
        val cached = cachedTrackList?.takeIf {
            it.path == path && it.count == trackCount && SystemClock.elapsedRealtime() - it.cachedAtMs < TRACK_CACHE_TTL_MS
        }
        val tracks = if (cached != null && !cached.awaitsChannelCount()) {
            cached.tracks
        } else {
            readTrackList(instance, trackCount).also {
                cachedTrackList = MpvTrackListCache(
                    path = path,
                    count = trackCount,
                    tracks = it,
                    channelCountRetriesLeft = cached?.let { prev -> prev.channelCountRetriesLeft - 1 }
                        ?: TRACK_CHANNEL_COUNT_RETRIES,
                    cachedAtMs = SystemClock.elapsedRealtime(),
                )
            }
        }
        val selectedAudioId = selectedTrackId(instance, "aid", "current-tracks/audio/id")
        val selectedSubId = selectedTrackId(instance, "sid", "current-tracks/sub/id")
        return MpvTrackSnapshot(
            audioTracks = tracks.filter { it.type == "audio" }
                .map { it.copy(isSelected = it.id == selectedAudioId) },
            subtitleTracks = tracks.filter { it.type == "sub" }
                .map { it.copy(isSelected = it.id == selectedSubId) },
        )
    }

    /**
     * `aid`/`sid` are strings: a numeric id when a track is chosen, `"no"` when none is, `"auto"`
     * when mpv picked one. The old `toIntOrNull() ?: current-tracks/…` fallback reported a
     * deliberately disabled track as selected because `"no"` also failed to parse.
     */
    private fun selectedTrackId(instance: MPV, property: String, currentTrackProperty: String): Int? {
        val raw = runCatching { instance.getPropertyString(property)?.trim()?.lowercase() }.getOrNull()
        return when (raw) {
            null -> runCatching { instance.getPropertyInt(currentTrackProperty) }.getOrNull()
            "no" -> null
            "auto" -> runCatching { instance.getPropertyInt(currentTrackProperty) }.getOrNull()
            else -> raw.toIntOrNull()
        }
    }

    private fun readTrackList(instance: MPV, trackCount: Int): List<MpvTrack> {
        val tracks = mutableListOf<MpvTrack>()
        for (i in 0 until trackCount) {
            val type = runCatching { instance.getPropertyString("track-list/$i/type")?.lowercase() }.getOrNull() ?: continue
            if (type != "audio" && type != "sub") continue
            val id = runCatching { instance.getPropertyInt("track-list/$i/id") }.getOrNull() ?: continue
            val language = runCatching { instance.getPropertyString("track-list/$i/lang")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val title = runCatching { instance.getPropertyString("track-list/$i/title")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val codec = runCatching { instance.getPropertyString("track-list/$i/codec")?.trim()?.takeIf(String::isNotBlank) }.getOrNull()
            val external = runCatching { instance.getPropertyBoolean("track-list/$i/external") == true }.getOrDefault(false)
            if (type == "audio") {
                val ch = runCatching {
                    instance.getPropertyInt("track-list/$i/demux-channel-count")
                        ?: instance.getPropertyInt("track-list/$i/audio-channels")
                        ?: instance.getPropertyInt("track-list/$i/channels")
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
                val forced = runCatching { instance.getPropertyBoolean("track-list/$i/forced") == true }.getOrDefault(false) ||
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

    /** Background-thread only. */
    fun readChapters(): List<MpvChapter> {
        val instance = activeMpvOrNull() ?: return emptyList()
        val count = runCatching { instance.getPropertyInt("chapter-list/count") ?: 0 }.getOrDefault(0)
        if (count <= 0) return emptyList()
        return (0 until count).mapNotNull { i ->
            val seconds = runCatching { instance.getPropertyDouble("chapter-list/$i/time") }.getOrNull() ?: return@mapNotNull null
            MpvChapter(
                startMs = (seconds * 1000.0).roundToLong(),
                title = runCatching { instance.getPropertyString("chapter-list/$i/title")?.trim()?.takeIf(String::isNotBlank) }.getOrNull(),
            )
        }
    }

    /** Must be called from a background thread (via MpvPlayerController). */
    fun releasePlayer() {
        markClosing()
        activeMpvOrNull()?.removeObserver(failureObserver)
        playbackFailure.set(null)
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
        cachedVideoAspect = null
        lastAppliedSubStyleKey = null
    }

    override fun initOptions() {
        val instance = mpv
        instance.command("apply-profile", "fast")
        instance.setOptionString("msg-level", "ffmpeg=warn,vd=warn,ad=warn,vo=warn,ao=warn,demux=warn,lavf=warn,cplayer=warn")
        setVo(if (hi10pGnextSoftwareFallbackActive && !isLowRamDevice) MPV_VIDEO_OUTPUT_GPU_NEXT else MPV_VIDEO_OUTPUT_GPU)
        instance.setOptionString("gpu-context", "android")
        instance.setOptionString("opengl-es", "yes")
        instance.setOptionString("framedrop", "vo")
        instance.setOptionString("video-sync", "audio")
        instance.setOptionString("user-agent", StreamPlaybackPolicy.DEFAULT_USER_AGENT)
        // FFmpeg 8 (mpv-android-lib 0.2.2) splits HLS allowlists into allowed_extensions (playlists)
        // and allowed_segment_extensions (segments) with extension_picky=1 by default — allow disguised
        // .jpg/.png/.jpeg/.webp/extensionless HLS playlists and segments.
        instance.setOptionString("demuxer-lavf-o", buildMpvLavfOptions())
        // Servers that answer with a malformed `Accept-Ranges` (they send a byte range such as
        // "0-608093676" instead of "bytes") make ffmpeg treat the file as unseekable: no
        // duration is reported, the timeline stays at 0:00, the buffer indicator never clears
        // and playback stalls in stops and starts because the reader can only go forward.
        // Forcing seekability makes mpv probe with Range requests anyway, which such panels do
        // honour (they return 206), so duration and scrubbing come back.
        instance.setOptionString("force-seekable", "yes")
        // Start showing frames as soon as the first ones are decoded instead of waiting for the
        // cache to fill, and stop the cache from growing without bound on a fast link.
        instance.setOptionString("cache", "yes")
        instance.setOptionString("cache-pause", "no")
        instance.setOptionString("cache-secs", "15")
        instance.setOptionString("demuxer-max-bytes", "67108864")
        instance.setOptionString("demuxer-readahead-secs", "20")
        instance.setOptionString("sub-ass-override", "no")
        instance.setOptionString("sub-codepage", "auto:utf-8")
        instance.setOptionString("sub-font", "Roboto")
        instance.setOptionString("sub-use-margins", "yes")
        instance.setOptionString("sub-ass-force-margins", "yes")
        instance.setOptionString(
            "hwdec",
            if (hi10pGnextSoftwareFallbackActive) MPV_HWDEC_DISABLED else hardwareDecodeMode.toMpvHwdecValue(),
        )
        appliedHi10pGnextSoftwareFallback = hi10pGnextSoftwareFallbackActive
        instance.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
        instance.setOptionString("ao", "audiotrack,opensles")
        instance.setOptionString("audio-set-media-role", "yes")
        instance.setOptionString("tls-verify", "yes")
        val caFile = File(context.applicationContext.filesDir, "cacert.pem")
        if (caFile.exists() && caFile.length() > 0L) {
            instance.setOptionString("tls-ca-file", caFile.path)
        } else {
            Log.w(TAG, "cacert.pem missing or empty; relying on system CA bundle for TLS")
        }
        instance.setOptionString("input-default-bindings", "no")
        instance.setOptionString("cache", "yes")
        instance.setOptionString("cache-on-disk", "no")
        instance.setOptionString("cache-pause-initial", "yes")
        // Start as soon as a little data is buffered: 2 s of cache-pause was a full second of dead
        // time before the first frame on 4K starts.
        instance.setOptionString("cache-pause-wait", "1")
        // Let libavcodec fall back to software decoding in place when the device's MediaCodec decoder
        // rejects the stream (typical for 4K HEVC Main10 / HDR on phones whose HEVC decoder is 8-bit
        // only). Without this the hardware-decoder failure ends the load and MYTHOS has to reload the
        // whole stream with hwdec disabled, roughly doubling the MPV start time.
        instance.setOptionString("vd-lavc-software-fallback", "yes")
        instance.setOptionString("network-timeout", "30")
        if (isLowRamDevice) {
            // Budget phone tuning (3–4 GB RAM / Helio P22 / PowerVR): prevents LMKD & UI lag.
            instance.setOptionString("demuxer-max-bytes", "${24 * 1024 * 1024}")
            instance.setOptionString("demuxer-max-back-bytes", "${12 * 1024 * 1024}")
            instance.setOptionString("demuxer-readahead-secs", "30")
            instance.setOptionString("scale", "bilinear")
            instance.setOptionString("dscale", "bilinear")
            instance.setOptionString("cscale", "bilinear")
            instance.setOptionString("dither", "no")
            instance.setOptionString("vd-lavc-fast", "yes")
            instance.setOptionString("vd-lavc-skiploopfilter", "nonref")
            instance.setOptionString("vd-lavc-threads", Runtime.getRuntime().availableProcessors().coerceIn(2, 4).toString())
        } else {
            instance.setOptionString("demuxer-max-bytes", "${48 * 1024 * 1024}")
            instance.setOptionString("demuxer-max-back-bytes", "${24 * 1024 * 1024}")
            instance.setOptionString("demuxer-readahead-secs", "60")
        }
        instance.setOptionString("keep-open", "yes")
        instance.setOptionString("softvol", "yes")
        instance.setOptionString("volume-max", MPV_MAX_VOLUME_PERCENT.toInt().toString())
    }

    override fun postInitOptions() {
        mpv.setOptionString("save-position-on-quit", "no")
    }

    override fun observeProperties() {
        mpv.observeProperty(MPV_TRACK_LIST_PROPERTY, MPV.mpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty(MPV_CHAPTER_LIST_PROPERTY, MPV.mpvFormat.MPV_FORMAT_NONE)
        mpv.observeProperty(MPV_SID_PROPERTY, MPV.mpvFormat.MPV_FORMAT_STRING)
    }

    fun applyClearKeys(clearKeys: String?) {
        ensureInitialized()
        activeMpvOrNull()?.setPropertyString("demuxer-lavf-o", buildMpvLavfOptions(clearKeys))
    }

    private fun applyHeaders(headers: Map<String, String>) {
        val instance = activeMpvOrNull() ?: return
        val (userAgent, otherHeaders) = extractMpvUserAgentAndHeaders(headers)
        instance.setPropertyString("user-agent", userAgent)
        if (otherHeaders.isEmpty()) {
            instance.setPropertyString("http-header-fields", "")
            return
        }
        val raw = otherHeaders.entries
            .sortedWith(compareBy({ it.key.lowercase(Locale.ROOT) }, { it.value }))
            .joinToString(separator = ",") { (key, value) ->
                "$key: $value"
                    .replace("\\", "\\\\")
                    .replace(",", "\\,")
            }
        instance.setPropertyString("http-header-fields", raw)
    }

    private fun buildMediaRequestKey(url: String, headers: Map<String, String>): String {
        val normalizedHeaders = headers.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .sortedWith(compareBy({ it.key.lowercase(Locale.ROOT) }, { it.value }))
            .joinToString(separator = "|") { "${it.key.trim()}:${it.value.trim()}" }
        return "$url#$normalizedHeaders"
    }

    private fun MpvHardwareDecodeMode.toMpvHwdecValue(): String = when (this) {
        // Direct MediaCodec surface output frequently black-screens on budget PowerVR/MediaTek GPUs;
        // prefer `mediacodec-copy` on low-RAM devices while keeping direct+copy on higher-end devices.
        MpvHardwareDecodeMode.LEGACY_DIRECT_COPY -> if (isLowRamDevice) "mediacodec-copy" else "mediacodec,mediacodec-copy"
        MpvHardwareDecodeMode.AUTO_SAFE -> "auto-safe"
        MpvHardwareDecodeMode.HARDWARE_COPY -> "mediacodec-copy"
        MpvHardwareDecodeMode.HARDWARE_DIRECT -> "mediacodec"
        MpvHardwareDecodeMode.DISABLED -> "no"
    }

    private fun toMpvColor(color: Int): String = String.format(Locale.US, "#%08X", color)

    private fun resolveAspectScale(mode: MpvAspectMode, viewAspect: Float, videoAspect: Float?): Pair<Float, Float> {
        // Before the first layout (and during PiP resizes) the view has no size, which made every
        // ratio branch divide by zero and assign Float.POSITIVE_INFINITY to scaleX/scaleY.
        if (viewAspect <= 0f || !viewAspect.isFinite()) return 1.0f to 1.0f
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
            // Both stretch modes must actually distort: one axis scales, the other stays at 1.
            // Returning `s to s` (the old behaviour) was a uniform zoom, so on a 16:9 video in a
            // 16:9 window the option did nothing at all.
            MpvAspectMode.VERTICAL_STRETCH -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                if (va > viewAspect) 1.0f to (va / viewAspect) else 1.0f to 1.0f
            }
            MpvAspectMode.HORIZONTAL_STRETCH -> {
                val va = videoAspect?.takeIf { it > 0f } ?: return 1.0f to 1.0f
                if (va < viewAspect) (viewAspect / va) to 1.0f else 1.0f to 1.0f
            }
        }
    }

    companion object {
        private const val TAG = "MythosMpvSurfaceView"
        private const val MPV_VIDEO_OUTPUT_GPU = "gpu"
        private const val MPV_VIDEO_OUTPUT_GPU_NEXT = "gpu-next"
        private const val MPV_HWDEC_DISABLED = "no"
        private const val LOADFILE_DEFAULT_INDEX = "-1"
        private const val MPV_MAX_VOLUME_PERCENT = 400.0
        private const val TRACK_CHANNEL_COUNT_RETRIES = 10
        private const val TRACK_CACHE_TTL_MS = 2_000L
    }
}

private class MpvTrackListCache(
    val path: String?,
    val count: Int,
    val tracks: List<MpvTrack>,
    val channelCountRetriesLeft: Int,
    val cachedAtMs: Long,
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

internal const val MPV_HLS_DISGUISED_EXT_LAVF_OPTIONS =
    "allowed_extensions=ALL,allowed_segment_extensions=ALL,extension_picky=0," +
        // ffmpeg probes 5 MB over 5 seconds before it reports format and duration. On a slow
        // panel that is exactly the wait the user sees before the range appears. 2 MB / 3 s is
        // still enough for MKV, MP4, TS and HLS manifests, and lets playback start much sooner.
        "probesize=2000000,analyzeduration=3000000"

internal fun clearKeyLavfOptions(clearKeys: String): String {
    val keys = clearKeys.split(',').joinToString(":") { it.replace(':', '=') }
    return "cenc_decryption_keys=%${keys.length}%$keys,decryption_keys=%${keys.length}%$keys"
}

internal fun buildMpvLavfOptions(clearKeys: String? = null): String {
    val clean = clearKeys?.trim()?.takeIf { it.isNotEmpty() }
    return if (clean == null) {
        MPV_HLS_DISGUISED_EXT_LAVF_OPTIONS
    } else {
        "$MPV_HLS_DISGUISED_EXT_LAVF_OPTIONS,${clearKeyLavfOptions(clean)}"
    }
}

internal fun extractMpvUserAgentAndHeaders(
    headers: Map<String, String>,
): Pair<String, Map<String, String>> {
    val sanitized = StreamPlaybackPolicy.sanitizeHeaders(headers)
    val hasExplicitUa = headers.entries.any { (k, v) ->
        k.trim().equals("User-Agent", ignoreCase = true) && v.trim().isNotEmpty()
    }
    val userAgent = if (hasExplicitUa) sanitized.userAgent else StreamPlaybackPolicy.DEFAULT_USER_AGENT
    return userAgent to sanitized.headers
}
