package app.mythos.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.preferences.MythosAppPreferences

@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onToggleLiveTvDemo: () -> Unit,
) {
    val tokens = LocalMythosTokens.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = tokens.screenEdgePadding, end = tokens.screenEdgePadding, top = 12.dp, bottom = 112.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(24.dp))
        }

        item { SettingSectionHeader("Appearance") }
        item { SettingRow("Accent Theme", prefs.accentTheme.label) }
        item { SettingRow("Glass UI Mode", prefs.glassIntensity.label) }
        item { SettingRow("Hero Style", prefs.heroStyle.label) }
        item { SettingRow("Dynamic Hero Background", if (prefs.dynamicBackground) "On" else "Off") }

        item { SettingSectionHeader("Playback & Audio DSP") }
        item { SettingRow("Night Mode Audio", prefs.player.nightMode.label) }
        item { SettingRow("Swipe to Seek", if (prefs.player.swipeToSeek) "On" else "Off") }
        item { SettingRow("Watched Threshold", "${prefs.player.watchedThresholdPercent}%") }
        item { SettingRow("Subtitle Background", if (prefs.subtitles.backgroundPerLine) "Per-line" else "Single box") }
        item { SettingRow("Private Viewing", if (prefs.player.privateViewing) "On" else "Off") }

        item { SettingSectionHeader("Sources & Integrations") }
        item { SettingRow("Jellyfin / WebDAV / Local", "Bring your own servers") }
        item { SettingRow("Addon Manifests", "Sandboxed JSON protocol") }
        item { SettingRow("Live TV (M3U / Xtream / XMLTV)", "Tap to toggle dock tab", onClick = onToggleLiveTvDemo) }
        item { SettingRow("TMDB Metadata Key", if (prefs.tmdbApiKey.isBlank()) "Not set (user key)" else "Configured") }

        item { SettingSectionHeader("About") }
        item { SettingRow("Version", "1.0.0 — Clean-room MIT") }
        item { SettingRow("Content Policy", "Neutral player · zero hosted media") }
    }
}

@Composable
private fun SettingSectionHeader(title: String) {
    Spacer(Modifier.height(20.dp))
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalMythosTokens.current.accent,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettingRow(title: String, value: String, onClick: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted)
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}
