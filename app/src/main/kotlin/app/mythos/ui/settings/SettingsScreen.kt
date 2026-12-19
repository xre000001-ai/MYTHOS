package app.mythos.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.BuildConfig
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.ObsidianSectionCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DohProvider
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.MaxResolutionCap
import app.mythos.core.model.NavBarPosition
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.model.SubtitleTextColor
import app.mythos.core.model.TransportMode
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import coil3.SingletonImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: MythosPreferencesRepository,
) : ViewModel() {
    fun cycleAccent(c: AccentTheme) = viewModelScope.launch { repo.setAccentTheme(AccentTheme.entries[(c.ordinal + 1) % AccentTheme.entries.size]) }
    fun cycleGlass(c: GlassUiIntensity) = viewModelScope.launch { repo.setGlassIntensity(GlassUiIntensity.entries[(c.ordinal + 1) % GlassUiIntensity.entries.size]) }
    fun toggleHeroStyle(c: HeroStyle) = viewModelScope.launch { repo.setHeroStyle(if (c == HeroStyle.FULL_BLEED) HeroStyle.ROUNDED_CARD else HeroStyle.FULL_BLEED) }
    fun toggleHeroAutoAdvance(v: Boolean) = viewModelScope.launch { repo.setHeroAutoAdvance(v) }
    fun toggleDynamicBg(v: Boolean) = viewModelScope.launch { repo.setDynamicBackground(v) }
    fun toggleAccentUnderline(v: Boolean) = viewModelScope.launch { repo.setCatalogAccentUnderline(v) }
    fun toggleLandscapeGrid(v: Boolean) = viewModelScope.launch { repo.setLandscapeGrid(v) }
    fun saveAppBgUrl(url: String) = viewModelScope.launch { repo.setAppBackgroundUrl(url) }
    fun toggleNavPosition(c: NavBarPosition) = viewModelScope.launch { repo.setNavBarPosition(if (c == NavBarPosition.BOTTOM) NavBarPosition.TOP else NavBarPosition.BOTTOM) }
    fun toggleLiveTvInDock(v: Boolean) = viewModelScope.launch { repo.setShowLiveTvInDock(v) }
    fun toggleCwShowTitle(v: Boolean) = viewModelScope.launch { repo.setCwShowTitle(v) }
    fun toggleCwShowBadge(v: Boolean) = viewModelScope.launch { repo.setCwShowBadge(v) }

    fun toggleIconActionRow(v: Boolean) = viewModelScope.launch { repo.setIconActionRow(v) }
    fun toggleShowDownloadButton(v: Boolean) = viewModelScope.launch { repo.setShowDownloadButton(v) }
    fun toggleSmartSort(v: Boolean) = viewModelScope.launch { repo.setSmartSorting(v) }
    fun toggleShowStreamSearchBar(v: Boolean) = viewModelScope.launch { repo.setShowStreamSearchBar(v) }
    fun toggleHideLowQuality(v: Boolean) = viewModelScope.launch { repo.setHideLowQualityStreams(v) }
    fun cycleMaxResCap(c: MaxResolutionCap) = viewModelScope.launch { repo.setMaxResolutionCap(MaxResolutionCap.entries[(c.ordinal + 1) % MaxResolutionCap.entries.size]) }
    fun toggleSaveDataCellular(v: Boolean) = viewModelScope.launch { repo.setSaveDataOnCellular(v) }
    fun cycleDefaultStreamSort(c: StreamSortMode) = viewModelScope.launch { repo.setDefaultStreamSortMode(StreamSortMode.entries[(c.ordinal + 1) % StreamSortMode.entries.size]) }
    fun toggleSmartAutoPlay(v: Boolean) = viewModelScope.launch { repo.setSmartAutoPlay(v) }
    fun toggleFallbackNext(v: Boolean) = viewModelScope.launch { repo.setFallbackToNextSource(v) }
    fun cyclePreferredAudio(cur: String) = viewModelScope.launch {
        val langs = listOf("en", "bn", "hi", "ja", "ko", "es", "fr", "de", "ar")
        repo.setPreferredAudioLanguage(langs[(langs.indexOf(cur).coerceAtLeast(-1) + 1) % langs.size])
    }
    fun cycleSecondaryAudio(cur: String) = viewModelScope.launch {
        val langs = listOf("", "en", "bn", "hi", "ja", "ko", "es", "fr")
        repo.setSecondaryAudioLanguage(langs[(langs.indexOf(cur).coerceAtLeast(-1) + 1) % langs.size])
    }

    fun toggleWifiOnlyDownloads(v: Boolean) = viewModelScope.launch { repo.setWifiOnlyDownloads(v) }
    fun toggleSmartDownloads(v: Boolean) = viewModelScope.launch { repo.setSmartDownloads(v) }
    fun saveDownloadSubfolder(s: String) = viewModelScope.launch { repo.setDownloadSubfolder(s) }

    fun cycleDoh(c: DohProvider) = viewModelScope.launch { repo.setDohProvider(DohProvider.entries[(c.ordinal + 1) % DohProvider.entries.size]) }
    fun toggleEpgAutoDetect(v: Boolean) = viewModelScope.launch { repo.setEpgAutoDetect(v) }

    fun toggleGlassControls(v: Boolean) = viewModelScope.launch { repo.setGlassControls(v) }
    fun toggleShowSkip(v: Boolean) = viewModelScope.launch { repo.setShowSkipButtons(v) }
    fun toggleShowEndTime(v: Boolean) = viewModelScope.launch { repo.setShowEndTime(v) }
    fun toggleShowTitleLogo(v: Boolean) = viewModelScope.launch { repo.setShowTitleLogo(v) }
    fun toggleAvoidNotch(v: Boolean) = viewModelScope.launch { repo.setAvoidNotch(v) }
    fun toggleSwipeToSeek(v: Boolean) = viewModelScope.launch { repo.setSwipeToSeek(v) }
    fun toggleAutoPip(v: Boolean) = viewModelScope.launch { repo.setAutoPip(v) }
    fun toggleMovieRecs(v: Boolean) = viewModelScope.launch { repo.setMovieRecommendations(v) }
    fun togglePrivateViewing(v: Boolean) = viewModelScope.launch { repo.setPrivateViewing(v) }
    fun setExternalPlayerPkg(pkg: String?) = viewModelScope.launch { repo.setExternalPlayerPackage(pkg) }
    fun cycleSkipOffset(c: Int) = viewModelScope.launch {
        repo.setSkipIntroOffset(when (c) { 15 -> 30; 30 -> 60; 60 -> 85; 85 -> 120; else -> 15 })
    }
    fun cycleDefaultSpeed(c: Float) = viewModelScope.launch {
        val steps = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        repo.setDefaultSpeed(steps[(steps.indexOfFirst { it == c }.let { if (it < 0) 2 else it } + 1) % steps.size])
    }
    fun cycleResizeMode(c: Int) = viewModelScope.launch { repo.setDefaultResizeMode((c + 1) % 3) }
    fun cycleDecoderMode(c: DecoderMode) = viewModelScope.launch { repo.setDecoderMode(DecoderMode.entries[(c.ordinal + 1) % DecoderMode.entries.size]) }
    fun cycleSeekPrecision(c: SeekPrecision) = viewModelScope.launch { repo.setSeekPrecision(SeekPrecision.entries[(c.ordinal + 1) % SeekPrecision.entries.size]) }
    fun cycleBufferProfile(c: BufferProfile) = viewModelScope.launch { repo.setBufferProfile(BufferProfile.entries[(c.ordinal + 1) % BufferProfile.entries.size]) }
    fun cycleTransportMode(c: TransportMode) = viewModelScope.launch { repo.setTransportMode(TransportMode.entries[(c.ordinal + 1) % TransportMode.entries.size]) }
    fun toggleSkipSilence(v: Boolean) = viewModelScope.launch { repo.setSkipSilence(v) }
    fun cycleWatchedThreshold(c: Int) = viewModelScope.launch {
        repo.setWatchedThreshold(when (c) { 80 -> 85; 85 -> 90; 90 -> 95; 95 -> 98; else -> 80 })
    }
    fun cycleNightMode(c: NightModeLevel) = viewModelScope.launch { repo.setNightMode(NightModeLevel.entries[(c.ordinal + 1) % NightModeLevel.entries.size]) }
    fun setVolumeBoost(pct: Int) = viewModelScope.launch { repo.setVolumeBoost(pct) }

    fun updateSubtitles(cfg: SubtitleStyleConfig) = viewModelScope.launch { repo.updateSubtitleStyle(cfg) }

    fun saveTmdbKey(k: String) = viewModelScope.launch { repo.setTmdbApiKey(k) }
    fun saveTraktClientId(k: String) = viewModelScope.launch { repo.setTraktClientId(k) }
    fun saveAnilistToken(k: String) = viewModelScope.launch { repo.setAnilistToken(k) }
    fun saveWetrakrKey(k: String) = viewModelScope.launch { repo.setWetrakrKey(k) }
    fun savePublicMetaDbKey(k: String) = viewModelScope.launch { repo.setPublicMetaDbKey(k) }
    fun saveWebDav(url: String, user: String, pass: String) = viewModelScope.launch { repo.setWebDavConfig(url, user, pass) }
    fun saveJellyfin(url: String, userId: String, token: String) = viewModelScope.launch { repo.setJellyfinConfig(url, userId, token) }
    fun resetAll() = viewModelScope.launch { repo.resetAll() }
}

@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onOpenLiveTv: () -> Unit,
    onOpenProfiles: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current

    var appBgDraft by remember(prefs.appBackgroundUrl) { mutableStateOf(prefs.appBackgroundUrl) }
    var subfolderDraft by remember(prefs.downloadSubfolder) { mutableStateOf(prefs.downloadSubfolder) }
    var tmdbDraft by remember(prefs.tmdbApiKey) { mutableStateOf(prefs.tmdbApiKey) }
    var traktDraft by remember(prefs.traktClientId) { mutableStateOf(prefs.traktClientId) }
    var anilistDraft by remember(prefs.anilistToken) { mutableStateOf(prefs.anilistToken) }
    var wetrakrDraft by remember(prefs.wetrakrKey) { mutableStateOf(prefs.wetrakrKey) }
    var pmdbDraft by remember(prefs.publicMetaDbKey) { mutableStateOf(prefs.publicMetaDbKey) }
    var webDavUrl by remember(prefs.webDavUrl) { mutableStateOf(prefs.webDavUrl) }
    var webDavUser by remember(prefs.webDavUsername) { mutableStateOf(prefs.webDavUsername) }
    var webDavPass by remember(prefs.webDavPassword) { mutableStateOf(prefs.webDavPassword) }
    var jfUrl by remember(prefs.jellyfinUrl) { mutableStateOf(prefs.jellyfinUrl) }
    var jfUserId by remember(prefs.jellyfinUserId) { mutableStateOf(prefs.jellyfinUserId) }
    var jfToken by remember(prefs.jellyfinAccessToken) { mutableStateOf(prefs.jellyfinAccessToken) }

    var showExtPlayerPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }

    var volBoostDraft by remember(prefs.player.volumeBoostPercent) { mutableFloatStateOf(prefs.player.volumeBoostPercent.toFloat()) }
    var subFontDraft by remember(prefs.subtitles.fontSizeSp) { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subOpacityDraft by remember(prefs.subtitles.backgroundOpacity) { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subOffsetDraft by remember(prefs.subtitles.bottomPaddingFraction) { mutableFloatStateOf(prefs.subtitles.bottomPaddingFraction) }

    val resizeLabel = when (prefs.defaultResizeMode) { 1 -> "Crop / Zoom"; 2 -> "Fill / Stretch"; else -> "Fit" }
    val subColorLabel = SubtitleTextColor.entries.firstOrNull { it.argb == prefs.subtitles.textColorArgb }?.label ?: "White"

    if (showExtPlayerPicker) {
        val players = remember { queryVideoPlayers(context) }
        AlertDialog(
            onDismissRequest = { showExtPlayerPicker = false },
            containerColor = MythosColors.Abyss,
            title = { Text("External Player App") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item {
                        Text(
                            "System Chooser (Default)",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (prefs.player.externalPlayerPackage == null) tokens.accent else Color.White,
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.setExternalPlayerPkg(null); showExtPlayerPicker = false }.padding(vertical = 8.dp),
                        )
                    }
                    items(players) { (label, pkg) ->
                        Text(
                            "$label ($pkg)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (prefs.player.externalPlayerPackage == pkg) tokens.accent else Color.White,
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.setExternalPlayerPkg(pkg); showExtPlayerPicker = false }.padding(vertical = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showExtPlayerPicker = false }) { Text("Close") } },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Reset All Settings?") },
            text = { Text("Restores default preferences without deleting your installed addons or watch history.") },
            confirmButton = {
                TextButton(onClick = { viewModel.resetAll(); showResetConfirm = false }) {
                    Text("Reset", color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
        )
    }

    // Center & cap Settings at 780dp on rotated tablets for clean Apple TV / Netflix readability
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = layout.edgePadding, end = layout.edgePadding, top = 14.dp, bottom = layout.bottomContentPadding),
        ) {
            item {
                Text("Settings", style = MaterialTheme.typography.displaySmall)
                cacheNotice?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = tokens.accent) }
            }

            item {
                SettingSectionHeader("Profile")
                ObsidianSectionCard {
                    SettingRow("Active Profile & Insights", prefs.activeProfileId, showDivider = false) { onOpenProfiles() }
                }
            }

            item {
                SettingSectionHeader("Appearance & Navigation")
                ObsidianSectionCard {
                    SettingRow("Accent Theme", prefs.accentTheme.label) { viewModel.cycleAccent(prefs.accentTheme) }
                    SettingRow("Glass UI Mode", prefs.glassIntensity.label) { viewModel.cycleGlass(prefs.glassIntensity) }
                    SettingRow("Hero Style", prefs.heroStyle.label) { viewModel.toggleHeroStyle(prefs.heroStyle) }
                    ToggleRow("Hero Auto-Advance", prefs.heroAutoAdvance) { viewModel.toggleHeroAutoAdvance(it) }
                    ToggleRow("Dynamic Hero Background", prefs.dynamicBackground) { viewModel.toggleDynamicBg(it) }
                    ToggleRow("Rail Accent Underline", prefs.catalogAccentUnderline) { viewModel.toggleAccentUnderline(it) }
                    ToggleRow("Landscape Catalog Grid (16:9)", prefs.landscapeGrid) { viewModel.toggleLandscapeGrid(it) }
                    SettingRow("Navigation Bar Position (Phone)", prefs.navBarPosition.label) { viewModel.toggleNavPosition(prefs.navBarPosition) }
                    ToggleRow("Show Live TV Tab in Dock", prefs.showLiveTvInDock) { viewModel.toggleLiveTvInDock(it) }
                    ToggleRow("Continue Watching: Show Title", prefs.cwShowTitle) { viewModel.toggleCwShowTitle(it) }
                    ToggleRow("Continue Watching: Show Badge", prefs.cwShowBadge) { viewModel.toggleCwShowBadge(it) }
                    ByoKeyField("App Background Image URL", appBgDraft, "https://.../bg.jpg (optional)", { appBgDraft = it }, showDivider = false) { viewModel.saveAppBgUrl(appBgDraft) }
                }
            }

            item {
                SettingSectionHeader("Details & Smart Streams")
                ObsidianSectionCard {
                    ToggleRow("Icon Action Row on Details", prefs.iconActionRow) { viewModel.toggleIconActionRow(it) }
                    ToggleRow("Show Download Button on Details", prefs.showDownloadButton) { viewModel.toggleShowDownloadButton(it) }
                    ToggleRow("Smart Stream Ranking", prefs.smartSortingEnabled) { viewModel.toggleSmartSort(it) }
                    ToggleRow("Search Bar in Stream Sheet", prefs.showStreamSearchBar) { viewModel.toggleShowStreamSearchBar(it) }
                    ToggleRow("Hide CAM / TS Low Quality", prefs.hideLowQualityStreams) { viewModel.toggleHideLowQuality(it) }
                    SettingRow("Default Stream Sort", prefs.defaultStreamSortMode.name.replace("_", " ")) { viewModel.cycleDefaultStreamSort(prefs.defaultStreamSortMode) }
                    SettingRow("Max Resolution Cap", prefs.maxResolutionCap.label) { viewModel.cycleMaxResCap(prefs.maxResolutionCap) }
                    ToggleRow("Save Data on Mobile Network", prefs.saveDataOnCellular) { viewModel.toggleSaveDataCellular(it) }
                    ToggleRow("Smart Auto-Play (Best Match)", prefs.smartAutoPlay) { viewModel.toggleSmartAutoPlay(it) }
                    ToggleRow("Fall Back to Next Source", prefs.fallbackToNextSource) { viewModel.toggleFallbackNext(it) }
                    SettingRow("Preferred Audio Language", prefs.preferredAudioLanguage.uppercase()) { viewModel.cyclePreferredAudio(prefs.preferredAudioLanguage) }
                    SettingRow("Secondary Audio Language", prefs.secondaryAudioLanguage.ifBlank { "None" }.uppercase()) { viewModel.cycleSecondaryAudio(prefs.secondaryAudioLanguage) }
                    SettingRow("External Player App", prefs.player.externalPlayerPackage ?: "System Chooser", showDivider = false) { showExtPlayerPicker = true }
                }
            }

            item {
                SettingSectionHeader("Player & Interface")
                ObsidianSectionCard {
                    SettingRow("Decoder Engine", prefs.player.decoderMode.label) { viewModel.cycleDecoderMode(prefs.player.decoderMode) }
                    SettingRow("Seek Precision", prefs.player.seekPrecision.label) { viewModel.cycleSeekPrecision(prefs.player.seekPrecision) }
                    SettingRow("Buffer & Back-Buffer Cache", prefs.player.bufferProfile.label) { viewModel.cycleBufferProfile(prefs.player.bufferProfile) }
                    SettingRow("HTTP Transport Engine", prefs.player.transportMode.label) { viewModel.cycleTransportMode(prefs.player.transportMode) }
                    ToggleRow("Skip Silence (Audio)", prefs.player.skipSilence) { viewModel.toggleSkipSilence(it) }
                    SettingRow("Default Playback Speed", "${prefs.defaultPlaybackSpeed}×") { viewModel.cycleDefaultSpeed(prefs.defaultPlaybackSpeed) }
                    SettingRow("Default Aspect / Resize", resizeLabel) { viewModel.cycleResizeMode(prefs.defaultResizeMode) }
                    ToggleRow("Glass Backgrounds on Controls", prefs.player.glassButtons) { viewModel.toggleGlassControls(it) }
                    ToggleRow("Show Skip Intro Button", prefs.player.showSkipButtons) { viewModel.toggleShowSkip(it) }
                    SettingRow("Skip Intro Duration", "${prefs.player.skipIntroOffsetSec}s") { viewModel.cycleSkipOffset(prefs.player.skipIntroOffsetSec) }
                    ToggleRow("Show 'Ends at' Clock Time", prefs.player.showEndTime) { viewModel.toggleShowEndTime(it) }
                    ToggleRow("Avoid Notch & Rounded Corners", prefs.player.avoidNotchAndCorners) { viewModel.toggleAvoidNotch(it) }
                    ToggleRow("Show Title Logo in Player", prefs.player.showTitleLogo) { viewModel.toggleShowTitleLogo(it) }
                    ToggleRow("Horizontal Swipe-to-Seek", prefs.player.swipeToSeek) { viewModel.toggleSwipeToSeek(it) }
                    ToggleRow("Auto Picture-in-Picture", prefs.player.autoPipOnMinimize) { viewModel.toggleAutoPip(it) }
                    ToggleRow("Movie Recommendations Near End", prefs.player.movieRecommendations) { viewModel.toggleMovieRecs(it) }
                    SettingRow("Watched Threshold", "${prefs.player.watchedThresholdPercent}%") { viewModel.cycleWatchedThreshold(prefs.player.watchedThresholdPercent) }
                    ToggleRow("Private Viewing (No History)", prefs.player.privateViewing, showDivider = false) { viewModel.togglePrivateViewing(it) }
                }
            }

            item {
                SettingSectionHeader("Audio DSP")
                ObsidianSectionCard {
                    SettingRow("Night Mode Dialogue Lift", prefs.player.nightMode.label) { viewModel.cycleNightMode(prefs.player.nightMode) }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Text("Default Volume Boost: ${volBoostDraft.roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = volBoostDraft,
                            onValueChange = { volBoostDraft = it },
                            onValueChangeFinished = { viewModel.setVolumeBoost(volBoostDraft.roundToInt()) },
                            valueRange = 100f..200f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                    }
                }
            }

            item {
                SettingSectionHeader("Subtitle Styling")
                ObsidianSectionCard {
                    SettingRow("Text Color", subColorLabel) {
                        val idx = SubtitleTextColor.entries.indexOfFirst { it.argb == prefs.subtitles.textColorArgb }.let { if (it < 0) 0 else it }
                        val next = SubtitleTextColor.entries[(idx + 1) % SubtitleTextColor.entries.size]
                        viewModel.updateSubtitles(prefs.subtitles.copy(textColorArgb = next.argb))
                    }
                    SettingRow("Edge Style", prefs.subtitles.edgeStyle.label) {
                        val next = SubtitleEdgeStyle.entries[(prefs.subtitles.edgeStyle.ordinal + 1) % SubtitleEdgeStyle.entries.size]
                        viewModel.updateSubtitles(prefs.subtitles.copy(edgeStyle = next))
                    }
                    SettingRow("Preferred Subtitle Language", prefs.subtitles.preferredLanguage.ifBlank { "Off" }.uppercase()) {
                        val langs = listOf("", "en", "bn", "hi", "ja", "ko", "es", "fr")
                        val next = langs[(langs.indexOf(prefs.subtitles.preferredLanguage).coerceAtLeast(-1) + 1) % langs.size]
                        viewModel.updateSubtitles(prefs.subtitles.copy(preferredLanguage = next))
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text("Font Size: ${subFontDraft.roundToInt()} sp", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = subFontDraft,
                            onValueChange = { subFontDraft = it },
                            onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(fontSizeSp = subFontDraft)) },
                            valueRange = 12f..38f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        Text("Background Opacity: ${(subOpacityDraft * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = subOpacityDraft,
                            onValueChange = { subOpacityDraft = it },
                            onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundOpacity = subOpacityDraft)) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        Text("Bottom Offset: ${(subOffsetDraft * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = subOffsetDraft,
                            onValueChange = { subOffsetDraft = it },
                            onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(bottomPaddingFraction = subOffsetDraft)) },
                            valueRange = 0.02f..0.30f,
                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                        )
                        HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                    }
                    ToggleRow("Per-Line Subtitle Background", prefs.subtitles.backgroundPerLine, showDivider = false) { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundPerLine = it)) }
                }
            }

            item {
                SettingSectionHeader("Downloads")
                ObsidianSectionCard {
                    ToggleRow("Wi-Fi Only Downloads", prefs.wifiOnlyDownloads) { viewModel.toggleWifiOnlyDownloads(it) }
                    ToggleRow("Smart Downloads", prefs.smartDownloads) { viewModel.toggleSmartDownloads(it) }
                    ByoKeyField("Download Subfolder (under Movies/)", subfolderDraft, "MYTHOS", { subfolderDraft = it }, showDivider = false) { viewModel.saveDownloadSubfolder(subfolderDraft) }
                }
            }

            item {
                SettingSectionHeader("Network & Live TV")
                ObsidianSectionCard {
                    SettingRow("DNS over HTTPS (DoH)", prefs.dohProvider.label) { viewModel.cycleDoh(prefs.dohProvider) }
                    ToggleRow("EPG Auto-Detect (M3U / Xtream)", prefs.epgAutoDetect) { viewModel.toggleEpgAutoDetect(it) }
                    SettingRow("Manage Live TV (M3U / Xtream / XMLTV)", "Open", showDivider = false) { onOpenLiveTv() }
                }
            }

            item {
                SettingSectionHeader("Self-Hosted Cloud (Library → Cloud)")
                ObsidianSectionCard {
                    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("WebDAV Server", style = MaterialTheme.typography.titleMedium)
                        MythosInputField(value = webDavUrl, onValueChange = { webDavUrl = it }, placeholder = "https://cloud.example.com/dav")
                        MythosInputField(value = webDavUser, onValueChange = { webDavUser = it }, placeholder = "Username")
                        MythosInputField(value = webDavPass, onValueChange = { webDavPass = it }, placeholder = "Password", visualTransformation = PasswordVisualTransformation())
                        Button(onClick = { viewModel.saveWebDav(webDavUrl, webDavUser, webDavPass) }, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent), shape = RoundedCornerShape(8.dp)) { Text("Save WebDAV") }
                    }
                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Jellyfin / Emby Server", style = MaterialTheme.typography.titleMedium)
                        MythosInputField(value = jfUrl, onValueChange = { jfUrl = it }, placeholder = "https://media.example.com")
                        MythosInputField(value = jfUserId, onValueChange = { jfUserId = it }, placeholder = "User ID")
                        MythosInputField(value = jfToken, onValueChange = { jfToken = it }, placeholder = "Access Token", visualTransformation = PasswordVisualTransformation())
                        Button(onClick = { viewModel.saveJellyfin(jfUrl, jfUserId, jfToken) }, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent), shape = RoundedCornerShape(8.dp)) { Text("Save Jellyfin") }
                    }
                }
            }

            item {
                SettingSectionHeader("Integrations & BYO Keys")
                ObsidianSectionCard {
                    ByoKeyField(
                        label = "TMDB API Key",
                        value = tmdbDraft,
                        placeholder = "Paste TMDB v3 key or v4 read token",
                        onValueChange = { tmdbDraft = it },
                        helperText = "Optional: unlocks More Like This recommendations, franchise collections, cast photos & metadata fallback (themoviedb.org). Leave blank to disable.",
                    ) { viewModel.saveTmdbKey(tmdbDraft) }
                    ByoKeyField("Trakt Client ID", traktDraft, "Paste Trakt Client ID", { traktDraft = it }) { viewModel.saveTraktClientId(traktDraft) }
                    ByoKeyField("AniList Access Token", anilistDraft, "Paste AniList token", { anilistDraft = it }) { viewModel.saveAnilistToken(anilistDraft) }
                    ByoKeyField("WeTrakr API Key", wetrakrDraft, "Paste WeTrakr key", { wetrakrDraft = it }) { viewModel.saveWetrakrKey(wetrakrDraft) }
                    ByoKeyField("PublicMetaDB Key", pmdbDraft, "Paste PublicMetaDB key", { pmdbDraft = it }, showDivider = false) { viewModel.savePublicMetaDbKey(pmdbDraft) }
                }
            }

            item {
                SettingSectionHeader("Maintenance & About")
                ObsidianSectionCard {
                    SettingRow("Clear Temp Subtitle & Image Cache", "Tap to clear") {
                        val subDir = File(context.cacheDir, "mythos_subs")
                        runCatching {
                            subDir.deleteRecursively()
                            SingletonImageLoader.get(context).memoryCache?.clear()
                            context.cacheDir.listFiles()?.forEach { if (it.name.contains("image")) it.deleteRecursively() }
                        }
                        cacheNotice = "Cache cleared."
                    }
                    SettingRow("Reset All Preferences", "Keep addons & history") { showResetConfirm = true }
                    SettingRow("Version", "${BuildConfig.VERSION_NAME} — App: MIT · FFmpeg: GPL-3.0")
                    SettingRow("Advanced Decoder", "Media3 1.11.1 + NextLib 0.19 (dav1d AV1, libass, H.264/HEVC, VP8/9, AC3, DTS, TrueHD)")
                    SettingRow("Catalog Source", "User-installed Stremio v3 HTTPS addons only", showDivider = false)
                }
            }
        }
    }
}

private fun queryVideoPlayers(context: Context): List<Pair<String, String>> = runCatching {
    val pm = context.packageManager
    val probe = Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse("https://example.invalid/v.mp4"), "video/*") }
    pm.queryIntentActivities(probe, 0)
        .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        .distinctBy { it.second }
        .sortedBy { it.first }
}.getOrDefault(emptyList())

@Composable
private fun ByoKeyField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    showDivider: Boolean = true,
    helperText: String? = null,
    onSave: () -> Unit,
) {
    val tokens = LocalMythosTokens.current
    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        if (!helperText.isNullOrBlank()) {
            Text(helperText, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
        }
        MythosInputField(value = value, onValueChange = onValueChange, placeholder = placeholder)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onSave, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White), shape = RoundedCornerShape(8.dp)) {
                Text(if (value.isBlank()) "Save" else "Update")
            }
            if (value.isNotBlank()) {
                TextButton(
                    onClick = {
                        onValueChange("")
                        onSave()
                    },
                ) {
                    Text("Clear", color = MythosColors.TextSecondary)
                }
            }
        }
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun SettingSectionHeader(title: String) {
    Spacer(Modifier.height(22.dp))
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalMythosTokens.current.accent,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingRow(title: String, value: String, showDivider: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(top = 13.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted)
        }
        Spacer(Modifier.height(13.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, showDivider: Boolean = true, onToggle: (Boolean) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onToggle)
        }
        Spacer(Modifier.height(4.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}
