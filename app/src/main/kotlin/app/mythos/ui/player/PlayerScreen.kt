package app.mythos.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import app.mythos.core.designsystem.components.MythosInputField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import app.mythos.core.model.DecoderPriorityMode
import app.mythos.core.model.InternalPlayerEngine
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlayerToolbarButton
import app.mythos.core.model.PlayerToolbarLayout
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.SkipIntervalRules
import app.mythos.core.model.SkipSegmentType
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.SubtitleFontFamily
import app.mythos.core.model.SubtitleTextColor
import app.mythos.core.model.TransportMode
import app.mythos.core.player.AudioOutputRouteKey
import app.mythos.core.player.MythosPlayerController
import app.mythos.core.player.PlayerErrorPresenter
import app.mythos.core.player.StreamPlaybackPolicy
import app.mythos.core.player.mpv.MythosMpvSurfaceView
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class PlayerSheet { NONE, QUALITY, AUDIO, SUBTITLES, SPEED_DSP, SOURCES, TOOLBAR_EDITOR }
private enum class SideSwipeKind { BRIGHTNESS, VOLUME }
private enum class SeekRippleSide { LEFT, RIGHT }
private enum class UnifiedDragMode { UNDECIDED, HORIZONTAL_SEEK, VERTICAL_BRIGHTNESS, VERTICAL_VOLUME, IGNORED }

@kotlin.OptIn(ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    prefs: MythosAppPreferences,
    isInPipMode: Boolean = false,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onPlayNextEpisode: (mediaId: String, mediaType: String, episodeVideoId: String) -> Unit = { _, _, _ -> },
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscapePlayer = configuration.screenWidthDp > configuration.screenHeightDp
    val isCompactPlayerWidth = configuration.screenWidthDp < 600
    val view = LocalView.current
    val activity = context as? Activity

    /** Screen brightness is a property of the window, and the window dies with the activity. */
    fun Activity?.setScreenBrightness(value: Float) {
        val window = this?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = value }
    }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxSystemVol = remember(audioManager) { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1 }
    val tokens = LocalMythosTokens.current

    val session = viewModel.session
    val title = session?.title ?: "Video"
    val streamUrl = session?.streamUrl.orEmpty()
    var lastAppliedSysVol by remember { mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    var lastAppliedBoostPct by remember { mutableIntStateOf(100) }
    var autoFallbackAttempts by remember { mutableIntStateOf(0) }
    var fallbackRevision by remember { mutableIntStateOf(0) }

    val info by viewModel.playbackInfo.collectAsStateWithLifecycle()
    val qualities by viewModel.availableQualities.collectAsStateWithLifecycle()
    val audioTracks by viewModel.audioTracks.collectAsStateWithLifecycle()
    val subtitleTracks by viewModel.subtitleTracks.collectAsStateWithLifecycle()
    val isBuffering by viewModel.isBuffering.collectAsStateWithLifecycle()
    val firstFrameRendered by viewModel.firstFrameRendered.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val endedNaturally by viewModel.endedNaturally.collectAsStateWithLifecycle()
    val selectedSpeed by viewModel.selectedSpeed.collectAsStateWithLifecycle()
    val enginePreference by viewModel.enginePreference.collectAsStateWithLifecycle()
    val activeEngine by viewModel.activeEngine.collectAsStateWithLifecycle()
    val isMpvActive = activeEngine == InternalPlayerEngine.MPV
    val latestIsMpv by rememberUpdatedState(isMpvActive)
    val decoderMode by viewModel.decoderMode.collectAsStateWithLifecycle()
    val seekPrecision by viewModel.seekPrecision.collectAsStateWithLifecycle()
    val bufferProfile by viewModel.bufferProfile.collectAsStateWithLifecycle()
    val transportMode by viewModel.transportMode.collectAsStateWithLifecycle()
    val skipSilence by viewModel.skipSilence.collectAsStateWithLifecycle()
    val decoderNotice by viewModel.decoderNotice.collectAsStateWithLifecycle()
    val animeShadersActive by viewModel.animeShadersActive.collectAsStateWithLifecycle()
    val skipIntervals by viewModel.skipIntervals.collectAsStateWithLifecycle()
    val activePlayer by viewModel.playerFlow.collectAsStateWithLifecycle()

    val exoPlayer = remember(
        activePlayer,
        prefs.extended.customBuffersEnabled,
        prefs.extended.customMinBufferSec,
        prefs.extended.customMaxBufferSec,
        prefs.extended.customStartBufferMs,
        prefs.extended.customRebufferMs,
        prefs.extended.customBackBufferSec,
        prefs.extended.customTargetBufferMb,
    ) {
        val ext = prefs.extended
        viewModel.controller.setCustomBufferOverride(
            if (ext.customBuffersEnabled) {
                val minMs = (ext.customMinBufferSec.coerceIn(5, 120) * 1_000)
                val maxMs = (ext.customMaxBufferSec.coerceIn(15, 300) * 1_000).coerceAtLeast(minMs)
                app.mythos.core.player.MythosPlayerController.CustomBufferOverride(
                    minBufferMs = minMs,
                    maxBufferMs = maxMs,
                    startPlaybackMs = ext.customStartBufferMs.coerceIn(250, 10_000),
                    rebufferMs = ext.customRebufferMs.coerceIn(500, 15_000),
                    backBufferMs = ext.customBackBufferSec.coerceIn(0, 120) * 1_000,
                    targetBufferBytes = ext.customTargetBufferMb.coerceIn(32, 512) * 1024 * 1024,
                )
            } else {
                null
            },
        )
        activePlayer ?: viewModel.controller.getOrCreatePlayer()
    }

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
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        mutableFloatStateOf((current.toFloat() / maxSystemVol * 100f).coerceIn(0f, 100f))
    }
    val brightnessPrefs = remember(context) {
        context.getSharedPreferences("mythos_player_ui", android.content.Context.MODE_PRIVATE)
    }
    var brightnessPercent by remember {
        val saved = if (prefs.extended.rememberBrightness && brightnessPrefs.contains("saved_brightness_pct")) {
            brightnessPrefs.getFloat("saved_brightness_pct", 65f).coerceIn(5f, 100f)
        } else {
            val initial = activity?.window?.attributes?.screenBrightness ?: -1f
            if (initial in 0f..1f) initial * 100f else 65f
        }
        mutableFloatStateOf(saved)
    }
    LaunchedEffect(prefs.extended.rememberBrightness, activity) {
        if (prefs.extended.rememberBrightness && brightnessPrefs.contains("saved_brightness_pct")) {
            val saved = brightnessPrefs.getFloat("saved_brightness_pct", 65f).coerceIn(5f, 100f)
            brightnessPercent = saved
            activity.setScreenBrightness(saved / 100f)
        }
    }
    var nightMode by remember { mutableStateOf(prefs.player.nightMode) }
    var resizeModeIdx by remember { mutableIntStateOf(prefs.defaultResizeMode) }
    var isLandscapeLocked by remember { mutableStateOf(prefs.player.defaultLandscapeLock) }
    LaunchedEffect(prefs.player.nightMode) { nightMode = prefs.player.nightMode }
    LaunchedEffect(prefs.defaultResizeMode) { resizeModeIdx = prefs.defaultResizeMode }
    LaunchedEffect(prefs.player.defaultLandscapeLock) { isLandscapeLocked = prefs.player.defaultLandscapeLock }
    var gestureHud by remember { mutableStateOf<String?>(null) }
    var sideSwipeKind by remember { mutableStateOf<SideSwipeKind?>(null) }
    var lastSideSwipeKind by remember { mutableStateOf(SideSwipeKind.VOLUME) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var showInfoHud by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var audioPanelTab by remember(activeSheet) { mutableIntStateOf(0) }
    var subPanelTab by remember(activeSheet) { mutableIntStateOf(0) }
    var enginePanelTab by remember(activeSheet) { mutableIntStateOf(0) }
    var subFontSp by remember { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subBgAlpha by remember { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subTextOpacity by remember { mutableFloatStateOf(prefs.subtitles.textOpacity) }
    var subBottomFrac by remember { mutableFloatStateOf(prefs.subtitles.bottomPaddingFraction) }
    var subTextColorArgb by remember { mutableLongStateOf(prefs.subtitles.textColorArgb) }
    var subEdgeStyle by remember { mutableStateOf(prefs.subtitles.edgeStyle) }
    var subFontFamily by remember { mutableStateOf(prefs.subtitles.fontFamily) }
    LaunchedEffect(
        prefs.subtitles.fontSizeSp,
        prefs.subtitles.backgroundOpacity,
        prefs.subtitles.textOpacity,
        prefs.subtitles.bottomPaddingFraction,
        prefs.subtitles.textColorArgb,
        prefs.subtitles.edgeStyle,
        prefs.subtitles.fontFamily,
    ) {
        subFontSp = prefs.subtitles.fontSizeSp
        subBgAlpha = prefs.subtitles.backgroundOpacity
        subTextOpacity = prefs.subtitles.textOpacity
        subBottomFrac = prefs.subtitles.bottomPaddingFraction
        subTextColorArgb = prefs.subtitles.textColorArgb
        subEdgeStyle = prefs.subtitles.edgeStyle
        subFontFamily = prefs.subtitles.fontFamily
    }
    LaunchedEffect(prefs.player.nightMode) {
        nightMode = prefs.player.nightMode
    }
    var subDelayMs by remember { mutableLongStateOf(prefs.subtitles.offsetMs) }
    LaunchedEffect(prefs.subtitles.offsetMs) { subDelayMs = prefs.subtitles.offsetMs }
    val skipStepMs = (prefs.player.doubleTapSeekSec.coerceIn(5, 60) * 1_000L)
    val glassControls = prefs.player.glassButtons
    var initialLoadCompleted by remember(streamUrl) { mutableStateOf(false) }
    var lastStartedStreamUrl by remember { mutableStateOf("") }
    var speedPopupVisible by remember { mutableStateOf(false) }
    var isTouchingTimeline by remember { mutableStateOf(false) }
    var dismissedSkipKeys by remember(streamUrl) { mutableStateOf(setOf<String>()) }
    var autoSkippedKeys by remember(streamUrl) { mutableStateOf(setOf<String>()) }
    var nextEpisodeDismissed by remember(streamUrl) { mutableStateOf(false) }
    var nextEpisodeTriggered by remember(streamUrl) { mutableStateOf(false) }
    var nextEpisodeCountdownSec by remember(streamUrl) { mutableIntStateOf(10) }
    var pausedClockTick by remember { mutableIntStateOf(0) }
    val toolbarLayout = remember(prefs.player.toolbarLayoutEncoded) {
        PlayerToolbarLayout.decode(prefs.player.toolbarLayoutEncoded)
    }
    LaunchedEffect(prefs.player.doubleTapSeekSec) {
        viewModel.setSeekIncrementSec(prefs.player.doubleTapSeekSec)
    }
    LaunchedEffect(firstFrameRendered, errorMsg) {
        if (firstFrameRendered && errorMsg == null) {
            initialLoadCompleted = true
        }
    }
    LaunchedEffect(activeSheet) {
        if (activeSheet == PlayerSheet.NONE) {
            val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            showInfoHud = false
        }
    }
    LaunchedEffect(showInfoHud) {
        if (showInfoHud) {
            viewModel.refreshInfo()
        }
    }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            while (true) {
                delay(30_000L)
                pausedClockTick++
            }
        }
    }
    var extSubUrl by remember { mutableStateOf("") }
    var interactionTick by remember { mutableIntStateOf(0) }
    var holdBoostActive by remember { mutableStateOf(false) }
    var holdBoostLabel by remember { mutableStateOf("2× Speed") }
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

    var showStillWatchingPrompt by remember(streamUrl) { mutableStateOf(false) }
    var introDraftStartMs by remember(streamUrl) { mutableStateOf<Long?>(null) }
    var rewindSubtitleUntilMs by remember(streamUrl) { mutableLongStateOf(0L) }
    val audioDelayPrefs = remember(context) {
        context.getSharedPreferences("mythos_audio_delay", android.content.Context.MODE_PRIVATE)
    }
    val audioRouteKey = remember(context, streamUrl) { AudioOutputRouteKey.resolve(context) }
    var audioDelayMsState by remember(audioRouteKey, prefs.extended.rememberAudioDelayPerDevice) {
        mutableLongStateOf(
            if (prefs.extended.rememberAudioDelayPerDevice) {
                audioDelayPrefs.getLong("delay_$audioRouteKey", 0L).coerceIn(-2_000L, 2_000L)
            } else 0L,
        )
    }

    val latestPrefs by rememberUpdatedState(prefs)

    fun triggerSeekFeedback(deltaMs: Long) {
        val side = if (deltaMs < 0L) SeekRippleSide.LEFT else SeekRippleSide.RIGHT
        val stepSec = (kotlin.math.abs(deltaMs) / 1000L).toInt().coerceAtLeast(1)
        seekRippleAccumSec = if (seekRippleSide == side) seekRippleAccumSec + stepSec else stepSec
        seekRippleSide = side
        seekRippleTick++
        if (deltaMs < 0L && latestPrefs.extended.subtitleAutoShowOnRewind) {
            rewindSubtitleUntilMs = System.currentTimeMillis() + 10_000L
            viewModel.setTemporarySubtitlesVisible(true)
        }
    }

    LaunchedEffect(rewindSubtitleUntilMs, prefs.extended.subtitleAutoShowOnRewind, volumePercent, prefs.extended.subtitleAutoShowOnMute) {
        val mutedActive = prefs.extended.subtitleAutoShowOnMute && volumePercent <= 0f
        if (mutedActive) {
            viewModel.setTemporarySubtitlesVisible(true)
            return@LaunchedEffect
        }
        val remaining = (rewindSubtitleUntilMs - System.currentTimeMillis())
        if (prefs.extended.subtitleAutoShowOnRewind && remaining > 0L) {
            viewModel.setTemporarySubtitlesVisible(true)
            delay(remaining)
            if (!(latestPrefs.extended.subtitleAutoShowOnMute && volumePercent <= 0f)) {
                viewModel.setTemporarySubtitlesVisible(false)
            }
        } else {
            viewModel.setTemporarySubtitlesVisible(false)
        }
    }

    LaunchedEffect(prefs.extended.subtitleStripSdh) {
        viewModel.setStripSdhEnabled(prefs.extended.subtitleStripSdh)
    }

    LaunchedEffect(prefs.extended.animeUpscaleEnabled, prefs.extended.animeLineSharpenEnabled) {
        viewModel.setAnimeShaders(
            upscale = prefs.extended.animeUpscaleEnabled,
            lineSharpen = prefs.extended.animeLineSharpenEnabled,
            persist = false,
        )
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
            speedPopupVisible = false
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
    val latestEnded by rememberUpdatedState(endedNaturally)
    val latestError by rememberUpdatedState(errorMsg)
    val latestOnBack by rememberUpdatedState(onBack)
    val latestIsLive by rememberUpdatedState(isLiveStream)
    val latestIsBuffering by rememberUpdatedState(isBuffering)
    val latestActiveSheet by rememberUpdatedState(activeSheet)
    val latestSpeedPopup by rememberUpdatedState(speedPopupVisible)
    val latestInfoHud by rememberUpdatedState(showInfoHud)
    val latestTouchingTimeline by rememberUpdatedState(isTouchingTimeline)
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestOnPlayNextEpisode by rememberUpdatedState(onPlayNextEpisode)

    // Guard system Back button when controls are locked, Info HUD, or Speed popup is open
    BackHandler(enabled = isLocked || showInfoHud || speedPopupVisible) {
        when {
            speedPopupVisible -> speedPopupVisible = false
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
    DisposableEffect(exoPlayer, isMpvActive) {
        if (isMpvActive) return@DisposableEffect onDispose {}
        isPlaying = exoPlayer.isPlaying
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // The Media3 session is what gives the notification shade, the lock screen and
                // Bluetooth their transport controls. Start it on the first real playback frame
                // so Android never has to wait for a foreground service that is not playing yet.
                if (playing) viewModel.controller.startMediaSessionService()
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // 0b. Leaving the foreground pauses playback unless PiP took over. Nothing used to handle
    // ON_STOP at all, so pressing Home kept the stream running with no notification and no way to
    // stop it. PiP keeps the activity started, so this never fires while the mini player is up.
    val playerLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(playerLifecycleOwner, isInPipMode) {
        // LocalLifecycleOwner.current is a @Composable read: it has to happen here in the composable
        // body, not inside the effect block.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode) {
                if (latestIsMpv) viewModel.mpvController.pause() else runCatching { latestPlayer.pause() }
                isPlaying = false
            }
        }
        playerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { playerLifecycleOwner.lifecycle.removeObserver(observer) }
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
            viewModel.setTemporaryBoostSpeed(null)
            val curPos = if (latestIsMpv) {
                viewModel.mpvController.positionMs.value
            } else {
                runCatching { latestPlayer.currentPosition }.getOrDefault(0L)
            }
            val curDur = if (latestIsMpv) {
                viewModel.mpvController.durationMs.value
            } else {
                runCatching { latestPlayer.duration }.getOrDefault(0L)
            }
            if (latestError == null && (curPos > 1_000L || latestEnded)) {
                viewModel.saveProgress(
                    profileId = latestPrefs.activeProfileId,
                    positionMs = curPos,
                    durationMs = curDur,
                    thresholdPercent = latestPrefs.player.watchedThresholdPercent,
                    ended = latestEnded,
                    privateViewing = latestPrefs.player.privateViewing,
                    rewatchMode = latestPrefs.extended.rewatchTrackMode,
                    smartDownloadsAutoDelete = latestPrefs.smartDownloads && latestPrefs.extended.smartDownloadsAutoDelete,
                    smartDownloadsAutoNext = latestPrefs.smartDownloads && latestPrefs.extended.smartDownloadsAutoNext,
                    appContext = context.applicationContext,
                )
            }
            if (latestIsMpv) {
                viewModel.mpvController.pause()
            } else {
                runCatching { latestPlayer.pause() }
            }
            activity.setScreenBrightness(prevBrightness)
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
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, sysVol, 0)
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
            // The boost is a linear percent mapped to millibels, so it is shown in decibels too:
            // "200 %" is +10 dB, not twice as loud.
            val boostDb = String.format(Locale.US, "%.1f", (clamped - 100f) / 10f)
            gestureHud = if (clamped > 100f) {
                "Volume ${clamped.roundToInt()}% (+$boostDb dB)"
            } else {
                "Volume ${clamped.roundToInt()}%"
            }
        }
    }

    // 3. Hardware keyboard / TV remote shortcuts wired to MainActivity.keyCommands
    LaunchedEffect(activity) {
        val main = activity as? MainActivity ?: return@LaunchedEffect
        main.keyCommands.collect { cmd ->
            if (isLocked || activeSheet != PlayerSheet.NONE) return@collect
            when (cmd) {
                PlayerKeyCommand.TogglePlayPause -> {
                    if (latestIsMpv) {
                        viewModel.mpvController.togglePlayPause()
                    } else {
                        val p = latestPlayer
                        if (p.isPlaying) p.pause() else p.play()
                    }
                    interactionTick++
                }
                is PlayerKeyCommand.SeekDelta -> {
                    val curPos = if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition
                    val isLive = session?.mediaType == "live" || (!latestIsMpv && latestPlayer.isCurrentMediaItemLive)
                    val target = StreamPlaybackPolicy.clampSeekPosition(curPos + cmd.deltaMs, latestDurationMs, isLive)
                    if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                    positionMs = target
                    triggerSeekFeedback(cmd.deltaMs)
                    interactionTick++
                }
                is PlayerKeyCommand.VolumeStep -> applyVolume(volumePercent + cmd.deltaPercent)
                PlayerKeyCommand.ExitPlayer -> latestOnBack()
            }
        }
    }

    // 4. Start real session (extracted to keep PlayerScreen register count well below ART verifier limits!)
    PlayerSessionStartEffect(
        streamUrl = streamUrl,
        lastStartedStreamUrl = lastStartedStreamUrl,
        isLiveMediaType = session?.mediaType == "live",
        prefs = prefs,
        audioDelayPrefs = audioDelayPrefs,
        audioRouteKey = audioRouteKey,
        audioManager = audioManager,
        maxSystemVol = maxSystemVol,
        nightMode = nightMode,
        viewModel = viewModel,
        onResetPlaybackUi = {
            abStartMs = null
            abEndMs = null
            sleepTargetEpochMs = null
            sleepSelectedMinutes = 0
            sleepAtEndOfVideo = false
            sleepRemainingMs = 0L
            durationMs = 0L
            isLiveStream = session?.mediaType == "live"
            isSeekable = false
        },
        onStartedStream = { startedUrl, savedDelay ->
            lastStartedStreamUrl = startedUrl
            audioDelayMsState = savedDelay
        },
        onVolumeBoostApplied = { boostPct ->
            lastAppliedSysVol = maxSystemVol
            lastAppliedBoostPct = boostPct
            volumePercent = boostPct.toFloat()
        },
    )

    PlayerSkipSegmentsEffect(
        streamUrl = streamUrl,
        durationMs = durationMs,
        prefs = prefs,
        viewModel = viewModel,
    )

    // 5. Live telemetry + A-B loop + Sleep Timer + periodic Room save
    LaunchedEffect(exoPlayer, isMpvActive) {
        var tick = 0
        while (true) {
            if (isMpvActive) {
                positionMs = viewModel.mpvController.positionMs.value.coerceAtLeast(0L)
                val rawDur = viewModel.mpvController.durationMs.value
                val live = session?.mediaType == "live"
                isLiveStream = live
                durationMs = if (rawDur > 0L) rawDur else 0L
                isSeekable = !live && rawDur > 0L
                bufferedMs = viewModel.mpvController.bufferedMs.value.coerceAtLeast(0L)
                isPlaying = viewModel.mpvController.isPlaying.value
            } else {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val rawDur = exoPlayer.duration
                val live = session?.mediaType == "live" || exoPlayer.isCurrentMediaItemLive
                isLiveStream = live
                durationMs = if (rawDur > 0L) rawDur else 0L
                isSeekable = !live && exoPlayer.isCurrentMediaItemSeekable && rawDur > 0L
                bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                isPlaying = exoPlayer.isPlaying
                if (showInfoHud || !initialLoadCompleted) {
                    viewModel.refreshInfo()
                }
            }

            val a = latestAbStartMs
            val b = latestAbEndMs
            if (a != null && b != null && b > a + 500L && (isPlaying || latestEnded) && positionMs >= b) {
                if (isMpvActive) {
                    viewModel.mpvController.seekTo(a)
                    if (latestEnded) viewModel.mpvController.play()
                } else {
                    exoPlayer.seekTo(a)
                    if (latestEnded) exoPlayer.play()
                }
                positionMs = a
            }

            val sleepAt = latestSleepTargetMs
            if (sleepAt != null) {
                val rem = (sleepAt - System.currentTimeMillis()).coerceAtLeast(0L)
                sleepRemainingMs = rem
                if (rem == 0L) {
                    if (isMpvActive) viewModel.mpvController.pause() else exoPlayer.pause()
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

            // Safety net for the media session: if the first onIsPlayingChanged fired before the
            // service could start, keep asking while playback runs. The call is idempotent.
            if (!isMpvActive && isPlaying) viewModel.controller.startMediaSessionService()

            tick++
            // 500 ms tick: every 30th tick is 15 s. A save every 5 s meant ~720 Room writes per
            // hour, each one re-reading the profile's whole watch history to find a single row.
            if (tick % 30 == 0 && durationMs > 10_000L && positionMs > 1_000L && errorMsg == null) {
                viewModel.saveProgress(
                    profileId = latestPrefs.activeProfileId,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    thresholdPercent = latestPrefs.player.watchedThresholdPercent,
                    ended = latestEnded,
                    privateViewing = latestPrefs.player.privateViewing,
                    rewatchMode = latestPrefs.extended.rewatchTrackMode,
                    smartDownloadsAutoDelete = latestPrefs.smartDownloads && latestPrefs.extended.smartDownloadsAutoDelete,
                    smartDownloadsAutoNext = latestPrefs.smartDownloads && latestPrefs.extended.smartDownloadsAutoNext,
                    appContext = context.applicationContext,
                )
            }
            delay(500)
        }
    }

    // 6. Auto-hide controls after N seconds while playing (pauses when scrubbing, speed popup open, or sheet visible)
    LaunchedEffect(controlsVisible, isPlaying, interactionTick, activeSheet, isTouchingTimeline, speedPopupVisible, initialLoadCompleted) {
        if (controlsVisible && isPlaying && initialLoadCompleted && activeSheet == PlayerSheet.NONE && !isTouchingTimeline && !speedPopupVisible) {
            delay(prefs.player.controlsAutoHideSec.coerceIn(2, 12) * 1_000L)
            controlsVisible = false
        }
    }

    // The error card owns the screen while it is up. Without this the controls overlay (composed
    // later, so painted on top) covered the card with its scrims and swallowed its button taps.
    LaunchedEffect(errorMsg) {
        if (errorMsg != null) {
            controlsVisible = false
            activeSheet = PlayerSheet.NONE
        }
    }

    // 7. Exact NuvioTV dual-engine auto-failover (ExoPlayer <-> MPV) first, then next ranked mirror
    val maxFallbackAttempts = prefs.extended.fallbackMaxSources.coerceIn(1, 10)
    LaunchedEffect(errorMsg, activeEngine, prefs.fallbackToNextSource, prefs.extended.autoPlayNextFallback, maxFallbackAttempts, fallbackRevision) {
        if (errorMsg != null) {
            if (viewModel.tryAutoFailoverEngine(positionMs, errorMsg)) {
                val nextEngineLabel = if (viewModel.isUsingMpv()) "MPV (libmpv)" else "ExoPlayer"
                gestureHud = "Switching to $nextEngineLabel..."
                initialLoadCompleted = false
                return@LaunchedEffect
            }
        }
        if (
            errorMsg != null &&
            prefs.fallbackToNextSource &&
            prefs.extended.autoPlayNextFallback &&
            autoFallbackAttempts < maxFallbackAttempts &&
            viewModel.hasNextFallbackSource()
        ) {
            autoFallbackAttempts++
            val next = viewModel.switchToNextFallbackSource(
                resumePositionMs = positionMs,
                preferredAudioLanguage = prefs.preferredAudioLanguage,
                secondaryAudioLanguage = prefs.secondaryAudioLanguage,
                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
            )
            if (next != null) {
                lastStartedStreamUrl = next.url
                initialLoadCompleted = false
                fallbackRevision++
                val nextLabel = next.providerName.ifBlank { "Mirror" }
                gestureHud = if (errorMsg?.contains("png2webp", ignoreCase = true) == true) {
                    "Upstream CDN error (png2webp) — trying $nextLabel"
                } else {
                    "Trying next source: $nextLabel"
                }
            }
        }
    }
    LaunchedEffect(streamUrl, firstFrameRendered, errorMsg, fallbackRevision, prefs.extended.fallbackStartupTimeoutSec, prefs.extended.autoPlayNextFallback, prefs.fallbackToNextSource) {
        if (
            streamUrl.isNotBlank() &&
            !firstFrameRendered &&
            errorMsg == null &&
            prefs.fallbackToNextSource &&
            prefs.extended.autoPlayNextFallback &&
            autoFallbackAttempts < maxFallbackAttempts &&
            viewModel.hasNextFallbackSource()
        ) {
            // Progress-aware stall watchdog: never abort a healthy stream that is actively
            // downloading/buffering on a slow (e.g. 2–3 Mbps) connection. Only fail over when
            // no data/buffer progress arrives for `fallbackStartupTimeoutSec`, or after a 3-min cap.
            val stallLimitMs = prefs.extended.fallbackStartupTimeoutSec.coerceIn(5, 60) * 1_000L
            val hardCapMs = 180_000L
            var stallMs = 0L
            var totalWaitMs = 0L
            var lastRxBytes = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid())
            var lastBuffered = bufferedMs
            // Playing counts as progress too: an audio-only or already-buffered stream downloads
            // nothing, and the watchdog used to read that silence as a stall and switch source on
            // a stream that was playing perfectly.
            var lastPosition = positionMs
            while (!firstFrameRendered && errorMsg == null && viewModel.hasNextFallbackSource()) {
                delay(1_000L)
                if (firstFrameRendered || errorMsg != null) return@LaunchedEffect
                totalWaitMs += 1_000L
                val nowRx = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid())
                val rxDelta = if (lastRxBytes >= 0L && nowRx >= 0L && nowRx >= lastRxBytes) nowRx - lastRxBytes else 0L
                if (nowRx >= 0L) lastRxBytes = nowRx
                val curBuffered = bufferedMs
                val curPosition = positionMs
                val positionAdvancing = curPosition > lastPosition + 500L
                if (positionAdvancing) lastPosition = curPosition
                val madeProgress = rxDelta >= 16_384L || curBuffered > lastBuffered + 100L || positionAdvancing
                if (curBuffered > lastBuffered + 100L || curBuffered < lastBuffered) {
                    lastBuffered = curBuffered
                }
                stallMs = if (madeProgress) 0L else stallMs + 1_000L
                if (stallMs >= stallLimitMs || totalWaitMs >= hardCapMs) {
                    autoFallbackAttempts++
                    val next = viewModel.switchToNextFallbackSource(
                        resumePositionMs = 0L,
                        preferredAudioLanguage = prefs.preferredAudioLanguage,
                        secondaryAudioLanguage = prefs.secondaryAudioLanguage,
                        preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                    )
                    if (next != null) {
                        lastStartedStreamUrl = next.url
                        initialLoadCompleted = false
                        fallbackRevision++
                        gestureHud = if (totalWaitMs >= hardCapMs) {
                            "Startup timed out — trying ${next.providerName.ifBlank { "Mirror" }}"
                        } else {
                            "Source stalled — trying ${next.providerName.ifBlank { "Mirror" }}"
                        }
                    }
                    return@LaunchedEffect
                }
            }
        }
    }

    fun openExternalPlayer() {
        val launched = ExternalPlayerLauncher.launch(
            context = context,
            streamUrl = streamUrl,
            title = title,
            headers = session?.headers.orEmpty(),
            subtitles = session?.subtitles.orEmpty(),
            positionMs = positionMs,
            skipIntervals = skipIntervals,
            externalPackage = prefs.player.externalPlayerPackage,
            forwardSubtitles = prefs.extended.externalForwardSubtitles,
            sendSkipSegments = prefs.extended.externalSendSkipSegments,
        )
        // With no external player installed every intent fails, and the button used to do nothing
        // at all. Say so instead of leaving the user tapping a dead control.
        if (!launched) gestureHud = "No external player found"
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
    val edgeType = when (subEdgeStyle) {
        SubtitleEdgeStyle.DROP_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        SubtitleEdgeStyle.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        SubtitleEdgeStyle.RAISED -> CaptionStyleCompat.EDGE_TYPE_RAISED
        SubtitleEdgeStyle.DEPRESSED -> CaptionStyleCompat.EDGE_TYPE_DEPRESSED
        SubtitleEdgeStyle.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
    }

    val endsAtFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val remainingMinutesBucket = if (isLiveStream || !prefs.player.showEndTime || durationMs <= 10_000L) {
        -1L
    } else {
        (((durationMs - positionMs).coerceAtLeast(0L) / selectedSpeed.coerceAtLeast(0.25f)).toLong()) / 60_000L
    }
    val endsAtText = remember(remainingMinutesBucket, pausedClockTick) {
        if (remainingMinutesBucket < 0L) ""
        else "Ends at ${endsAtFormatter.format(Date(System.currentTimeMillis() + remainingMinutesBucket * 60_000L))}"
    }
    val customSubPath = prefs.subtitles.customFontPath?.trim().orEmpty()
    val cachedCustomSubTypeface = remember(customSubPath) {
        if (customSubPath.isNotBlank()) {
            runCatching {
                val f = java.io.File(customSubPath)
                if (f.isFile) Typeface.createFromFile(f) else null
            }.getOrNull()
        } else null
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
            .pointerInput(isLocked, activeSheet, speedPopupVisible, showInfoHud, isTouchingTimeline, prefs.player.holdToSpeedEnabled, prefs.extended.holdSpeedMultiplier) {
                // Dedicated hold-for-2x gesture:
                // - Generous 320ms activation window and 1.8x touchSlop tolerance so natural thumb tremor never cancels 2x
                // - Uses temporary boost speed (never mutates user's saved playbackSpeed or StateFlow)
                // - Consumes all events after activation so releasing never toggles controls or triggers tap-seek
                // - Always restores original speed cleanly on release, pointer loss, cancellation, or error
                if (
                    !isLocked &&
                    activeSheet == PlayerSheet.NONE &&
                    !speedPopupVisible &&
                    !showInfoHud &&
                    !isTouchingTimeline &&
                    prefs.player.holdToSpeedEnabled
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val topDeadzone = 84.dp.toPx()
                        val bottomDeadzone = 132.dp.toPx()
                        if (latestControlsVisible && (down.position.y < topDeadzone || down.position.y > size.height - bottomDeadzone)) {
                            return@awaitEachGesture
                        }
                        val holdSlop = viewConfiguration.touchSlop * 1.8f
                        var cancelled = false
                        val upOrMove = withTimeoutOrNull(320L) {
                            while (true) {
                                val ev = awaitPointerEvent(pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                if (ev.changes.size > 1) {
                                    cancelled = true
                                    return@withTimeoutOrNull true
                                }
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                                if (!ch.pressed) {
                                    cancelled = true
                                    return@withTimeoutOrNull true
                                }
                                if ((ch.position - down.position).getDistance() > holdSlop) {
                                    cancelled = true
                                    return@withTimeoutOrNull true
                                }
                            }
                        }
                        if (
                            upOrMove == null &&
                            !cancelled &&
                            latestActiveSheet == PlayerSheet.NONE &&
                            !latestSpeedPopup &&
                            !latestInfoHud &&
                            !latestTouchingTimeline &&
                            latestError == null &&
                            scrubPreviewMs == null &&
                            (if (latestIsMpv) viewModel.mpvController.isPlaying.value else latestPlayer.playWhenReady)
                        ) {
                            val configuredBoost = prefs.extended.holdSpeedMultiplier.coerceIn(1.25f, 3.0f)
                            val boostTarget = if (latestSelectedSpeed >= configuredBoost) (configuredBoost + 0.5f).coerceAtMost(3.5f) else configuredBoost
                            val boostLabelNum = if (boostTarget % 1f == 0f) "${boostTarget.toInt()}" else String.format(Locale.US, "%.2g", boostTarget)
                            holdBoostLabel = "${boostLabelNum}× Speed"
                            holdBoostActive = true
                            viewModel.setTemporaryBoostSpeed(boostTarget)
                            runCatching {
                                view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            }
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent(pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    ev.changes.forEach { it.consume() }
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    if (
                                        latestActiveSheet != PlayerSheet.NONE ||
                                        latestSpeedPopup ||
                                        latestInfoHud ||
                                        latestTouchingTimeline ||
                                        latestError != null
                                    ) {
                                        break
                                    }
                                }
                            } finally {
                                holdBoostActive = false
                                viewModel.setTemporaryBoostSpeed(null)
                            }
                        }
                    }
                }
            }
            .pointerInput(isLocked, activeSheet, speedPopupVisible, showInfoHud, isTouchingTimeline, prefs.player.doubleTapSeekEnabled, skipStepMs) {
                if (activeSheet != PlayerSheet.NONE || speedPopupVisible || showInfoHud || isTouchingTimeline) return@pointerInput
                detectTapGestures(
                    onTap = { offset ->
                        if (latestActiveSheet != PlayerSheet.NONE || latestSpeedPopup || latestInfoHud || latestTouchingTimeline) return@detectTapGestures
                        val activeSide = seekRippleSide
                        val curPos = if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition
                        val isLive = session?.mediaType == "live" || (!latestIsMpv && latestPlayer.isCurrentMediaItemLive)
                        if (!isLocked && prefs.player.doubleTapSeekEnabled && activeSide != null) {
                            when {
                                activeSide == SeekRippleSide.LEFT && offset.x < size.width * 0.34f -> {
                                    val target = (curPos - skipStepMs).coerceAtLeast(0L)
                                    if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                    positionMs = target
                                    triggerSeekFeedback(-skipStepMs)
                                    interactionTick++
                                    return@detectTapGestures
                                }
                                activeSide == SeekRippleSide.RIGHT && offset.x > size.width * 0.66f -> {
                                    val target = StreamPlaybackPolicy.clampSeekPosition(curPos + skipStepMs, latestDurationMs, isLive)
                                    if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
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
                        if (isLocked || latestActiveSheet != PlayerSheet.NONE || latestSpeedPopup || latestInfoHud || latestTouchingTimeline) return@detectTapGestures
                        val curPos = if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition
                        val isLive = session?.mediaType == "live" || (!latestIsMpv && latestPlayer.isCurrentMediaItemLive)
                        when {
                            prefs.player.doubleTapSeekEnabled && offset.x < size.width * 0.34f -> {
                                val target = (curPos - skipStepMs).coerceAtLeast(0L)
                                if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                positionMs = target
                                triggerSeekFeedback(-skipStepMs)
                            }
                            prefs.player.doubleTapSeekEnabled && offset.x > size.width * 0.66f -> {
                                val target = StreamPlaybackPolicy.clampSeekPosition(curPos + skipStepMs, latestDurationMs, isLive)
                                if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                positionMs = target
                                triggerSeekFeedback(skipStepMs)
                            }
                            else -> {
                                if (latestIsMpv) {
                                    viewModel.mpvController.togglePlayPause()
                                    val nowPlaying = viewModel.mpvController.isPlaying.value
                                    isPlaying = nowPlaying
                                    gestureHud = if (nowPlaying) "Playing" else "Paused"
                                } else {
                                    val p = latestPlayer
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
                        }
                        interactionTick++
                    },
                )
            }
            .pointerInput(isLocked, activeSheet, speedPopupVisible, showInfoHud, isTouchingTimeline, prefs.player.sideGesturesEnabled, prefs.player.swipeToSeek, isSeekable) {
                if (
                    isLocked ||
                    activeSheet != PlayerSheet.NONE ||
                    speedPopupVisible ||
                    showInfoHud ||
                    isTouchingTimeline ||
                    (!prefs.player.sideGesturesEnabled && !(prefs.player.swipeToSeek && isSeekable))
                ) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (down.isConsumed) return@awaitEachGesture
                    val topDeadzone = 84.dp.toPx()
                    val bottomDeadzone = 132.dp.toPx()
                    if (latestControlsVisible && (down.position.y < topDeadzone || down.position.y > size.height - bottomDeadzone)) {
                        return@awaitEachGesture
                    }
                    val slop = viewConfiguration.touchSlop
                    val startX = down.position.x
                    val startY = down.position.y
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    var mode = UnifiedDragMode.UNDECIDED
                    var dragStartPos = 0L
                    var totalHorizPx = 0f
                    var lastY = startY
                    var sideSynced = false

                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.size > 1) break
                            if (latestActiveSheet != PlayerSheet.NONE || latestSpeedPopup || latestInfoHud || latestTouchingTimeline) break
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (mode == UnifiedDragMode.UNDECIDED && ch.isConsumed) break
                            if (holdBoostActive) {
                                lastY = ch.position.y
                                continue
                            }
                            val dx = ch.position.x - startX
                            val dy = ch.position.y - startY
                            if (mode == UnifiedDragMode.UNDECIDED) {
                                if (kotlin.math.abs(dx) < slop && kotlin.math.abs(dy) < slop) continue
                                mode = when {
                                    prefs.player.swipeToSeek && isSeekable && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.15f -> {
                                        dragStartPos = (if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition).coerceAtLeast(0L)
                                        totalHorizPx = 0f
                                        UnifiedDragMode.HORIZONTAL_SEEK
                                    }
                                    prefs.player.sideGesturesEnabled && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.15f -> {
                                        when {
                                            startX < width * 0.42f -> UnifiedDragMode.VERTICAL_BRIGHTNESS
                                            startX > width * 0.58f -> UnifiedDragMode.VERTICAL_VOLUME
                                            else -> UnifiedDragMode.IGNORED
                                        }
                                    }
                                    else -> UnifiedDragMode.IGNORED
                                }
                                lastY = ch.position.y
                            }
                            when (mode) {
                                UnifiedDragMode.HORIZONTAL_SEEK -> {
                                    if (!latestIsBuffering) {
                                        val stepX = ch.position.x - ch.previousPosition.x
                                        totalHorizPx += stepX
                                        val target = StreamPlaybackPolicy.clampSeekPosition(
                                            dragStartPos + (totalHorizPx * 130f).toLong(),
                                            latestDurationMs,
                                            latestIsLive,
                                        )
                                        scrubPreviewMs = target
                                        val deltaSec = (target - dragStartPos) / 1000L
                                        val sign = if (deltaSec >= 0) "+" else ""
                                        gestureHud = "${formatTime(target)} ($sign${deltaSec}s)"
                                        interactionTick++
                                    }
                                    ch.consume()
                                }
                                UnifiedDragMode.VERTICAL_BRIGHTNESS -> {
                                    val deltaY = ch.position.y - lastY
                                    lastY = ch.position.y
                                    brightnessPercent = (brightnessPercent - deltaY * 0.2f).coerceIn(5f, 100f)
                                    activity.setScreenBrightness(brightnessPercent / 100f)
                                    if (latestPrefs.extended.rememberBrightness) {
                                        brightnessPrefs.edit().putFloat("saved_brightness_pct", brightnessPercent).apply()
                                    }
                                    lastSideSwipeKind = SideSwipeKind.BRIGHTNESS
                                    sideSwipeKind = SideSwipeKind.BRIGHTNESS
                                    ch.consume()
                                }
                                UnifiedDragMode.VERTICAL_VOLUME -> {
                                    if (!sideSynced) {
                                        sideSynced = true
                                        val curSys = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                        if (curSys < maxSystemVol || volumePercent <= 100f) {
                                            volumePercent = (curSys.toFloat() / maxSystemVol * 100f).coerceIn(0f, 100f)
                                            lastAppliedSysVol = curSys
                                            if (curSys < maxSystemVol && lastAppliedBoostPct > 100) {
                                                lastAppliedBoostPct = 100
                                                viewModel.setVolumeBoost(100)
                                            }
                                        }
                                    }
                                    val deltaY = ch.position.y - lastY
                                    lastY = ch.position.y
                                    applyVolume(volumePercent - deltaY * 0.35f, showSideBar = true)
                                    ch.consume()
                                }
                                UnifiedDragMode.IGNORED, UnifiedDragMode.UNDECIDED -> Unit
                            }
                        }
                    } finally {
                        if (mode == UnifiedDragMode.HORIZONTAL_SEEK) {
                            scrubPreviewMs?.let { target ->
                                if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                positionMs = target
                            }
                            scrubPreviewMs = null
                            gestureHud = null
                        } else if (mode == UnifiedDragMode.VERTICAL_BRIGHTNESS || mode == UnifiedDragMode.VERTICAL_VOLUME) {
                            gestureHud = null
                            sideSwipeKind = null
                        }
                    }
                }
            },
    ) {
        if (isMpvActive) {
            DisposableEffect(Unit) {
                onDispose { viewModel.mpvController.attachView(null) }
            }
            LaunchedEffect(resizeMode) {
                viewModel.mpvController.applyMedia3ResizeMode(resizeMode)
            }
            LaunchedEffect(prefs.subtitles, prefs.extended.subtitleStripSdh) {
                viewModel.mpvController.applySubtitleStyle(prefs.subtitles, prefs.extended.subtitleStripSdh)
            }
            AndroidView(
                factory = { ctx ->
                    MythosMpvSurfaceView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        viewModel.mpvController.attachView(this)
                    }
                },
                update = { _ ->
                    // All resize/subtitle/lifecycle updates run via deduplicated LaunchedEffects
                    // so Compose recompositions never fire JNI calls into libmpv.
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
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
                    val customPath = prefs.subtitles.customFontPath?.trim().orEmpty()
                    val shadowAlpha = (prefs.subtitles.shadowStrength.coerceIn(0f, 1f) * 255).roundToInt()
                    val effectiveBottomFrac = if (controlsVisible && prefs.extended.subtitleLiftWithControls) {
                        (subBottomFrac + 0.13f).coerceAtMost(0.36f)
                    } else {
                        subBottomFrac
                    }
                    val styleKey = "$subFontSp|$subTextOpacity|$subBgAlpha|$subFontFamily|$customPath|$shadowAlpha|$edgeType|$subTextColorArgb|${prefs.subtitles.backgroundPerLine}|$effectiveBottomFrac|${prefs.extended.subtitleBold}|${prefs.extended.subtitleOutlineEnabled}|${prefs.extended.subtitleOutlineColorArgb}|${prefs.extended.subtitleBackgroundColorArgb}"
                    if (tag != styleKey) {
                        tag = styleKey
                        // Preserve embedded ASS/SSA/SRT styling (anime typesetting, signs, colors, italics)
                        // unless the user explicitly customized subtitle color or opaque background override.
                        val useEmbeddedStyles = subTextColorArgb == 0xFFFFFFFFL && subBgAlpha <= 0.50f
                        setApplyEmbeddedStyles(useEmbeddedStyles)
                        setApplyEmbeddedFontSizes(false)
                        setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, subFontSp)
                        setBottomPaddingFraction(effectiveBottomFrac)
                        val bgAlpha = (subBgAlpha * 255).roundToInt().coerceIn(0, 255)
                        val rawBg = prefs.extended.subtitleBackgroundColorArgb.toInt()
                        val bgColor = AndroidColor.argb(
                            bgAlpha,
                            AndroidColor.red(rawBg),
                            AndroidColor.green(rawBg),
                            AndroidColor.blue(rawBg),
                        )
                        val windowColor = if (prefs.subtitles.backgroundPerLine) AndroidColor.TRANSPARENT else bgColor
                        val rawFg = subTextColorArgb.toInt()
                        val fgAlpha = (subTextOpacity * 255).roundToInt().coerceIn(51, 255)
                        val fgColor = AndroidColor.argb(
                            fgAlpha,
                            AndroidColor.red(rawFg),
                            AndroidColor.green(rawFg),
                            AndroidColor.blue(rawFg),
                        )
                        val customTypeface = cachedCustomSubTypeface
                        val baseTypeface = customTypeface ?: when (subFontFamily) {
                            SubtitleFontFamily.SANS_SERIF -> Typeface.SANS_SERIF
                            SubtitleFontFamily.SERIF -> Typeface.SERIF
                            SubtitleFontFamily.MONOSPACE -> Typeface.MONOSPACE
                            SubtitleFontFamily.DEFAULT -> Typeface.DEFAULT
                        }
                        val typeface = if (prefs.subtitles.customFontPath.isNullOrBlank() && prefs.extended.subtitleBold) {
                            Typeface.create(baseTypeface, Typeface.BOLD)
                        } else if (subFontFamily == SubtitleFontFamily.DEFAULT && customTypeface == null) {
                            null
                        } else {
                            baseTypeface
                        }
                        val effectiveEdgeType = if (prefs.extended.subtitleOutlineEnabled) {
                            edgeType
                        } else {
                            CaptionStyleCompat.EDGE_TYPE_NONE
                        }
                        val rawOutline = prefs.extended.subtitleOutlineColorArgb.toInt()
                        val edgeColor = AndroidColor.argb(
                            shadowAlpha.coerceIn(0, 255),
                            AndroidColor.red(rawOutline),
                            AndroidColor.green(rawOutline),
                            AndroidColor.blue(rawOutline),
                        )
                        setStyle(
                            CaptionStyleCompat(
                                fgColor,
                                if (prefs.subtitles.backgroundPerLine) bgColor else AndroidColor.TRANSPARENT,
                                windowColor,
                                effectiveEdgeType,
                                edgeColor,
                                typeface,
                            ),
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        }

        // Exact NuvioMobile-Enhanced OpeningOverlay (backdrop + pulsing logo + status + speed)
        if (!isInPipMode) {
            NuvioOpeningOverlay(
                visible = prefs.extended.loadingOverlayEnabled && !initialLoadCompleted && errorMsg == null,
                artworkUrl = session?.backdropUrl,
                logoUrl = session?.logoUrl,
                title = title,
                statusMessage = if (durationMs <= 0L) "Starting stream..." else "Buffering...",
                speedLabel = if (info.downloadSpeedMbps > 0.05f) "${String.format(Locale.US, "%.2f", info.downloadSpeedMbps)} Mbps" else null,
                accent = tokens.accent,
                safeMarginMod = safeMarginMod,
                onBack = onBack,
                mediaId = session?.mediaId,
                posterUrl = session?.posterUrl,
            )
        }

        // Exact NuvioMobile-Enhanced PauseMetadataOverlay ("You're watching", logo/title, episode, overview)
        if (!isInPipMode) {
            NuvioPauseMetadataOverlay(
                visible = prefs.extended.pauseOverlayEnabled && initialLoadCompleted && !isPlaying && !isBuffering && !controlsVisible && !isLocked && errorMsg == null && activeSheet == PlayerSheet.NONE,
                title = title,
                logoUrl = session?.logoUrl,
                seasonNumber = session?.seasonNumber,
                episodeNumber = session?.episodeNumber,
                episodeTitle = session?.episodeTitle,
                overview = session?.overview.orEmpty(),
                providerName = session?.providerName.orEmpty(),
                modifier = safeMarginMod,
            )
        }

        // Playback Error Card (matte obsidian — no glass glare)
        if (!isInPipMode) errorMsg?.let { err ->
            // One card for every failure, built from the same advice the log records: a readable
            // headline, one actionable sentence, the technical text behind "Details", and every
            // escape hatch the player has. Whichever recovery the failure says can work goes first.
            val advice = remember(err) { PlayerErrorPresenter.summarize(err) }
            val errorActions = buildList {
                if (viewModel.hasNextFallbackSource()) {
                    add(
                        PlayerErrorAction(
                            label = "Next Source",
                            icon = Icons.Rounded.SkipNext,
                            containerColor = Color(0xFF1A7F37),
                            promoted = !advice.retryWorthwhile,
                        ) {
                            val next = viewModel.switchToNextFallbackSource(
                                resumePositionMs = positionMs,
                                preferredAudioLanguage = prefs.preferredAudioLanguage,
                                secondaryAudioLanguage = prefs.secondaryAudioLanguage,
                                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                            )
                            if (next != null) {
                                lastStartedStreamUrl = next.url
                                autoFallbackAttempts = 0
                                initialLoadCompleted = false
                                fallbackRevision++
                                gestureHud = "Switched to ${next.providerName.ifBlank { "next source" }}"
                            }
                        },
                    )
                }
                add(
                    PlayerErrorAction(
                        label = "Retry",
                        icon = Icons.Rounded.Refresh,
                        containerColor = tokens.accent,
                        promoted = advice.retryWorthwhile,
                    ) { viewModel.retry() },
                )
                if (!isMpvActive) {
                    add(
                        PlayerErrorAction(
                            label = "Switch HTTP",
                            icon = Icons.Rounded.SwapHoriz,
                            containerColor = Color(0xFF2D333B),
                            promoted = advice.kind == PlayerErrorPresenter.Kind.NETWORK,
                        ) { viewModel.switchHttpTransportFallback() },
                    )
                }
                if (viewModel.ffmpegAvailable && decoderMode != DecoderMode.SOFTWARE && !isMpvActive) {
                    add(
                        PlayerErrorAction(
                            label = "Try SW+",
                            icon = Icons.Rounded.Memory,
                            containerColor = Color(0xFF1F6FEB),
                            promoted = advice.kind == PlayerErrorPresenter.Kind.DECODER,
                        ) { viewModel.switchDecoderMode(DecoderMode.SOFTWARE, persist = false) },
                    )
                }
                add(
                    PlayerErrorAction(
                        label = if (isMpvActive) "Try EXO" else "Try MPV",
                        icon = Icons.Rounded.PlayArrow,
                        containerColor = Color(0xFF6E40C9),
                        promoted = advice.kind == PlayerErrorPresenter.Kind.DECODER ||
                            advice.kind == PlayerErrorPresenter.Kind.FORMAT,
                    ) {
                        val nextEngine = if (isMpvActive) InternalPlayerEngine.EXOPLAYER else InternalPlayerEngine.MPV
                        viewModel.switchInternalPlayerEngine(nextEngine, positionMs, persist = false)
                        gestureHud = "Switched to ${nextEngine.shortLabel}"
                    },
                )
                add(
                    PlayerErrorAction(
                        label = "External",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        containerColor = MythosColors.Mist,
                    ) { openExternalPlayer() },
                )
            }
            PlayerErrorCard(
                message = err,
                contextLine = "Decoder: ${decoderMode.shortLabel} · Transport: ${info.transportEngine}",
                advice = advice,
                actions = errorActions,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight(0.94f)
                    .padding(horizontal = 24.dp),
                accent = tokens.accent,
            )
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
                Text(holdBoostLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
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
        if (showInfoHud && initialLoadCompleted && activeSheet == PlayerSheet.NONE && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(safeMarginMod)
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = 360.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.86f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val engineBadge = StreamPlaybackPolicy.classifyEngineBadge(
                        info.videoDecoderName,
                        info.audioDecoderName,
                        decoderMode.shortLabel,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Engine: $engineBadge (${decoderMode.shortLabel})${if (info.ffmpegVersion.isNotBlank()) " · FFmpeg ${info.ffmpegVersion}" else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.accent,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close Info HUD",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { showInfoHud = false },
                        )
                    }
                    Text("Video: ${info.videoCodec} · ${info.resolution} ${if (info.fps > 0) "@ ${String.format(Locale.US, "%.1f", info.fps)}fps" else ""} · MIME: ${info.containerMime}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Text("V-Dec: ${info.videoDecoderName}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Audio: ${info.audioCodec} · A-Dec: ${info.audioDecoderName}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Net: ${info.transportEngine} · Recoveries: ${info.recoveryCount} · Seek: ${info.seekPrecision} · Cache: ${info.bufferProfile} (back ${info.backBufferSec.roundToInt()}s)", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("DSP: Night ${nightMode.label} · Vol ${volumePercent.roundToInt()}% · SilSkip ${if (info.skipSilence) "ON" else "OFF"} · ${selectedSpeed}× · $resizeLabel", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Bitrate: ${info.bitrateKbps} kbps · Speed: ${String.format(Locale.US, "%.2f", info.downloadSpeedMbps)} Mbps · Buf: ${String.format(Locale.US, "%.1f", info.bufferAheadSec)}s · Drop: ${info.droppedFrames}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Skip Meta: ${SkipIntervalRules.formatSkipSummary(skipIntervals)}", style = MaterialTheme.typography.labelSmall, color = if (skipIntervals.isNotEmpty()) tokens.accent else MythosColors.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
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

        // Exact NuvioMobile-Enhanced side gesture bar (LEFT drag -> Brightness bar on RIGHT, RIGHT drag -> Volume bar on LEFT)
        if (!isInPipMode) {
            val isBright = lastSideSwipeKind == SideSwipeKind.BRIGHTNESS
            val rawPct = if (isBright) brightnessPercent else volumePercent
            val barLevel = if (isBright) (rawPct / 100f).coerceIn(0f, 1f) else (rawPct / 200f).coerceIn(0f, 1f)
            val reading = if (!isBright && rawPct > 100f) "${rawPct.roundToInt()}%" else "${rawPct.roundToInt()}"
            NuvioGestureSideBar(
                visible = sideSwipeKind != null,
                isBrightness = isBright,
                level = barLevel,
                reading = reading,
                accent = if (!isBright && rawPct > 100f) tokens.accent else Color.White,
                safeMarginMod = safeMarginMod,
            )
        }

        // Real community skip markers (TheIntroDB v4 + IntroDB.app + AniSkip v2) — NO fake "+85s" unless user opts in!
        val activeSkipPrompt = remember(
            skipIntervals,
            positionMs,
            durationMs,
            isLiveStream,
            controlsVisible,
            prefs.player.manualSkipFallbackEnabled,
            prefs.player.skipIntroOffsetSec,
        ) {
            SkipIntervalRules.resolveActivePrompt(
                intervals = skipIntervals,
                positionMs = positionMs,
                durationMs = durationMs,
                isLive = isLiveStream,
                controlsVisible = controlsVisible,
                manualFallbackEnabled = prefs.player.manualSkipFallbackEnabled,
                manualOffsetSec = prefs.player.skipIntroOffsetSec,
            )
        }
        LaunchedEffect(
            activeSkipPrompt?.key,
            isPlaying,
            initialLoadCompleted,
            prefs.player.autoSkipIntro,
            prefs.player.autoSkipRecap,
            prefs.player.autoSkipOutro,
        ) {
            val prompt = activeSkipPrompt ?: return@LaunchedEffect
            if (!initialLoadCompleted || !isPlaying || errorMsg != null) return@LaunchedEffect
            if (prompt.key in autoSkippedKeys || prompt.key in dismissedSkipKeys) return@LaunchedEffect
            val shouldAuto = SkipIntervalRules.shouldAutoSkip(
                prompt = prompt,
                autoSkipIntro = prefs.player.autoSkipIntro,
                autoSkipRecap = prefs.player.autoSkipRecap,
                autoSkipOutro = prefs.player.autoSkipOutro,
            )
            if (shouldAuto) {
                autoSkippedKeys = autoSkippedKeys + prompt.key
                dismissedSkipKeys = dismissedSkipKeys + prompt.key
                val target = StreamPlaybackPolicy.clampSeekPosition(prompt.targetMs, latestDurationMs, latestIsLive)
                if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                positionMs = target
                gestureHud = "Auto-${prompt.label.replaceFirstChar { it.lowercase() }}"
            }
        }
        val nextEp = session?.nextEpisode
        val pastPreloadThreshold = durationMs > 60_000L && positionMs >= (durationMs * 3L) / 4L
        LaunchedEffect(prefs.extended.preloadNextEpisode, pastPreloadThreshold, nextEp?.videoId) {
            if (prefs.extended.preloadNextEpisode && pastPreloadThreshold && nextEp != null && prefs.player.skipIntroEnabled) {
                viewModel.preloadNextEpisodeSkipSegments(
                    nextSeason = nextEp.seasonNumber,
                    nextEpisode = nextEp.episodeNumber,
                    animeSkipEnabled = prefs.extended.animeSkipEnabled,
                    animeSkipClientId = prefs.extended.animeSkipClientId,
                    introDbApiKey = prefs.extended.introDbApiKey,
                    preferredAnimeSource = prefs.extended.animeIdPreference.name,
                )
            }
        }
        val shouldShowNextEp = remember(
            nextEp,
            positionMs,
            durationMs,
            skipIntervals,
            endedNaturally,
            prefs.player.nextEpisodePromptEnabled,
            prefs.player.nextEpisodeThresholdMode,
            prefs.player.nextEpisodeThresholdPercent,
            prefs.player.nextEpisodeThresholdMinutes,
            isLiveStream,
            errorMsg,
            initialLoadCompleted,
            isLocked,
            activeSheet,
            nextEpisodeDismissed,
        ) {
            nextEp != null &&
                prefs.player.nextEpisodePromptEnabled &&
                !isLiveStream &&
                errorMsg == null &&
                initialLoadCompleted &&
                !isLocked &&
                activeSheet == PlayerSheet.NONE &&
                !nextEpisodeDismissed &&
                SkipIntervalRules.shouldShowNextEpisodeCard(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    intervals = skipIntervals,
                    thresholdMode = prefs.player.nextEpisodeThresholdMode,
                    thresholdPercent = prefs.player.nextEpisodeThresholdPercent,
                    thresholdMinutesBeforeEnd = prefs.player.nextEpisodeThresholdMinutes,
                    isEnded = endedNaturally,
                )
        }
        LaunchedEffect(shouldShowNextEp, prefs.player.autoPlayNextEpisode, isPlaying, endedNaturally, nextEp?.videoId) {
            if (!shouldShowNextEp || nextEp == null || !prefs.player.autoPlayNextEpisode || nextEpisodeTriggered) {
                nextEpisodeCountdownSec = 10
                return@LaunchedEffect
            }
            if (!isPlaying && !endedNaturally) return@LaunchedEffect
            nextEpisodeCountdownSec = 10
            while (nextEpisodeCountdownSec > 0) {
                delay(1_000L)
                nextEpisodeCountdownSec--
            }
            if (!nextEpisodeDismissed && !nextEpisodeTriggered) {
                val threshold = prefs.extended.stillWatchingThreshold.coerceIn(1, 20)
                if (prefs.extended.stillWatchingEnabled && viewModel.getAutoPlayCount() >= threshold) {
                    if (latestIsMpv) viewModel.mpvController.pause() else latestPlayer.pause()
                    showStillWatchingPrompt = true
                } else {
                    nextEpisodeTriggered = true
                    viewModel.recordAutoPlayedEpisode()
                    latestOnPlayNextEpisode(session.mediaId, session.mediaType, nextEp.videoId)
                }
            }
        }
        if (!isInPipMode &&
            controlsVisible &&
            !isLocked &&
            activeSheet == PlayerSheet.NONE &&
            prefs.extended.introSubmitEnabled &&
            prefs.extended.introDbApiKey.isNotBlank() &&
            session?.mediaId?.startsWith("tt", ignoreCase = true) == true
        ) {
            val markStart = introDraftStartMs
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .then(safeMarginMod)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 172.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (markStart != null) tokens.accent.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.65f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                    .clickable {
                        if (markStart == null) {
                            introDraftStartMs = positionMs
                            gestureHud = "Intro start marked (${formatTime(positionMs)})"
                        } else if (positionMs > markStart + 2_000L) {
                            val start = markStart
                            val end = positionMs
                            introDraftStartMs = null
                            gestureHud = "Submitting intro..."
                            viewModel.submitIntroSegment(start, end, prefs.extended.introDbApiKey) { ok ->
                                gestureHud = if (ok) "Intro submitted!" else "Intro submit failed"
                            }
                        } else {
                            introDraftStartMs = null
                            gestureHud = "Intro mark cleared"
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = if (markStart == null) "Mark Intro" else "Submit Intro",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
        if (!isInPipMode && showStillWatchingPrompt && nextEp != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MythosColors.Abyss.copy(alpha = 0.96f))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Still watching?", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        "Continue to ${nextEp.title.ifBlank { "Next Episode" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MythosColors.TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                showStillWatchingPrompt = false
                                viewModel.resetAutoPlayCount()
                                nextEpisodeDismissed = true
                                onBack()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White),
                        ) { Text("Exit") }
                        Button(
                            onClick = {
                                showStillWatchingPrompt = false
                                viewModel.resetAutoPlayCount()
                                nextEpisodeTriggered = true
                                latestOnPlayNextEpisode(session.mediaId, session.mediaType, nextEp.videoId)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                        ) { Text("Continue Watching") }
                    }
                }
            }
        }
        if (!isInPipMode && !isLocked && initialLoadCompleted && prefs.player.showSkipButtons && isSeekable && errorMsg == null && activeSkipPrompt != null && !shouldShowNextEp) {
            NuvioSkipIntroButton(
                visible = activeSkipPrompt.key !in dismissedSkipKeys,
                skipKey = activeSkipPrompt.key,
                label = activeSkipPrompt.label,
                controlsVisible = controlsVisible,
                accent = tokens.accent,
                onSkip = {
                    val target = StreamPlaybackPolicy.clampSeekPosition(
                        activeSkipPrompt.targetMs,
                        latestDurationMs,
                        latestIsLive,
                    )
                    if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                    positionMs = target
                    dismissedSkipKeys = dismissedSkipKeys + activeSkipPrompt.key
                    interactionTick++
                },
                onDismiss = { dismissedSkipKeys = dismissedSkipKeys + activeSkipPrompt.key },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(safeMarginMod)
                    .navigationBarsPadding()
                    .padding(
                        end = if (isCompactPlayerWidth) 16.dp else 24.dp,
                        bottom = if (controlsVisible) 172.dp else 28.dp,
                    ),
            )
        }
        if (!isInPipMode && nextEp != null) {
            NuvioNextEpisodeCard(
                nextEpisode = nextEp,
                visible = shouldShowNextEp,
                countdownSec = if (prefs.player.autoPlayNextEpisode) nextEpisodeCountdownSec else null,
                autoPlayEnabled = prefs.player.autoPlayNextEpisode,
                accent = tokens.accent,
                onPlayNext = {
                    if (!nextEpisodeTriggered) {
                        viewModel.resetAutoPlayCount()
                        nextEpisodeTriggered = true
                        latestOnPlayNextEpisode(session.mediaId, session.mediaType, nextEp.videoId)
                    }
                },
                onDismiss = { nextEpisodeDismissed = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(safeMarginMod)
                    .navigationBarsPadding()
                    .padding(
                        start = 16.dp,
                        end = if (isCompactPlayerWidth) 16.dp else 24.dp,
                        bottom = if (controlsVisible) 172.dp else 28.dp,
                    ),
            )
        }

        // Single centered rebuffer indicator when controls are hidden during mid-playback rebuffer
        AnimatedVisibility(
            visible = initialLoadCompleted && isBuffering && !controlsVisible && errorMsg == null && !isInPipMode,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .nuvioPlayerGlass(CircleShape, enabled = glassControls),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            }
        }

        val decoderBadge = StreamPlaybackPolicy.classifyEngineBadge(
            info.videoDecoderName,
            info.audioDecoderName,
            decoderMode.shortLabel,
        )

        // === EXACT NUVIO MOBILE-ENHANCED (PlayerControls.kt + PlayerControlActions.kt) OVERLAY ===
        AnimatedVisibility(
            visible = initialLoadCompleted && controlsVisible && !isLocked && !isInPipMode && errorMsg == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
        ) {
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
            val scrubFadeAlpha by animateFloatAsState(
                targetValue = if (isTouchingTimeline) 0f else 1f,
                animationSpec = tween(150),
                label = "nuvioScrubFade",
            )
            val scrubDimAlpha by animateFloatAsState(
                targetValue = if (isTouchingTimeline) 0.25f else 0f,
                animationSpec = tween(180),
                label = "nuvioScrubDim",
            )
            val actionScroll = rememberScrollState()
            val speedLabel = if (selectedSpeed == selectedSpeed.toInt().toFloat()) "${selectedSpeed.toInt()}.0×" else "${selectedSpeed}×"
            val stepSec = (skipStepMs / 1_000L).toInt()
            val playIconSize = if (isCompactPlayerWidth) 36.dp else 44.dp
            val playPad = if (isCompactPlayerWidth) 13.dp else 16.dp
            val sidePad = if (isCompactPlayerWidth) 10.dp else 13.dp
            val centerGap = if (isCompactPlayerWidth) 36.dp else 68.dp

            Box(modifier = Modifier.fillMaxSize()) {
                if (scrubDimAlpha > 0f) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrubDimAlpha)))
                }
                // Top scrim (160dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = if (glassControls) 0.38f else 0.72f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
                // Bottom scrim (260dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = if (glassControls) 0.58f else 0.84f),
                            ),
                        ),
                )

                Box(modifier = Modifier.fillMaxSize().then(safeMarginMod)) {
                    // 1. TOP-RIGHT LIQUID-GLASS UTILITY CAPSULE (window-level actions only — zero duplicates with bottom bar!)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(horizontal = if (isCompactPlayerWidth) 16.dp else 22.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.nuvioPlayerGlass(PlayerGlassCapsuleShape, enabled = glassControls),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    isLandscapeLocked = !isLandscapeLocked
                                    interactionTick++
                                },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = {
                                    interactionTick++
                                    activeSheet = PlayerSheet.TOOLBAR_EDITOR
                                },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Rounded.Build, contentDescription = "Customize Toolbar", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = {
                                    isLocked = true
                                    interactionTick++
                                },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .nuvioPlayerGlass(CircleShape, enabled = glassControls)
                                .clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                    }

                    // 2. CENTER CONTROLS — Single loading ring inside Play/Pause button + exact SkipStepIcon + Next Episode (series only)
                    val nextSession = session?.takeIf { !isLiveStream && it.nextEpisode != null }
                    val activeNextEp = nextSession?.nextEpisode
                    val effectiveCenterGap = when {
                        nextSession != null && activeNextEp != null && isCompactPlayerWidth -> 20.dp
                        nextSession != null && activeNextEp != null -> 44.dp
                        else -> centerGap
                    }
                    if (seekRippleSide == null) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .graphicsLayer { alpha = scrubFadeAlpha },
                            horizontalArrangement = Arrangement.spacedBy(effectiveCenterGap),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (prefs.player.showSkipButtons && isSeekable) {
                                Box(
                                    modifier = Modifier
                                        .nuvioPlayerGlass(CircleShape, enabled = glassControls)
                                        .clickable {
                                            val curPos = if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition
                                            val target = StreamPlaybackPolicy.clampSeekPosition(curPos - skipStepMs, latestDurationMs, latestIsLive)
                                            if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                            positionMs = target
                                            triggerSeekFeedback(-skipStepMs)
                                            interactionTick++
                                        }
                                        .padding(sidePad),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NuvioSkipStepIcon(seconds = stepSec, forward = false, size = playIconSize)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .nuvioPlayerGlass(CircleShape, enabled = glassControls)
                                    .clickable {
                                        if (latestIsMpv) {
                                            viewModel.mpvController.togglePlayPause()
                                            isPlaying = viewModel.mpvController.isPlaying.value
                                        } else {
                                            val p = latestPlayer
                                            if (p.isPlaying) {
                                                p.pause()
                                                isPlaying = false
                                            } else {
                                                p.play()
                                                isPlaying = true
                                            }
                                        }
                                        interactionTick++
                                    }
                                    .padding(playPad),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isBuffering && errorMsg == null) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(playIconSize),
                                    )
                                } else {
                                    Icon(
                                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(playIconSize),
                                    )
                                }
                            }
                            if (prefs.player.showSkipButtons && isSeekable) {
                                Box(
                                    modifier = Modifier
                                        .nuvioPlayerGlass(CircleShape, enabled = glassControls)
                                        .clickable {
                                            val curPos = if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition
                                            val target = StreamPlaybackPolicy.clampSeekPosition(curPos + skipStepMs, latestDurationMs, latestIsLive)
                                            if (latestIsMpv) viewModel.mpvController.seekTo(target) else latestPlayer.seekTo(target)
                                            positionMs = target
                                            triggerSeekFeedback(skipStepMs)
                                            interactionTick++
                                        }
                                        .padding(sidePad),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NuvioSkipStepIcon(seconds = stepSec, forward = true, size = playIconSize)
                                }
                            }
                            if (nextSession != null && activeNextEp != null) {
                                Box(
                                    modifier = Modifier
                                        .nuvioPlayerGlass(CircleShape, enabled = glassControls)
                                        .clickable {
                                            if (!nextEpisodeTriggered) {
                                                nextEpisodeTriggered = true
                                                latestOnPlayNextEpisode(nextSession.mediaId, nextSession.mediaType, activeNextEp.videoId)
                                            }
                                            interactionTick++
                                        }
                                        .padding(sidePad),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Next Episode",
                                        tint = Color.White,
                                        modifier = Modifier.size(playIconSize * 0.88f),
                                    )
                                }
                            }
                        }
                    }

                    // 3. BOTTOM STACK — exact NuvioMobile-Enhanced PlayerTimelineDetails -> EndTimeAnchor -> PlayerTimeline -> PlayerControlActions
                    val currentChapterTitle = if (prefs.extended.showChapters && prefs.extended.showChapterTitle) {
                        val activeSeg = skipIntervals.firstOrNull { positionMs in it.startMs..it.endMs }
                        when (activeSeg?.type) {
                            SkipSegmentType.RECAP -> "Chapter: Recap"
                            SkipSegmentType.INTRO -> "Chapter: Opening"
                            SkipSegmentType.OUTRO, SkipSegmentType.MOVIE_CREDITS -> "Chapter: Credits"
                            SkipSegmentType.POST_CREDITS -> "Chapter: Post-Credits"
                            SkipSegmentType.PREVIEW -> "Chapter: Preview"
                            null -> if (skipIntervals.isNotEmpty() && durationMs > 0L) "Chapter: Feature" else ""
                        }
                    } else ""
                    val streamBadgeSummary = if (prefs.extended.streamBadgesInPlayer) {
                        val badgePackUrls = remember(prefs.extended.streamBadgeRuleUrl, prefs.extended.streamBadgeRuleUrls) {
                            app.mythos.core.sources.remote.CustomStreamBadgeRules.effectivePackUrls(
                                prefs.extended.streamBadgeRuleUrl,
                                prefs.extended.streamBadgeRuleUrls,
                            )
                        }
                        val allCustomRules = remember(
                            context,
                            prefs.extended.customBadgeRulesJson,
                            badgePackUrls,
                            prefs.extended.streamBadgeDisabledRemoteIds,
                            session?.streamUrl,
                        ) {
                            app.mythos.data.BadgePackCache.mergedRules(context, prefs.extended).second
                        }
                        val streamLabel = session?.streamLabel.orEmpty()
                        val providerName = session?.providerName.orEmpty()
                        val bingeGroup = session?.bingeGroup.orEmpty()
                        val exclusive = prefs.extended.streamBadgeExclusiveGroups
                        val maxCount = prefs.extended.streamBadgeMaxPerStream.coerceIn(1, 6)
                        remember(streamLabel, providerName, bingeGroup, allCustomRules, exclusive, maxCount) {
                            app.mythos.core.sources.remote.CustomStreamBadgeRules
                                .matchRulesFields(
                                    fields = listOf(streamLabel, bingeGroup, providerName),
                                    rules = allCustomRules,
                                    maxMatches = maxCount,
                                    exclusiveGroups = exclusive,
                                )
                                .joinToString(" · ") { it.label }
                        }
                    } else ""
                    val statusTags = buildList {
                        if (prefs.player.privateViewing) add("Private")
                        if (currentChapterTitle.isNotBlank()) add(currentChapterTitle)
                        if (streamBadgeSummary.isNotBlank()) add(streamBadgeSummary)
                        if (sleepRemainingMs > 0L) add("Sleep ${StreamPlaybackPolicy.formatRemainingTimer(sleepRemainingMs)}")
                        else if (sleepAtEndOfVideo) add("Sleep at End")
                        if (abStartMs != null) add(StreamPlaybackPolicy.formatAbLoopLabel(abStartMs, abEndMs))
                        if (audioDelayMsState != 0L) add("Audio ${if (audioDelayMsState > 0) "+" else ""}${audioDelayMsState}ms")
                        if (nightMode != NightModeLevel.OFF) add("Night ${nightMode.name}")
                    }.joinToString(" · ")

                    val availableActions = buildMap<PlayerToolbarButton, Triple<String, ImageVector, () -> Unit>> {
                        if (nextSession != null && activeNextEp != null) {
                            this[PlayerToolbarButton.NEXT_EPISODE] = Triple("Next Episode", Icons.Rounded.SkipNext) {
                                if (!nextEpisodeTriggered) {
                                    nextEpisodeTriggered = true
                                    latestOnPlayNextEpisode(nextSession.mediaId, nextSession.mediaType, activeNextEp.videoId)
                                }
                                interactionTick++
                            }
                        }
                        this[PlayerToolbarButton.SUBTITLES] = Triple("Subtitles", Icons.Rounded.Subtitles) {
                            interactionTick++
                            activeSheet = PlayerSheet.SUBTITLES
                        }
                        this[PlayerToolbarButton.AUDIO] = Triple("Audio", Icons.Rounded.Audiotrack) {
                            interactionTick++
                            activeSheet = PlayerSheet.AUDIO
                        }
                        this[PlayerToolbarButton.QUALITY] = Triple("Quality", Icons.Rounded.HighQuality) {
                            interactionTick++
                            activeSheet = PlayerSheet.QUALITY
                        }
                        if ((session?.allSources?.size ?: 0) > 1) {
                            this[PlayerToolbarButton.SOURCES] = Triple("Sources", Icons.Rounded.VideoLibrary) {
                                interactionTick++
                                activeSheet = PlayerSheet.SOURCES
                            }
                        }
                        this[PlayerToolbarButton.DECODER] = Triple("Engine", Icons.Rounded.Memory) {
                            interactionTick++
                            activeSheet = PlayerSheet.SPEED_DSP
                        }
                        if (prefs.player.showSpeedRail) {
                            this[PlayerToolbarButton.SPEED] = Triple("Speed $speedLabel", Icons.Rounded.Speed) {
                                speedPopupVisible = !speedPopupVisible
                                interactionTick++
                            }
                        }
                        this[PlayerToolbarButton.RESIZE] = Triple(resizeLabel, Icons.Rounded.AspectRatio) {
                            val nextIdx = (resizeModeIdx + 1) % 3
                            resizeModeIdx = nextIdx
                            gestureHud = "Aspect: " + when (nextIdx) {
                                1 -> "Crop"
                                2 -> "Fill"
                                else -> "Fit"
                            }
                            interactionTick++
                        }
                        this[PlayerToolbarButton.LOOP] = Triple("A-B Loop", Icons.Rounded.Repeat) {
                            val now = (if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition).coerceAtLeast(0L)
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
                        this[PlayerToolbarButton.PIP] = Triple("PiP", Icons.Rounded.PictureInPictureAlt) {
                            onEnterPip()
                        }
                        this[PlayerToolbarButton.INFO] = Triple("Info", Icons.Rounded.Info) {
                            showInfoHud = !showInfoHud
                            interactionTick++
                        }
                        this[PlayerToolbarButton.EXTERNAL] = Triple("External", Icons.AutoMirrored.Rounded.OpenInNew) {
                            openExternalPlayer()
                        }
                    }

                    val primaryButtons = toolbarLayout.visibleButtons.filter { it in availableActions }
                    val overflowButtons = toolbarLayout.overflowButtons.filter { it in availableActions }
                    val hasOverflow = overflowButtons.isNotEmpty()
                    var prevMoreExpanded by remember { mutableStateOf(bottomMoreExpanded) }
                    LaunchedEffect(bottomMoreExpanded, actionScroll.maxValue) {
                        if (bottomMoreExpanded) {
                            actionScroll.animateScrollTo(actionScroll.maxValue)
                        } else if (prevMoreExpanded) {
                            actionScroll.scrollTo(0)
                        }
                        prevMoreExpanded = bottomMoreExpanded
                    }

                    val barBoxAlignment = when (prefs.player.toolbarAlignment) {
                        app.mythos.core.model.PlayerBarAlignment.LEFT -> Alignment.CenterStart
                        app.mythos.core.model.PlayerBarAlignment.CENTER -> Alignment.Center
                        app.mythos.core.model.PlayerBarAlignment.RIGHT -> Alignment.CenterEnd
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = if (isCompactPlayerWidth) 16.dp else 24.dp, vertical = 12.dp),
                    ) {
                        // Title / Logo + Episode + Quality badges + Release Info (fades cleanly while scrubbing!)
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .graphicsLayer { alpha = scrubFadeAlpha },
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            NuvioTitleLogo(
                                title = title,
                                logoUrl = session?.logoUrl,
                                showLogo = prefs.player.showTitleLogo,
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = if (isCompactPlayerWidth) 19.sp else 23.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                maxLogoHeight = if (isCompactPlayerWidth) 32.dp else 40.dp,
                                maxLogoWidth = if (isCompactPlayerWidth) 240.dp else 320.dp,
                            )
                            val epLine = if (session?.seasonNumber != null && session.episodeNumber != null) {
                                val code = String.format(Locale.US, "S%02dE%02d", session.seasonNumber, session.episodeNumber)
                                if (session.episodeTitle.isNullOrBlank()) code else "$code • ${session.episodeTitle}"
                            } else {
                                session?.streamLabel.orEmpty()
                            }
                            if (epLine.isNotBlank()) {
                                Text(
                                    text = epLine,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = if (isCompactPlayerWidth) 12.5.sp else 13.5.sp),
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (qualityChips.isNotEmpty() && (prefs.player.showQualityChipsOnPause || !isPlaying)) {
                                Row(
                                    modifier = Modifier
                                        .padding(vertical = 3.dp)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    qualityChips.forEach { NuvioQualityBadge(it) }
                                }
                            }
                            if (!session?.releaseInfo.isNullOrBlank()) {
                                Text(
                                    text = session.releaseInfo.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Floating scrub preview above timeline while dragging (frame thumbnail only when opted in)
                        AnimatedVisibility(
                            visible = scrubPreviewMs != null && !isLiveStream,
                            enter = fadeIn(tween(100)),
                            exit = fadeOut(tween(120)),
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 2.dp),
                        ) {
                            if (prefs.extended.seekBarThumbnailsEnabled) {
                                SeekPreviewThumbnailBubble(
                                    enabled = true,
                                    allowMobileData = prefs.extended.seekBarThumbnailsMobileData,
                                    isScrubbing = scrubPreviewMs != null,
                                    isLive = isLiveStream,
                                    streamUrl = streamUrl,
                                    headers = session?.headers.orEmpty(),
                                    previewPositionMs = scrubPreviewMs ?: displayPosMs,
                                    formattedTime = formatTime(scrubPreviewMs ?: displayPosMs),
                                )
                            } else {
                                Text(
                                    text = formatTime(scrubPreviewMs ?: displayPosMs),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier
                                        .nuvioPlayerGlass(RoundedCornerShape(8.dp), enabled = true)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        // End-Time Anchor Row (status tags on LEFT, "Ends at HH:mm" on RIGHT)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Text(
                                text = statusTags,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                                color = if (statusTags.isNotBlank()) tokens.accent else Color.Transparent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (endsAtText.isNotBlank()) {
                                Text(
                                    text = endsAtText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.90f),
                                    maxLines = 1,
                                )
                            }
                        }

                        // Exact NuvioMobile-Enhanced PlayerTimeline (6dp -> 10dp capsule, buffered track, accent fill)
                        NuvioCapsuleSeekbar(
                            positionMs = displayPosMs,
                            bufferedMs = if (prefs.player.showBufferedRange) bufferedMs else 0L,
                            durationMs = durationMs,
                            isSeekable = isSeekable,
                            isLive = isLiveStream,
                            accentColor = if (isLiveStream) tokens.accent.copy(alpha = 0.85f) else tokens.accent,
                            onTouchChange = { touching -> isTouchingTimeline = touching },
                            onScrubChange = { target ->
                                scrubPreviewMs = StreamPlaybackPolicy.clampSeekPosition(target, durationMs, latestIsLive)
                                interactionTick++
                            },
                            onScrubFinished = { target ->
                                val clamped = StreamPlaybackPolicy.clampSeekPosition(target, latestDurationMs, latestIsLive)
                                if (latestIsMpv) viewModel.mpvController.seekTo(clamped) else latestPlayer.seekTo(clamped)
                                positionMs = clamped
                                scrubPreviewMs = null
                                interactionTick++
                            },
                            onScrubCancel = {
                                scrubPreviewMs = null
                                interactionTick++
                            },
                        )

                        Spacer(Modifier.height(6.dp))

                        // Exact NuvioMobile-Enhanced PlayerControlActions Row:
                        // LEFT: Single scrollable liquid-glass capsule + expand chevron '>' / '<'
                        // RIGHT: Single 44dp liquid-glass runtime pill ("00:12 / 45:00", tap toggles remaining)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = barBoxAlignment,
                            ) {
                                val displayedButtons = if (bottomMoreExpanded && hasOverflow) {
                                    primaryButtons + overflowButtons
                                } else {
                                    primaryButtons
                                }
                                if (displayedButtons.isNotEmpty() || hasOverflow) {
                                    Row(
                                        modifier = Modifier
                                            .nuvioPlayerGlass(PlayerGlassCapsuleShape, enabled = glassControls)
                                            .horizontalScroll(actionScroll),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        displayedButtons.forEach { btn ->
                                            val entry = availableActions[btn] ?: return@forEach
                                            val tinted = when (btn) {
                                                PlayerToolbarButton.DECODER -> decoderMode == DecoderMode.SOFTWARE || nightMode != NightModeLevel.OFF
                                                PlayerToolbarButton.SPEED -> selectedSpeed != 1.0f || speedPopupVisible
                                                PlayerToolbarButton.LOOP -> abStartMs != null
                                                PlayerToolbarButton.INFO -> showInfoHud
                                                else -> false
                                            }
                                            Box {
                                                IconButton(
                                                    onClick = entry.third,
                                                    modifier = Modifier.size(46.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = entry.second,
                                                        contentDescription = entry.first,
                                                        tint = if (tinted) tokens.accent else Color.White,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
                                                if (btn == PlayerToolbarButton.SPEED) {
                                                    NuvioSpeedPopup(
                                                        visible = speedPopupVisible,
                                                        currentSpeed = selectedSpeed,
                                                        accent = tokens.accent,
                                                        onSpeedSelected = { sp ->
                                                            viewModel.setSpeed(sp)
                                                            speedPopupVisible = false
                                                            gestureHud = "${sp}×"
                                                            interactionTick++
                                                        },
                                                        onDismiss = {
                                                            speedPopupVisible = false
                                                            interactionTick++
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                        if (hasOverflow) {
                                            IconButton(
                                                onClick = {
                                                    bottomMoreExpanded = !bottomMoreExpanded
                                                    interactionTick++
                                                },
                                                modifier = Modifier.size(46.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (bottomMoreExpanded) Icons.AutoMirrored.Rounded.KeyboardArrowLeft else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = if (bottomMoreExpanded) "Fewer actions" else "More actions",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .height(44.dp)
                                    .widthIn(min = 54.dp)
                                    .nuvioPlayerGlass(PlayerGlassCapsuleShape, enabled = glassControls)
                                    .clickable(enabled = !isLiveStream) {
                                        showRemainingTime = !showRemainingTime
                                        interactionTick++
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val runtimeText = when {
                                    isLiveStream -> "LIVE"
                                    durationMs <= 0L -> formatTime(displayPosMs)
                                    showRemainingTime -> "-${formatTime((durationMs - displayPosMs).coerceAtLeast(0L))} / ${formatTime(durationMs)}"
                                    else -> "${formatTime(displayPosMs)} / ${formatTime(durationMs)}"
                                }
                                Text(
                                    text = runtimeText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = if (isCompactPlayerWidth) 12.sp else 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = if (isLiveStream) tokens.accent else Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        // === NUVIO MOBILE-ENHANCED SLIDE-IN SIDE PANELS (replaces ModalBottomSheet) ===

        // 1. VIDEO QUALITY SIDE PANEL
        NuvioSidePanel(
            visible = activeSheet == PlayerSheet.QUALITY,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        ) {
            val liveSpecChips = remember(info.resolution, info.videoCodec, info.dynamicRange, info.bitrateKbps) {
                buildList {
                    if (info.resolution != "—" && info.resolution.isNotBlank()) add(info.resolution)
                    val codec = info.videoCodec.substringAfter("/").uppercase()
                    if (codec.isNotBlank() && codec != "—") add(codec)
                    if (info.dynamicRange.isNotBlank() && info.dynamicRange != "SDR") add(info.dynamicRange)
                    if (info.bitrateKbps > 0) add("${String.format(Locale.US, "%.1f", info.bitrateKbps / 1000f)} Mbps")
                }
            }
            NuvioPanelHeader(
                title = "Video Quality",
                subtitle = when {
                    isBuffering && qualities.isEmpty() -> "Loading stream renditions..."
                    liveSpecChips.isNotEmpty() && qualities.size <= 1 -> "Direct stream · native rendition"
                    qualities.size <= 1 -> "Direct single-quality stream"
                    else -> "Pick a rendition or keep Auto adaptive"
                },
                onClose = {
                    activeSheet = PlayerSheet.NONE
                    interactionTick++
                },
            )
            if (liveSpecChips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    liveSpecChips.forEachIndexed { i, chip ->
                        PanelSpecChip(
                            text = chip,
                            accent = if (i == 0) tokens.accent else Color.White.copy(alpha = 0.88f),
                        )
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(qualities, key = { it.id }) { q ->
                    TrackRow(
                        title = q.label,
                        subtitle = q.subLabel,
                        selected = q.isSelected,
                        accent = tokens.accent,
                        maxSubtitleLines = 2,
                        enabled = q.isSupported || q.isAuto,
                        onClick = {
                            viewModel.selectQuality(q)
                            gestureHud = "Quality: ${q.label}"
                            activeSheet = PlayerSheet.NONE
                            interactionTick++
                        },
                    )
                }
            }
        }

        // 2. AUDIO SIDE PANEL — Clean 2-tab layout (Tracks | Sound)
        NuvioSidePanel(
            visible = activeSheet == PlayerSheet.AUDIO,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        ) {
            NuvioPanelHeader(
                title = "Audio",
                subtitle = if (audioTracks.isEmpty()) "Default track" else "${audioTracks.size} track(s) available",
                onClose = {
                    activeSheet = PlayerSheet.NONE
                    interactionTick++
                },
            )
            NuvioPanelTabBar(
                tabs = listOf("Tracks", "Sound"),
                selectedIndex = audioPanelTab,
                onSelect = { audioPanelTab = it },
            )
            if (audioPanelTab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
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
                                interactionTick++
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PanelGroupCard {
                        PanelSectionLabel(
                            text = "Volume",
                            trailing = "${volumePercent.roundToInt()}%" + if (volumePercent > 100f) " · Boost" else "",
                            trailingColor = if (volumePercent > 100f) tokens.accent else Color.White.copy(alpha = 0.72f),
                        )
                        Slider(
                            value = volumePercent,
                            onValueChange = { applyVolume(it) },
                            valueRange = 0f..200f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = if (volumePercent > 100f) tokens.accent else Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                            ),
                        )
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Dialogue Lift")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NightModeLevel.entries.forEach { lvl ->
                                NuvioPanelButton(
                                    label = lvl.name.lowercase().replaceFirstChar { it.uppercase() },
                                    highlighted = nightMode == lvl,
                                    accent = tokens.accent,
                                    onClick = {
                                        nightMode = lvl
                                        viewModel.setNightMode(lvl, persist = false)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    PanelGroupCard {
                        val routeLabel = audioRouteKey.replaceFirstChar { it.uppercase() }.replace("_", " ")
                        val delayLabel = "${if (audioDelayMsState > 0) "+" else ""}${audioDelayMsState} ms"
                        PanelSectionLabel(
                            text = "Audio Delay",
                            trailing = if (prefs.extended.rememberAudioDelayPerDevice) "$delayLabel · $routeLabel" else delayLabel,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(-100L to "-100ms", 0L to "Reset", 100L to "+100ms").forEach { (delta, lbl) ->
                                NuvioPanelButton(
                                    label = lbl,
                                    highlighted = delta == 0L && audioDelayMsState == 0L,
                                    accent = tokens.accent,
                                    onClick = {
                                        val next = if (delta == 0L) 0L else (audioDelayMsState + delta).coerceIn(-2_000L, 2_000L)
                                        audioDelayMsState = next
                                        viewModel.setAudioDelayMs(next)
                                        if (prefs.extended.rememberAudioDelayPerDevice) {
                                            audioDelayPrefs.edit().putLong("delay_$audioRouteKey", next).apply()
                                        }
                                        gestureHud = "Audio delay ${if (next > 0) "+" else ""}${next}ms"
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    PanelHairlineDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Skip Silence", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White)
                            Text("Fast-forward quiet gaps automatically", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.46f))
                        }
                        NuvioPanelButton(
                            label = if (skipSilence) "On" else "Off",
                            highlighted = skipSilence,
                            accent = tokens.accent,
                            onClick = { viewModel.setSkipSilence(!skipSilence, persist = false) },
                        )
                    }
                }
            }
        }

        // 3. SUBTITLES SIDE PANEL — Clean 3-tab layout (Tracks | Style | Sync)
        NuvioSidePanel(
            visible = activeSheet == PlayerSheet.SUBTITLES,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        ) {
            NuvioPanelHeader(
                title = "Subtitles",
                subtitle = "${subtitleTracks.count { !it.isOff }} track(s) · Offset ${subDelayMs}ms",
                onClose = {
                    activeSheet = PlayerSheet.NONE
                    interactionTick++
                },
            )
            NuvioPanelTabBar(
                tabs = listOf("Tracks", "Style", "Sync"),
                selectedIndex = subPanelTab,
                onSelect = { subPanelTab = it },
            )
            when (subPanelTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().imePadding(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(subtitleTracks, key = { it.id }) { tr ->
                            TrackRow(tr.label, tr.subLabel, tr.isSelected, tokens.accent) {
                                viewModel.selectSubtitle(tr)
                                gestureHud = "Subtitle: ${tr.label}"
                                activeSheet = PlayerSheet.NONE
                                interactionTick++
                            }
                        }
                        item {
                            Spacer(Modifier.height(14.dp))
                            PanelHairlineDivider()
                            Spacer(Modifier.height(14.dp))
                            PanelSectionLabel("External Subtitle", trailing = ".srt / .vtt")
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                MythosInputField(
                                    value = extSubUrl,
                                    onValueChange = { extSubUrl = it },
                                    placeholder = "https://.../sub.srt",
                                    modifier = Modifier.weight(1f),
                                )
                                val canAdd = CatalogOrganizer.isHttpUrl(extSubUrl)
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (canAdd) Color.White else Color.White.copy(alpha = 0.08f))
                                        .clickable(enabled = canAdd) {
                                            viewModel.addExternalSubtitle(extSubUrl, "Custom URL")
                                            extSubUrl = ""
                                            gestureHud = "External subtitle loaded"
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Add",
                                        tint = if (canAdd) Color(0xFF0A0B0E) else Color.White.copy(alpha = 0.35f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
                1 -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Compact live preview card (reflects font, color, opacity, background, edge & shadow!)
                        val previewFam = when (subFontFamily) {
                            SubtitleFontFamily.SANS_SERIF -> FontFamily.SansSerif
                            SubtitleFontFamily.SERIF -> FontFamily.Serif
                            SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
                            SubtitleFontFamily.DEFAULT -> FontFamily.Default
                        }
                        val previewShadow = if (prefs.extended.subtitleOutlineEnabled && (subEdgeStyle == SubtitleEdgeStyle.DROP_SHADOW || subEdgeStyle == SubtitleEdgeStyle.OUTLINE)) {
                            val sAlpha = prefs.subtitles.shadowStrength.coerceIn(0f, 1f)
                            val bRad = prefs.subtitles.outlineBlurRadius.coerceIn(0f, 8f)
                            Shadow(
                                color = Color(prefs.extended.subtitleOutlineColorArgb).copy(alpha = sAlpha),
                                offset = Offset(1.5f, 1.5f),
                                blurRadius = if (subEdgeStyle == SubtitleEdgeStyle.DROP_SHADOW) (2f + sAlpha * 6f + bRad * 1.5f) else (2f + bRad * 1.2f),
                            )
                        } else null
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .padding(horizontal = 14.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Sample subtitle preview",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = previewFam,
                                    fontSize = subFontSp.coerceIn(12f, 26f).sp,
                                    shadow = previewShadow,
                                ),
                                color = Color(subTextColorArgb).copy(alpha = subTextOpacity),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = subBgAlpha))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        PanelSectionLabel("Font")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SubtitleFontFamily.entries.forEach { fam ->
                                NuvioPanelButton(
                                    label = fam.label,
                                    highlighted = subFontFamily == fam,
                                    accent = tokens.accent,
                                    onClick = {
                                        subFontFamily = fam
                                        viewModel.saveSubtitleStyle(prefs.subtitles.copy(fontFamily = fam))
                                    },
                                )
                            }
                        }
                        PanelHairlineDivider()
                        PanelSectionLabel("Color")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SubtitleTextColor.entries.filter { it != SubtitleTextColor.BLACK }.forEach { tc ->
                                val selected = subTextColorArgb == tc.argb
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(tc.argb))
                                        .border(
                                            width = if (selected) 2.dp else 0.75.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.22f),
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            subTextColorArgb = tc.argb
                                            viewModel.saveSubtitleStyle(prefs.subtitles.copy(textColorArgb = tc.argb))
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = tc.label,
                                            tint = Color(0xFF0A0B0E),
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                            }
                        }
                        PanelHairlineDivider()
                        PanelSectionLabel("Edge")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SubtitleEdgeStyle.entries.forEach { edge ->
                                NuvioPanelButton(
                                    label = edge.label.substringBefore(" "),
                                    highlighted = subEdgeStyle == edge,
                                    accent = tokens.accent,
                                    onClick = {
                                        subEdgeStyle = edge
                                        viewModel.saveSubtitleStyle(prefs.subtitles.copy(edgeStyle = edge))
                                    },
                                )
                            }
                        }
                        PanelHairlineDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PanelSectionLabel("Size", trailing = "${subFontSp.roundToInt()} sp")
                            Slider(
                                value = subFontSp,
                                onValueChange = { subFontSp = it },
                                onValueChangeFinished = { viewModel.saveSubtitleStyle(prefs.subtitles.copy(fontSizeSp = subFontSp)) },
                                valueRange = 12f..60f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                            )
                            PanelSectionLabel("Text Opacity", trailing = "${(subTextOpacity * 100).roundToInt()}%")
                            Slider(
                                value = subTextOpacity,
                                onValueChange = { subTextOpacity = it },
                                onValueChangeFinished = { viewModel.saveSubtitleStyle(prefs.subtitles.copy(textOpacity = subTextOpacity)) },
                                valueRange = 0.2f..1f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                            )
                            PanelSectionLabel("Background", trailing = "${(subBgAlpha * 100).roundToInt()}%")
                            Slider(
                                value = subBgAlpha,
                                onValueChange = { subBgAlpha = it },
                                onValueChangeFinished = { viewModel.saveSubtitleStyle(prefs.subtitles.copy(backgroundOpacity = subBgAlpha)) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                            )
                            PanelSectionLabel("Bottom Offset", trailing = "${(subBottomFrac * 100).roundToInt()}%")
                            Slider(
                                value = subBottomFrac,
                                onValueChange = { subBottomFrac = it },
                                onValueChangeFinished = { viewModel.saveSubtitleStyle(prefs.subtitles.copy(bottomPaddingFraction = subBottomFrac)) },
                                valueRange = 0.02f..0.30f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PanelGroupCard {
                            PanelSectionLabel("Offset", trailing = "${if (subDelayMs > 0) "+" else ""}${subDelayMs} ms")
                            Text(
                                "Tap Heard when dialogue starts, then Saw when text appears (external SRT/VTT only).",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                                color = Color.White.copy(alpha = 0.50f),
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NuvioPanelButton(
                                label = "Heard",
                                highlighted = true,
                                accent = tokens.accent,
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
                                modifier = Modifier.weight(1f),
                            )
                            NuvioPanelButton(
                                label = "Saw",
                                highlighted = false,
                                accent = tokens.accent,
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
                                modifier = Modifier.weight(1f),
                            )
                        }
                        }
                        PanelGroupCard {
                            PanelSectionLabel("Fine Tune")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NuvioPanelButton(
                                    label = "-100ms",
                                    highlighted = false,
                                    accent = tokens.accent,
                                    onClick = {
                                        subDelayMs -= 100L
                                        viewModel.applySubtitleOffset(subDelayMs) { n ->
                                            val sign = if (subDelayMs > 0) "+" else ""
                                            gestureHud = if (n > 0) "Sync $sign${subDelayMs}ms" else "Offset $sign${subDelayMs}ms (no ext sub)"
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                NuvioPanelButton(
                                    label = "+100ms",
                                    highlighted = false,
                                    accent = tokens.accent,
                                    onClick = {
                                        subDelayMs += 100L
                                        viewModel.applySubtitleOffset(subDelayMs) { n ->
                                            val sign = if (subDelayMs > 0) "+" else ""
                                            gestureHud = if (n > 0) "Sync $sign${subDelayMs}ms" else "Offset $sign${subDelayMs}ms (no ext sub)"
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                NuvioPanelButton(
                                    label = "Reset",
                                    highlighted = false,
                                    accent = tokens.accent,
                                    onClick = {
                                        subDelayMs = 0L
                                        viewModel.controller.syncCalculator.reset()
                                        viewModel.applySubtitleOffset(0L) { gestureHud = "Subtitle sync reset" }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. PLAYBACK & ENGINE SIDE PANEL — Clean 2-tab layout (Engine | Tools), zero duplicates with Audio/Speed!
        NuvioSidePanel(
            visible = activeSheet == PlayerSheet.SPEED_DSP,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        ) {
            NuvioPanelHeader(
                title = "Engine & Tools",
                subtitle = if (viewModel.ffmpegAvailable) {
                    "Active: $decoderBadge · FFmpeg ${viewModel.ffmpegVersion.ifBlank { "Ready" }}"
                } else {
                    "Active: $decoderBadge · System MediaCodec"
                },
                onClose = {
                    activeSheet = PlayerSheet.NONE
                    interactionTick++
                },
            )
            NuvioPanelTabBar(
                tabs = listOf("Engine", "Tools"),
                selectedIndex = enginePanelTab,
                onSelect = { enginePanelTab = it },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (enginePanelTab == 0) {
                    PanelGroupCard {
                        val animeUpscale = animeShadersActive.first
                        val animeSharpen = animeShadersActive.second
                        val prefOn = prefs.extended.animeUpscaleEnabled || prefs.extended.animeLineSharpenEnabled
                        val liveOn = animeUpscale || animeSharpen
                        PanelSectionLabel(
                            text = "Anime GPU Shaders",
                            trailing = when {
                                liveOn -> "GLSL Active"
                                prefOn -> "Auto-Off"
                                else -> "Off"
                            },
                            trailingColor = when {
                                liveOn -> Color(0xFF4ADE80)
                                prefOn -> Color(0xFFF59E0B)
                                else -> Color.White.copy(alpha = 0.48f)
                            },
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NuvioPanelButton(
                                label = "Upscale",
                                highlighted = animeUpscale,
                                accent = tokens.accent,
                                onClick = {
                                    viewModel.setAnimeShaders(
                                        upscale = !animeUpscale,
                                        lineSharpen = animeSharpen,
                                        persist = false,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            NuvioPanelButton(
                                label = "Line Sharpen",
                                highlighted = animeSharpen,
                                accent = tokens.accent,
                                onClick = {
                                    viewModel.setAnimeShaders(
                                        upscale = animeUpscale,
                                        lineSharpen = !animeSharpen,
                                        persist = false,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Player Engine (This Session)", trailing = activeEngine.shortLabel)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InternalPlayerEngine.entries.forEach { eng ->
                                NuvioPanelButton(
                                    label = eng.shortLabel,
                                    highlighted = enginePreference == eng,
                                    accent = tokens.accent,
                                    onClick = {
                                        viewModel.switchInternalPlayerEngine(eng, positionMs, persist = false)
                                        gestureHud = "Engine (this video): ${eng.label}"
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Text(
                            "Changes here apply to this video only. Set defaults in Settings → Player.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.44f),
                        )
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Decoder", trailing = decoderBadge)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DecoderMode.entries.forEach { dm ->
                                NuvioPanelButton(
                                    label = dm.shortLabel,
                                    highlighted = decoderMode == dm,
                                    accent = tokens.accent,
                                    onClick = { viewModel.switchDecoderMode(dm, persist = false) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Buffer Cache", trailing = "${bufferProfile.maxBufferMs / 1000}s")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BufferProfile.entries.forEach { bp ->
                                NuvioPanelButton(
                                    label = bp.shortLabel,
                                    highlighted = bufferProfile == bp,
                                    accent = tokens.accent,
                                    onClick = { viewModel.setBufferProfile(bp, persist = false) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("HTTP Transport", trailing = info.transportEngine)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TransportMode.entries.forEach { tm ->
                                NuvioPanelButton(
                                    label = tm.shortLabel,
                                    highlighted = transportMode == tm,
                                    accent = tokens.accent,
                                    onClick = { viewModel.setTransportMode(tm, persist = false) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Seek Precision", trailing = seekPrecision.label)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SeekPrecision.entries.forEach { sp ->
                                NuvioPanelButton(
                                    label = sp.shortLabel,
                                    highlighted = seekPrecision == sp,
                                    accent = tokens.accent,
                                    onClick = { viewModel.setSeekPrecision(sp, persist = false) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                } else {
                    PanelGroupCard {
                        PanelSectionLabel(
                            text = "Sleep Timer",
                            trailing = when (sleepSelectedMinutes) {
                                0 -> "Off"
                                -1 -> "End of Video"
                                else -> "${sleepSelectedMinutes}m"
                            },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf("Off" to 0, "15m" to 15, "30m" to 30, "45m" to 45, "60m" to 60, "End" to -1).forEach { (lbl, mins) ->
                                NuvioPanelButton(
                                    label = lbl,
                                    highlighted = sleepSelectedMinutes == mins,
                                    accent = tokens.accent,
                                    onClick = {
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
                                    },
                                )
                            }
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("A–B Loop", trailing = StreamPlaybackPolicy.formatAbLoopLabel(abStartMs, abEndMs))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NuvioPanelButton(
                                label = "Set A",
                                highlighted = abStartMs != null,
                                accent = tokens.accent,
                                onClick = {
                                    val now = (if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition).coerceAtLeast(0L)
                                    abStartMs = now
                                    val existingEnd = abEndMs
                                    if (existingEnd != null && existingEnd <= now) abEndMs = null
                                    gestureHud = "Loop A: ${formatTime(now)}"
                                },
                                modifier = Modifier.weight(1f),
                            )
                            NuvioPanelButton(
                                label = "Set B",
                                highlighted = abEndMs != null,
                                accent = tokens.accent,
                                onClick = {
                                    val start = abStartMs ?: 0L
                                    val now = (if (latestIsMpv) viewModel.mpvController.positionMs.value else latestPlayer.currentPosition).coerceAtLeast(0L)
                                    if (now > start + 1_000L) {
                                        abStartMs = start
                                        abEndMs = now
                                        gestureHud = StreamPlaybackPolicy.formatAbLoopLabel(start, now)
                                    } else {
                                        gestureHud = "Move ahead of A first"
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            NuvioPanelButton(
                                label = "Clear",
                                highlighted = false,
                                accent = tokens.accent,
                                onClick = {
                                    abStartMs = null
                                    abEndMs = null
                                    gestureHud = "A–B Loop Cleared"
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    PanelGroupCard {
                        PanelSectionLabel("Aspect Ratio")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Fit" to 0, "Crop" to 1, "Fill" to 2).forEach { (lbl, idx) ->
                                NuvioPanelButton(
                                    label = lbl,
                                    highlighted = resizeModeIdx == idx,
                                    accent = tokens.accent,
                                    onClick = { resizeModeIdx = idx },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        // 5. SOURCES / MIRRORS SWITCHER SIDE PANEL (switches non-destructively between all ranked streams)
        NuvioSidePanel(
            visible = activeSheet == PlayerSheet.SOURCES,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        ) {
            val sources = remember(session?.allSources) { session?.allSources.orEmpty().distinctBy { it.url } }
            NuvioPanelHeader(
                title = "Sources (${sources.size})",
                subtitle = "Switch server or mirror without losing your playback position.",
                onClose = {
                    activeSheet = PlayerSheet.NONE
                    interactionTick++
                },
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(sources, key = { it.url }) { src ->
                    val isCurrent = src.url == streamUrl
                    TrackRow(
                        title = src.addonDisplayName.ifBlank { src.providerName.ifBlank { "Source" } },
                        subtitle = src.rawDescription.ifBlank { src.streamLabel.ifBlank { src.url.take(64) } },
                        selected = isCurrent,
                        accent = tokens.accent,
                        maxSubtitleLines = 6,
                    ) {
                        if (!isCurrent) {
                            lastStartedStreamUrl = src.url
                            autoFallbackAttempts = 0
                            initialLoadCompleted = false
                            viewModel.switchToSource(
                                candidate = src,
                                resumePositionMs = positionMs,
                                preferredAudioLanguage = prefs.preferredAudioLanguage,
                                secondaryAudioLanguage = prefs.secondaryAudioLanguage,
                                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                            )
                            gestureHud = "Switched to ${src.providerName.ifBlank { "source" }}"
                        }
                        activeSheet = PlayerSheet.NONE
                        interactionTick++
                    }
                }
            }
        }

        // 6. TOOLBAR LAYOUT CUSTOMIZER SIDE PANEL (exact NuvioMobile-Enhanced PlayerToolbarSidePanel)
        NuvioToolbarEditorPanel(
            visible = activeSheet == PlayerSheet.TOOLBAR_EDITOR,
            layout = toolbarLayout,
            alignment = prefs.player.toolbarAlignment,
            accent = tokens.accent,
            avoidNotch = prefs.player.avoidNotchAndCorners,
            onLayoutChange = { next -> viewModel.setToolbarLayoutEncoded(next.encode()) },
            onAlignmentChange = { next -> viewModel.setToolbarAlignment(next) },
            onDismiss = {
                activeSheet = PlayerSheet.NONE
                interactionTick++
            },
        )
    }
}

@Composable
private fun TrackRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    maxSubtitleLines: Int = 3,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.025f))
            .border(
                width = 0.6.dp,
                color = if (selected) accent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.055f),
                shape = shape,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 14.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (enabled) Color.White else MythosColors.TextMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = Color.White.copy(alpha = 0.48f),
                    maxLines = maxSubtitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = if (lum > 0.62f) Color(0xFF0A0B0E) else Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayerSessionStartEffect(
    streamUrl: String,
    lastStartedStreamUrl: String,
    isLiveMediaType: Boolean,
    prefs: MythosAppPreferences,
    audioDelayPrefs: android.content.SharedPreferences,
    audioRouteKey: String,
    audioManager: AudioManager?,
    maxSystemVol: Int,
    nightMode: NightModeLevel,
    viewModel: PlayerViewModel,
    onResetPlaybackUi: () -> Unit,
    onStartedStream: (String, Long) -> Unit,
    onVolumeBoostApplied: (Int) -> Unit,
) {
    LaunchedEffect(streamUrl) {
        onResetPlaybackUi()
        if (streamUrl.isNotBlank() && streamUrl != lastStartedStreamUrl) {
            val effectiveDecoderMode = when (prefs.extended.decoderPriority) {
                DecoderPriorityMode.AUTO -> prefs.player.decoderMode
                DecoderPriorityMode.PREFER_DEVICE -> DecoderMode.AUTO
                DecoderPriorityMode.DEVICE_ONLY -> DecoderMode.HARDWARE
                DecoderPriorityMode.PREFER_APP -> DecoderMode.SOFTWARE
            }
            val savedDelay = if (prefs.extended.rememberAudioDelayPerDevice) {
                audioDelayPrefs.getLong("delay_$audioRouteKey", 0L).coerceIn(-2_000L, 2_000L)
            } else 0L
            onStartedStream(streamUrl, savedDelay)
            viewModel.startActiveSession(
                initialSpeed = prefs.defaultPlaybackSpeed,
                preferredAudioLanguage = prefs.preferredAudioLanguage,
                secondaryAudioLanguage = prefs.secondaryAudioLanguage,
                preferredSubtitleLanguage = prefs.subtitles.preferredLanguage,
                decoderMode = effectiveDecoderMode,
                seekPrecision = prefs.player.seekPrecision,
                bufferProfile = prefs.player.bufferProfile,
                transportMode = prefs.player.transportMode,
                skipSilence = prefs.player.skipSilence,
                engineOptions = MythosPlayerController.EngineOptions(
                    tunneledPlayback = prefs.extended.tunneledPlayback,
                    audioPassthrough = prefs.extended.audioPassthrough,
                    dv7ToHevcFallback = prefs.extended.dv7ToHevcFallback,
                    autoSwitchEngineOnError = prefs.extended.autoSwitchEngineOnError,
                    audioDownmixEnabled = prefs.extended.audioDownmixEnabled,
                    audioDownmixChannels = prefs.extended.audioDownmixChannels,
                    audioDownmixMaintainVolume = prefs.extended.audioDownmixMaintainVolume,
                    subtitleStripSdh = prefs.extended.subtitleStripSdh,
                    subtitleSecondaryLanguage = prefs.extended.subtitleSecondaryLanguage,
                    subtitleUseForced = prefs.extended.subtitleUseForced,
                    subtitlePreferredOnly = prefs.extended.subtitlePreferredOnly,
                    vodDiskCacheEnabled = prefs.extended.vodDiskCacheEnabled,
                    vodDiskCacheAutoSize = prefs.extended.vodDiskCacheAutoSize,
                    vodDiskCacheSizeMb = prefs.extended.vodDiskCacheSizeMb,
                    audioDelayMs = savedDelay,
                    animeUpscaleEnabled = prefs.extended.animeUpscaleEnabled,
                    animeLineSharpenEnabled = prefs.extended.animeLineSharpenEnabled,
                ),
                internalPlayerEngine = prefs.player.internalPlayerEngine,
                mpvHardwareDecodeMode = prefs.player.mpvHardwareDecodeMode,
                volumeBoostPercent = prefs.player.volumeBoostPercent,
                subtitleStyle = prefs.subtitles,
            )
            viewModel.setNightMode(nightMode)
            if (prefs.player.volumeBoostPercent > 100) {
                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, maxSystemVol, 0)
                onVolumeBoostApplied(prefs.player.volumeBoostPercent)
                viewModel.setVolumeBoost(prefs.player.volumeBoostPercent)
            }
            if (!isLiveMediaType) {
                viewModel.loadSkipSegments(
                    enabled = prefs.player.skipIntroEnabled,
                    durationMs = 0L,
                    timingOffsetSec = prefs.extended.skipIntroTimingOffsetSec,
                    animeSkipEnabled = prefs.extended.animeSkipEnabled,
                    animeSkipClientId = prefs.extended.animeSkipClientId,
                    introDbApiKey = prefs.extended.introDbApiKey,
                    preferredAnimeSource = prefs.extended.animeIdPreference.name,
                )
            }
        }
    }
}

@Composable
private fun PlayerSkipSegmentsEffect(
    streamUrl: String,
    durationMs: Long,
    prefs: MythosAppPreferences,
    viewModel: PlayerViewModel,
) {
    LaunchedEffect(
        durationMs,
        prefs.player.skipIntroEnabled,
        prefs.extended.skipIntroTimingOffsetSec,
        prefs.extended.animeSkipEnabled,
        prefs.extended.animeSkipClientId,
        prefs.extended.introDbApiKey,
        prefs.extended.animeIdPreference,
        streamUrl,
    ) {
        if (streamUrl.isNotBlank() && prefs.player.skipIntroEnabled && durationMs > 30_000L) {
            viewModel.loadSkipSegments(
                enabled = true,
                durationMs = durationMs,
                timingOffsetSec = prefs.extended.skipIntroTimingOffsetSec,
                animeSkipEnabled = prefs.extended.animeSkipEnabled,
                animeSkipClientId = prefs.extended.animeSkipClientId,
                introDbApiKey = prefs.extended.introDbApiKey,
                preferredAnimeSource = prefs.extended.animeIdPreference.name,
            )
        } else if (streamUrl.isBlank() || !prefs.player.skipIntroEnabled) {
            // Nothing used to clear the intervals: switching the feature off (or leaving the stream)
            // kept offering "Skip Intro" at a position that belonged to the previous video.
            viewModel.loadSkipSegments(enabled = false)
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return buildString(8) {
        if (h > 0) {
            append(h)
            append(':')
        }
        if (m < 10) append('0')
        append(m)
        append(':')
        if (s < 10) append('0')
        append(s)
    }
}
