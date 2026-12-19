package app.mythos.ui.player

import android.app.Activity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.NightModeLevel
import app.mythos.core.preferences.MythosAppPreferences
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Real Media3 ExoPlayer Screen using AndroidView(PlayerView).
 * Actually decodes & plays real HLS/DASH/MP4 video with:
 * - Real hardware video rendering
 * - Real LoudnessEnhancer Volume Boost (>100%)
 * - Real Night Mode compressor (+6/+10/+15 dB)
 * - Real HLS Quality Track Selection
 * - Real Playback Info HUD (codec, resolution, FPS, bitrate, buffer)
 * - Swipe Gestures (Brightness / Volume+Boost / Seek), Skip Intro & PiP
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    title: String,
    streamUrl: String,
    headers: Map<String, String> = emptyMap(),
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val info by viewModel.playbackInfo.collectAsState()
    val qualities by viewModel.availableQualities.collectAsState()

    val exoPlayer = remember { viewModel.controller.getOrCreatePlayer() }

    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }
    var volumePercent by remember { mutableFloatStateOf(100f) }
    var brightnessPercent by remember { mutableFloatStateOf(80f) }
    var nightMode by remember { mutableStateOf(prefs.player.nightMode) }
    var gestureHud by remember { mutableStateOf<String?>(null) }
    var showInfoHud by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }

    LaunchedEffect(streamUrl, headers) {
        viewModel.startStream(streamUrl, headers)
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(1L)
            isPlaying = exoPlayer.isPlaying
            delay(500)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.pause()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(prefs.player.swipeToSeek) {
                detectVerticalDragGestures(onDragEnd = { gestureHud = null }) { change, dragAmount ->
                    if (change.position.x < size.width / 2f) {
                        brightnessPercent = (brightnessPercent - dragAmount * 0.2f).coerceIn(10f, 100f)
                        (context as? Activity)?.window?.attributes =
                            (context as? Activity)?.window?.attributes?.apply {
                                screenBrightness = brightnessPercent / 100f
                            }
                        gestureHud = "Brightness ${brightnessPercent.roundToInt()}%"
                    } else {
                        volumePercent = (volumePercent - dragAmount * 0.35f).coerceIn(0f, 200f)
                        viewModel.setVolumeBoost(volumePercent.roundToInt())
                        gestureHud = "Volume ${volumePercent.roundToInt()}%" + if (volumePercent > 100f) " BOOST" else ""
                    }
                }
            }
            .pointerInput(prefs.player.swipeToSeek) {
                if (prefs.player.swipeToSeek) {
                    detectHorizontalDragGestures(onDragEnd = { gestureHud = null }) { _, dragAmount ->
                        val deltaMs = (dragAmount * 120f).toLong()
                        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, durationMs)
                        exoPlayer.seekTo(target)
                        gestureHud = "Seek ${formatTime(target)}"
                    }
                }
            }
            .clickable { controlsVisible = !controlsVisible },
    ) {
        // Real hardware-accelerated Media3 ExoPlayer surface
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
            modifier = Modifier.fillMaxSize(),
        )

        gestureHud?.let { label ->
            GlassSurface(
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        if (showInfoHud) {
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 20.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Video: ${info.videoCodec} (${info.resolution})", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Text("Audio: ${info.audioCodec} · Night ${nightMode.label}", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                    Text("Bitrate: ${info.bitrateKbps} kbps · Buffer ${"%.1f".format(info.bufferAheadSec)}s", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                }
            }
        }

        if (showQualityMenu && qualities.isNotEmpty()) {
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 70.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    qualities.forEach { q ->
                        Text(
                            text = q.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier
                                .clickable {
                                    viewModel.selectQuality(q)
                                    showQualityMenu = false
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f),
                        ),
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.clickable(onClick = onBack))
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                            if (prefs.player.privateViewing) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(12.dp))
                                    Text("Private", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.HighQuality, contentDescription = "Quality", tint = Color.White, modifier = Modifier.clickable { showQualityMenu = !showQualityMenu })
                        Icon(
                            Icons.Rounded.NightlightRound,
                            contentDescription = "Night Mode",
                            tint = if (nightMode != NightModeLevel.OFF) tokens.accent else Color.White,
                            modifier = Modifier.clickable {
                                val next = NightModeLevel.entries[(nightMode.ordinal + 1) % NightModeLevel.entries.size]
                                nightMode = next
                                viewModel.setNightMode(next)
                                gestureHud = "Night Mode: ${next.label}"
                            },
                        )
                        Icon(Icons.Rounded.Info, contentDescription = "Info", tint = Color.White, modifier = Modifier.clickable { showInfoHud = !showInfoHud })
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.clickable(onClick = onEnterPip))
                    }
                }

                GlassSurface(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(66.dp)
                        .clickable {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }

                GlassSurface(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 104.dp)
                        .clickable { exoPlayer.seekTo((exoPlayer.currentPosition + 30_000L).coerceAtMost(durationMs)) },
                ) {
                    Text(
                        text = "Skip Intro  →",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                ) {
                    Slider(
                        value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { exoPlayer.seekTo((it * durationMs).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(positionMs), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
