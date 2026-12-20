package app.mythos.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import app.mythos.core.designsystem.components.MythosInputField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import app.mythos.MainActivity
import app.mythos.PlayerKeyCommand
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.SubtitleFontFamily
import app.mythos.core.model.TransportMode
import coil3.compose.AsyncImage
import app.mythos.core.player.StreamPlaybackPolicy
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class PlayerSheet { NONE, QUALITY, AUDIO, SUBTITLES, SPEED_DSP }
private enum class SideSwipeKind { BRIGHTNESS, VOLUME }
private enum class SeekRippleSide { LEFT, RIGHT }

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    prefs: MythosAppPreferences,
    isInPipMode: Boolean = false,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscapePlayer = configuration.screenWidthDp > configuration.screenHeightDp
    val isCompactPlayerWidth = configuration.screenWidthDp < 600
    val view = LocalView.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val tokens = LocalMythosTokens.current

    val session = viewModel.session
    val title = session?.title ?: "Video"
    val streamUrl = session?.streamUrl.orEmpty()
    var lastAppliedSysVol by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var lastAppliedBoostPct by remember { mutableIntStateOf(100) }
    var autoFallbackAttempts by remember { mutableIntStateOf(0) }
    var fallbackRevision by remember { mutableIntStateOf(0) }

    val info by viewModel.playbackInfo.collectAsState()
    val qualities by viewModel.availableQualities.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    val subtitleTracks by viewModel.subtitleTracks.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val errorMsg by viewModel.errorMessage.collectAsState()
    val endedNaturally by viewModel.endedNaturally.collectAsState()
    val selectedSpeed by viewModel.selectedSpeed.collectAsState()
    val decoderMode by viewModel.decoderMode.collectAsState()
    val seekPrecision by viewModel.seekPrecision.collectAsState()
    val bufferProfile by viewModel.bufferProfile.collectAsState()
    val transportMode by viewModel.transportMode.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val decoderNotice by viewModel.decoderNotice.collectAsState()
    val activePlayer by viewModel.playerFlow.collectAsState()

    val exoPlayer = remember(activePlayer) { activePlayer ?: viewModel.controller.getOrCreatePlayer() }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var isLiveStream by remember { mutableStateOf(session?.mediaType == "live") }
    var isSeekable by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }

    var volumePercent by remember {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((current.toFloat() / maxSystemVol * 100f).coerceIn(0f, 100f))
    }
    var brightnessPercent by remember {
        val initial = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (initial in 0f..1f) initial * 100f else 65f)
    }
    var nightMode by remember { mutableStateOf(prefs.player.nightMode) }
    var resizeModeIdx by remember { mutableIntStateOf(prefs.defaultResizeMode) }
    var isLandscapeLocked by remember { mutableStateOf(prefs.player.defaultLandscapeLock) }
    var gestureHud by remember { mutableStateOf<String?>(null) }
    var sideSwipeKind by remember { mutableStateOf<SideSwipeKind?>(null) }
    var lastSideSwipeKind by remember { mutableStateOf(SideSwipeKind.VOLUME) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var showInfoHud by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var subFontSp by remember { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subBgAlpha by remember { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subTextOpacity by remember { mutableFloatStateOf(prefs.subtitles.textOpacity) }
    var subFontFamily by remember { mutableStateOf(prefs.subtitles.fontFamily) }
    LaunchedEffect(
        prefs.subtitles.fontSizeSp,
        prefs.subtitles.backgroundOpacity,
        prefs.subtitles.textOpacity,
        prefs.subtitles.fontFamily,
    ) {
        subFontSp = prefs.subtitles.fontSizeSp
        subBgAlpha = prefs.subtitles.backgroundOpacity
        subTextOpacity = prefs.subtitles.textOpacity
        subFontFamily = prefs.subtitles.fontFamily
    }
    LaunchedEffect(prefs.player.nightMode) {
        nightMode = prefs.player.nightMode
    }
    var subDelayMs by remember { mutableLongStateOf(prefs.subtitles.offsetMs) }
    var logoLoadFailed by remember(session?.logoUrl) { mutableStateOf(false) }
    val skipStepMs = (prefs.player.doubleTapSeekSec.coerceIn(5, 60) * 1_000L)
    val glassControls = prefs.player.glassButtons
    var extSubUrl by remember { mutableStateOf("") }
    var interactionTick by remember { mutableIntStateOf(0) }
    var holdBoostActive by remember { mutableStateOf(false) }
    var abStartMs by remember { mutableStateOf<Long?>(null) }
    var abEndMs by remember { mutableStateOf<Long?>(null) }
    var sleepTargetEpochMs by remember { mutableStateOf<Long?>(null) }
    var sleepSelectedMinutes by remember { mutableIntStateOf(0) }
    var sleepRemainingMs by remember { mutableLongStateOf(0L) }
    var sleepAtEndOfVideo by remember { mutableStateOf(false) }
    var bottomMoreExpanded by remember { mutableStateOf(false) }
    var seekRippleSide by remember { mutableStateOf<SeekRippleSide?>(null) }
    var seekRippleAccumSec by remember { mutableIntStateOf(0) }
    var seekRippleTick by remember { mutableIntStateOf(0) }

    fun triggerSeekFeedback(deltaMs: Long) {
        val side = if (deltaMs < 0L) SeekRippleSide.LEFT else SeekRippleSide.RIGHT
        val stepSec = (kotlin.math.abs(deltaMs) / 1000L).toInt().coerceAtLeast(1)
        seekRippleAccumSec = if (seekRippleSide == side) seekRippleAccumSec + stepSec else stepSec
        seekRippleSide = side
        seekRippleTick++
    }

    LaunchedEffect(seekRippleTick) {
        if (seekRippleTick > 0 && seekRippleSide != null) {
            delay(850L)
            seekRippleSide = null
            seekRippleAccumSec = 0
        }
    }

    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            bottomMoreExpanded = false
        }
    }

    // Always-fresh refs for gesture/lifecycle lambdas (prevents stale player, speed, loop, or durationMs!)
    val latestPlayer by rememberUpdatedState(exoPlayer)
    val latestSelectedSpeed by rememberUpdatedState(selectedSpeed)
    val latestAbStartMs by rememberUpdatedState(abStartMs)
    val latestAbEndMs by rememberUpdatedState(abEndMs)
    val latestSleepTargetMs by rememberUpdatedState(sleepTargetEpochMs)
    val latestSleepAtEnd by rememberUpdatedState(sleepAtEndOfVideo)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestPrefs by rememberUpdatedState(prefs)
    val latestEnded by rememberUpdatedState(endedNaturally)
    val latestError by rememberUpdatedState(errorMsg)
    val latestOnBack by rememberUpdatedState(onBack)
    val latestIsLive by rememberUpdatedState(isLiveStream)
    val latestIsBuffering by rememberUpdatedState(isBuffering)

    // Guard system Back button when controls are locked or Info HUD is open
    BackHandler(enabled = isLocked || showInfoHud) {
        when {
            isLocked -> {
                controlsVisible = true
                gestureHud = "Locked — tap lock icon to unlock"
                interactionTick++
            }
            showInfoHud -> showInfoHud = false
        }
    }

    LaunchedEffect(decoderNotice) {
        decoderNotice?.let { notice ->
            gestureHud = notice
            viewModel.clearDecoderNotice()
        }
    }

    // 0. Instant Player.Listener sync (eliminates 500ms lag on Bluetooth / notification / tap play-pause)
    DisposableEffect(exoPlayer) {
        isPlaying = exoPlayer.isPlaying
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // 1. Lifecycle Effect — runs ONCE per PlayerScreen mount (rotating never pauses video!)
    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val prevBrightness = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insets = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            val p = latestPlayer
            val curPos = runCatching { p.currentPosition }.getOrDefault(0L)
            val curDur = runCatching { p.duration }.getOrDefault(0L)
            if (latestError == null && (curPos > 1_000L || latestEnded)) {
                viewModel.saveProgress(
                    profileId = latestPrefs.activeProfileId,
                    positionMs = curPos,
                    durationMs = curDur,
                    thresholdPercent = latestPrefs.player.watchedThresholdPercent,
                    ended = latestEnded,
                    privateViewing = latestPrefs.player.privateViewing,
                )
            }
            runCatching { p.pause() }
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = prevBrightness
            }
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = prevOrientation
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 2. Orientation-only Effect (safe to toggle without touching playback!)
    LaunchedEffect(activity, isLandscapeLocked) {
        activity?.requestedOrientation = if (isLandscapeLocked) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun applyVolume(newPercent: Float, showSideBar: Boolean = false) {
        val clamped = newPercent.coerceIn(0f, 200f)
        volumePercent = clamped
        val sysFrac = (clamped / 100f).coerceIn(0f, 1f)
        val sysVol = (sysFrac * maxSystemVol).roundToInt()
        if (sysVol != lastAppliedSysVol) {
            lastAppliedSysVol = sysVol
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, sysVol, 0)
        }
        val targetBoost = if (clamped > 100f) clamped.roundToInt() else 100
        if (targetBoost != lastAppliedBoostPct) {
            lastAppliedBoostPct = targetBoost
            viewModel.setVolumeBoost(targetBoost)
        }
        if (showSideBar) {
            lastSideSwipeKind = SideSwipeKind.VOLUME
            sideSwipeKind = SideSwipeKind.VOLUME
        } else {
            gestureHud = "Volume ${clamped.roundToInt()}%" + if (clamped > 100f) " BOOST" else ""
        }
    }

    // 3. Hardware keyboard / TV remote shortcuts wired to MainActivity.keyCommands
    LaunchedEffect(activity) {
        val main = activity as? MainActivity ?: return@LaunchedEffect
        main.keyCommands.collect { cmd ->
            if (isLocked || activeSheet != PlayerSheet.NONE) return@collect
            when (cmd) {
                PlayerKeyCommand.TogglePlayPause -> {
                    val p = latestPlayer
                    if (p.isPlaying) p.pause() else p.play()
                    interactionTick++
                }
                is PlayerKeyCommand.SeekDelta -> {
                    val p = latestPlayer
                    val isLive = session?.mediaType == "live" || p.isCurrentMediaItemLive
                    val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition + cmd.deltaMs, latestDurationMs, isLive)
                    p.seekTo(target)
                    positionMs = target
                    triggerSeekFeedback(cmd.deltaMs)
                    interactionTick++
                }
                is PlayerKeyCommand.VolumeStep -> applyVolume(volumePercent + cmd.deltaPercent)
                PlayerKeyCommand.ExitPlayer -> latestOnBack()
            }
        }
    }

    // 4. Start real session (also resets per-stream loop/sleep state)
    LaunchedEffect(streamUrl) {
        abStartMs = null
        abEndMs = null
        sleepTargetEpochMs = null
        sleepSelectedMinutes = 0
        sleepAtEndOfVideo = false
        sleepRemainingMs = 0L
        durationMs = 0L
        isLiveStream = session?.mediaType == "live"
        isSeekable = false
        if (streamUrl.isNotBlank()) {
            viewModel.startActiveSession(
                initialSpeed = prefs.defaultPlaybackSpeed,
                preferredAudioLanguage = prefs.preferredAudioLanguage,
                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                decoderMode = prefs.player.decoderMode,
                seekPrecision = prefs.player.seekPrecision,
                bufferProfile = prefs.player.bufferProfile,
                transportMode = prefs.player.transportMode,
                skipSilence = prefs.player.skipSilence,
            )
            viewModel.setNightMode(nightMode)
            if (prefs.player.volumeBoostPercent > 100) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSystemVol, 0)
                volumePercent = prefs.player.volumeBoostPercent.toFloat()
                viewModel.setVolumeBoost(prefs.player.volumeBoostPercent)
            }
        }
    }

    // 5. Live telemetry + A-B loop + Sleep Timer + periodic Room save
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val rawDur = exoPlayer.duration
            val live = session?.mediaType == "live" || exoPlayer.isCurrentMediaItemLive
            isLiveStream = live
            durationMs = if (rawDur > 0L) rawDur else 0L
            isSeekable = !live && exoPlayer.isCurrentMediaItemSeekable && rawDur > 0L
            bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            viewModel.refreshInfo()

            val a = latestAbStartMs
            val b = latestAbEndMs
            if (a != null && b != null && b > a + 500L && (isPlaying || latestEnded) && positionMs >= b) {
                exoPlayer.seekTo(a)
                if (latestEnded) exoPlayer.play()
                positionMs = a
            }

            val sleepAt = latestSleepTargetMs
            if (sleepAt != null) {
                val rem = (sleepAt - System.currentTimeMillis()).coerceAtLeast(0L)
                sleepRemainingMs = rem
                if (rem == 0L) {
                    exoPlayer.pause()
                    sleepTargetEpochMs = null
                    sleepSelectedMinutes = 0
                    gestureHud = "Sleep Timer: Paused"
                }
            } else {
                sleepRemainingMs = 0L
            }

            if (latestSleepAtEnd && latestEnded) {
                sleepAtEndOfVideo = false
                sleepSelectedMinutes = 0
                gestureHud = "Sleep Timer: Ended"
            }

            tick++
            if (tick % 10 == 0 && durationMs > 10_000L && positionMs > 1_000L && errorMsg == null) {
                viewModel.saveProgress(
                    profileId = latestPrefs.activeProfileId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    thresholdPercent = latestPrefs.player.watchedThresholdPercent,
                    ended = latestEnded,
                    privateViewing = latestPrefs.player.privateViewing,
                )
            }
            delay(500)
        }
    }

    // 6. Auto-hide controls after N seconds while playing
    LaunchedEffect(controlsVisible, isPlaying, interactionTick, activeSheet) {
        if (controlsVisible && isPlaying && activeSheet == PlayerSheet.NONE) {
            delay(prefs.player.controlsAutoHideSec.coerceIn(2, 12) * 1_000L)
            controlsVisible = false
        }
    }

    // 7. Auto-fallback to the next ranked source on playback failure (honors prefs.fallbackToNextSource)
    LaunchedEffect(errorMsg, prefs.fallbackToNextSource, fallbackRevision) {
        if (
            errorMsg != null &&
            prefs.fallbackToNextSource &&
            autoFallbackAttempts < 2 &&
            viewModel.hasNextFallbackSource()
        ) {
            autoFallbackAttempts++
            val next = viewModel.switchToNextFallbackSource(
                resumePositionMs = positionMs,
                preferredAudioLanguage = prefs.player.preferredAudioLanguage,
                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
            )
            if (next != null) {
                fallbackRevision++
                gestureHud = "Trying next source: ${next.providerName.ifBlank { "Mirror" }}"
            }
        }
    }

    fun openExternalPlayer() {
        if (streamUrl.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(streamUrl), "video/*")
                putExtra("title", title)
                val headers = session?.headers.orEmpty()
                if (headers.isNotEmpty()) {
                    putExtra("headers", headers.entries.flatMap { listOf(it.key, it.value) }.toTypedArray())
                }
                prefs.player.externalPlayerPackage?.takeIf { it.isNotBlank() }?.let { pkg ->
                    setPackage(pkg)
                }
            }
            if (prefs.player.externalPlayerPackage.isNullOrBlank()) {
                context.startActivity(Intent.createChooser(intent, "Open in external player"))
            } else {
                context.startActivity(intent)
            }
        }.onFailure {
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(streamUrl), "video/*")
                    putExtra("title", title)
                }
                context.startActivity(Intent.createChooser(fallback, "Open in external player"))
            }
        }
    }

    val resizeLabel = when (resizeModeIdx) {
        1 -> "Crop"
        2 -> "Fill"
        else -> "Fit"
    }
    val resizeMode = when (resizeModeIdx) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val edgeType = when (prefs.subtitles.edgeStyle) {
        SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleEdgeStyle.RAISED -> CaptionStyleCompat.EDGE_TYPE_RAISED
        SubtitleEdgeStyle.DEPRESSED -> CaptionStyleCompat.EDGE_TYPE_DEPRESSED
        SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
    }

    val endsAtText = remember(positionMs, durationMs, selectedSpeed, prefs.player.showEndTime, isLiveStream) {
        if (isLiveStream || !prefs.player.showEndTime || durationMs <= 10_000L) ""
        else {
            val remainingMs = ((durationMs - positionMs).coerceAtLeast(0L) / selectedSpeed.coerceAtLeast(0.25f)).toLong()
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            "Ends ${fmt.format(Date(System.currentTimeMillis() + remainingMs))}"
        }
    }

    if (streamUrl.isBlank()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No active stream selected.", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent)) {
                    Text("Go Back")
                }
            }
        }
        return
    }

    val displayPosMs = scrubPreviewMs ?: positionMs
    val safeMarginMod = if (prefs.player.avoidNotchAndCorners) Modifier.displayCutoutPadding() else Modifier

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked, activeSheet, prefs.player.holdToSpeedEnabled) {
                // Hold anywhere for 2× temporary speed boost (YouTube/Netflix/Nuvio-style); honors toggle & cancels on drag.
                if (!isLocked && activeSheet == PlayerSheet.NONE && prefs.player.holdToSpeedEnabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        var moved = false
                        val savedSpeed = latestSelectedSpeed
                        val upOrMove = withTimeoutOrNull(420L) {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.size > 1) {
                                    moved = true
                                    return@withTimeoutOrNull true
                                }
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                                if (!ch.pressed) return@withTimeoutOrNull true
                                if ((ch.position - down.position).getDistance() > slop) {
                                    moved = true
                                    return@withTimeoutOrNull true
                                }
                            }
                        }
                        if (
                            upOrMove == null &&
                            !moved &&
                            !latestIsBuffering &&
                            latestError == null &&
                            scrubPreviewMs == null &&
                            latestPlayer.isPlaying &&
                            savedSpeed < 2.0f
                        ) {
                            holdBoostActive = true
                            viewModel.setSpeed(2.0f)
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    ch.consume()
                                    if (!ch.pressed) break
                                }
                            } finally {
                                holdBoostActive = false
                                viewModel.setSpeed(savedSpeed)
                                if (savedSpeed != 1.0f) {
                                    gestureHud = "${savedSpeed}×"
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(isLocked, prefs.player.doubleTapSeekEnabled, skipStepMs) {
                detectTapGestures(
                    onTap = { offset ->
                        val activeSide = seekRippleSide
                        val p = latestPlayer
                        val isLive = session?.mediaType == "live" || p.isCurrentMediaItemLive
                        if (!isLocked && prefs.player.doubleTapSeekEnabled && activeSide != null) {
                            when {
                                activeSide == SeekRippleSide.LEFT && offset.x < size.width * 0.34f -> {
                                    val target = (p.currentPosition - skipStepMs).coerceAtLeast(0L)
                                    p.seekTo(target)
                                    positionMs = target
                                    triggerSeekFeedback(-skipStepMs)
                                    interactionTick++
                                    return@detectTapGestures
                                }
                                activeSide == SeekRippleSide.RIGHT && offset.x > size.width * 0.66f -> {
                                    val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition + skipStepMs, latestDurationMs, isLive)
                                    p.seekTo(target)
                                    positionMs = target
                                    triggerSeekFeedback(skipStepMs)
                                    interactionTick++
                                    return@detectTapGestures
                                }
                            }
                        }
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        val p = latestPlayer
                        val isLive = session?.mediaType == "live" || p.isCurrentMediaItemLive
                        when {
                            // Nuvio-style 3-zone double-tap with customizable step & clean vector side ripple (zero emojis!)
                            prefs.player.doubleTapSeekEnabled && offset.x < size.width * 0.34f -> {
                                val target = (p.currentPosition - skipStepMs).coerceAtLeast(0L)
                                p.seekTo(target)
                                positionMs = target
                                triggerSeekFeedback(-skipStepMs)
                            }
                            prefs.player.doubleTapSeekEnabled && offset.x > size.width * 0.66f -> {
                                val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition + skipStepMs, latestDurationMs, isLive)
                                p.seekTo(target)
                                positionMs = target
                                triggerSeekFeedback(skipStepMs)
                            }
                            else -> {
                                if (p.isPlaying) {
                                    p.pause()
                                    isPlaying = false
                                    gestureHud = "Paused"
                                } else {
                                    p.play()
                                    isPlaying = true
                                    gestureHud = "Playing"
                                }
                            }
                        }
                        interactionTick++
                    },
                )
            }
            .pointerInput(isLocked, prefs.player.sideGesturesEnabled) {
                if (!isLocked && prefs.player.sideGesturesEnabled) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            // Re-sync with hardware volume buttons before adjusting so volume never jumps
                            val curSys = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            if (volumePercent <= 100f) {
                                volumePercent = (curSys.toFloat() / maxSystemVol * 100f).coerceIn(0f, 100f)
                            }
                        },
                        onDragEnd = {
                            gestureHud = null
                            sideSwipeKind = null
                        },
                        onDragCancel = {
                            gestureHud = null
                            sideSwipeKind = null
                        },
                    ) { change, dragAmount ->
                        if (holdBoostActive) return@detectVerticalDragGestures
                        if (change.position.x < size.width / 2f) {
                            brightnessPercent = (brightnessPercent - dragAmount * 0.2f).coerceIn(5f, 100f)
                            activity?.window?.attributes = activity?.window?.attributes?.apply {
                                screenBrightness = brightnessPercent / 100f
                            }
                            lastSideSwipeKind = SideSwipeKind.BRIGHTNESS
                            sideSwipeKind = SideSwipeKind.BRIGHTNESS
                        } else {
                            applyVolume(volumePercent - dragAmount * 0.35f, showSideBar = true)
                        }
                    }
                }
            }
            .pointerInput(isLocked, prefs.player.swipeToSeek, isSeekable) {
                if (!isLocked && prefs.player.swipeToSeek && isSeekable) {
                    var dragStartPos = 0L
                    var totalDragPx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragStartPos = latestPlayer.currentPosition.coerceAtLeast(0L)
                            totalDragPx = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (holdBoostActive || latestIsBuffering) return@detectHorizontalDragGestures
                            totalDragPx += dragAmount
                            val target = StreamPlaybackPolicy.clampSeekPosition(dragStartPos + (totalDragPx * 130f).toLong(), latestDurationMs, latestIsLive)
                            scrubPreviewMs = target
                            val deltaSec = (target - dragStartPos) / 1000L
                            val sign = if (deltaSec >= 0) "+" else ""
                            gestureHud = "${formatTime(target)} ($sign${deltaSec}s)"
                            interactionTick++
                        },
                        onDragEnd = {
                            scrubPreviewMs?.let { target ->
                                latestPlayer.seekTo(target)
                                positionMs = target
                            }
                            scrubPreviewMs = null
                            gestureHud = null
                        },
                        onDragCancel = {
                            scrubPreviewMs = null
                            gestureHud = null
                        },
                    )
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { pv ->
                if (pv.player !== exoPlayer) {
                    pv.player = exoPlayer
                }
                pv.resizeMode = resizeMode
                pv.subtitleView?.apply {
                    val styleKey = "$subFontSp|$subTextOpacity|$subBgAlpha|$subFontFamily|$edgeType|${prefs.subtitles.textColorArgb}|${prefs.subtitles.backgroundPerLine}|${prefs.subtitles.bottomPaddingFraction}"
                    if (tag != styleKey) {
                        tag = styleKey
                        setApplyEmbeddedStyles(false)
                        setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, subFontSp)
                        setBottomPaddingFraction(prefs.subtitles.bottomPaddingFraction)
                        val bgAlpha = (subBgAlpha * 255).roundToInt().coerceIn(0, 255)
                        val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
                        val windowColor = if (prefs.subtitles.backgroundPerLine) AndroidColor.TRANSPARENT else bgColor
                        val rawFg = prefs.subtitles.textColorArgb.toInt()
                        val fgAlpha = (subTextOpacity * 255).roundToInt().coerceIn(51, 255)
                        val fgColor = AndroidColor.argb(
                            fgAlpha,
                            AndroidColor.red(rawFg),
                            AndroidColor.green(rawFg),
                            AndroidColor.blue(rawFg),
                        )
                        val typeface = when (subFontFamily) {
                            SubtitleFontFamily.SANS_SERIF -> Typeface.SANS_SERIF
                            SubtitleFontFamily.SERIF -> Typeface.SERIF
                            SubtitleFontFamily.MONOSPACE -> Typeface.MONOSPACE
                            SubtitleFontFamily.DEFAULT -> null
                        }
                        setStyle(
                            CaptionStyleCompat(
                                fgColor,
                                if (prefs.subtitles.backgroundPerLine) bgColor else AndroidColor.TRANSPARENT,
                                windowColor,
                                edgeType,
                                AndroidColor.BLACK,
                                typeface,
                            ),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Buffering spinner + live download speed readout
        if (isBuffering && errorMsg == null && !isInPipMode) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(color = tokens.accent, modifier = Modifier.size(46.dp))
                if (info.downloadSpeedMbps > 0.05f) {
                    Text(
                        text = "${"%.2f".format(info.downloadSpeedMbps)} Mbps",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        // Playback Error Card (matte obsidian — no glass glare)
        if (!isInPipMode) errorMsg?.let { err ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MythosColors.Abyss.copy(alpha = 0.96f)),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Playback Error", style = MaterialTheme.typography.headlineSmall, color = Color(0xFFFF6B6B))
                    Text(
                        "Decoder: ${decoderMode.shortLabel} · Transport: ${info.transportEngine}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = tokens.accent,
                    )
                    Text(err, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (viewModel.hasNextFallbackSource()) {
                            Button(
                                onClick = {
                                    val next = viewModel.switchToNextFallbackSource(
                                        resumePositionMs = positionMs,
                                        preferredAudioLanguage = prefs.player.preferredAudioLanguage,
                                        preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                                    )
                                    if (next != null) {
                                        fallbackRevision++
                                        gestureHud = "Switched to ${next.providerName.ifBlank { "next source" }}"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A7F37), contentColor = Color.White),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Next Source")
                            }
                        }
                        Button(onClick = { viewModel.retry() }, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                        Button(
                            onClick = { viewModel.switchHttpTransportFallback() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D333B), contentColor = Color.White),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Switch HTTP")
                        }
                        if (viewModel.ffmpegAvailable && decoderMode != DecoderMode.SOFTWARE) {
                            Button(
                                onClick = { viewModel.switchDecoderMode(DecoderMode.SOFTWARE, persist = false) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F6FEB), contentColor = Color.White),
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Try SW+")
                            }
                        }
                        Button(onClick = { openExternalPlayer() }, colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist, contentColor = Color.White)) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("External")
                        }
                    }
                }
            }
        }

        LaunchedEffect(gestureHud, scrubPreviewMs, holdBoostActive) {
            if (gestureHud != null && scrubPreviewMs == null && !holdBoostActive) {
                delay(1_100)
                gestureHud = null
            }
        }

        if (!isInPipMode) gestureHud?.let { label ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(safeMarginMod)
                    .padding(top = 64.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50)),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                )
            }
        }

        // Vector Hold-for-2× pill (top-center, zero emojis!)
        AnimatedVisibility(
            visible = holdBoostActive && !isInPipMode,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(safeMarginMod)
                .padding(top = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text("2× Speed", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
            }
        }

        // Cinematic side-aligned double-tap seek ripples (LEFT rewind / RIGHT forward, zero emojis!)
        AnimatedVisibility(
            visible = seekRippleSide == SeekRippleSide.LEFT && !isInPipMode,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.36f)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.White.copy(alpha = 0.14f),
                                0.72f to Color.Black.copy(alpha = 0.16f),
                                1f to Color.Transparent,
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.FastRewind,
                            contentDescription = "Rewind",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            "-${seekRippleAccumSec}s",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = seekRippleSide == SeekRippleSide.RIGHT && !isInPipMode,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.36f)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.28f to Color.Black.copy(alpha = 0.16f),
                                1f to Color.White.copy(alpha = 0.14f),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.FastForward,
                            contentDescription = "Forward",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            "+${seekRippleAccumSec}s",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Live Info Telemetry HUD (plain dark matte panel — no glass glare, clamped safely for portrait)
        if (showInfoHud && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(safeMarginMod)
                    .padding(top = 62.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 360.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.84f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val engineBadge = StreamPlaybackPolicy.classifyEngineBadge(
                        info.videoDecoderName,
                        info.audioDecoderName,
                        decoderMode.shortLabel,
                    )
                    Text("Engine: $engineBadge (${decoderMode.shortLabel})${if (info.ffmpegVersion.isNotBlank()) " · FFmpeg ${info.ffmpegVersion}" else ""}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = tokens.accent)
                    Text("Video: ${info.videoCodec} · ${info.resolution} ${if (info.fps > 0) "@ ${"%.1f".format(info.fps)}fps" else ""} · MIME: ${info.containerMime}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Text("V-Dec: ${info.videoDecoderName}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Audio: ${info.audioCodec} · A-Dec: ${info.audioDecoderName}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Net: ${info.transportEngine} · Recoveries: ${info.recoveryCount} · Seek: ${info.seekPrecision} · Cache: ${info.bufferProfile} (back ${info.backBufferSec.roundToInt()}s)", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("DSP: Night ${nightMode.label} · Vol ${volumePercent.roundToInt()}% · SilSkip ${if (info.skipSilence) "ON" else "OFF"} · ${selectedSpeed}× · $resizeLabel", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Bitrate: ${info.bitrateKbps} kbps · Speed: ${"%.2f".format(info.downloadSpeedMbps)} Mbps · Buf: ${"%.1f".format(info.bufferAheadSec)}s · Drop: ${info.droppedFrames}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                }
            }
        }

        if (isLocked && controlsVisible && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .then(safeMarginMod)
                    .padding(start = 24.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .clickable { isLocked = false },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = tokens.accent, modifier = Modifier.size(24.dp))
            }
        }

        // Side-aligned brightness (LEFT) / volume (RIGHT) capsule indicators — exact NuvioMobile-Enhanced style
        AnimatedVisibility(
            visible = sideSwipeKind != null && !isInPipMode,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val isBright = lastSideSwipeKind == SideSwipeKind.BRIGHTNESS
            val rawPct = if (isBright) brightnessPercent else volumePercent
            val barLevel = if (isBright) (rawPct / 100f).coerceIn(0f, 1f) else (rawPct / 200f).coerceIn(0f, 1f)
            val animLevel by animateFloatAsState(barLevel, tween(80), label = "sideSwipeBar")
            val reading = if (!isBright && rawPct > 100f) "${rawPct.roundToInt()}%" else "${rawPct.roundToInt()}"
            Box(Modifier.fillMaxSize().then(safeMarginMod)) {
                Column(
                    modifier = Modifier
                        .align(if (isBright) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 24.dp)
                        .width(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = reading,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            shadow = Shadow(Color.Black.copy(alpha = 0.85f), blurRadius = 8f),
                        ),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.wrapContentWidth(unbounded = true),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(animLevel)
                                .clip(RoundedCornerShape(50))
                                .background(if (!isBright && rawPct > 100f) tokens.accent else Color.White),
                        )
                    }
                }
            }
        }

        // === NUVIO MOBILE-ENHANCED (issue #258 / feature/player-ui-redesign) PLAYER OVERLAY ===
        AnimatedVisibility(visible = controlsVisible && !isLocked && !isInPipMode, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            val decoderBadge = StreamPlaybackPolicy.classifyEngineBadge(
                info.videoDecoderName,
                info.audioDecoderName,
                decoderMode.shortLabel,
            )
            val qualityChips = remember(
                info.widthPx,
                info.heightPx,
                info.videoCodec,
                info.dynamicRange,
                info.audioCodec,
                info.audioChannels,
                info.audioLanguage,
                decoderBadge,
                session?.providerName,
            ) {
                StreamPlaybackPolicy.buildQualityChips(
                    widthPx = info.widthPx,
                    heightPx = info.heightPx,
                    videoCodec = info.videoCodec,
                    dynamicRange = info.dynamicRange,
                    audioCodec = info.audioCodec,
                    audioChannels = info.audioChannels,
                    audioLanguage = info.audioLanguage,
                    decoderBadge = decoderBadge,
                    providerName = session?.providerName.orEmpty(),
                )
            }
            val bottomScroll = rememberScrollState()

            Box(modifier = Modifier.fillMaxSize()) {
                // Top scrim (160dp subtle fade, zero clutter)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.72f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
                // Bottom scrim (260dp smooth fade protecting title + quality chips + timeline + action row)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.84f),
                            ),
                        ),
                )

                Box(modifier = Modifier.fillMaxSize().then(safeMarginMod)) {
                    // TOP BAR — Pro cinema layout: Back + Title/status on left, Decoder pill + utility icons on right
                    val topStatusLine = buildList {
                        if (prefs.player.privateViewing) add("Private")
                        if (sleepRemainingMs > 0L) add("Sleep ${StreamPlaybackPolicy.formatRemainingTimer(sleepRemainingMs)}")
                        else if (sleepAtEndOfVideo) add("Sleep at End")
                        if (abStartMs != null) add(StreamPlaybackPolicy.formatAbLoopLabel(abStartMs, abEndMs))
                        if (endsAtText.isNotBlank()) add(endsAtText)
                    }.joinToString(" · ")
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                        ) {
                            TopIcon(Icons.Rounded.ArrowBack, "Back", glass = glassControls, onClick = onBack)
                            Column(modifier = Modifier.weight(1f)) {
                                val showLogo = prefs.player.showTitleLogo && !session?.logoUrl.isNullOrBlank() && !logoLoadFailed
                                if (showLogo) {
                                    AsyncImage(
                                        model = session?.logoUrl,
                                        contentDescription = title,
                                        contentScale = ContentScale.Fit,
                                        alignment = Alignment.CenterStart,
                                        onError = { logoLoadFailed = true },
                                        modifier = Modifier
                                            .height(26.dp)
                                            .widthIn(max = 180.dp),
                                    )
                                } else {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (topStatusLine.isNotBlank()) {
                                    Text(
                                        text = topStatusLine,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = if (sleepRemainingMs > 0L || sleepAtEndOfVideo || abStartMs != null) tokens.accent else Color.White.copy(alpha = 0.70f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (glassControls) 4.dp else 2.dp),
                        ) {
                            // Clear active Decoder Mode pill (tap opens Engine sheet — zero accidental mid-play rebuild!)
                            Row(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (decoderMode == DecoderMode.SOFTWARE) tokens.accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = if (glassControls) 0.45f else 0.22f))
                                    .border(
                                        0.75.dp,
                                        if (decoderMode == DecoderMode.SOFTWARE) tokens.accent.copy(alpha = 0.75f) else Color.White.copy(alpha = if (glassControls) 0.26f else 0.14f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable {
                                        interactionTick++
                                        activeSheet = PlayerSheet.SPEED_DSP
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = if (decoderMode == DecoderMode.SOFTWARE) tokens.accent else Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = decoderBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                                    color = if (decoderMode == DecoderMode.SOFTWARE) tokens.accent else Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            if (!isCompactPlayerWidth) {
                                TopIcon(Icons.Rounded.PictureInPictureAlt, "PiP", glass = glassControls) { onEnterPip() }
                            }
                            TopIcon(Icons.Rounded.ScreenRotation, "Rotate", glass = glassControls) { isLandscapeLocked = !isLandscapeLocked }
                            TopIcon(Icons.Rounded.Info, "Info", if (showInfoHud) tokens.accent else Color.White, glass = glassControls) { showInfoHud = !showInfoHud }
                            TopIcon(Icons.Rounded.LockOpen, "Lock", glass = glassControls) { isLocked = true }
                        }
                    }

                    // MIDDLE-LEFT VERTICAL SPEED RAIL (+ / 1.0× / −) — Nuvio Enhanced Beta #258 style on landscape
                    val stepSpeeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    if (isLandscapePlayer && prefs.player.showSpeedRail && sideSwipeKind != SideSwipeKind.BRIGHTNESS && seekRippleSide != SeekRippleSide.LEFT) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 18.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.50f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                .padding(vertical = 3.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "+",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val next = stepSpeeds.firstOrNull { it > selectedSpeed + 0.01f } ?: stepSpeeds.last()
                                        viewModel.setSpeed(next)
                                        gestureHud = "${next}×"
                                        interactionTick++
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                            Text(
                                if (selectedSpeed == selectedSpeed.toInt().toFloat()) "${selectedSpeed.toInt()}.0×" else "${selectedSpeed}×",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                                color = if (selectedSpeed != 1.0f) tokens.accent else Color.White.copy(alpha = 0.90f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        interactionTick++
                                        activeSheet = PlayerSheet.SPEED_DSP
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Text(
                                "−",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val prev = stepSpeeds.lastOrNull { it < selectedSpeed - 0.01f } ?: stepSpeeds.first()
                                        viewModel.setSpeed(prev)
                                        gestureHud = "${prev}×"
                                        interactionTick++
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // CENTER TRANSPORT CLUSTER — clean unobstructed Play/Pause; borderless skip glyphs honor showSkipButtons
                    if ((!isBuffering || errorMsg != null) && seekRippleSide == null) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompactPlayerWidth) 28.dp else 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (prefs.player.showSkipButtons && isSeekable) {
                                val stepSec = (skipStepMs / 1000L).toInt()
                                Column(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (glassControls) {
                                                Modifier
                                                    .background(Color.Black.copy(alpha = 0.34f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                            } else Modifier,
                                        )
                                        .clickable {
                                            val p = latestPlayer
                                            val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition - skipStepMs, latestDurationMs, latestIsLive)
                                            p.seekTo(target)
                                            positionMs = target
                                            triggerSeekFeedback(-skipStepMs)
                                            interactionTick++
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        if (stepSec == 10) Icons.Rounded.Replay10 else Icons.Rounded.FastRewind,
                                        contentDescription = "Back ${stepSec}s",
                                        tint = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.size(if (stepSec == 10) 30.dp else 22.dp),
                                    )
                                    if (stepSec != 10) {
                                        Text("-${stepSec}s", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = Color.White)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = if (glassControls) 0.48f else 0.28f))
                                    .then(
                                        if (glassControls) Modifier.border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                        else Modifier,
                                    )
                                    .clickable {
                                        val p = latestPlayer
                                        if (p.isPlaying) {
                                            p.pause()
                                            isPlaying = false
                                        } else {
                                            p.play()
                                            isPlaying = true
                                        }
                                        interactionTick++
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                            if (prefs.player.showSkipButtons && isSeekable) {
                                val stepSec = (skipStepMs / 1000L).toInt()
                                Column(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (glassControls) {
                                                Modifier
                                                    .background(Color.Black.copy(alpha = 0.34f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                            } else Modifier,
                                        )
                                        .clickable {
                                            val p = latestPlayer
                                            val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition + skipStepMs, latestDurationMs, latestIsLive)
                                            p.seekTo(target)
                                            positionMs = target
                                            triggerSeekFeedback(skipStepMs)
                                            interactionTick++
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        if (stepSec == 10) Icons.Rounded.Forward10 else Icons.Rounded.FastForward,
                                        contentDescription = "Forward ${stepSec}s",
                                        tint = Color.White.copy(alpha = 0.92f),
                                        modifier = Modifier.size(if (stepSec == 10) 30.dp else 22.dp),
                                    )
                                    if (stepSec != 10) {
                                        Text("+${stepSec}s", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    // SKIP INTRO — crisp pill cleanly above bottom controls
                    if (prefs.player.showSkipButtons && isSeekable) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 22.dp, bottom = if (!isPlaying && prefs.player.showQualityChipsOnPause) 142.dp else 116.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = if (glassControls) 0.62f else 0.36f))
                                .border(0.75.dp, Color.White.copy(alpha = if (glassControls) 0.28f else 0.16f), RoundedCornerShape(8.dp))
                                .clickable {
                                    val p = latestPlayer
                                    val target = StreamPlaybackPolicy.clampSeekPosition(p.currentPosition + prefs.player.skipIntroOffsetSec * 1_000L, latestDurationMs, latestIsLive)
                                    p.seekTo(target)
                                    interactionTick++
                                },
                        ) {
                            Text(
                                "Skip +${prefs.player.skipIntroOffsetSec}s",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }

                    // BOTTOM STACK — Quality chips (paused) -> Scrub preview badge -> Capsule seekbar -> Organized Nuvio Beta action bar
                    val showExpandedBottomInline = configuration.screenWidthDp >= 700
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = if (isCompactPlayerWidth) 14.dp else 22.dp, vertical = 10.dp),
                    ) {
                        AnimatedVisibility(
                            visible = scrubPreviewMs != null && !isLiveStream,
                            enter = fadeIn(tween(100)),
                            exit = fadeOut(tween(120)),
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp),
                        ) {
                            Text(
                                text = formatTime(scrubPreviewMs ?: displayPosMs),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        AnimatedVisibility(
                            visible = !isPlaying && prefs.player.showQualityChipsOnPause && qualityChips.isNotEmpty() && scrubPreviewMs == null,
                            enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(160)) + shrinkVertically(tween(160)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(bottom = 6.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                qualityChips.forEach { chip ->
                                    NuvioQualityChip(chip)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isLiveStream) "LIVE" else formatTime(displayPosMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isLiveStream) tokens.accent else Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.widthIn(min = 44.dp),
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                NuvioCapsuleTimeline(
                                    positionMs = displayPosMs,
                                    bufferedMs = if (prefs.player.showBufferedRange) bufferedMs else 0L,
                                    durationMs = durationMs,
                                    isSeekable = isSeekable,
                                    isLive = isLiveStream,
                                    accentColor = tokens.accent,
                                    onScrubChange = { target ->
                                        scrubPreviewMs = StreamPlaybackPolicy.clampSeekPosition(target, durationMs, latestIsLive)
                                        interactionTick++
                                    },
                                    onScrubFinished = { target ->
                                        val clamped = StreamPlaybackPolicy.clampSeekPosition(target, latestDurationMs, latestIsLive)
                                        latestPlayer.seekTo(clamped)
                                        positionMs = clamped
                                        scrubPreviewMs = null
                                        interactionTick++
                                    },
                                )
                            }
                            Text(
                                text = if (isLiveStream) "" else if (showRemainingTime && durationMs > 0L) "-${formatTime((durationMs - displayPosMs).coerceAtLeast(0L))}" else formatTime(durationMs),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .widthIn(min = 44.dp)
                                    .clickable(enabled = !isLiveStream) {
                                        showRemainingTime = !showRemainingTime
                                        interactionTick++
                                    },
                                textAlign = TextAlign.End,
                            )
                        }

                        // Organized secondary drawer on portrait / narrow widths (zero clutter, zero clipping!)
                        val speedLabel = if (selectedSpeed == selectedSpeed.toInt().toFloat()) "${selectedSpeed.toInt()}.0×" else "${selectedSpeed}×"
                        AnimatedVisibility(
                            visible = !showExpandedBottomInline && bottomMoreExpanded,
                            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
                            exit = fadeOut(tween(120)) + shrinkVertically(tween(140)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 4.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PlayerControlPill(
                                    icon = Icons.Rounded.Speed,
                                    label = speedLabel,
                                    highlighted = selectedSpeed != 1.0f,
                                    accent = tokens.accent,
                                ) {
                                    interactionTick++
                                    activeSheet = PlayerSheet.SPEED_DSP
                                }
                                PlayerControlPill(Icons.Rounded.AspectRatio, resizeLabel) {
                                    val nextIdx = (resizeModeIdx + 1) % 3
                                    resizeModeIdx = nextIdx
                                    gestureHud = "Aspect: " + when (nextIdx) {
                                        1 -> "Crop"
                                        2 -> "Fill"
                                        else -> "Fit"
                                    }
                                    interactionTick++
                                }
                                PlayerControlPill(
                                    icon = Icons.Rounded.Repeat,
                                    label = "Loop",
                                    highlighted = abStartMs != null,
                                    accent = tokens.accent,
                                ) {
                                    val now = latestPlayer.currentPosition.coerceAtLeast(0L)
                                    when {
                                        abStartMs == null -> {
                                            abStartMs = now
                                            gestureHud = "Loop A: ${formatTime(now)}"
                                        }
                                        abEndMs == null -> {
                                            val start = abStartMs ?: now
                                            if (now > start + 1_000L) {
                                                abEndMs = now
                                                gestureHud = StreamPlaybackPolicy.formatAbLoopLabel(start, now)
                                            } else {
                                                gestureHud = "Move ahead of A first"
                                            }
                                        }
                                        else -> {
                                            abStartMs = null
                                            abEndMs = null
                                            gestureHud = "A–B Loop Cleared"
                                        }
                                    }
                                    interactionTick++
                                }
                                if (isCompactPlayerWidth) {
                                    PlayerControlPill(Icons.Rounded.PictureInPictureAlt, "PiP") { onEnterPip() }
                                }
                                PlayerControlPill(Icons.Rounded.OpenInNew, "External") { openExternalPlayer() }
                            }
                        }

                        // Primary bottom bar: clean Nuvio Enhanced Beta order — CC · Audio · Quality · Decoder (+ More on narrow / inline on wide!)
                        val wideBarArrangement = when (prefs.player.toolbarAlignment) {
                            PlayerBarAlignment.LEFT -> Arrangement.SpaceBetween
                            PlayerBarAlignment.CENTER -> Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                            PlayerBarAlignment.RIGHT -> Arrangement.spacedBy(10.dp, Alignment.End)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (showExpandedBottomInline) wideBarArrangement else Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isCompactPlayerWidth) 0.dp else 4.dp),
                            ) {
                                PlayerControlPill(
                                    icon = Icons.Rounded.Subtitles,
                                    label = if (isCompactPlayerWidth) "CC" else "Subtitles",
                                    compact = isCompactPlayerWidth,
                                ) {
                                    interactionTick++
                                    activeSheet = PlayerSheet.SUBTITLES
                                }
                                PlayerControlPill(
                                    icon = Icons.Rounded.Audiotrack,
                                    label = "Audio",
                                    compact = isCompactPlayerWidth,
                                ) {
                                    interactionTick++
                                    activeSheet = PlayerSheet.AUDIO
                                }
                                PlayerControlPill(
                                    icon = Icons.Rounded.HighQuality,
                                    label = "Quality",
                                    compact = isCompactPlayerWidth,
                                ) {
                                    interactionTick++
                                    activeSheet = PlayerSheet.QUALITY
                                }
                                PlayerControlPill(
                                    icon = Icons.Rounded.Memory,
                                    label = if (isCompactPlayerWidth) decoderBadge else "Decoder",
                                    highlighted = decoderMode == DecoderMode.SOFTWARE || nightMode != NightModeLevel.OFF,
                                    accent = tokens.accent,
                                    compact = isCompactPlayerWidth,
                                ) {
                                    interactionTick++
                                    activeSheet = PlayerSheet.SPEED_DSP
                                }
                            }

                            if (showExpandedBottomInline) {
                                Row(
                                    modifier = Modifier.horizontalScroll(bottomScroll),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 6.dp)
                                            .width(1.dp)
                                            .height(18.dp)
                                            .background(Color.White.copy(alpha = 0.22f)),
                                    )
                                    PlayerControlPill(Icons.Rounded.AspectRatio, resizeLabel) {
                                        val nextIdx = (resizeModeIdx + 1) % 3
                                        resizeModeIdx = nextIdx
                                        gestureHud = "Aspect: " + when (nextIdx) {
                                            1 -> "Crop"
                                            2 -> "Fill"
                                            else -> "Fit"
                                        }
                                        interactionTick++
                                    }
                                    PlayerControlPill(
                                        icon = Icons.Rounded.Repeat,
                                        label = "Loop",
                                        highlighted = abStartMs != null,
                                        accent = tokens.accent,
                                    ) {
                                        val now = latestPlayer.currentPosition.coerceAtLeast(0L)
                                        when {
                                            abStartMs == null -> {
                                                abStartMs = now
                                                gestureHud = "Loop A: ${formatTime(now)}"
                                            }
                                            abEndMs == null -> {
                                                val start = abStartMs ?: now
                                                if (now > start + 1_000L) {
                                                    abEndMs = now
                                                    gestureHud = StreamPlaybackPolicy.formatAbLoopLabel(start, now)
                                                } else {
                                                    gestureHud = "Move ahead of A first"
                                                }
                                            }
                                            else -> {
                                                abStartMs = null
                                                abEndMs = null
                                                gestureHud = "A–B Loop Cleared"
                                            }
                                        }
                                        interactionTick++
                                    }
                                    PlayerControlPill(Icons.Rounded.OpenInNew, "External") { openExternalPlayer() }
                                }
                            } else {
                                PlayerControlPill(
                                    icon = if (bottomMoreExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.MoreHoriz,
                                    label = "More",
                                    highlighted = bottomMoreExpanded,
                                    accent = tokens.accent,
                                    compact = isCompactPlayerWidth,
                                ) {
                                    bottomMoreExpanded = !bottomMoreExpanded
                                    interactionTick++
                                }
                            }
                        }
                    }
                }
            }
        }

        // === QUALITY SHEET ===
        if (activeSheet == PlayerSheet.QUALITY) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text("Video Quality", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                isBuffering && qualities.isEmpty() -> "Loading stream renditions..."
                                qualities.size <= 1 -> "Single-quality stream detected (no alternate HLS/DASH bitrates)."
                                else -> "Select exact rendition or keep Auto adaptive."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MythosColors.TextMuted,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    items(qualities, key = { it.id }) { q ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (q.isSelected) tokens.accent.copy(alpha = 0.22f) else MythosColors.Mist)
                                .clickable(enabled = q.isSupported || q.isAuto) {
                                    viewModel.selectQuality(q)
                                    gestureHud = "Quality: ${q.label}"
                                    activeSheet = PlayerSheet.NONE
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(q.label, style = MaterialTheme.typography.titleMedium, color = if (q.isSupported || q.isAuto) Color.White else MythosColors.TextMuted)
                                if (q.subLabel.isNotBlank()) Text(q.subLabel, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                            }
                            if (q.isSelected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = tokens.accent)
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }

        // === DEDICATED AUDIO TRACKS SHEET ===
        if (activeSheet == PlayerSheet.AUDIO) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = tokens.accent)
                            Text("Audio Tracks (${audioTracks.size})", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    if (audioTracks.isEmpty()) {
                        item {
                            Text(
                                "Default audio track only.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextMuted,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        items(audioTracks, key = { it.id }) { tr ->
                            TrackRow(tr.label, tr.subLabel, tr.isSelected, tokens.accent) {
                                viewModel.selectAudio(tr)
                                gestureHud = "Audio: ${tr.label}"
                                activeSheet = PlayerSheet.NONE
                            }
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
            }
        }

        // === DEDICATED SUBTITLES SHEET ===
        if (activeSheet == PlayerSheet.SUBTITLES) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = tokens.accent)
                            Text("Subtitles (${(subtitleTracks.size - 1).coerceAtLeast(0)})", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                    items(subtitleTracks, key = { it.id }) { tr ->
                        TrackRow(tr.label, tr.subLabel, tr.isSelected, tokens.accent) {
                            viewModel.selectSubtitle(tr)
                            gestureHud = "Subtitle: ${tr.label}"
                            activeSheet = PlayerSheet.NONE
                        }
                    }

                    item {
                        Spacer(Modifier.height(8.dp))
                        Text("Load External Subtitle URL (.srt / .vtt)", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MythosInputField(
                                value = extSubUrl,
                                onValueChange = { extSubUrl = it },
                                placeholder = "https://.../sub.srt",
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    viewModel.addExternalSubtitle(extSubUrl, "Custom URL")
                                    extSubUrl = ""
                                    gestureHud = "External subtitle loaded"
                                },
                                enabled = extSubUrl.trim().lowercase().startsWith("http"),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Subtitle Font", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SubtitleFontFamily.entries.forEach { fam ->
                                val sel = subFontFamily == fam
                                Text(
                                    text = fam.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                    color = if (sel) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) Color.White else MythosColors.Mist)
                                        .clickable {
                                            subFontFamily = fam
                                            viewModel.saveSubtitleStyle(prefs.subtitles.copy(fontFamily = fam))
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Subtitle Size: ${subFontSp.roundToInt()} sp", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = subFontSp,
                            onValueChange = { subFontSp = it },
                            onValueChangeFinished = {
                                viewModel.saveSubtitleStyle(prefs.subtitles.copy(fontSizeSp = subFontSp))
                            },
                            valueRange = 12f..60f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        Text("Text Opacity: ${(subTextOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = subTextOpacity,
                            onValueChange = { subTextOpacity = it },
                            onValueChangeFinished = {
                                viewModel.saveSubtitleStyle(prefs.subtitles.copy(textOpacity = subTextOpacity))
                            },
                            valueRange = 0.2f..1f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        Text("Subtitle Background Opacity: ${(subBgAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = subBgAlpha,
                            onValueChange = { subBgAlpha = it },
                            onValueChangeFinished = {
                                viewModel.saveSubtitleStyle(prefs.subtitles.copy(backgroundOpacity = subBgAlpha))
                            },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        Text("Sync-by-Ear Delay (external SRT/VTT): ${subDelayMs} ms", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val delta = viewModel.controller.syncCalculator.markHeard(System.currentTimeMillis())
                                    if (delta != null) {
                                        subDelayMs += delta
                                        viewModel.applySubtitleOffset(subDelayMs) { n ->
                                            gestureHud = if (n > 0) "Shifted $n sub(s) by ${subDelayMs}ms" else "Offset ${subDelayMs}ms (external subs only)"
                                        }
                                    } else {
                                        gestureHud = "Tap 'Saw' when subtitle appears"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                            ) { Text("Heard") }
                            Button(
                                onClick = {
                                    val delta = viewModel.controller.syncCalculator.markSaw(System.currentTimeMillis())
                                    if (delta != null) {
                                        subDelayMs += delta
                                        viewModel.applySubtitleOffset(subDelayMs) { n ->
                                            gestureHud = if (n > 0) "Shifted $n sub(s) by ${subDelayMs}ms" else "Offset ${subDelayMs}ms (external subs only)"
                                        }
                                    } else {
                                        gestureHud = "Tap 'Heard' when voice speaks"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist),
                            ) { Text("Saw") }
                            Button(
                                onClick = {
                                    subDelayMs = 0L
                                    viewModel.controller.syncCalculator.reset()
                                    viewModel.applySubtitleOffset(0L) { gestureHud = "Subtitle sync reset" }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist),
                            ) { Text("Reset") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    subDelayMs -= 100L
                                    viewModel.applySubtitleOffset(subDelayMs) { n ->
                                        gestureHud = if (n > 0) "Sync ${subDelayMs}ms" else "Offset ${subDelayMs}ms (no ext sub)"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist),
                            ) { Text("-100ms") }
                            Button(
                                onClick = {
                                    subDelayMs += 100L
                                    viewModel.applySubtitleOffset(subDelayMs) { n ->
                                        gestureHud = if (n > 0) "Sync ${subDelayMs}ms" else "Offset ${subDelayMs}ms (no ext sub)"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist),
                            ) { Text("+100ms") }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }

        // === SPEED & DSP SHEET ===
        if (activeSheet == PlayerSheet.SPEED_DSP) {
            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Memory, contentDescription = null, tint = tokens.accent)
                        Text("Decoder & Playback", style = MaterialTheme.typography.headlineSmall)
                    }

                    Text(
                        text = if (viewModel.ffmpegAvailable) {
                            "Decoder Engine (FFmpeg ${viewModel.ffmpegVersion.ifBlank { "Ready" }} · H.264/HEVC/VP8-9/AC3/DTS/TrueHD)"
                        } else {
                            "Decoder Engine (System MediaCodec)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DecoderMode.entries.forEach { dm ->
                            val sel = decoderMode == dm
                            Text(
                                text = dm.shortLabel,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.switchDecoderMode(dm, persist = true) }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Text("Seek Precision (${seekPrecision.label})", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SeekPrecision.entries.forEach { sp ->
                            val sel = seekPrecision == sp
                            Text(
                                text = sp.shortLabel,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.setSeekPrecision(sp, persist = true) }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Text("Buffer & Back-Buffer Cache (max ${bufferProfile.maxBufferMs / 1000}s · rewind ${bufferProfile.backBufferMs / 1000}s)", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BufferProfile.entries.forEach { bp ->
                            val sel = bufferProfile == bp
                            Text(
                                text = bp.shortLabel,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.setBufferProfile(bp, persist = true) }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Text("HTTP Transport (Active: ${info.transportEngine})", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransportMode.entries.forEach { tm ->
                            val sel = transportMode == tm
                            Text(
                                text = tm.shortLabel,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.setTransportMode(tm, persist = true) }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Skip Silence (Audio)", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = if (skipSilence) "ON" else "OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (skipSilence) Color.Black else Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (skipSilence) Color.White else MythosColors.Mist)
                                .clickable { viewModel.setSkipSilence(!skipSilence, persist = true) }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                        Text("Sleep Timer", style = MaterialTheme.typography.labelMedium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("Off" to 0, "15m" to 15, "30m" to 30, "45m" to 45, "60m" to 60, "End" to -1).forEach { (lbl, mins) ->
                            val sel = sleepSelectedMinutes == mins
                            Text(
                                text = lbl,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .widthIn(min = 50.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) tokens.accent else MythosColors.Mist)
                                    .clickable {
                                        sleepSelectedMinutes = mins
                                        when (mins) {
                                            0 -> {
                                                sleepTargetEpochMs = null
                                                sleepAtEndOfVideo = false
                                                gestureHud = "Sleep Timer: Off"
                                            }
                                            -1 -> {
                                                sleepTargetEpochMs = null
                                                sleepAtEndOfVideo = true
                                                gestureHud = "Sleep Timer: End of Video"
                                            }
                                            else -> {
                                                sleepAtEndOfVideo = false
                                                sleepTargetEpochMs = System.currentTimeMillis() + mins * 60_000L
                                                gestureHud = "Sleep Timer: ${mins}m"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }

                    Text("A–B Loop: ${StreamPlaybackPolicy.formatAbLoopLabel(abStartMs, abEndMs)}", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Set A",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MythosColors.Mist)
                                .clickable {
                                    val now = latestPlayer.currentPosition.coerceAtLeast(0L)
                                    abStartMs = now
                                    val existingEnd = abEndMs
                                    if (existingEnd != null && existingEnd <= now) abEndMs = null
                                    gestureHud = "Loop A: ${formatTime(now)}"
                                }
                                .padding(vertical = 8.dp),
                        )
                        Text(
                            text = "Set B",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MythosColors.Mist)
                                .clickable {
                                    val start = abStartMs ?: 0L
                                    val now = latestPlayer.currentPosition.coerceAtLeast(0L)
                                    if (now > start + 1_000L) {
                                        abStartMs = start
                                        abEndMs = now
                                        gestureHud = StreamPlaybackPolicy.formatAbLoopLabel(start, now)
                                    } else {
                                        gestureHud = "Move ahead of A first"
                                    }
                                }
                                .padding(vertical = 8.dp),
                        )
                        Text(
                            text = "Clear",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MythosColors.Mist)
                                .clickable {
                                    abStartMs = null
                                    abEndMs = null
                                    gestureHud = "A–B Loop Cleared"
                                }
                                .padding(vertical = 8.dp),
                        )
                    }

                    Text("Playback Speed (Tip: hold video for 2×)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        speeds.forEach { sp ->
                            val sel = selectedSpeed == sp
                            Text(
                                text = "${sp}×",
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .widthIn(min = 50.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.setSpeed(sp) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }

                    Text("Volume & Boost: ${volumePercent.roundToInt()}% (>100% uses LoudnessEnhancer)", style = MaterialTheme.typography.labelMedium)
                    Slider(value = volumePercent, onValueChange = { applyVolume(it) }, valueRange = 0f..200f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))

                    Text("Night Mode Dialogue Lift (DynamicsProcessing)", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NightModeLevel.entries.forEach { lvl ->
                            val sel = nightMode == lvl
                            Text(
                                text = lvl.name,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable {
                                        nightMode = lvl
                                        viewModel.setNightMode(lvl, persist = true)
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Text("Aspect Ratio / Resize Mode", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Fit" to 0, "Crop" to 1, "Fill" to 2).forEach { (lbl, idx) ->
                            val sel = resizeModeIdx == idx
                            Text(
                                text = lbl,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { resizeModeIdx = idx }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun TopIcon(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    glass: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .then(
                if (glass) {
                    Modifier
                        .background(Color.Black.copy(alpha = 0.34f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                } else Modifier,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun PlayerControlPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    accent: Color = Color.White,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val contentColor = if (highlighted) accent else Color.White.copy(alpha = 0.92f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 7.dp else 10.dp, vertical = if (compact) 7.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(if (compact) 17.dp else 18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 10.5.sp else 11.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun NuvioQualityChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Thumbless capsule seekbar matching devenchande/NuvioMobile-Enhanced PlayerTimeline.kt:
 * 6dp resting track expanding smoothly to 10dp while dragging or pressing.
 */
@Composable
private fun NuvioCapsuleTimeline(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    isSeekable: Boolean,
    isLive: Boolean,
    accentColor: Color,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragTargetMs by remember { mutableLongStateOf(0L) }
    val trackThickness by animateDpAsState(
        targetValue = if (dragging) 10.dp else 6.dp,
        animationSpec = tween(if (dragging) 120 else 180),
        label = "nuvioTimelineThickness",
    )
    val safeDur = durationMs.coerceAtLeast(1L)
    val playedFrac = if (isLive) 1f else if (durationMs > 0L) (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f
    val bufferedFrac = if (isSeekable) (bufferedMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .pointerInput(isSeekable, safeDur) {
                if (!isSeekable) return@pointerInput
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onScrubFinished((frac * safeDur).toLong())
                }
            }
            .pointerInput(isSeekable, safeDur) {
                if (!isSeekable) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragTargetMs = (frac * safeDur).toLong()
                        onScrubChange(dragTargetMs)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragTargetMs = (frac * safeDur).toLong()
                        onScrubChange(dragTargetMs)
                    },
                    onDragEnd = {
                        dragging = false
                        onScrubFinished(dragTargetMs)
                    },
                    onDragCancel = {
                        dragging = false
                        onScrubFinished(dragTargetMs)
                    },
                )
            }
            .drawBehind {
                val th = trackThickness.toPx()
                val topY = (size.height - th) / 2f
                val r = CornerRadius(th / 2f, th / 2f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, th),
                    cornerRadius = r,
                )
                if (bufferedFrac > 0f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.44f),
                        topLeft = Offset(0f, topY),
                        size = Size(size.width * bufferedFrac, th),
                        cornerRadius = r,
                    )
                }
                if (playedFrac > 0f) {
                    drawRoundRect(
                        color = if (isLive) accentColor.copy(alpha = 0.85f) else accentColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width * playedFrac, th),
                        cornerRadius = r,
                    )
                }
            },
    )
}

@Composable
private fun TrackRow(title: String, subtitle: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else MythosColors.Mist)
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent)
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
