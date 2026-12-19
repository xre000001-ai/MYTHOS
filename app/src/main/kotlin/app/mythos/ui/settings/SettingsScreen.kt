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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.NightModeLevel
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: MythosPreferencesRepository,
) : ViewModel() {
    fun cycleAccent(current: AccentTheme) {
        val next = AccentTheme.entries[(current.ordinal + 1) % AccentTheme.entries.size]
        viewModelScope.launch { repo.setAccentTheme(next) }
    }
    fun cycleGlass(current: GlassUiIntensity) {
        val next = GlassUiIntensity.entries[(current.ordinal + 1) % GlassUiIntensity.entries.size]
        viewModelScope.launch { repo.setGlassIntensity(next) }
    }
    fun toggleDynamicBg(enabled: Boolean) = viewModelScope.launch { repo.setDynamicBackground(enabled) }
    fun cycleNightMode(current: NightModeLevel) {
        val next = NightModeLevel.entries[(current.ordinal + 1) % NightModeLevel.entries.size]
        viewModelScope.launch { repo.setNightMode(next) }
    }
    fun togglePrivateViewing(enabled: Boolean) = viewModelScope.launch { repo.setPrivateViewing(enabled) }
    fun cycleWatchedThreshold(current: Int) {
        val next = when (current) {
            80 -> 85
            85 -> 90
            90 -> 95
            else -> 80
        }
        viewModelScope.launch { repo.setWatchedThreshold(next) }
    }
    fun saveTmdbKey(key: String) = viewModelScope.launch { repo.setTmdbApiKey(key) }
}

@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onToggleLiveTvDemo: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    var tmdbDraft by remember(prefs.tmdbApiKey) { mutableStateOf(prefs.tmdbApiKey) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = tokens.screenEdgePadding, end = tokens.screenEdgePadding, top = 12.dp, bottom = 112.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))
        }

        item { SettingSectionHeader("Appearance") }
        item { SettingRow("Accent Theme", prefs.accentTheme.label) { viewModel.cycleAccent(prefs.accentTheme) } }
        item { SettingRow("Glass UI Mode", prefs.glassIntensity.label) { viewModel.cycleGlass(prefs.glassIntensity) } }
        item {
            ToggleRow("Dynamic Hero Background", prefs.dynamicBackground) {
                viewModel.toggleDynamicBg(it)
            }
        }

        item { SettingSectionHeader("Playback & Audio DSP") }
        item { SettingRow("Night Mode Audio", prefs.player.nightMode.label) { viewModel.cycleNightMode(prefs.player.nightMode) } }
        item { SettingRow("Watched Threshold", "${prefs.player.watchedThresholdPercent}%") { viewModel.cycleWatchedThreshold(prefs.player.watchedThresholdPercent) } }
        item {
            ToggleRow("Private Viewing", prefs.player.privateViewing) {
                viewModel.togglePrivateViewing(it)
            }
        }
        item { SettingRow("Swipe to Seek", if (prefs.player.swipeToSeek) "On" else "Off") }
        item { SettingRow("Subtitle Background", if (prefs.subtitles.backgroundPerLine) "Per-line" else "Single box") }

        item { SettingSectionHeader("BYO Keys & Sources") }
        item {
            Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TMDB API Key (Optional BYO)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = tmdbDraft,
                    onValueChange = { tmdbDraft = it },
                    placeholder = { Text("Paste personal TMDB v3/v4 key") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.saveTmdbKey(tmdbDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                ) {
                    Text(if (prefs.tmdbApiKey.isBlank()) "Save Key" else "Update Key")
                }
            }
        }
        item { SettingRow("Live TV (M3U / Xtream / XMLTV)", "Tap to open Live TV") { onToggleLiveTvDemo() } }
        item { SettingRow("Trakt Sync (BYO Client ID)", "Device-code OAuth ready") }

        item { SettingSectionHeader("About") }
        item { SettingRow("Version", "1.0.0 — Clean-room MIT") }
        item { SettingRow("Catalog Source", "User-installed Stremio v3 addons only") }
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted)
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Switch(checked = checked, onCheckedChange = onToggle)
        }
        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}
