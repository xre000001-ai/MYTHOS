package app.mythos.ui.player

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.surface.GlassSurface
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.preferences.MythosAppPreferences
import kotlin.math.roundToInt

/**
 * MYTHOS Cinema Player UI Surface.
 * Pairs with MythosPlayerController (Media3 ExoPlayer + AudioDspEngine + SubtitleSyncCalculator).
 * Includes gesture seek/volume-boost/brightness readouts, Skip Intro pill, PiP trigger,
 * plain-controls option, and Private Viewing indicator.
 */
@Composable
fun PlayerScreen(
    title: String,
    prefs: MythosAppPreferences,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    var controlsVisible by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionFraction by remember { mutableFloatStateOf(0.28f) }
    var volumePercent by remember { mutableFloatStateOf(100f) }
    var brightnessPercent by remember { mutableFloatStateOf(78f) }
    var gestureHud by remember { mutableStateOf<String?>(null) }
    var showInfoHud by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(prefs.player.swipeToSeek) {
                detectVerticalDragGestures(
                    onDragEnd = { gestureHud = null },
                ) { change, dragAmount ->
                    val isLeft = change.position.x < size.width / 2f
                    if (isLeft) {
                        brightnessPercent = (brightnessPercent - dragAmount * 0.25f).coerceIn(5f, 100f)
                        gestureHud = "Brightness ${brightnessPercent.roundToInt()}%"
                    } else {
                        // Volume Boost up to 200% (LoudnessEnhancer above 100%)
                        volumePercent = (volumePercent - dragAmount * 0.35f).coerceIn(0f, 200f)
                        val boostNote = if (volumePercent > 100f) " · BOOST" else ""
                        gestureHud = "Volume ${volumePercent.roundToInt()}%$boostNote"
                    }
                }
            }
            .pointerInput(prefs.player.swipeToSeek) {
                if (prefs.player.swipeToSeek) {
                    detectHorizontalDragGestures(
                        onDragEnd = { gestureHud = null },
                    ) { _, dragAmount ->
                        positionFraction = (positionFraction + dragAmount / 2400f).coerceIn(0f, 1f)
                        gestureHud = "Seek ${(positionFraction * 100).roundToInt()}%"
                    }
                }
            }
            .clickable { controlsVisible = !controlsVisible },
    ) {
        // Center gesture HUD pill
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

        // Optional Playback Info overlay
        if (showInfoHud) {
            GlassSurface(
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 20.dp),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Codec: HEVC Main10 (HW)", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    Text("Audio: E-AC-3 · Night ${prefs.player.nightMode.label}", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
                    Text("Volume Gain: ${volumePercent.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MythosColors.TextSecondary)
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
                // Top overlay bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = "Exit",
                            tint = Color.White,
                            modifier = Modifier.clickable(onClick = onBack),
                        )
                        Column {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                            if (prefs.player.privateViewing) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(12.dp))
                                    Text("Private Viewing", style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Icon(Icons.Rounded.HighQuality, contentDescription = "Quality", tint = Color.White)
                        Icon(Icons.Rounded.Hearing, contentDescription = "Sync by ear", tint = Color.White)
                        Icon(Icons.Rounded.Info, contentDescription = "Playback info", tint = Color.White, modifier = Modifier.clickable { showInfoHud = !showInfoHud })
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.clickable(onClick = onEnterPip))
                    }
                }

                // Center Play/Pause
                GlassSurface(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(68.dp)
                        .clickable { isPlaying = !isPlaying },
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Toggle playback",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }

                // Skip Intro pill on the right edge (cleanly clears chapter names)
                GlassSurface(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 22.dp, bottom = 104.dp)
                        .clickable { positionFraction = (positionFraction + 0.08f).coerceAtMost(1f) },
                ) {
                    Text(
                        text = "Skip Intro  →",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }

                // Bottom scrub bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                ) {
                    Slider(
                        value = positionFraction,
                        onValueChange = { positionFraction = it },
                        colors = SliderDefaults.colors(
                            thumbColor = tokens.accent,
                            activeTrackColor = tokens.accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                        ),
                    )
                    if (prefs.player.showEndTime) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${(positionFraction * 148).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                            Text("Ends in ${(148 * (1f - positionFraction)).roundToInt()}m", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                        }
                    }
                }
            }
        }
    }
}
