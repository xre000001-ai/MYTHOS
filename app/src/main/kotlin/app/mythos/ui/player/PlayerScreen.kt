package app.mythos.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.NightModeLevel
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class PlayerSheet { NONE, QUALITY, TRACKS, SPEED_DSP }

/**
 * Fullscreen Landscape Pro Media3 ExoPlayer Screen.
 * - Real sensor-landscape + immersive hidden system bars + KEEP_SCREEN_ON
 * - Accurate multi-bitrate Quality selector with active checkmark & codec/bitrate labels
 * - Audio track & Subtitle track selector (embedded + external addon SRT/VTT)
 * - Real AudioManager volume (0–100%) + LoudnessEnhancer Boost (101–200%)
 * - Real DynamicsProcessing Night Mode (+6/+10/+15 dB)
 * - Playback speed (0.5x–2.0x), Aspect Ratio (Fit/Crop/Fill), Screen Lock, Double-tap ±10s
 * - Auto-hiding controls, Buffering spinner, Error card w/ Retry & External Player handoff
 * - Live Info HUD & Room watch-progress persistence
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val tokens = LocalMythosTokens.current

    val session = viewModel.session
    val title = session?.title ?: "Video"
    val streamUrl = session?.streamUrl.orEmpty()

    val info by viewModel.playbackInfo.collectAsState()
    val qualities by viewModel.availableQualities.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    val subtitleTracks by viewModel.subtitleTracks.collectAsState()
    val isBuffering by viewModel.isBuffering.collectAsState()
    val errorMsg by viewModel.errorMessage.collectAsState()
    val endedNaturally by viewModel.endedNaturally.collectAsState()
    val selectedSpeed by viewModel.selectedSpeed.collectAsState()

    val exoPlayer = remember { viewModel.controller.getOrCreatePlayer() }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var volumePercent by remember {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf((current.toFloat() / maxSystemVol * 100f).coerceIn(0f, 100f))
    }
    var brightnessPercent by remember { mutableFloatStateOf(80f) }
    var nightMode by remember { mutableStateOf(prefs.player.nightMode) }
    var resizeModeIdx by remember { mutableIntStateOf(prefs.defaultResizeMode) }
    var isLandscapeLocked by remember { mutableStateOf(true) }
    var gestureHud by remember { mutableStateOf<String?>(null) }
    var showInfoHud by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var subFontSp by remember { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subBgAlpha by remember { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subDelayMs by remember { mutableLongStateOf(0L) }
    var interactionTick by remember { mutableIntStateOf(0) }

    // Immersive fullscreen + keep screen on + sensor landscape
    DisposableEffect(activity, isLandscapeLocked) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (isLandscapeLocked) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val insets = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insets?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            viewModel.saveProgress(
                positionMs = exoPlayer.currentPosition,
                durationMs = exoPlayer.duration,
                thresholdPercent = prefs.player.watchedThresholdPercent,
                ended = endedNaturally,
                privateViewing = prefs.player.privateViewing,
            )
            exoPlayer.pause()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = prevOrientation
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Start real session
    LaunchedEffect(streamUrl) {
        if (streamUrl.isNotBlank()) {
            viewModel.startActiveSession(initialSpeed = prefs.defaultPlaybackSpeed)
            viewModel.setNightMode(nightMode)
            if (prefs.player.volumeBoostPercent > 100) {
                volumePercent = prefs.player.volumeBoostPercent.toFloat()
                viewModel.setVolumeBoost(prefs.player.volumeBoostPercent)
            }
        }
    }

    // Live position / buffer / telemetry loop + periodic Room save
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(1L)
            bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            viewModel.refreshInfo()
            tick++
            if (tick % 10 == 0 && durationMs > 10_000L) {
                viewModel.saveProgress(positionMs, durationMs, prefs.player.watchedThresholdPercent, endedNaturally, prefs.player.privateViewing)
            }
            delay(500)
        }
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(controlsVisible, isPlaying, interactionTick, activeSheet) {
        if (controlsVisible && isPlaying && activeSheet == PlayerSheet.NONE) {
            delay(4_000)
            controlsVisible = false
        }
    }

    fun applyVolume(newPercent: Float) {
        val clamped = newPercent.coerceIn(0f, 200f)
        volumePercent = clamped
        val sysFrac = (clamped / 100f).coerceIn(0f, 1f)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (sysFrac * maxSystemVol).roundToInt(), 0)
        viewModel.setVolumeBoost(if (clamped > 100f) clamped.roundToInt() else 100)
        gestureHud = "Volume ${clamped.roundToInt()}%" + if (clamped > 100f) " BOOST" else ""
    }

    fun openExternalPlayer() {
        if (streamUrl.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(streamUrl), "video/*")
                putExtra("title", title)
            }
            context.startActivity(Intent.createChooser(intent, "Open in external player"))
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        interactionTick++
                    },
                    onDoubleTap = { offset ->
                        if (isLocked) return@detectTapGestures
                        if (offset.x < size.width / 2f) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            gestureHud = "⏪ -10s"
                        } else {
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs))
                            gestureHud = "⏩ +10s"
                        }
                        interactionTick++
                    },
                )
            }
            .pointerInput(isLocked, prefs.player.swipeToSeek) {
                if (!isLocked) {
                    detectVerticalDragGestures(onDragEnd = { gestureHud = null }) { change, dragAmount ->
                        if (change.position.x < size.width / 2f) {
                            brightnessPercent = (brightnessPercent - dragAmount * 0.2f).coerceIn(5f, 100f)
                            activity?.window?.attributes = activity?.window?.attributes?.apply {
                                screenBrightness = brightnessPercent / 100f
                            }
                            gestureHud = "Brightness ${brightnessPercent.roundToInt()}%"
                        } else {
                            applyVolume(volumePercent - dragAmount * 0.35f)
                        }
                    }
                }
            }
            .pointerInput(isLocked, prefs.player.swipeToSeek) {
                if (!isLocked && prefs.player.swipeToSeek) {
                    detectHorizontalDragGestures(onDragEnd = { gestureHud = null }) { _, dragAmount ->
                        val target = (exoPlayer.currentPosition + (dragAmount * 140f).toLong()).coerceIn(0L, durationMs)
                        exoPlayer.seekTo(target)
                        gestureHud = "Seek ${formatTime(target)}"
                        interactionTick++
                    }
                }
            },
    ) {
        // Real hardware-accelerated Media3 ExoPlayer surface + live styled subtitles
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { pv ->
                pv.resizeMode = resizeMode
                pv.subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, subFontSp)
                    setBottomPaddingFraction(prefs.subtitles.bottomPaddingFraction)
                    val bgAlpha = (subBgAlpha * 255).roundToInt().coerceIn(0, 255)
                    val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
                    setStyle(
                        CaptionStyleCompat(
                            AndroidColor.WHITE,
                            bgColor,
                            AndroidColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                            AndroidColor.BLACK,
                            null,
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Buffering spinner
        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(
                color = tokens.accent,
                modifier = Modifier.align(Alignment.Center).size(48.dp),
            )
        }

        // Real playback error card with Retry & External Player
        errorMsg?.let { err ->
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Playback Error", style = MaterialTheme.typography.headlineSmall, color = Color(0xFFFF6B6B))
                    Text(err, style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { viewModel.retry() },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry")
                        }
                        Button(
                            onClick = { openExternalPlayer() },
                            colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist, contentColor = Color.White),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("External")
                        }
                    }
                }
            }
        }

        // Auto-clear gesture HUD
        LaunchedEffect(gestureHud) {
            if (gestureHud != null) {
                delay(1_100)
                gestureHud = null
            }
        }

        gestureHud?.let { label ->
            GlassSurface(shape = RoundedCornerShape(50), modifier = Modifier.align(Alignment.Center)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }

        // Live Info Telemetry HUD
        if (showInfoHud) {
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 22.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Video: ${info.videoCodec} · ${info.resolution} ${if (info.fps > 0) "@ ${"%.1f".format(info.fps)}fps" else ""}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    Text("Audio: ${info.audioCodec} · Night ${nightMode.label} · Vol ${volumePercent.roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Bitrate: ${info.bitrateKbps} kbps · Dropped: ${info.droppedFrames}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                    Text("Buffer: ${"%.1f".format(info.bufferAheadSec)}s · Speed: ${selectedSpeed}× · Resize: $resizeLabel", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                }
            }
        }

        // Locked Screen Minimal Unlock Button
        if (isLocked && controlsVisible) {
            GlassSurface(
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
                    .size(52.dp)
                    .clickable { isLocked = false },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = tokens.accent)
                }
            }
        }

        // Full Controls Overlay
        AnimatedVisibility(visible = controlsVisible && !isLocked, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.78f),
                            0.32f to Color.Transparent,
                            0.68f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            ) {
                // TOP BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(26.dp).clickable(onClick = onBack))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${qualities.firstOrNull { it.isSelected }?.label ?: "Auto"} · ${selectedSpeed}× · $resizeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextSecondary,
                                )
                                if (prefs.player.privateViewing) {
                                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        TopIcon(Icons.Rounded.LockOpen, "Lock") { isLocked = true }
                        TopIcon(Icons.Rounded.ScreenRotation, "Rotate") { isLandscapeLocked = !isLandscapeLocked }
                        TopIcon(Icons.Rounded.Info, "Info", if (showInfoHud) tokens.accent else Color.White) { showInfoHud = !showInfoHud }
                        TopIcon(Icons.Rounded.OpenInNew, "External") { openExternalPlayer() }
                        TopIcon(Icons.Rounded.PictureInPictureAlt, "PiP") { onEnterPip() }
                    }
                }

                // CENTER TRANSPORT: -10s / Play-Pause / +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .size(54.dp)
                            .clickable {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                interactionTick++
                            },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }

                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .size(72.dp)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                interactionTick++
                            },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }

                    GlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .size(54.dp)
                            .clickable {
                                exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs))
                                interactionTick++
                            },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                }

                // SKIP INTRO PILL
                if (prefs.player.showSkipButtons) {
                    GlassSurface(
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 22.dp, bottom = 108.dp)
                            .clickable {
                                exoPlayer.seekTo((exoPlayer.currentPosition + prefs.player.skipIntroOffsetSec * 1_000L).coerceAtMost(durationMs))
                                interactionTick++
                            },
                    ) {
                        Text("Skip +${prefs.player.skipIntroOffsetSec}s →", style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }

                // BOTTOM SCRUBBER + PRO ACTION BAR
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(formatTime(positionMs), style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Slider(
                            value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = {
                                exoPlayer.seekTo((it * durationMs).toLong())
                                interactionTick++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BottomPill(Icons.Rounded.HighQuality, qualities.firstOrNull { it.isSelected }?.label?.substringBefore(" ") ?: "Quality") {
                            activeSheet = PlayerSheet.QUALITY
                        }
                        BottomPill(Icons.Rounded.Subtitles, "Audio & Subs") {
                            activeSheet = PlayerSheet.TRACKS
                        }
                        BottomPill(Icons.Rounded.Speed, "${selectedSpeed}× · DSP") {
                            activeSheet = PlayerSheet.SPEED_DSP
                        }
                        BottomPill(Icons.Rounded.AspectRatio, resizeLabel) {
                            resizeModeIdx = (resizeModeIdx + 1) % 3
                            gestureHud = "Aspect: $resizeLabel"
                            interactionTick++
                        }
                        BottomPill(
                            Icons.Rounded.NightlightRound,
                            if (nightMode == NightModeLevel.OFF) "Night" else nightMode.label.substringBefore(" "),
                            if (nightMode != NightModeLevel.OFF) tokens.accent else Color.White,
                        ) {
                            val next = NightModeLevel.entries[(nightMode.ordinal + 1) % NightModeLevel.entries.size]
                            nightMode = next
                            viewModel.setNightMode(next)
                            gestureHud = "Night Mode: ${next.label}"
                        }
                    }
                }
            }
        }

        // === BOTTOM SHEET: QUALITY PICKER ===
        if (activeSheet == PlayerSheet.QUALITY) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text("Video Quality", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (qualities.size <= 1) "Single-quality stream detected (no alternate HLS/DASH bitrates)." else "Select exact stream rendition or keep Auto adaptive.",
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
                                Text(
                                    q.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (q.isSupported || q.isAuto) Color.White else MythosColors.TextMuted,
                                )
                                if (q.subLabel.isNotBlank()) {
                                    Text(q.subLabel, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                                }
                            }
                            if (q.isSelected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = tokens.accent)
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }

        // === BOTTOM SHEET: AUDIO & SUBTITLES ===
        if (activeSheet == PlayerSheet.TRACKS) {
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = null, tint = tokens.accent)
                            Text("Audio Tracks (${audioTracks.size})", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (audioTracks.isEmpty()) {
                        item { Text("Default audio track only.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted) }
                    } else {
                        items(audioTracks, key = { it.id }) { tr ->
                            TrackRow(tr.label, tr.subLabel, tr.isSelected, tokens.accent) {
                                viewModel.selectAudio(tr)
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = tokens.accent)
                            Text("Subtitles (${(subtitleTracks.size - 1).coerceAtLeast(0)})", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    items(subtitleTracks, key = { it.id }) { tr ->
                        TrackRow(tr.label, tr.subLabel, tr.isSelected, tokens.accent) {
                            viewModel.selectSubtitle(tr)
                        }
                    }

                    item {
                        Spacer(Modifier.height(10.dp))
                        Text("Subtitle Size: ${subFontSp.roundToInt()} sp", style = MaterialTheme.typography.labelMedium)
                        Slider(value = subFontSp, onValueChange = { subFontSp = it }, valueRange = 12f..36f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                        Text("Subtitle Background Opacity: ${(subBgAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                        Slider(value = subBgAlpha, onValueChange = { subBgAlpha = it }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                        Text("Sync-by-Ear Delay: ${subDelayMs} ms", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val delta = viewModel.controller.syncCalculator.markHeard(System.currentTimeMillis())
                                    if (delta != null) subDelayMs += delta
                                    gestureHud = if (delta != null) "Synced ${subDelayMs}ms" else "Tap 'Saw' when subtitle appears"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                            ) { Text("Heard") }
                            Button(
                                onClick = {
                                    val delta = viewModel.controller.syncCalculator.markSaw(System.currentTimeMillis())
                                    if (delta != null) subDelayMs += delta
                                    gestureHud = if (delta != null) "Synced ${subDelayMs}ms" else "Tap 'Heard' when voice speaks"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist),
                            ) { Text("Saw") }
                            Button(onClick = { subDelayMs = 0L; viewModel.controller.syncCalculator.reset() }, colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist)) { Text("Reset") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { subDelayMs -= 100L }, colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist)) { Text("-100ms") }
                            Button(onClick = { subDelayMs += 100L }, colors = ButtonDefaults.buttonColors(containerColor = MythosColors.Mist)) { Text("+100ms") }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }

        // === BOTTOM SHEET: SPEED, DSP & BOOST ===
        if (activeSheet == PlayerSheet.SPEED_DSP) {
            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
            ModalBottomSheet(
                onDismissRequest = { activeSheet = PlayerSheet.NONE },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MythosColors.Abyss,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = tokens.accent)
                        Text("Speed, Audio DSP & Volume Boost", style = MaterialTheme.typography.headlineSmall)
                    }

                    Text("Playback Speed", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        speeds.forEach { sp ->
                            val sel = selectedSpeed == sp
                            Text(
                                text = "${sp}×",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable { viewModel.setSpeed(sp) }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }

                    Text("Volume & Boost: ${volumePercent.roundToInt()}% (above 100% uses LoudnessEnhancer)", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = volumePercent,
                        onValueChange = { applyVolume(it) },
                        valueRange = 0f..200f,
                        colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                    )

                    Text("Night Mode Dialogue Lift (DynamicsProcessing)", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NightModeLevel.entries.forEach { lvl ->
                            val sel = nightMode == lvl
                            Text(
                                text = lvl.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel) Color.White else MythosColors.Mist)
                                    .clickable {
                                        nightMode = lvl
                                        viewModel.setNightMode(lvl)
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
private fun TopIcon(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp).clickable(onClick = onClick))
}

@Composable
private fun BottomPill(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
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
