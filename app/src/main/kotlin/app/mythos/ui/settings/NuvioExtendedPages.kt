package app.mythos.ui.settings

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import app.mythos.BuildConfig
import app.mythos.MythosCrashLog
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.mythosCardDepth
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CardDepthCoverage
import app.mythos.core.model.CardDepthEdge
import app.mythos.core.model.CardDepthSheen
import app.mythos.core.model.CollectionTileShape
import app.mythos.core.model.GlobalPosterShapeMode
import app.mythos.core.model.DecoderPriorityMode
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.UpdateChannelOption
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ALERTS_CHANNEL_ID = "mythos_alerts"
private const val TEST_NOTIFICATION_ID = 9401
private const val RELEASES_URL = "https://github.com/xre000001-ai/MYTHOS/releases"

internal fun sendMythosTestNotification(context: Context): String {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return "Notification service unavailable."
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            ALERTS_CHANNEL_ID,
            "Episode & System Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Local episode release alerts and test notifications from MYTHOS."
        }
        nm.createNotificationChannel(channel)
    }
    return runCatching {
        val notification = NotificationCompat.Builder(context, ALERTS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MYTHOS Alert Test")
            .setContentText("Notifications are working on MYTHOS v${BuildConfig.VERSION_NAME}.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        nm.notify(TEST_NOTIFICATION_ID, notification)
        "Test notification sent."
    }.getOrElse { err ->
        "Could not post notification: ${err.message ?: "unknown error"}"
    }
}

@Composable
internal fun NuvioPosterCustomizationContent(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    legacyLandscapeGrid: Boolean = false,
    onLandscapeFlagChanged: ((Boolean) -> Unit)? = null,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    var posterUrlDraft by remember(ext.customPosterSourceUrl) { mutableStateOf(ext.customPosterSourceUrl) }
    var radiusDraft by remember(ext.posterCornerRadiusDp) { mutableFloatStateOf(ext.posterCornerRadiusDp.toFloat()) }
    var widthDraft by remember(ext.posterWidthDp) { mutableFloatStateOf(ext.posterWidthDp.toFloat()) }
    val activeGlobalShape = ext.effectiveGlobalPosterShape(legacyLandscapeGrid = legacyLandscapeGrid)
    val activeShape = when (activeGlobalShape) {
        GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
        GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
        GlobalPosterShapeMode.POSTER, GlobalPosterShapeMode.AUTO -> CollectionTileShape.POSTER
    }
    val previewAspect = when (activeShape) {
        CollectionTileShape.WIDE -> 16f / 9f
        CollectionTileShape.SQUARE -> 1f
        CollectionTileShape.POSTER -> 2f / 3f
    }
    val previewWidthDp = when (activeShape) {
        CollectionTileShape.WIDE -> (widthDraft * 1.45f).coerceIn(160f, 250f).dp
        CollectionTileShape.SQUARE -> (widthDraft * 1.05f).coerceIn(110f, 175f).dp
        CollectionTileShape.POSTER -> widthDraft.coerceIn(96f, 168f).dp
    }
    val previewShape = RoundedCornerShape(radiusDraft.roundToInt().coerceIn(0, 28).dp)

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Live Preview", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier.width(previewWidthDp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(previewAspect)
                                .clip(previewShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accent.copy(alpha = 0.65f),
                                            Color(0xFF1C1D2A),
                                            Color(0xFF0A0B12),
                                        ),
                                    ),
                                )
                                .mythosCardDepth(
                                    shape = previewShape,
                                    enabled = ext.cardDepthEnabled,
                                    edge = ext.cardDepthEdge,
                                    sheen = ext.cardDepthSheen,
                                    coverage = ext.cardDepthCoverage,
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                                        ),
                                    ),
                            )
                            Text(
                                text = activeShape.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                            )
                        }
                        if (!ext.posterHideLabels) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "MYTHOS Preview",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Text("${radiusDraft.roundToInt()} dp radius", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text("Shape: ${if (activeGlobalShape == GlobalPosterShapeMode.AUTO) "Auto (Addon · previewing Poster 2:3)" else activeGlobalShape.label}", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        Text("Width: ${widthDraft.roundToInt()} dp", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextSecondary)
                        Text(
                            if (ext.cardDepthEnabled) "Depth: ${ext.cardDepthEdge.label} · ${ext.cardDepthSheen.label} · ${ext.cardDepthCoverage.label}"
                            else "Depth: Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }
            }
        }

        NuvioSettingsSection(title = "Poster Card Style", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 10.dp)) {
                    NuvioChipGroup(
                        title = "Poster Shape",
                        options = GlobalPosterShapeMode.entries,
                        selected = activeGlobalShape,
                        labelOf = { it.label },
                        accent = accent,
                        showDivider = true,
                    ) { mode ->
                        onLandscapeFlagChanged?.invoke(mode == GlobalPosterShapeMode.WIDE)
                        onUpdate {
                            it.copy(
                                globalPosterShapeMode = mode,
                                posterShapeMode = when (mode) {
                                    GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
                                    GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
                                    GlobalPosterShapeMode.POSTER, GlobalPosterShapeMode.AUTO -> CollectionTileShape.POSTER
                                },
                                posterLandscapeEnabled = mode == GlobalPosterShapeMode.WIDE,
                            )
                        }
                    }
                    Text(
                        text = "Auto (Addon) honors each addon catalog's declared portrait/square/landscape shape. Selecting Poster 2:3, Square 1:1, or Landscape 16:9 explicitly overrides cards across Home, Search, Library, Details & Collection titles.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Corner Radius", style = MaterialTheme.typography.titleMedium)
                        Text("${radiusDraft.roundToInt()} dp", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    Slider(
                        value = radiusDraft,
                        onValueChange = { radiusDraft = it },
                        onValueChangeFinished = {
                            val rounded = radiusDraft.roundToInt().coerceIn(0, 28)
                            radiusDraft = rounded.toFloat()
                            onUpdate { it.copy(posterCornerRadiusDp = rounded) }
                        },
                        valueRange = 0f..28f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                    )
                    NuvioChipGroup(
                        title = "Radius Presets",
                        options = listOf(0, 6, 10, 12, 16, 22, 28),
                        selected = radiusDraft.roundToInt(),
                        labelOf = { "${it}dp" },
                        accent = accent,
                        showDivider = true,
                    ) { r ->
                        radiusDraft = r.toFloat()
                        onUpdate { it.copy(posterCornerRadiusDp = r) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Poster Width", style = MaterialTheme.typography.titleMedium)
                        Text("${widthDraft.roundToInt()} dp", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    Slider(
                        value = widthDraft,
                        onValueChange = { widthDraft = it },
                        onValueChangeFinished = {
                            val rounded = widthDraft.roundToInt().coerceIn(96, 180)
                            widthDraft = rounded.toFloat()
                            onUpdate { it.copy(posterWidthDp = rounded) }
                        },
                        valueRange = 96f..180f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(alpha = 0.14f)),
                    )
                    NuvioChipGroup(
                        title = "Width Presets",
                        options = listOf(108, 126, 148, 168),
                        selected = widthDraft.roundToInt(),
                        labelOf = { "${it}dp" },
                        accent = accent,
                        showDivider = false,
                    ) { w ->
                        widthDraft = w.toFloat()
                        onUpdate { it.copy(posterWidthDp = w) }
                    }
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    "Names under posters",
                    "The show or film name under each card. Off = artwork only. Per-catalog control is in Settings → Catalogs → Names on/off.",
                    !ext.posterHideLabels,
                    accent,
                    isTablet,
                ) { v -> onUpdate { it.copy(posterHideLabels = !v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Always backdrop with logo for landscape", "Overlay title clearlogos on landscape posters.", ext.landscapeBackdropWithLogo, accent, isTablet) { v -> onUpdate { it.copy(landscapeBackdropWithLogo = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Show \"In library\" badge", "Indicate saved titles directly on poster cards.", ext.posterShowInLibraryBadge, accent, isTablet) { v -> onUpdate { it.copy(posterShowInLibraryBadge = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            radiusDraft = 12f
                            widthDraft = 126f
                            onLandscapeFlagChanged?.invoke(false)
                            onUpdate {
                                it.copy(
                                    posterCornerRadiusDp = 12,
                                    posterWidthDp = 126,
                                    globalPosterShapeMode = GlobalPosterShapeMode.AUTO,
                                    posterShapeMode = CollectionTileShape.POSTER,
                                    posterLandscapeEnabled = false,
                                    posterHideLabels = false,
                                    cardDepthEnabled = true,
                                    cardDepthEdge = CardDepthEdge.SUBTLE,
                                    cardDepthSheen = CardDepthSheen.OFF,
                                    cardDepthCoverage = CardDepthCoverage.TOP,
                                )
                            }
                            onNotice("Poster & Depth settings reset to defaults.")
                        },
                    ) {
                        Text("Reset Poster & Depth Defaults", color = MythosColors.TextSecondary)
                    }
                }
            }
        }

        NuvioSettingsSection(title = "Card Depth Effect", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioSwitchRow(
                    title = "Enable depth effect",
                    description = "Subtle rim highlight and sheen across poster & episode cards.",
                    checked = ext.cardDepthEnabled,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(cardDepthEnabled = v) } },
                )
                if (ext.cardDepthEnabled) {
                    NuvioPlainDivider(isTablet = isTablet)
                    Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                        NuvioChipGroup("Edge Strength", CardDepthEdge.entries, ext.cardDepthEdge, { it.label }, accent) { v ->
                            onUpdate { it.copy(cardDepthEdge = v) }
                        }
                        NuvioChipGroup("Sheen", CardDepthSheen.entries, ext.cardDepthSheen, { it.label }, accent) { v ->
                            onUpdate { it.copy(cardDepthSheen = v) }
                        }
                        NuvioChipGroup("Coverage", CardDepthCoverage.entries, ext.cardDepthCoverage, { it.label }, accent, showDivider = false) { v ->
                            onUpdate { it.copy(cardDepthCoverage = v) }
                        }
                    }
                }
            }
        }

        NuvioSettingsSection(title = "Custom Poster Source", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Column(
                    modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "Optional RPDB / custom poster template URL ({id} replaced with IMDb/TMDB ID).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                    MythosInputField(
                        value = posterUrlDraft,
                        onValueChange = { posterUrlDraft = it },
                        placeholder = "https://api.ratingposterdb.com/KEY/imdb/poster-default/{id}.jpg",
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onUpdate { it.copy(customPosterSourceUrl = posterUrlDraft.trim()) }
                                onNotice(if (posterUrlDraft.isBlank()) "Custom poster source cleared." else "Custom poster source saved.")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = if (accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f > 0.55f) Color.Black else Color.White,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) { Text("Save") }
                        if (ext.customPosterSourceUrl.isNotBlank() || posterUrlDraft.isNotBlank()) {
                            TextButton(onClick = {
                                posterUrlDraft = ""
                                onUpdate { it.copy(customPosterSourceUrl = "") }
                                onNotice("Custom poster source cleared.")
                            }) { Text("Clear", color = MythosColors.TextSecondary) }
                        }
                    }
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Apply on Home", null, ext.customPosterOnHome, accent, isTablet) { v -> onUpdate { it.copy(customPosterOnHome = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Apply on Continue Watching", null, ext.customPosterOnCw, accent, isTablet) { v -> onUpdate { it.copy(customPosterOnCw = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Apply on Library", null, ext.customPosterOnLibrary, accent, isTablet) { v -> onUpdate { it.copy(customPosterOnLibrary = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Apply on Search", null, ext.customPosterOnSearch, accent, isTablet) { v -> onUpdate { it.copy(customPosterOnSearch = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Apply on Details Screen", null, ext.customPosterOnDetails, accent, isTablet) { v -> onUpdate { it.copy(customPosterOnDetails = v) } }
            }
        }
    }
}

@Composable
internal fun NuvioVideoSettingsContent(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Decoder", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                    NuvioChipGroup("Decoder Priority", DecoderPriorityMode.entries, ext.decoderPriority, { it.label }, accent, showDivider = false) { v ->
                        onUpdate { it.copy(decoderPriority = v) }
                    }
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    title = "DV7 - HEVC Fallback",
                    description = "Fall back to base HEVC when a device cannot decode Dolby Vision Profile 7.",
                    checked = ext.dv7ToHevcFallback,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(dv7ToHevcFallback = v) } },
                )
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    title = "Tunneled Playback",
                    description = "Route HDR video directly through hardware display tunneling when supported.",
                    checked = ext.tunneledPlayback,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(tunneledPlayback = v) } },
                )
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    title = "Audio Passthrough",
                    description = "Pass encoded AC3/EAC3/DTS bitstreams to external HDMI receivers.",
                    checked = ext.audioPassthrough,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(audioPassthrough = v) } },
                )
            }
        }
        NuvioSettingsSection(title = "Anime GPU Shaders (Real-Time GLSL)", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioSwitchRow(
                    title = "Anime Upscale (CAS)",
                    description = "Edge-directed Contrast Adaptive Sharpening with anti-ringing clamp on GPU (bypasses hardware tunneling while active).",
                    checked = ext.animeUpscaleEnabled,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(animeUpscaleEnabled = v) } },
                )
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    title = "Anime Line Sharpener",
                    description = "Sobel dark-line contour thinning & outline boost for blurry 720p/1080p anime.",
                    checked = ext.animeLineSharpenEnabled,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(animeLineSharpenEnabled = v) } },
                )
            }
        }
    }
}

@Composable
internal fun NuvioNotificationsContent(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onNotice(sendMythosTestNotification(context))
        } else {
            onNotice("Notification permission denied. Enable it in Android App Settings.")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Alerts", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioSwitchRow(
                    title = "Episode release alerts",
                    description = "Save preference to receive local alerts when new episodes air.",
                    checked = ext.episodeReleaseAlertsEnabled,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(episodeReleaseAlertsEnabled = v) } },
                )
            }
        }
        NuvioSettingsSection(title = "Test", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = "Send Test Notification",
                    description = if (ext.episodeReleaseAlertsEnabled) "Post a local test notification now." else "Notifications are currently disabled above — tap to test anyway.",
                    icon = Icons.Rounded.Notifications,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onNotice(sendMythosTestNotification(context))
                            else permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onNotice(sendMythosTestNotification(context))
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun NuvioBackupSection(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onExportJson: suspend () -> String,
    onImportJson: suspend (String) -> Result<Int>,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var showPasteBackup by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = runCatching {
                    val json = onExportJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Cannot open output stream")
                    }
                }
                onNotice(if (res.isSuccess) "Settings backup exported." else "Export failed: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        }
                    }.getOrNull()
                }
                if (content.isNullOrBlank()) {
                    onNotice("Could not read selected backup file.")
                } else {
                    pendingImportJson = content
                }
            }
        }
    }

    if (showPasteBackup) {
        var jsonDraft by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPasteBackup = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Paste Settings Backup (JSON)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isBlank()) errMsg = "Clipboard is empty."
                        else { jsonDraft = clip; errMsg = null }
                    }) {
                        Text("Paste from Clipboard", color = accent)
                    }
                    MythosInputField(
                        value = jsonDraft,
                        onValueChange = { jsonDraft = it; errMsg = null },
                        placeholder = "{ \"schemaVersion\": 1, ... }",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp).verticalScroll(rememberScrollState()),
                    )
                    if (!errMsg.isNullOrBlank()) {
                        Text(errMsg.orEmpty(), style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = jsonDraft.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val res = onImportJson(jsonDraft.trim())
                            if (res.isSuccess) {
                                showPasteBackup = false
                                onNotice("Settings backup imported successfully.")
                            } else {
                                errMsg = res.exceptionOrNull()?.message ?: "Invalid backup JSON."
                            }
                        }
                    },
                ) { Text("Import", color = accent) }
            },
            dismissButton = { TextButton(onClick = { showPasteBackup = false }) { Text("Cancel") } },
        )
    }

    val confirmJson = pendingImportJson
    if (confirmJson != null) {
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            containerColor = MythosColors.Abyss,
            title = { Text("Import Settings Backup?") },
            text = {
                Text(
                    "This restores preferences from the selected JSON file. If the backup includes credentials, local API keys will also be updated.",
                    color = MythosColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val json = confirmJson
                    pendingImportJson = null
                    scope.launch {
                        val result = onImportJson(json)
                        onNotice(
                            if (result.isSuccess) "Settings backup imported successfully."
                            else "Invalid backup file: ${result.exceptionOrNull()?.message ?: "parse error"}",
                        )
                    }
                }) { Text("Import", color = accent) }
            },
            dismissButton = { TextButton(onClick = { pendingImportJson = null }) { Text("Cancel") } },
        )
    }

    NuvioSettingsSection(title = "Backup & Restore", isTablet = isTablet) {
        NuvioSettingsCard(surfaceColor = surfaceColor) {
            NuvioSwitchRow(
                title = "Include sensitive keys",
                description = "Include TMDB, Trakt, WebDAV, Jellyfin, MDBList & OMDb keys in exports.",
                checked = ext.backupIncludeSensitive,
                accent = accent,
                isTablet = isTablet,
                onCheckedChange = { v -> onUpdate { it.copy(backupIncludeSensitive = v) } },
            )
            NuvioPlainDivider(isTablet = isTablet)
            NuvioNavigationRow(
                title = "Export Settings (JSON)",
                description = "Save a portable backup file to device storage.",
                icon = Icons.Rounded.Upload,
                accent = accent,
                isTablet = isTablet,
                onClick = { exportLauncher.launch("mythos-settings-v${BuildConfig.VERSION_NAME}.json") },
            )
            NuvioGroupDivider(isTablet = isTablet)
            NuvioNavigationRow(
                title = "Paste Settings (JSON)",
                description = "Paste an exported MYTHOS settings backup directly from clipboard.",
                icon = Icons.Rounded.ContentPaste,
                accent = accent,
                isTablet = isTablet,
                onClick = { showPasteBackup = true },
            )
            NuvioGroupDivider(isTablet = isTablet)
            NuvioNavigationRow(
                title = "Import Settings (File)",
                description = "Restore settings from a JSON backup file on storage.",
                icon = Icons.Rounded.Download,
                accent = accent,
                isTablet = isTablet,
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            )
        }
    }
}

@Composable
internal fun NuvioDebugLogsContent(
    crashLogText: String?,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onCleared: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val hasCrash = !crashLogText.isNullOrBlank()

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Debugging", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = "Copy Logs to Clipboard",
                    description = if (hasCrash) "Copy captured crash report (${crashLogText?.length ?: 0} chars)." else "No crash report captured yet.",
                    icon = Icons.Rounded.ContentCopy,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = hasCrash,
                    onClick = {
                        clipboard.setText(AnnotatedString(crashLogText.orEmpty()))
                        onNotice("Crash log copied to clipboard.")
                    },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Clear Logs",
                    description = if (hasCrash) "Delete stored local crash report." else "Nothing to clear.",
                    icon = Icons.Rounded.DeleteSweep,
                    accent = Color(0xFFFF6B6B),
                    isTablet = isTablet,
                    enabled = hasCrash,
                    onClick = {
                        MythosCrashLog.clearPendingCrash(context)
                        onCleared()
                        onNotice("Logs cleared.")
                    },
                )
            }
        }
        NuvioSettingsSection(title = "Last Captured Report", isTablet = isTablet, badge = if (hasCrash) "Scroll inside" else null) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                if (!hasCrash) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(20.dp))
                        Text("No logs captured yet.", style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted)
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = crashLogText.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                            ),
                            color = MythosColors.TextSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NuvioAboutContent(
    ext: NuvioExtendedSettings,
    accent: Color,
    surfaceColor: Color,
    isTablet: Boolean,
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showChangelog by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatusBadge by remember { mutableStateOf<String?>(null) }
    var updateSummary by remember { mutableStateOf<String?>(null) }
    var latestReleaseUrl by remember { mutableStateOf<String?>(null) }

    if (showChangelog) {
        AlertDialog(
            onDismissRequest = { showChangelog = false },
            containerColor = MythosColors.Abyss,
            title = { Text("What's New in v${BuildConfig.VERSION_NAME}") },
            text = {
                Text(
                    buildString {
                        appendLine("• PER-ADDON STREAM AUTO-RETRY (v1.9.7): optional per-addon pre-warm retry (Off by default; no migration) — 'After delay' fires a forced no-cache retry N seconds after the 1st request starts (5s default, 1s–30s stepper), and 'After 1st response' discards attempt #1 and returns ONLY the retry's full result; shown as a RETRY Ns / RETRY 1ST badge on addon cards and configured per addon in the manage sheet, with first-response failures still auto-retrying and session/health tracking recording only the final outcome")
                        appendLine("• DISGUISED HLS (.jpg/.png/.jpeg) & DUAL-PLAYER FIX (v1.9.6): configured FFmpeg 8 / libmpv demuxer-lavf-o with allowed_extensions=ALL, allowed_segment_extensions=ALL, and extension_picky=0 (and preserved them across applyClearKeys) so HLS playlists and fMP4 segments served with image extensions play natively in MPV as well as ExoPlayer; guarded tls-ca-file when cacert.pem is missing/empty; fixed cold-start TOCTOU race between MythosMpvSurfaceView.setMedia() and onSurfaceAttachedAsync() under mpvLock; fixed 16 KiB data-loss bug in PngTsChunkStream step-5 passthrough (missing setPushback); rewrote lying Content-Type: image/* headers on clean #EXTM3U playlists and fMP4 segments to application/vnd.apple.mpegurl and video/mp4 without stripping Content-Length; hardened release keystore decoding and added signing cert SHA-256 summary in CI")
                        appendLine("• SESSION-ONLY IN-PLAYER CONTROLS (v1.9.5): changing Engine, Decoder, Buffer Cache, HTTP Transport, Seek Precision, Dialogue Lift (Night Mode), Skip Silence, or Anime GPU Shaders inside the player panel now applies ONLY to the current playback session instead of silently overwriting your global defaults (configure persistent defaults in Settings → Player)")
                        appendLine("• PLAYER & LIBMPV STABILITY FIX (v1.9.5): fixed MythosBaseMpvView.attachSurfaceSafely() silently dropping loadfile when the Surface was already attached (root cause of \"MPV stayed idle\" / black-screen startup timeouts); eliminated surfaceExecutor race in MythosMpvSurfaceView.setMedia(); sanitized MPV HTTP headers (stripping Host/Range/Connection/Content-Length/Accept-Encoding); switched low-RAM devices (<=4.5 GB) from direct mediacodec to mediacodec-copy & vo=gpu (avoiding PowerVR/MediaTek black screens & gpu-next glitches); raised MPV idle-after-load grace to 8s; stopped ExoPlayer from blindly failing over into MPV on HTTP 4xx/5xx, dead hosts, or png2webp errors (and respected explicit ExoPlayer mode); stopped needless AUTO->SOFTWARE rebuild bounces on H.264/HEVC video/runtime errors where FFmpeg audio isn't involved; hid inactive \"Switch HTTP\" button on MPV")
                        appendLine("• LIVE TV METADATA & STREAM FIX (v1.9.5): preserved original Stremio addon type=\"tv\" on MediaItem (rawAddonType + routeMediaType()) across Home, Discover, Collections, Details, and DetailsViewModel.resolveEffectiveType() so live-TV / sports addons receive /meta/tv/... and /stream/tv/... instead of crushed /meta/series/... (which returned null / \"No metadata returned\"); added symmetric series <-> tv fallback for meta & stream targets and treated tv items with defaultVideoId as complete without wasting quota searching for episodes")
                        appendLine("• HLS 502/503/504 RENDITION FALLBACK (v1.9.5): loadErrorHandlingPolicy now excludes HLS video/playlist renditions returning HTTP 502/503/504 when another rendition exists in the master playlist (e.g. automatically dropping from broken 1080p/720p to a healthy 360p stream instead of failing playback)")
                        appendLine("• SLOW-NETWORK STREAMING FIX (v1.9.4): fixed 5 compounding bugs that stopped videos from starting on slow 2–3 Mbps connections even while actively buffering — (1) PlayerScreen startup auto-switch timer is now progress-aware (never aborts a stream actively downloading/buffering; only fails over on real zero-data stalls or 3-min hard cap); (2) cleared inherited 65s OkHttp callTimeout on all 3 streaming clients & bumped readTimeout to 35s (including Android HTTP fallback) so continuous streams never abort mid-download; (3) fixed MPV startup watchdog resetting its cache anchor every 500ms, added real TrafficStats progress checks, raised stall/hard caps to 30s/180s, and tuned cache-pause-wait=2 + network-timeout=30 + demuxer-readahead-secs; (4) replaced overly aggressive 24 Mbps Wi-Fi ABR initial estimate with honest 6 Mbps Wi-Fi / 2.5 Mbps cellular & faster 6s downshifts (0.72 fraction) so slow Wi-Fi stops starving on 4K first")
                        appendLine("• TRUE 4-ABI UNIVERSAL + COMPACT PER-ABI APKs (v1.9.3): keeps all 4 ABIs in MYTHOS-v1.9.3-universal.apk (~99 MiB) for full phone/tablet/Chromebook/emulator compatibility, and also publishes compact per-ABI splits (~30–33 MiB each for arm64-v8a, armeabi-v7a, x86_64, x86) while excluding redundant crypto-js docs & packaging metadata")
                        appendLine("• CLEANED Large-Tablet Navigation Rail: removed the unclickable monogram badge sitting above Home on wide tablets (>= 840dp) and vertically centered the rail destinations cleanly")
                        appendLine("• FULL-APP AUDIT & BUG FIXES: fixed Settings Clear Metadata Cache wrong folder path (http_cache -> mythos_http_cache + Home snapshots + lock-safe mythos_vod_cache clear + accurate cache size calc); fixed CollectionFolderScreen looping trailer playing in background & Activity context leak; fixed HeroTrailerLayer WebView reload/flicker loop & hardened file/content access + onPause teardown; replaced fragile R8 reflection in ArtworkFallbackInterceptor with typed coil3.network.HttpException; added OOM size caps to HlsParameterSetInitDataSource (4 MiB), subtitle delay shifter (8 MiB), & plugin manifest fetch (2 MiB); fixed MPV stale sub-delay carry-over, pause-button bounce & stale state on release; reset preBoostMpvSpeed on engine/source switch; synced PlayerScreen nightMode pref; fixed HomeViewModel skipping TMDB rails on fresh cache snapshot; fixed LiveTvScreen, DiscoverScreen & LibraryScreen stuck busy/loading states on cancellation; fixed PluginRuntime unsynchronized loadedDocIds & StaleWhileRevalidate disk snapshot close order; fixed CancellationException swallowing across 7 network/prefs/player/plugin clients; replaced deprecated Display access & unsafe system-service casts; eliminated all Kotlin !! force-unwraps in production code; removed unused HomeScreen callback; tracked Room v2 schema; updated About/Licenses/User-Agent strings & docs")
                        appendLine("• FIXED MPV Freeze / Full-App Lag (v1.9.2): moved ALL libmpv work (asset copy, init, loadfile, polling, track scans, subtitle styling & close) off the Android Main thread onto a dedicated single-thread worker dispatcher; removed the AndroidView.update recomposition JNI storm (aspect/subtitle updates now run only when changed via LaunchedEffect); removed unused sub-text observer; prevented ExoPlayer listener from clobbering MPV isPlaying state")
                        appendLine("• TUNED MPV for 3–4 GB RAM Phones (vivo 1904 / Helio P22 / PowerVR): adaptive 24 MB/12 MB demuxer cache (vs 128 MB), framedrop=vo, video-sync=audio, bilinear scaling, dither=no, vd-lavc-fast & skiploopfilter=nonref, plus cached video aspect & ApplicationContext-safe MPV lifecycle")
                        appendLine("• CLEANED GitHub Repo & CI: tightened dependabot.yml (monthly grouped minor/patch only, ignoring breaking major bumps like Kotlin 2.5 / Gradle 9), added Release APK concurrency control, closed stale failing Dependabot PRs & cleaned old failed runs")
                        appendLine("• FIXED Stream-Tap Crash on v1.9.0 (v1.9.1): restored android.permission.WAKE_LOCK + added ACCESS_WIFI_STATE in AndroidManifest.xml (dropped when migrating from Maven media3-exoplayer to NuvioTV's local lib-exoplayer-release.aar) and guarded setWakeMode() against missing WAKE_LOCK on ExoPlayer:Playback")
                        appendLine("• PORTED NuvioTV PlaybackSocketFactory + NoDelaySocketFactory (TCP_NODELAY + kernel-checked 8 MB SO_RCVBUF receive window) for faster HLS/MP4 startup and smoother high-bitrate streaming")
                        appendLine("• FIXED MPV Hold-to-2x Speed Restore, Fallback Language Sync & Lint (@OptIn(UnstableApi::class) on MpvPlayerController & MythosMpvSurfaceView)")
                        appendLine("• PORTED EXACT NuvioTV Dual-Player Engine (v1.9.0, GPL-3.0): Nuvio's Media3 1.8.0 fork + FFmpeg audio (libffmpegJNI.so), Google AV1 (libgav1JNI.so), IAMF 3D (libiamf.so), MPEG-H 3D (libmpeghJNI.so) & Atlas nuvio-libass (libasskt.so) alongside Nuvio's full MPV player (io.github.abdallahmehiz:mpv-android-lib:0.2.2, zero .so collisions)")
                        appendLine("• ADDED Player Engine Switcher (AUTO / EXO / MPV) in Settings & Player Tools sheet + live ExoPlayer <-> MPV auto-failover at exact timestamp, Hi10P gpu-next software fallback, MPV HW Decode selector (HW Direct+Copy / Auto Safe / Copy / Direct / SW) & full subtitle/audio/chapter/delay/aspect/speed/volume control on both engines")
                        appendLine("• PORTED NuvioTV HLS & Network Resilience: HlsParameterSetInitDataSource (SPS/PPS init segment injection for mid-stream seek/resume) layered over PngTsUnwrapDataSource, IPv4FirstDns (prevents 60s IPv6 stalls), trust-all SSLException fallback for self-signed LAN servers & 32-conn pool")
                        appendLine("• UPGRADED Build Toolchain to exact NuvioTV parity: AGP 8.13.2, Gradle 8.13, Kotlin 2.3.0, KSP 2.3.0, Hilt 2.58, Room 2.8.4, compileSdk 36 & R8 JNI keep rules for DefaultAllocatorNative / SampleDataQueueNative / is.xyz.mpv / com.nuvio.tv.libass")
                        appendLine("• ADDED Automatic Malformed-Container Rescue Ladder: tolerant Media3 extractors (ignore broken edit lists / TFDT / MKV cues, multi-PMT TS, 564 KB TS sync scan, always-CBR seeking) → seamless MPV (libmpv) failover")
                        appendLine("• FIXED ExoPlayer playback parity with Nuvio: cache(null) on streaming OkHttp client (prevents poisoned 200 OK .m3u8/segment disk caching), transparent single-shot HTTPS 403/426 HTTP/2 fallback with same-host LRU caching & self-healing UA fallback, range-free manifest probe fallback, 5s HLS timestamp adjuster init timeout & hardened PNG-TS unwrapping (image/jpg, image/avif, text/plain + 4 KiB 3-sync post-IEND scan)")
                        appendLine("• ZERO Poster Quality Drop & Addon Quality Preservation: raised poster decode caps (1000×1500 posters/squares, 780×1170 season posters), preserved all query-param/signed URLs, rating-poster hosts (RPDB/AIORatings/Top-Posters/Btttr), Amazon _CR/_QL/_FM directives & >=w500 TMDB posters verbatim, and stopped silent resolution downgrades on transient 5xx/429/network errors via full-quality wsrv.nl retry")
                        appendLine("• UPGRADED Artwork Quality across the entire app: full-HD/2K Heroes (TMDB original + 1920×1080 / 2048×1152 decode), native 1:1 Poster & Landscape card decodes, crisp original TMDB clearlogos & Metahub /logo/medium/ safeguard, upgraded Gallery (w1280 / 1280×720), Season Posters (w780), Episode stills (960×540), Streams/Glass/Collection full-HD backdrops, explicit Scale.FILL on all cropped artwork & wsrv.nl q=95 for extensionless Metahub JPEGs")
                        appendLine("• FIXED Home Hero pushed off-screen on startup when Collections are cached locally by reserving the Hero slot (matching shimmer) during initial load & pinning viewport to top until the user scrolls")
                        appendLine("• FIXED PNG-disguised HLS streams (Cinejoy Polaris / tsDa chunks & post-IEND MPEG-TS) via O(1) streaming unwrapper + DefaultHlsExtractorFactory flags, with instant png2webp CDN corruption detection & clearer fallback HUD")
                        appendLine("• FIXED Android 11 (API 30) VerifyError permanently by switching R8 release config to proguard-android.txt (-dontoptimize) so Compose screens never suffer aggressive inlining / String-Object register coalescing")
                        appendLine("• FIXED Android 11 (API 30) VerifyError crash on stream click by splitting PlayerScreen session & skip-segment effects into clean standalone composables")
                        appendLine("• UPGRADED Nuvio-Parity Stream Badges: up to 3 HTTPS packs (auto GitHub blob → raw), groups & priority exclusivity, tagStyle (filled / bordered / fill + border / minimal), exact #AARRGGBB alpha, imageURL deduplication, multi-field matching, ReDoS guards, collapsible group browser & per-badge mute toggles")
                        appendLine("• MODERNIZED Settings & Player Tools UI: refined dark-glass cards, animated pill segmented tracks, sleek sliders, live stream specs pills & status indicator dots (main player overlay controls untouched)")
                        appendLine("• WIRED all Nuvio Android/TV settings: Hero & Details background trailers (direct video & cookie-less YouTube), Continue Watching airtime filter / 7-day premieres / furthest-episode / spoiler blur / release alerts, optional scrubbing preview thumbnails, Smart Downloads (auto-next, auto-delete, preferred resolution & background mode), rewatch tracking & TMDB community reviews")
                        appendLine("• FIXED subtitle sync HUD sign formatting, stale hardcoded user-agent/changelog strings & expanded custom badge pack limits (300 rules / 1 MB)")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { showChangelog = false }) { Text("Close", color = accent) } },
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "MYTHOS stores preferences, watch history, profiles, API keys, and crash reports locally on your device. " +
                        "There is no telemetry, no analytics SDK, and no MYTHOS cloud server. Network requests only go to " +
                        "addons, DNS-over-HTTPS providers, metadata services, or self-hosted servers you explicitly configure.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("Close", color = accent) } },
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Licenses & Attribution") },
            text = {
                Text(
                    buildString {
                        appendLine("• MYTHOS App — MIT License")
                        appendLine("• AndroidX Media3 1.8.0 (NuvioTV fork) — Apache 2.0")
                        appendLine("• FFmpeg / AV1 / IAMF / MPEG-H / nuvio-libass — GPL-3.0")
                        appendLine("• mpv-android-lib 0.2.2 (libmpv) — GPL-3.0")
                        appendLine("• Jetpack Compose & Material 3 — Apache 2.0")
                        appendLine("• Coil 3 — Apache 2.0")
                        appendLine("• Ktor & Kotlinx Serialization — Apache 2.0")
                        appendLine("• Settings UI inspired by NuvioMobile-Enhanced")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextSecondary,
                )
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close", color = accent) } },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Updates", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                    NuvioChipGroup("Update Channel", UpdateChannelOption.entries, ext.updateChannel, { it.label }, accent, showDivider = false) { v ->
                        latestReleaseUrl = null
                        updateStatusBadge = null
                        updateSummary = null
                        onUpdate { it.copy(updateChannel = v) }
                    }
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = if (checkingUpdate) "Checking for updates..." else "Check for updates",
                    description = updateSummary
                        ?: "Current version v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}) · ${ext.updateChannel.label} channel",
                    icon = Icons.Rounded.Update,
                    accent = accent,
                    isTablet = isTablet,
                    enabled = !checkingUpdate,
                    badge = updateStatusBadge,
                    onClick = {
                        val openUrl = latestReleaseUrl
                        if (openUrl != null) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, openUrl.toUri()))
                            }.onFailure {
                                onNotice("Could not open browser for releases page.")
                            }
                            return@NuvioNavigationRow
                        }
                        checkingUpdate = true
                        updateStatusBadge = "Checking"
                        scope.launch {
                            val res = app.mythos.core.sources.remote.ReleaseUpdateChecker.checkLatest(
                                currentVersion = BuildConfig.VERSION_NAME,
                                includePrereleases = ext.updateChannel == UpdateChannelOption.BETA,
                            )
                            checkingUpdate = false
                            res.onSuccess { info ->
                                when {
                                    info == null -> {
                                        updateStatusBadge = "None"
                                        updateSummary = "No ${ext.updateChannel.label.lowercase()} releases found. Tap to open releases."
                                        latestReleaseUrl = RELEASES_URL
                                    }
                                    info.isNewer -> {
                                        updateStatusBadge = info.tagName
                                        updateSummary = "Update available (${info.tagName}). Tap again to download."
                                        latestReleaseUrl = info.htmlUrl.ifBlank { RELEASES_URL }
                                        onNotice("New version ${info.tagName} available!")
                                    }
                                    else -> {
                                        updateStatusBadge = "Up to date"
                                        updateSummary = "You're on the latest ${ext.updateChannel.label.lowercase()} build (${info.tagName})."
                                        onNotice("MYTHOS v${BuildConfig.VERSION_NAME} is up to date.")
                                    }
                                }
                            }.onFailure {
                                updateStatusBadge = "Releases"
                                updateSummary = "Could not check GitHub right now. Tap to open releases."
                                latestReleaseUrl = RELEASES_URL
                            }
                        }
                    },
                )
            }
        }
        NuvioSettingsSection(title = "About", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioNavigationRow(
                    title = "What's New",
                    description = "Changes in MYTHOS v${BuildConfig.VERSION_NAME}.",
                    icon = Icons.Rounded.History,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { showChangelog = true },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Privacy Policy",
                    description = "Learn how MYTHOS handles your data locally.",
                    icon = Icons.Rounded.Shield,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { showPrivacy = true },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Licenses & Attribution",
                    description = "Open-source libraries and FFmpeg attribution.",
                    icon = Icons.Rounded.Description,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { showLicenses = true },
                )
                NuvioGroupDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Playback Stack",
                    description = "NuvioTV Media3 1.8.0 (FFmpeg/AV1/IAMF/MPEG-H/libass) + MPV 0.2.2",
                    icon = Icons.Rounded.OpenInNew,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { onNotice("MYTHOS v${BuildConfig.VERSION_NAME} · Media3 1.8.0 + MPV 0.2.2") },
                )
            }
        }
        NuvioSettingsFooter(accent = accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> NuvioChipGroup(
    title: String,
    options: List<T>,
    // Nullable: a set of numbers that matches none of the options must not light one of them up.
    selected: T?,
    labelOf: (T) -> String,
    accent: Color,
    showDivider: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { opt ->
                val active = opt == selected
                val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
                val activeText = if (lum > 0.55f) Color.Black else Color.White
                Text(
                    text = labelOf(opt),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (active) activeText else MythosColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent else Color.White.copy(alpha = 0.06f))
                        .border(
                            0.75.dp,
                            if (active) accent else Color.White.copy(alpha = 0.10f),
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
    }
    if (showDivider) {
        androidx.compose.material3.HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.5.dp)
    }
}
