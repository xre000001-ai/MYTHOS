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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.CardDepthCoverage
import app.mythos.core.model.CardDepthEdge
import app.mythos.core.model.CardDepthSheen
import app.mythos.core.model.DecoderPriorityMode
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.UpdateChannelOption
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
    onUpdate: ((NuvioExtendedSettings) -> NuvioExtendedSettings) -> Unit,
    onNotice: (String) -> Unit,
) {
    var posterUrlDraft by remember(ext.customPosterSourceUrl) { mutableStateOf(ext.customPosterSourceUrl) }
    var radiusDraft by remember(ext.posterCornerRadiusDp) { mutableFloatStateOf(ext.posterCornerRadiusDp.toFloat()) }
    var widthDraft by remember(ext.posterWidthDp) { mutableFloatStateOf(ext.posterWidthDp.toFloat()) }

    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp)) {
        NuvioSettingsSection(title = "Poster Card Style", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Corner Radius", style = MaterialTheme.typography.titleMedium)
                        Text("${radiusDraft.toInt()} dp", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    Slider(
                        value = radiusDraft,
                        onValueChange = { radiusDraft = it },
                        onValueChangeFinished = {
                            onUpdate { it.copy(posterCornerRadiusDp = radiusDraft.toInt()) }
                        },
                        valueRange = 4f..22f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Poster Width", style = MaterialTheme.typography.titleMedium)
                        Text("${widthDraft.toInt()} dp", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                    Slider(
                        value = widthDraft,
                        onValueChange = { widthDraft = it },
                        onValueChangeFinished = {
                            onUpdate { it.copy(posterWidthDp = widthDraft.toInt()) }
                        },
                        valueRange = 96f..180f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    )
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Hide labels", "Show artwork only without title text below cards.", ext.posterHideLabels, accent, isTablet) { v -> onUpdate { it.copy(posterHideLabels = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Landscape Posters", "Use 16:9 landscape artwork cards across Home rails.", ext.posterLandscapeEnabled, accent, isTablet) { v -> onUpdate { it.copy(posterLandscapeEnabled = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Always backdrop with logo for landscape", "Overlay title clearlogos on landscape posters.", ext.landscapeBackdropWithLogo, accent, isTablet) { v -> onUpdate { it.copy(landscapeBackdropWithLogo = v) } }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow("Show \"In library\" badge", "Indicate saved titles directly on poster cards.", ext.posterShowInLibraryBadge, accent, isTablet) { v -> onUpdate { it.copy(posterShowInLibraryBadge = v) } }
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
        NuvioSettingsSection(title = "Anime Enhancement", isTablet = isTablet) {
            NuvioSettingsCard(surfaceColor = surfaceColor) {
                NuvioSwitchRow(
                    title = "Anime 2x Upscaler",
                    description = "Saved preference for future GPU shader anime upscaling.",
                    checked = ext.animeUpscaleEnabled,
                    accent = accent,
                    isTablet = isTablet,
                    onCheckedChange = { v -> onUpdate { it.copy(animeUpscaleEnabled = v) } },
                )
                NuvioPlainDivider(isTablet = isTablet)
                NuvioSwitchRow(
                    title = "Anime Line Sharpener",
                    description = "Saved preference for subtle line-art sharpening on animated content.",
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
        NuvioSettingsSection(title = "Last Captured Report", isTablet = isTablet) {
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
    var showChangelog by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    if (showChangelog) {
        AlertDialog(
            onDismissRequest = { showChangelog = false },
            containerColor = MythosColors.Abyss,
            title = { Text("What's New in v${BuildConfig.VERSION_NAME}") },
            text = {
                Text(
                    buildString {
                        appendLine("• Collections rebuilt to match NuvioMobile-Enhanced 1:1 (exact JSON schema, pinToTop, TABBED_GRID / ROWS / FOLLOW_LAYOUT, 18 TMDB Discover filters, manifestId matching, addon genre support, pagination & 1-tap 11-preset Starter Pack)")
                        appendLine("• Fixed TMDB collection request paths, raw-JSON popularity/vote_count sorting, backdrop fallback, and original_title/original_name fallback")
                        appendLine("• Wired 59 / 160 extended settings live across Home, Collections, Discover, Details (TMDB credits/details), Streams, and Player")
                        appendLine("• Wired Home settings live: Hero visibility, Continue Watching style/blur/sort/click action, Catalog Type badges, Hide Unreleased, Follow Addons Order")
                        appendLine("• Wired Poster & Navigation Bar settings live: Poster width, corner radius, hide labels, landscape mode, In-Library badge, Card Depth, Floating/Glass Nav Bar styling")
                        appendLine("• Wired Details, Streams & Player settings live: Meta background mode, Shuffle toggle, Blur unwatched episodes, TMDB module toggles, Stream size badges & position, Regex auto-select, Hold speed multiplier, Subtitle bold/outline/lift, Pause/Opening overlays & Custom buffers")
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
                        appendLine("• AndroidX Media3 1.11.1 — Apache 2.0")
                        appendLine("• NextLib 0.19 (FFmpeg / AV1 / libass) — GPL-3.0")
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
                        onUpdate { it.copy(updateChannel = v) }
                    }
                }
                NuvioPlainDivider(isTablet = isTablet)
                NuvioNavigationRow(
                    title = "Check for updates",
                    description = "Current version v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}) · Open releases",
                    icon = Icons.Rounded.Update,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, RELEASES_URL.toUri()))
                        }.onFailure {
                            onNotice("Could not open browser for releases page.")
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
                    description = "Media3 1.11.1 + NextLib 0.19 (FFmpeg, AV1, libass)",
                    icon = Icons.Rounded.OpenInNew,
                    accent = accent,
                    isTablet = isTablet,
                    onClick = { onNotice("MYTHOS v${BuildConfig.VERSION_NAME} · Media3 1.11.1 + NextLib 0.19") },
                )
            }
        }
        NuvioSettingsFooter(accent = accent)
    }
}

@Composable
internal fun <T> NuvioChipGroup(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    accent: Color,
    showDivider: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { opt ->
                val active = opt == selected
                val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
                val activeText = if (lum > 0.55f) Color.Black else Color.White
                Text(
                    text = labelOf(opt),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = if (active) activeText else MythosColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent else MythosColors.Mist)
                        .border(0.75.dp, if (active) accent else MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
    if (showDivider) {
        androidx.compose.material3.HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}
