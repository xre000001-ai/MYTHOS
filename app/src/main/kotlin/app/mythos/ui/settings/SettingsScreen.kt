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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import app.mythos.core.model.DohProvider
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.NavBarPosition
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: MythosPreferencesRepository,
) : ViewModel() {
    fun cycleAccent(current: AccentTheme) = viewModelScope.launch {
        repo.setAccentTheme(AccentTheme.entries[(current.ordinal + 1) % AccentTheme.entries.size])
    }
    fun cycleGlass(current: GlassUiIntensity) = viewModelScope.launch {
        repo.setGlassIntensity(GlassUiIntensity.entries[(current.ordinal + 1) % GlassUiIntensity.entries.size])
    }
    fun toggleDynamicBg(enabled: Boolean) = viewModelScope.launch { repo.setDynamicBackground(enabled) }
    fun toggleAccentUnderline(enabled: Boolean) = viewModelScope.launch { repo.setCatalogAccentUnderline(enabled) }
    fun toggleLandscapeGrid(enabled: Boolean) = viewModelScope.launch { repo.setLandscapeGrid(enabled) }
    fun toggleCwShowTitle(enabled: Boolean) = viewModelScope.launch { repo.setCwShowTitle(enabled) }
    fun toggleCwShowBadge(enabled: Boolean) = viewModelScope.launch { repo.setCwShowBadge(enabled) }
    fun toggleGlassControls(enabled: Boolean) = viewModelScope.launch { repo.setGlassControls(enabled) }
    fun toggleSmartSort(enabled: Boolean) = viewModelScope.launch { repo.setSmartSorting(enabled) }
    fun cycleNightMode(current: NightModeLevel) = viewModelScope.launch {
        repo.setNightMode(NightModeLevel.entries[(current.ordinal + 1) % NightModeLevel.entries.size])
    }
    fun setVolumeBoost(percent: Int) = viewModelScope.launch { repo.setVolumeBoost(percent) }
    fun toggleSwipeToSeek(enabled: Boolean) = viewModelScope.launch { repo.setSwipeToSeek(enabled) }
    fun toggleShowSkip(enabled: Boolean) = viewModelScope.launch { repo.setShowSkipButtons(enabled) }
    fun toggleAutoPip(enabled: Boolean) = viewModelScope.launch { repo.setAutoPip(enabled) }
    fun togglePrivateViewing(enabled: Boolean) = viewModelScope.launch { repo.setPrivateViewing(enabled) }
    fun cycleSkipOffset(current: Int) = viewModelScope.launch {
        val next = when (current) {
            30 -> 60
            60 -> 85
            85 -> 120
            else -> 30
        }
        repo.setSkipIntroOffset(next)
    }
    fun cycleDefaultSpeed(current: Float) = viewModelScope.launch {
        val steps = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val idx = steps.indexOfFirst { it == current }.let { if (it < 0) 1 else (it + 1) % steps.size }
        repo.setDefaultSpeed(steps[idx])
    }
    fun cycleResizeMode(current: Int) = viewModelScope.launch {
        repo.setDefaultResizeMode((current + 1) % 3)
    }
    fun cycleWatchedThreshold(current: Int) = viewModelScope.launch {
        val next = when (current) {
            80 -> 85
            85 -> 90
            90 -> 95
            else -> 80
        }
        repo.setWatchedThreshold(next)
    }
    fun cycleDoh(current: DohProvider) = viewModelScope.launch {
        repo.setDohProvider(DohProvider.entries[(current.ordinal + 1) % DohProvider.entries.size])
    }
    fun toggleNavPosition(current: NavBarPosition) = viewModelScope.launch {
        repo.setNavBarPosition(if (current == NavBarPosition.BOTTOM) NavBarPosition.TOP else NavBarPosition.BOTTOM)
    }
    fun toggleLiveTvInDock(enabled: Boolean) = viewModelScope.launch { repo.setShowLiveTvInDock(enabled) }
    fun toggleWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { repo.setWifiOnlyDownloads(enabled) }
    fun toggleSmartDownloads(enabled: Boolean) = viewModelScope.launch { repo.setSmartDownloads(enabled) }
    fun cyclePreferredAudio(current: String) = viewModelScope.launch {
        val langs = listOf("en", "bn", "hi", "ja", "es", "fr", "ko")
        val idx = langs.indexOf(current).let { if (it < 0) 0 else (it + 1) % langs.size }
        repo.setPreferredAudioLanguage(langs[idx])
    }
    fun updateSubtitles(cfg: SubtitleStyleConfig) = viewModelScope.launch { repo.updateSubtitleStyle(cfg) }
    fun saveTmdbKey(key: String) = viewModelScope.launch { repo.setTmdbApiKey(key) }
    fun saveTraktClientId(id: String) = viewModelScope.launch { repo.setTraktClientId(id) }
    fun saveAnilistToken(tok: String) = viewModelScope.launch { repo.setAnilistToken(tok) }
    fun saveWetrakrKey(key: String) = viewModelScope.launch { repo.setWetrakrKey(key) }
    fun savePublicMetaDbKey(key: String) = viewModelScope.launch { repo.setPublicMetaDbKey(key) }
    fun saveWebDavUrl(url: String) = viewModelScope.launch { repo.setWebDavUrl(url) }
    fun saveJellyfinUrl(url: String) = viewModelScope.launch { repo.setJellyfinUrl(url) }
}

@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onToggleLiveTvDemo: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val tokens = LocalMythosTokens.current
    var tmdbDraft by remember(prefs.tmdbApiKey) { mutableStateOf(prefs.tmdbApiKey) }
    var traktDraft by remember(prefs.traktClientId) { mutableStateOf(prefs.traktClientId) }
    var anilistDraft by remember(prefs.anilistToken) { mutableStateOf(prefs.anilistToken) }
    var wetrakrDraft by remember(prefs.wetrakrKey) { mutableStateOf(prefs.wetrakrKey) }
    var pmdbDraft by remember(prefs.publicMetaDbKey) { mutableStateOf(prefs.publicMetaDbKey) }
    var webDavDraft by remember(prefs.webDavUrl) { mutableStateOf(prefs.webDavUrl) }
    var jellyfinDraft by remember(prefs.jellyfinUrl) { mutableStateOf(prefs.jellyfinUrl) }

    val resizeLabel = when (prefs.defaultResizeMode) {
        1 -> "Crop / Zoom"
        2 -> "Fill / Stretch"
        else -> "Fit"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = tokens.screenEdgePadding, end = tokens.screenEdgePadding, top = 12.dp, bottom = 112.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(14.dp))
        }

        item { SettingSectionHeader("Appearance") }
        item { SettingRow("Accent Theme", prefs.accentTheme.label) { viewModel.cycleAccent(prefs.accentTheme) } }
        item { SettingRow("Glass UI Mode", prefs.glassIntensity.label) { viewModel.cycleGlass(prefs.glassIntensity) } }
        item { ToggleRow("Dynamic Hero Background", prefs.dynamicBackground) { viewModel.toggleDynamicBg(it) } }
        item { ToggleRow("Rail Accent Underline", prefs.catalogAccentUnderline) { viewModel.toggleAccentUnderline(it) } }
        item { ToggleRow("Landscape Catalog Grid (16:9)", prefs.landscapeGrid) { viewModel.toggleLandscapeGrid(it) } }
        item { ToggleRow("Continue Watching: Show Title", prefs.cwShowTitle) { viewModel.toggleCwShowTitle(it) } }
        item { ToggleRow("Continue Watching: Show Badge", prefs.cwShowBadge) { viewModel.toggleCwShowBadge(it) } }
        item { ToggleRow("Glass Player Control Buttons", prefs.player.glassButtons) { viewModel.toggleGlassControls(it) } }

        item { SettingSectionHeader("Playback Controls") }
        item { SettingRow("Default Playback Speed", "${prefs.defaultPlaybackSpeed}×") { viewModel.cycleDefaultSpeed(prefs.defaultPlaybackSpeed) } }
        item { SettingRow("Default Aspect / Resize", resizeLabel) { viewModel.cycleResizeMode(prefs.defaultResizeMode) } }
        item { ToggleRow("Horizontal Swipe-to-Seek", prefs.player.swipeToSeek) { viewModel.toggleSwipeToSeek(it) } }
        item { ToggleRow("Show Skip Intro Button", prefs.player.showSkipButtons) { viewModel.toggleShowSkip(it) } }
        item { SettingRow("Skip Intro Duration", "${prefs.player.skipIntroOffsetSec}s") { viewModel.cycleSkipOffset(prefs.player.skipIntroOffsetSec) } }
        item { ToggleRow("Auto Picture-in-Picture", prefs.player.autoPipOnMinimize) { viewModel.toggleAutoPip(it) } }
        item { SettingRow("Watched Threshold", "${prefs.player.watchedThresholdPercent}%") { viewModel.cycleWatchedThreshold(prefs.player.watchedThresholdPercent) } }
        item { ToggleRow("Private Viewing (No History)", prefs.player.privateViewing) { viewModel.togglePrivateViewing(it) } }

        item { SettingSectionHeader("Audio DSP") }
        item { SettingRow("Night Mode Dialogue Lift", prefs.player.nightMode.label) { viewModel.cycleNightMode(prefs.player.nightMode) } }
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text("Default Volume Boost: ${prefs.player.volumeBoostPercent}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = prefs.player.volumeBoostPercent.toFloat(),
                    onValueChange = { viewModel.setVolumeBoost(it.roundToInt()) },
                    valueRange = 100f..200f,
                    colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                )
                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
            }
        }

        item { SettingSectionHeader("Subtitles Styling") }
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("Font Size: ${prefs.subtitles.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = prefs.subtitles.fontSizeSp,
                    onValueChange = { viewModel.updateSubtitles(prefs.subtitles.copy(fontSizeSp = it)) },
                    valueRange = 12f..36f,
                    colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                )
                Text("Background Opacity: ${(prefs.subtitles.backgroundOpacity * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = prefs.subtitles.backgroundOpacity,
                    onValueChange = { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundOpacity = it)) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                )
                Text("Bottom Offset: ${(prefs.subtitles.bottomPaddingFraction * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = prefs.subtitles.bottomPaddingFraction,
                    onValueChange = { viewModel.updateSubtitles(prefs.subtitles.copy(bottomPaddingFraction = it)) },
                    valueRange = 0.02f..0.28f,
                    colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                )
                HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
            }
        }
        item {
            ToggleRow("Per-Line Subtitle Background", prefs.subtitles.backgroundPerLine) {
                viewModel.updateSubtitles(prefs.subtitles.copy(backgroundPerLine = it))
            }
        }

        item { SettingSectionHeader("Streams, Downloads & Network") }
        item { ToggleRow("Smart Stream Ranking", prefs.smartSortingEnabled) { viewModel.toggleSmartSort(it) } }
        item { SettingRow("Preferred Audio Language", prefs.preferredAudioLanguage.uppercase()) { viewModel.cyclePreferredAudio(prefs.preferredAudioLanguage) } }
        item { SettingRow("DNS over HTTPS (DoH)", prefs.dohProvider.label) { viewModel.cycleDoh(prefs.dohProvider) } }
        item { SettingRow("Navigation Bar Position", prefs.navBarPosition.label) { viewModel.toggleNavPosition(prefs.navBarPosition) } }
        item { ToggleRow("Show Live TV Tab in Dock", prefs.showLiveTvInDock) { viewModel.toggleLiveTvInDock(it) } }
        item { ToggleRow("Wi-Fi Only Downloads", prefs.wifiOnlyDownloads) { viewModel.toggleWifiOnlyDownloads(it) } }
        item { ToggleRow("Smart Downloads", prefs.smartDownloads) { viewModel.toggleSmartDownloads(it) } }
        item { SettingRow("Live TV (M3U / Xtream)", "Open Live TV") { onToggleLiveTvDemo() } }
        item {
            Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TMDB API Key (Optional BYO)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = tmdbDraft,
                    onValueChange = { tmdbDraft = it },
                    placeholder = { Text("Paste personal TMDB key") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.saveTmdbKey(tmdbDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                ) { Text(if (prefs.tmdbApiKey.isBlank()) "Save TMDB Key" else "Update TMDB Key") }
            }
        }
        item {
            Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trakt Client ID (Optional BYO)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = traktDraft,
                    onValueChange = { traktDraft = it },
                    placeholder = { Text("Paste personal Trakt Client ID") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.saveTraktClientId(traktDraft) },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                ) { Text(if (prefs.traktClientId.isBlank()) "Save Trakt ID" else "Update Trakt ID") }
            }
        }

        item {
            ByoKeyField("AniList Access Token (Optional BYO)", anilistDraft, "Paste AniList token", { anilistDraft = it }) {
                viewModel.saveAnilistToken(anilistDraft)
            }
        }
        item {
            ByoKeyField("WeTrakr API Key (Optional BYO)", wetrakrDraft, "Paste WeTrakr key", { wetrakrDraft = it }) {
                viewModel.saveWetrakrKey(wetrakrDraft)
            }
        }
        item {
            ByoKeyField("PublicMetaDB Key (Optional BYO)", pmdbDraft, "Paste PublicMetaDB key", { pmdbDraft = it }) {
                viewModel.savePublicMetaDbKey(pmdbDraft)
            }
        }
        item {
            ByoKeyField("WebDAV Server URL (Read-Only)", webDavDraft, "https://cloud.example.com/dav", { webDavDraft = it }) {
                viewModel.saveWebDavUrl(webDavDraft)
            }
        }
        item {
            ByoKeyField("Jellyfin / Emby Server URL", jellyfinDraft, "https://media.example.com", { jellyfinDraft = it }) {
                viewModel.saveJellyfinUrl(jellyfinDraft)
            }
        }

        item { SettingSectionHeader("About") }
        item { SettingRow("Version", "1.1.0 — Full Nuvio Parity · Clean-room MIT") }
        item { SettingRow("Catalog Source", "User-installed Stremio v3 addons only") }
    }
}

@Composable
private fun ByoKeyField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    Column(modifier = Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
            shape = RoundedCornerShape(50),
        ) { Text(if (value.isBlank()) "Save" else "Update") }
    }
}

@Composable
private fun SettingSectionHeader(title: String) {
    Spacer(Modifier.height(20.dp))
    Text(text = title.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalMythosTokens.current.accent)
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Switch(checked = checked, onCheckedChange = onToggle)
        }
        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}
