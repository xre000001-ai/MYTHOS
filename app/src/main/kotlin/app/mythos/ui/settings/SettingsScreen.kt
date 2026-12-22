package app.mythos.ui.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.mythos.BuildConfig
import app.mythos.MythosCrashLog
import app.mythos.core.database.LibraryDao
import app.mythos.core.database.ProfileDao
import app.mythos.core.database.ProfileEntity
import app.mythos.core.database.WatchProgressDao
import app.mythos.core.designsystem.components.MythosInputField
import app.mythos.core.designsystem.components.ObsidianSectionCard
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.BackgroundMode
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CatalogRef
import app.mythos.core.model.CustomCatalogKind
import app.mythos.core.model.CustomCatalogSpec
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DiscoverLayoutMode
import app.mythos.core.model.DohProvider
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.MaxResolutionCap
import app.mythos.core.model.NavBarPosition
import app.mythos.core.model.NextEpisodeThresholdMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.PlayerToolbarButton
import app.mythos.core.model.PlayerToolbarLayout
import app.mythos.core.model.PlayerToolbarPlacement
import app.mythos.core.model.SearchGroupingMode
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.SubtitleFontFamily
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.model.SubtitleTextColor
import app.mythos.core.model.TransportMode
import app.mythos.core.model.UpgradedCatalogPreset
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.core.preferences.MythosPreferencesRepository
import app.mythos.data.InstalledAddonRepository
import coil3.SingletonImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

@kotlin.OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: MythosPreferencesRepository,
    addonRepo: InstalledAddonRepository,
    profileDao: ProfileDao,
    libraryDao: LibraryDao,
    watchProgressDao: WatchProgressDao,
) : ViewModel() {
    private val _activeProfileId = MutableStateFlow("default")

    val catalogRefs: StateFlow<List<CatalogRef>> = addonRepo.installedAddons
        .map { addons ->
            addons.filter { it.enabled }.flatMap { addon ->
                addon.manifest.catalogs.map { cat ->
                    CatalogRef(
                        key = CatalogOrganizer.keyOf(addon.id, cat.type, cat.id),
                        addonId = addon.id,
                        addonName = addon.manifest.name,
                        catalogId = cat.id,
                        type = cat.type,
                        originalName = cat.name,
                        requiresExtra = cat.requiresExtra(),
                        supportsSearch = cat.supportsSearch(),
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val profiles: StateFlow<List<ProfileEntity>> = profileDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedCount: StateFlow<Int> = _activeProfileId
        .flatMapLatest { libraryDao.observeLibrary(it) }
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val avgRating: StateFlow<Float> = _activeProfileId
        .flatMapLatest { libraryDao.observeLibrary(it) }
        .map { list ->
            val rated = list.mapNotNull { it.userRating }
            if (rated.isEmpty()) 0f else rated.average().toFloat()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0f)

    val watchedCount: StateFlow<Int> = _activeProfileId
        .flatMapLatest { watchProgressDao.observeHistory(it) }
        .map { list -> list.count { it.isWatched } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val minutesWatched: StateFlow<Int> = _activeProfileId
        .flatMapLatest { watchProgressDao.observeHistory(it) }
        .map { list -> (list.sumOf { it.positionMs.coerceAtLeast(0L) } / 60_000L).toInt() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun syncProfile(id: String) {
        val clean = id.ifBlank { "default" }
        if (_activeProfileId.value != clean) _activeProfileId.value = clean
    }

    // Appearance & Navigation
    fun setAccent(t: AccentTheme) = viewModelScope.launch { repo.setAccentTheme(t) }
    fun setBackgroundMode(m: BackgroundMode) = viewModelScope.launch { repo.setBackgroundMode(m) }
    fun toggleUpgradedCatalog(key: String, enabled: Boolean) = viewModelScope.launch { repo.setUpgradedCatalogEnabled(key, enabled) }
    fun addCustomCatalog(spec: CustomCatalogSpec) = viewModelScope.launch { repo.addCustomCatalog(spec) }
    fun removeCustomCatalog(id: String) = viewModelScope.launch { repo.removeCustomCatalog(id) }
    fun setGlass(g: GlassUiIntensity) = viewModelScope.launch { repo.setGlassIntensity(g) }
    fun setHeroStyle(s: HeroStyle) = viewModelScope.launch { repo.setHeroStyle(s) }
    fun toggleHeroAutoAdvance(v: Boolean) = viewModelScope.launch { repo.setHeroAutoAdvance(v) }
    fun toggleDynamicBg(v: Boolean) = viewModelScope.launch { repo.setDynamicBackground(v) }
    fun toggleAccentUnderline(v: Boolean) = viewModelScope.launch { repo.setCatalogAccentUnderline(v) }
    fun toggleLandscapeGrid(v: Boolean) = viewModelScope.launch { repo.setLandscapeGrid(v) }
    fun saveAppBgUrl(url: String) = viewModelScope.launch { repo.setAppBackgroundUrl(url) }
    fun setNavPosition(p: NavBarPosition) = viewModelScope.launch { repo.setNavBarPosition(p) }
    fun toggleLiveTvInDock(v: Boolean) = viewModelScope.launch { repo.setShowLiveTvInDock(v) }
    fun toggleCwShowTitle(v: Boolean) = viewModelScope.launch { repo.setCwShowTitle(v) }
    fun toggleCwShowBadge(v: Boolean) = viewModelScope.launch { repo.setCwShowBadge(v) }
    fun saveCatalogConfig(cfg: CatalogOrganizationConfig) = viewModelScope.launch { repo.setCatalogConfig(cfg) }

    // Search & Discover
    fun setSearchGroupingMode(m: SearchGroupingMode) = viewModelScope.launch { repo.setSearchGroupingMode(m) }
    fun setDiscoverLayoutMode(m: DiscoverLayoutMode) = viewModelScope.launch { repo.setDiscoverLayoutMode(m) }
    fun toggleRecentSearches(v: Boolean) = viewModelScope.launch { repo.setRecentSearchesEnabled(v) }
    fun clearRecentSearches() = viewModelScope.launch { repo.clearRecentSearches() }

    // Details & Smart Streams
    fun toggleIconActionRow(v: Boolean) = viewModelScope.launch { repo.setIconActionRow(v) }
    fun toggleShowDownloadButton(v: Boolean) = viewModelScope.launch { repo.setShowDownloadButton(v) }
    fun toggleSmartSort(v: Boolean) = viewModelScope.launch { repo.setSmartSorting(v) }
    fun toggleShowStreamSearchBar(v: Boolean) = viewModelScope.launch { repo.setShowStreamSearchBar(v) }
    fun toggleHideLowQuality(v: Boolean) = viewModelScope.launch { repo.setHideLowQualityStreams(v) }
    fun setMaxResCap(c: MaxResolutionCap) = viewModelScope.launch { repo.setMaxResolutionCap(c) }
    fun toggleSaveDataCellular(v: Boolean) = viewModelScope.launch { repo.setSaveDataOnCellular(v) }
    fun setDefaultStreamSort(m: StreamSortMode) = viewModelScope.launch { repo.setDefaultStreamSortMode(m) }
    fun toggleSmartAutoPlay(v: Boolean) = viewModelScope.launch { repo.setSmartAutoPlay(v) }
    fun toggleFallbackNext(v: Boolean) = viewModelScope.launch { repo.setFallbackToNextSource(v) }

    // Audio & DSP
    fun setPreferredAudio(lang: String) = viewModelScope.launch { repo.setPreferredAudioLanguage(lang) }
    fun setSecondaryAudio(lang: String) = viewModelScope.launch { repo.setSecondaryAudioLanguage(lang) }
    fun setNightMode(n: NightModeLevel) = viewModelScope.launch { repo.setNightMode(n) }
    fun setVolumeBoost(pct: Int) = viewModelScope.launch { repo.setVolumeBoost(pct) }
    fun toggleSkipSilence(v: Boolean) = viewModelScope.launch { repo.setSkipSilence(v) }

    // Downloads
    fun toggleWifiOnlyDownloads(v: Boolean) = viewModelScope.launch { repo.setWifiOnlyDownloads(v) }
    fun toggleSmartDownloads(v: Boolean) = viewModelScope.launch { repo.setSmartDownloads(v) }
    fun saveDownloadSubfolder(s: String) = viewModelScope.launch { repo.setDownloadSubfolder(s) }

    // Network & Live TV
    fun setDoh(p: DohProvider) = viewModelScope.launch { repo.setDohProvider(p) }
    fun toggleAllowUnverifiedImageTls(v: Boolean) = viewModelScope.launch {
        app.mythos.MythosApplication.allowUnverifiedImageTls = v
        repo.setAllowUnverifiedImageTls(v)
    }
    fun toggleEpgAutoDetect(v: Boolean) = viewModelScope.launch { repo.setEpgAutoDetect(v) }
    fun saveCustomEpgUrl(url: String) = viewModelScope.launch { repo.setCustomEpgUrl(url) }

    // Player & Controls
    fun setDecoderMode(m: DecoderMode) = viewModelScope.launch { repo.setDecoderMode(m) }
    fun setSeekPrecision(p: SeekPrecision) = viewModelScope.launch { repo.setSeekPrecision(p) }
    fun setBufferProfile(p: BufferProfile) = viewModelScope.launch { repo.setBufferProfile(p) }
    fun setTransportMode(m: TransportMode) = viewModelScope.launch { repo.setTransportMode(m) }
    fun setDefaultSpeed(s: Float) = viewModelScope.launch { repo.setDefaultSpeed(s) }
    fun setResizeMode(m: Int) = viewModelScope.launch { repo.setDefaultResizeMode(m) }
    fun toggleDefaultLandscapeLock(v: Boolean) = viewModelScope.launch { repo.setDefaultLandscapeLock(v) }
    fun toggleGlassControls(v: Boolean) = viewModelScope.launch { repo.setGlassControls(v) }
    fun toggleShowSkip(v: Boolean) = viewModelScope.launch { repo.setShowSkipButtons(v) }
    fun toggleDoubleTapSeek(v: Boolean) = viewModelScope.launch { repo.setDoubleTapSeekEnabled(v) }
    fun setDoubleTapSeekSec(sec: Int) = viewModelScope.launch { repo.setDoubleTapSeekSec(sec) }
    fun toggleHoldToSpeed(v: Boolean) = viewModelScope.launch { repo.setHoldToSpeedEnabled(v) }
    fun toggleSideGestures(v: Boolean) = viewModelScope.launch { repo.setSideGesturesEnabled(v) }
    fun toggleShowSpeedRail(v: Boolean, currentEncoded: String) = viewModelScope.launch {
        repo.setShowSpeedRail(v)
        val next = PlayerToolbarLayout.decode(currentEncoded).withPlacement(
            PlayerToolbarButton.SPEED,
            if (v) PlayerToolbarPlacement.BAR else PlayerToolbarPlacement.HIDDEN,
        )
        repo.setToolbarLayoutEncoded(next.encode())
    }
    fun toggleQualityChipsOnPause(v: Boolean) = viewModelScope.launch { repo.setShowQualityChipsOnPause(v) }
    fun toggleBufferedRange(v: Boolean) = viewModelScope.launch { repo.setShowBufferedRange(v) }
    fun toggleShowEndTime(v: Boolean) = viewModelScope.launch { repo.setShowEndTime(v) }
    fun toggleShowTitleLogo(v: Boolean) = viewModelScope.launch { repo.setShowTitleLogo(v) }
    fun toggleAvoidNotch(v: Boolean) = viewModelScope.launch { repo.setAvoidNotch(v) }
    fun setControlsAutoHideSec(sec: Int) = viewModelScope.launch { repo.setControlsAutoHideSec(sec) }
    fun setToolbarAlignment(a: PlayerBarAlignment) = viewModelScope.launch { repo.setToolbarAlignment(a) }
    fun toggleSkipIntroEnabled(v: Boolean) = viewModelScope.launch { repo.setSkipIntroEnabled(v) }
    fun toggleAutoSkipIntro(v: Boolean) = viewModelScope.launch { repo.setAutoSkipIntro(v) }
    fun toggleAutoSkipRecap(v: Boolean) = viewModelScope.launch { repo.setAutoSkipRecap(v) }
    fun toggleAutoSkipOutro(v: Boolean) = viewModelScope.launch { repo.setAutoSkipOutro(v) }
    fun toggleManualSkipFallback(v: Boolean) = viewModelScope.launch { repo.setManualSkipFallbackEnabled(v) }
    fun setSkipIntroOffset(sec: Int) = viewModelScope.launch { repo.setSkipIntroOffset(sec) }
    fun toggleNextEpisodePrompt(v: Boolean) = viewModelScope.launch { repo.setNextEpisodePromptEnabled(v) }
    fun toggleAutoPlayNextEpisode(v: Boolean) = viewModelScope.launch { repo.setAutoPlayNextEpisode(v) }
    fun setNextEpisodeThresholdMode(m: NextEpisodeThresholdMode) = viewModelScope.launch { repo.setNextEpisodeThresholdMode(m) }
    fun setNextEpisodeThresholdPercent(pct: Int) = viewModelScope.launch { repo.setNextEpisodeThresholdPercent(pct) }
    fun setNextEpisodeThresholdMinutes(mins: Float) = viewModelScope.launch { repo.setNextEpisodeThresholdMinutes(mins) }
    fun toggleSwipeToSeek(v: Boolean) = viewModelScope.launch { repo.setSwipeToSeek(v) }
    fun toggleAutoPip(v: Boolean) = viewModelScope.launch { repo.setAutoPip(v) }
    fun setWatchedThreshold(pct: Int) = viewModelScope.launch { repo.setWatchedThreshold(pct) }
    fun togglePrivateViewing(v: Boolean) = viewModelScope.launch { repo.setPrivateViewing(v) }
    fun setExternalPlayerPkg(pkg: String?) = viewModelScope.launch { repo.setExternalPlayerPackage(pkg) }

    // Subtitles
    fun updateSubtitles(cfg: SubtitleStyleConfig) = viewModelScope.launch { repo.updateSubtitleStyle(cfg) }

    // Integrations & Cloud
    fun saveTmdbKey(k: String) = viewModelScope.launch { repo.setTmdbApiKey(k) }
    fun saveTraktClientId(k: String) = viewModelScope.launch { repo.setTraktClientId(k) }
    fun saveAnilistToken(k: String) = viewModelScope.launch { repo.setAnilistToken(k) }
    fun saveWetrakrKey(k: String) = viewModelScope.launch { repo.setWetrakrKey(k) }
    fun savePublicMetaDbKey(k: String) = viewModelScope.launch { repo.setPublicMetaDbKey(k) }
    fun saveWebDav(url: String, user: String, pass: String) = viewModelScope.launch { repo.setWebDavConfig(url, user, pass) }
    fun saveJellyfin(url: String, userId: String, token: String) = viewModelScope.launch { repo.setJellyfinConfig(url, userId, token) }
    fun resetAll() = viewModelScope.launch { repo.resetAll() }
}

/**
 * Full NuvioMobile-Enhanced Settings screen ported onto MYTHOS preferences & ViewModel:
 * 72/84dp profile card with accent ring, 5 rounded grouped cards (You / Look / Watch / Services / System),
 * indented text-aligned dividers, collapsible Theme picker, nested Playback & Integrations sub-pages,
 * instant cross-page search, two-pane tablet sidebar, and local crash log viewer.
 */
@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onOpenLiveTv: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenAddons: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current
    val isTablet = layout.isExpanded

    val catalogRefs by viewModel.catalogRefs.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val savedCount by viewModel.savedCount.collectAsStateWithLifecycle()
    val watchedCount by viewModel.watchedCount.collectAsStateWithLifecycle()
    val minutesWatched by viewModel.minutesWatched.collectAsStateWithLifecycle()
    val avgRating by viewModel.avgRating.collectAsStateWithLifecycle()

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.syncProfile(prefs.activeProfileId)
    }

    var selectedGroup by rememberSaveable { mutableStateOf(SettingsGroup.YOU) }
    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var layoutStreamsOrigin by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showExtPlayerPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showCrashLogDialog by remember { mutableStateOf(false) }
    var crashLogText by remember { mutableStateOf<String?>(null) }
    var renamingCatalog by remember { mutableStateOf<CatalogRef?>(null) }
    var renameCatalogDraft by remember { mutableStateOf("") }
    var catalogFilterQuery by remember { mutableStateOf("") }
    var catalogAddonFilter by remember { mutableStateOf<String?>(null) }
    var customCatalogName by remember { mutableStateOf("") }
    var customCatalogId by remember { mutableStateOf("") }
    var customCatalogKind by remember { mutableStateOf(CustomCatalogKind.LIST) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }
    var cacheSizeLabel by remember { mutableStateOf("Calculating...") }
    val ioScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        cacheSizeLabel = withContext(Dispatchers.IO) { computeCacheSizeLabel(context) }
        crashLogText = withContext(Dispatchers.IO) { MythosCrashLog.readPendingCrash(context) }
    }
    LaunchedEffect(cacheNotice) {
        if (cacheNotice != null) {
            delay(2_600L)
            cacheNotice = null
        }
    }

    var appBgDraft by remember(prefs.appBackgroundUrl) { mutableStateOf(prefs.appBackgroundUrl) }
    var subfolderDraft by remember(prefs.downloadSubfolder) { mutableStateOf(prefs.downloadSubfolder) }
    var epgDraft by remember(prefs.customEpgUrl) { mutableStateOf(prefs.customEpgUrl) }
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

    var volBoostDraft by remember(prefs.player.volumeBoostPercent) { mutableFloatStateOf(prefs.player.volumeBoostPercent.toFloat()) }
    var subFontDraft by remember(prefs.subtitles.fontSizeSp) { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subTextOpacityDraft by remember(prefs.subtitles.textOpacity) { mutableFloatStateOf(prefs.subtitles.textOpacity) }
    var subOpacityDraft by remember(prefs.subtitles.backgroundOpacity) { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subOffsetDraft by remember(prefs.subtitles.bottomPaddingFraction) { mutableFloatStateOf(prefs.subtitles.bottomPaddingFraction) }
    var subShadowDraft by remember(prefs.subtitles.shadowStrength) { mutableFloatStateOf(prefs.subtitles.shadowStrength) }

    fun navigateTo(cat: SettingsCategory?, fromLayoutStreams: Boolean = false) {
        layoutStreamsOrigin = (cat == SettingsCategory.STREAMS && fromLayoutStreams)
        selectedCategory = cat
        if (cat != null) {
            selectedGroup = if (layoutStreamsOrigin) SettingsGroup.LOOK else cat.group
        }
    }

    fun navigateBack() {
        val current = selectedCategory ?: return
        if (current == SettingsCategory.STREAMS && layoutStreamsOrigin) {
            layoutStreamsOrigin = false
            selectedCategory = SettingsCategory.LAYOUT
        } else {
            selectedCategory = current.parent
        }
    }

    BackHandler(enabled = selectedCategory != null) {
        navigateBack()
    }

    val activeProfile = profiles.firstOrNull { it.id == prefs.activeProfileId }
    val profileName = activeProfile?.name ?: "Default"
    val profileColor = remember(activeProfile?.avatarColorHex) {
        runCatching { Color(activeProfile?.avatarColorHex ?: 0xFFE50914) }.getOrDefault(Color(0xFFE50914))
    }
    val orderedCatalogs = remember(catalogRefs, prefs.catalogConfig) {
        CatalogOrganizer.sortAndFilter(catalogRefs, prefs.catalogConfig, includeHidden = true)
    }
    val allCatalogKeys = remember(orderedCatalogs) { orderedCatalogs.map { it.key } }
    LaunchedEffect(orderedCatalogs, catalogAddonFilter) {
        if (catalogAddonFilter != null && orderedCatalogs.none { it.addonId == catalogAddonFilter }) {
            catalogAddonFilter = null
        }
    }
    val activeAddonCount = remember(orderedCatalogs) { orderedCatalogs.map { it.addonId }.distinct().size }
    val shownCatalogCount = remember(orderedCatalogs, prefs.catalogConfig) {
        orderedCatalogs.count { it.key !in prefs.catalogConfig.hiddenKeys }
    }
    val watchHours = minutesWatched / 60
    val watchMins = minutesWatched % 60
    val watchTimeText = if (watchHours > 0) "${watchHours}h ${watchMins}m" else "${watchMins}m"

    fun pageBreadcrumb(cat: SettingsCategory): String {
        val parent = if (cat == SettingsCategory.STREAMS && layoutStreamsOrigin) SettingsCategory.LAYOUT else cat.parent
        return if (parent != null) "${parent.title} › ${cat.title}" else cat.group.label
    }

    fun dynamicSummary(cat: SettingsCategory): String = when (cat) {
        SettingsCategory.ACCOUNT -> "$watchedCount watched · $watchTimeText · $savedCount saved"
        SettingsCategory.APPEARANCE -> "${prefs.accentTheme.label.substringBefore(" ")} · ${prefs.backgroundMode.label} · ${prefs.glassIntensity.label}"
        SettingsCategory.LAYOUT -> "Home, streams, detail page, and navigation bar."
        SettingsCategory.LAYOUT_HOME -> "${prefs.heroStyle.label}${if (prefs.catalogConfig.heroBackdropsOnly) " · Backdrops" else ""}${if (prefs.catalogConfig.maxItemsPerRail > 0) " · ${prefs.catalogConfig.maxItemsPerRail}/rail" else ""}"
        SettingsCategory.LAYOUT_CW -> "Title ${if (prefs.cwShowTitle) "on" else "off"} · Badge ${if (prefs.cwShowBadge) "on" else "off"}"
        SettingsCategory.LAYOUT_DETAILS -> "Icon row ${if (prefs.iconActionRow) "on" else "off"} · Download ${if (prefs.showDownloadButton) "on" else "off"}"
        SettingsCategory.LAYOUT_NAV -> "${prefs.navBarPosition.label} · Live TV tab ${if (prefs.showLiveTvInDock) "shown" else "hidden"}"
        SettingsCategory.CONTENT_DISCOVERY -> "Manage search, addons, Live TV and home catalogs."
        SettingsCategory.SEARCH -> "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}${if (prefs.recentSearchesEnabled) " · ${prefs.recentSearches.size} recent" else " · History off"}"
        SettingsCategory.CATALOGS -> "$shownCatalogCount visible / ${orderedCatalogs.size} catalogs · ${prefs.customCatalogs.size} custom"
        SettingsCategory.PLAYBACK -> "Player, subtitles, audio, skip and auto-play."
        SettingsCategory.PLAYBACK_PLAYER -> "${prefs.player.decoderMode.shortLabel} · ${prefs.defaultPlaybackSpeed}× · ${prefs.player.seekPrecision.shortLabel}"
        SettingsCategory.STREAMS -> "${prefs.defaultStreamSortMode.name.replace("_", " ")} · Max ${prefs.maxResolutionCap.label}${if (prefs.smartAutoPlay) " · Auto-play" else ""}"
        SettingsCategory.PLAYBACK_UP_NEXT -> "Card ${if (prefs.player.nextEpisodePromptEnabled) "on" else "off"} · Auto-play ${if (prefs.player.autoPlayNextEpisode) "on" else "off"}"
        SettingsCategory.PLAYBACK_SKIP -> "Detect ${if (prefs.player.skipIntroEnabled) "on" else "off"} · Intro ${if (prefs.player.autoSkipIntro) "auto" else "manual"}"
        SettingsCategory.PLAYBACK_INTERFACE -> "${if (prefs.player.glassButtons) "Frosted Glass" else "Nuvio Clean"} · ${prefs.player.controlsAutoHideSec}s hide · ${prefs.player.toolbarAlignment.label}"
        SettingsCategory.AUDIO -> "${prefs.preferredAudioLanguage.uppercase()} · Boost ${prefs.player.volumeBoostPercent}% · ${prefs.player.nightMode.name.lowercase().replaceFirstChar(Char::uppercase)}"
        SettingsCategory.SUBTITLES -> "${prefs.subtitles.fontFamily.label} · ${prefs.subtitles.fontSizeSp.roundToInt()}sp · ${prefs.subtitles.edgeStyle.label}"
        SettingsCategory.PLAYBACK_BUFFER -> "${prefs.player.bufferProfile.shortLabel} · ${prefs.player.transportMode.shortLabel}"
        SettingsCategory.DOWNLOADS -> "${if (prefs.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} · Movies/${prefs.downloadSubfolder.ifBlank { "MYTHOS" }}"
        SettingsCategory.INTEGRATIONS -> {
            val n = listOf(prefs.webDavUrl, prefs.jellyfinUrl, prefs.tmdbApiKey).count { it.isNotBlank() }
            "$n / 3 services configured · DoH ${prefs.dohProvider.label.substringBefore(" ")}"
        }
        SettingsCategory.INTEGRATIONS_WEBDAV -> if (prefs.webDavUrl.isNotBlank()) "Configured" else "Not configured"
        SettingsCategory.INTEGRATIONS_JELLYFIN -> if (prefs.jellyfinUrl.isNotBlank()) "Configured" else "Not configured"
        SettingsCategory.INTEGRATIONS_TMDB -> if (prefs.tmdbApiKey.isNotBlank()) "Active" else "Addons only"
        SettingsCategory.LIVETV_NETWORK -> "DoH ${prefs.dohProvider.label.substringBefore(" ")} · EPG ${if (prefs.epgAutoDetect) "auto" else "manual"}"
        SettingsCategory.TRACKING -> {
            val n = listOf(prefs.traktClientId, prefs.anilistToken, prefs.wetrakrKey, prefs.publicMetaDbKey).count { it.isNotBlank() }
            "$n / 4 keys saved locally"
        }
        SettingsCategory.ADVANCED -> "Cache $cacheSizeLabel · ${if (crashLogText != null) "Crash log saved" else "No crashes"}"
        SettingsCategory.ABOUT -> "v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}) · Media3 + NextLib"
    }

    // === Dialogs ===
    val renameTarget = renamingCatalog
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renamingCatalog = null },
            containerColor = MythosColors.Abyss,
            title = { Text("Rename Catalog") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Original: ${renameTarget.originalName} (${renameTarget.addonName})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                    MythosInputField(
                        value = renameCatalogDraft,
                        onValueChange = { renameCatalogDraft = it },
                        placeholder = renameTarget.originalName,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCatalogConfig(
                            CatalogOrganizer.rename(renameTarget.key, renameCatalogDraft, prefs.catalogConfig),
                        )
                        renamingCatalog = null
                        cacheNotice = if (renameCatalogDraft.isBlank()) "Restored original catalog name." else "Catalog renamed."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (prefs.catalogConfig.customNames.containsKey(renameTarget.key)) {
                        TextButton(
                            onClick = {
                                viewModel.saveCatalogConfig(
                                    CatalogOrganizer.rename(renameTarget.key, "", prefs.catalogConfig),
                                )
                                renamingCatalog = null
                                cacheNotice = "Restored original catalog name."
                            },
                        ) { Text("Reset", color = MythosColors.TextSecondary) }
                    }
                    TextButton(onClick = { renamingCatalog = null }) { Text("Cancel") }
                }
            },
        )
    }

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
                    items(players, key = { it.second }) { (label, pkg) ->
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
                TextButton(onClick = { viewModel.resetAll(); showResetConfirm = false; cacheNotice = "All preferences reset to defaults." }) {
                    Text("Reset", color = Color(0xFFFF6B6B))
                }
            },
            dismissButton = { TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showCrashLogDialog) {
        val logContent = crashLogText
        AlertDialog(
            onDismissRequest = { showCrashLogDialog = false },
            containerColor = MythosColors.Abyss,
            title = { Text("Last Crash Log") },
            text = {
                if (logContent.isNullOrBlank()) {
                    Text("No crash log is stored on this device.", color = MythosColors.TextSecondary)
                } else {
                    SelectionContainer {
                        Text(
                            text = logContent,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                            color = MythosColors.TextSecondary,
                            modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        )
                    }
                }
            },
            confirmButton = {
                if (!logContent.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(logContent))
                            cacheNotice = "Crash log copied to clipboard."
                        },
                    ) { Text("Copy", color = tokens.accent) }
                }
            },
            dismissButton = {
                Row {
                    if (!logContent.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                MythosCrashLog.clearPendingCrash(context)
                                crashLogText = null
                                showCrashLogDialog = false
                                cacheNotice = "Crash log cleared."
                            },
                        ) { Text("Clear", color = Color(0xFFFF6B6B)) }
                    }
                    TextButton(onClick = { showCrashLogDialog = false }) { Text("Close") }
                }
            },
        )
    }

    val searchMatches = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else SettingsCategory.entries.filter {
            it.title.lowercase().contains(q) ||
                it.description.lowercase().contains(q) ||
                it.searchKeywords.contains(q)
        }
    }

    @Composable
    fun renderGroupCard(group: SettingsGroup, showProfileCardFirst: Boolean) {
        if (showProfileCardFirst) {
            NuvioProfileCard(
                profileName = profileName,
                profileColor = profileColor,
                subtitle = "$watchedCount watched · $watchTimeText · Tap to switch",
                accent = tokens.accent,
                isTablet = isTablet,
                onClick = onOpenProfiles,
            )
            Spacer(Modifier.height(if (isTablet) 20.dp else 18.dp))
        }
        val groupItems = remember(group) {
            SettingsCategory.entries.filter { it.parent == null && it.group == group }.sortedBy { it.rootOrder }
        }
        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
            groupItems.forEachIndexed { idx, cat ->
                NuvioNavigationRow(
                    title = cat.title,
                    description = cat.description,
                    icon = cat.icon,
                    accent = tokens.accent,
                    isTablet = isTablet,
                    onClick = { navigateTo(cat) },
                )
                if (idx < groupItems.lastIndex) {
                    NuvioGroupDivider(isTablet = isTablet)
                }
            }
        }
    }

    @Composable
    fun renderCategoryContent(activeCat: SettingsCategory) {
        val horizPad = if (isTablet) 36.dp else layout.edgePadding
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizPad,
                end = horizPad,
                top = if (isTablet) 24.dp else 14.dp,
                bottom = layout.bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 22.dp else 18.dp),
        ) {
            item {
                NuvioPageHeader(
                    title = activeCat.title,
                    subtitle = pageBreadcrumb(activeCat),
                    surfaceColor = tokens.surfaceColor,
                    isTablet = isTablet,
                    onBack = { navigateBack() },
                )
            }

            if (cacheNotice != null) {
                item {
                    Text(
                        cacheNotice.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.accent.copy(alpha = 0.14f))
                            .border(0.75.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            when (activeCat) {
                SettingsCategory.ACCOUNT -> {
                    item {
                        NuvioProfileCard(
                            profileName = profileName,
                            profileColor = profileColor,
                            subtitle = "Active Profile · Tap to switch or edit",
                            accent = tokens.accent,
                            isTablet = isTablet,
                            onClick = onOpenProfiles,
                        )
                    }
                    item {
                        NuvioSettingsSection(title = "Watch Insights", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    InsightStatTile("Watched", watchedCount.toString(), Modifier.weight(1f))
                                    InsightStatTile("Time", watchTimeText, Modifier.weight(1f))
                                    InsightStatTile("Library", savedCount.toString(), Modifier.weight(1f))
                                    InsightStatTile(
                                        "Avg Rating",
                                        if (avgRating > 0f) String.format(Locale.US, "%.1f", avgRating) else "—",
                                        Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Quick Status", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Installed Addons & Catalogs",
                                    description = "$activeAddonCount addons · $shownCatalogCount visible catalogs",
                                    icon = Icons.Rounded.Extension,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = onOpenAddons,
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Manage Profiles",
                                    description = "${profiles.size} profile${if (profiles.size == 1) "" else "s"} on this device",
                                    icon = Icons.Rounded.People,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = onOpenProfiles,
                                )
                            }
                        }
                    }
                }

                SettingsCategory.APPEARANCE -> {
                    item {
                        NuvioSettingsSection(title = "Theme", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                AppearanceThemeSelector(
                                    selectedTheme = prefs.accentTheme,
                                    isTablet = isTablet,
                                    onThemeSelected = { viewModel.setAccent(it) },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "App Background", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ByoKeyField(
                                        label = "App Background Image URL",
                                        value = appBgDraft,
                                        storedValue = prefs.appBackgroundUrl,
                                        placeholder = "https://.../bg.jpg (optional)",
                                        onValueChange = { appBgDraft = it },
                                        showDivider = false,
                                    ) { cleaned ->
                                        val trimmed = cleaned.trim()
                                        if (trimmed.isNotEmpty() && !CatalogOrganizer.isHttpUrl(trimmed)) {
                                            cacheNotice = "Invalid URL: must start with http:// or https://"
                                        } else {
                                            viewModel.saveAppBgUrl(trimmed)
                                            cacheNotice = if (trimmed.isBlank()) "App background cleared." else "App background URL saved."
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Display", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock(
                                        title = "Background Surface",
                                        options = BackgroundMode.entries,
                                        selected = prefs.backgroundMode,
                                        labelOf = { it.label },
                                    ) { viewModel.setBackgroundMode(it) }
                                    SegmentedSettingBlock(
                                        title = "Glass UI Mode",
                                        options = GlassUiIntensity.entries,
                                        selected = prefs.glassIntensity,
                                        labelOf = { it.label },
                                        showDivider = false,
                                    ) { viewModel.setGlass(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT -> {
                    item {
                        NuvioSettingsSection(title = "Home", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Home Layout",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_HOME),
                                    icon = Icons.Rounded.Home,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_HOME) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Continue Watching",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_CW),
                                    icon = Icons.Rounded.ViewStream,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_CW) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Dynamic Artwork Background",
                                    description = "Tint the Home background from the featured hero artwork.",
                                    checked = prefs.dynamicBackground,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleDynamicBg(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Catalog Rail Accent Underline",
                                    description = "Draw a subtle accent bar below Home catalog headers.",
                                    checked = prefs.catalogAccentUnderline,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleAccentUnderline(it) },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Streams", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Streams",
                                    description = dynamicSummary(SettingsCategory.STREAMS),
                                    icon = Icons.Rounded.AutoAwesome,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.STREAMS, fromLayoutStreams = true) },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Detail Page", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Detail Page",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_DETAILS),
                                    icon = Icons.Rounded.Tune,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_DETAILS) },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Navigation Bar", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Navigation Bar",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_NAV),
                                    icon = Icons.Rounded.ViewCarousel,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_NAV) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_HOME -> {
                    item {
                        NuvioSettingsSection(title = "Hero Section", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Hero Style", HeroStyle.entries, prefs.heroStyle, { it.label }) { viewModel.setHeroStyle(it) }
                                    ToggleRow("Hero Auto-Advance", prefs.heroAutoAdvance) { viewModel.toggleHeroAutoAdvance(it) }
                                    ToggleRow("Dynamic Hero Background Tint", prefs.dynamicBackground) { viewModel.toggleDynamicBg(it) }
                                    ToggleRow("Hero: Widescreen Backdrops Only", prefs.catalogConfig.heroBackdropsOnly, showDivider = false) { enabled ->
                                        viewModel.saveCatalogConfig(prefs.catalogConfig.copy(heroBackdropsOnly = enabled))
                                    }
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Catalog Rails & Cards", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Catalog Rail Accent Underline", prefs.catalogAccentUnderline) { viewModel.toggleAccentUnderline(it) }
                                    ToggleRow("Landscape Catalog Grid (16:9)", prefs.landscapeGrid) { viewModel.toggleLandscapeGrid(it) }
                                    SegmentedSettingBlock(
                                        title = "Max Items Per Home Rail",
                                        options = listOf(0, 10, 15, 20),
                                        selected = prefs.catalogConfig.maxItemsPerRail,
                                        labelOf = { if (it == 0) "All" else "$it" },
                                        showDivider = false,
                                    ) { limit ->
                                        viewModel.saveCatalogConfig(prefs.catalogConfig.copy(maxItemsPerRail = limit))
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_CW -> {
                    item {
                        NuvioSettingsSection(title = "Card Display", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Show Title on Card",
                                    description = "Display movie or series title below Continue Watching artwork.",
                                    checked = prefs.cwShowTitle,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleCwShowTitle(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Show Badge on Card",
                                    description = "Display episode or progress badges on Continue Watching cards.",
                                    checked = prefs.cwShowBadge,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleCwShowBadge(it) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_DETAILS -> {
                    item {
                        NuvioSettingsSection(title = "Detail Screen Controls", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Icon Action Row on Details",
                                    description = "Use compact icon buttons for library, trailer and actions.",
                                    checked = prefs.iconActionRow,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleIconActionRow(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Show Download Button on Details",
                                    description = "Expose offline download action directly on title detail pages.",
                                    checked = prefs.showDownloadButton,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleShowDownloadButton(it) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_NAV -> {
                    item {
                        NuvioSettingsSection(title = "Navigation Bar", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Nav Bar Position (Phone)", NavBarPosition.entries, prefs.navBarPosition, { it.label }) { viewModel.setNavPosition(it) }
                                    ToggleRow("Show Live TV Tab in Dock", prefs.showLiveTvInDock, showDivider = false) { viewModel.toggleLiveTvInDock(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.CONTENT_DISCOVERY -> {
                    item {
                        NuvioSettingsSection(title = "Search", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Recent Searches",
                                    description = "Save recent search queries locally on this device.",
                                    checked = prefs.recentSearchesEnabled,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleRecentSearches(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Search & Discover",
                                    description = dynamicSummary(SettingsCategory.SEARCH),
                                    icon = Icons.Rounded.Search,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.SEARCH) },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Sources", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Addons",
                                    description = "$activeAddonCount installed addon${if (activeAddonCount == 1) "" else "s"} · Manage Stremio v3 addons",
                                    icon = Icons.Rounded.Extension,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = onOpenAddons,
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Live TV",
                                    description = "Open IPTV playlists, Xtream & Stalker providers.",
                                    icon = Icons.Rounded.LiveTv,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = onOpenLiveTv,
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Home", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Catalogs",
                                    description = dynamicSummary(SettingsCategory.CATALOGS),
                                    icon = Icons.Rounded.ViewCarousel,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.CATALOGS) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.SEARCH -> {
                    item {
                        NuvioSettingsSection(title = "Search Layout & Grouping", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock(
                                        title = "Search Results Layout",
                                        options = SearchGroupingMode.entries,
                                        selected = prefs.searchGroupingMode,
                                        labelOf = { it.label },
                                    ) { viewModel.setSearchGroupingMode(it) }
                                    SegmentedSettingBlock(
                                        title = "Default Discover View",
                                        options = DiscoverLayoutMode.entries,
                                        selected = prefs.discoverDefaultLayout,
                                        labelOf = { it.label },
                                        showDivider = false,
                                    ) { viewModel.setDiscoverLayoutMode(it) }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Unified mode shows a cinematic Top Result hero card plus merged Movies & Series rows (Nuvio Enhanced style). Per Addon keeps each addon's catalog separated.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MythosColors.TextMuted,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Search History", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Save Recent Searches", prefs.recentSearchesEnabled) {
                                        viewModel.toggleRecentSearches(it)
                                    }
                                    SettingRow(
                                        title = "Clear Recent Searches",
                                        value = if (prefs.recentSearches.isEmpty()) "Empty" else "${prefs.recentSearches.size} saved",
                                        showDivider = false,
                                    ) {
                                        viewModel.clearRecentSearches()
                                        cacheNotice = "Recent search history cleared."
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.CATALOGS -> {
                            item {
                                val addonGroups = remember(orderedCatalogs) {
                                    orderedCatalogs.map { it.addonId to it.addonName }.distinctBy { it.first }
                                }
                                val shownCatalogs = remember(orderedCatalogs, prefs.catalogConfig) {
                                    orderedCatalogs.filter { it.key !in prefs.catalogConfig.hiddenKeys }
                                }
                                val filteredCatalogs = remember(orderedCatalogs, catalogFilterQuery, catalogAddonFilter) {
                                    val q = catalogFilterQuery.trim().lowercase()
                                    orderedCatalogs.filter { ref ->
                                        val addonOk = catalogAddonFilter == null || ref.addonId == catalogAddonFilter
                                        val display = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig).lowercase()
                                        val qOk = q.isEmpty() || display.contains(q) ||
                                            ref.originalName.lowercase().contains(q) ||
                                            ref.addonName.lowercase().contains(q) ||
                                            ref.type.lowercase().contains(q)
                                        addonOk && qOk
                                    }
                                }
                                val indexByKey = remember(allCatalogKeys) {
                                    allCatalogKeys.withIndex().associate { (i, k) -> k to i }
                                }

                                // Live Home Order Preview Strip
                                if (shownCatalogs.isNotEmpty()) {
                                    SettingSectionLabel("Live Home Rail Preview")
                                    ObsidianSectionCard {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            shownCatalogs.take(8).forEachIndexed { idx, ref ->
                                                val title = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                                Text(
                                                    text = "${idx + 1}. $title",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(tokens.accent.copy(alpha = 0.16f))
                                                        .border(0.75.dp, tokens.accent.copy(alpha = 0.36f), RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                                )
                                            }
                                            if (shownCatalogs.size > 8) {
                                                Text(
                                                    text = "+${shownCatalogs.size - 8} more",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MythosColors.TextMuted,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SettingSectionLabel("Addon Catalog Order (${orderedCatalogs.size})")
                                    Text(
                                        text = "${shownCatalogs.size} shown · ${orderedCatalogs.size - shownCatalogs.size} hidden",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }

                                if (orderedCatalogs.isEmpty()) {
                                    ObsidianSectionCard {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Rounded.ViewCarousel, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(32.dp))
                                            Text("No catalogs found", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "Install or enable Stremio addons to reorder, rename, or hide their catalogs across Home and Discover.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MythosColors.TextMuted,
                                                textAlign = TextAlign.Center,
                                            )
                                            Button(
                                                onClick = onOpenAddons,
                                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                                                shape = RoundedCornerShape(8.dp),
                                            ) {
                                                Text("Open Addons")
                                            }
                                        }
                                    }
                                } else {
                                    // Quick search + Addon filter chips + Bulk action bar
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            MythosInputField(
                                                value = catalogFilterQuery,
                                                onValueChange = { catalogFilterQuery = it },
                                                placeholder = "Filter catalogs by name, addon or type…",
                                                leadingIcon = {
                                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(16.dp))
                                                },
                                            )
                                        }
                                        if (catalogFilterQuery.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(MythosColors.Mist)
                                                    .clickable { catalogFilterQuery = "" },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }

                                    if (addonGroups.size > 1) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(bottom = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            HubStatusChip(
                                                label = "All Addons (${orderedCatalogs.size})",
                                                accent = if (catalogAddonFilter == null) tokens.accent else MythosColors.TextMuted,
                                                highlighted = catalogAddonFilter == null,
                                                onClick = { catalogAddonFilter = null },
                                            )
                                            addonGroups.forEach { (id, name) ->
                                                val sel = catalogAddonFilter == id
                                                val cnt = orderedCatalogs.count { it.addonId == id }
                                                HubStatusChip(
                                                    label = "$name ($cnt)",
                                                    accent = if (sel) tokens.accent else MythosColors.TextMuted,
                                                    highlighted = sel,
                                                    onClick = { catalogAddonFilter = if (sel) null else id },
                                                )
                                            }
                                        }
                                    }

                                    val bulkKeys = filteredCatalogs.map { it.key }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(bottom = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        BulkActionChip(label = "Show All", icon = Icons.Rounded.Visibility) {
                                            viewModel.saveCatalogConfig(CatalogOrganizer.showAll(bulkKeys, prefs.catalogConfig))
                                            cacheNotice = "Shown ${bulkKeys.size} catalog(s)."
                                        }
                                        BulkActionChip(label = "Hide All", icon = Icons.Rounded.VisibilityOff) {
                                            viewModel.saveCatalogConfig(CatalogOrganizer.hideAll(bulkKeys, prefs.catalogConfig))
                                            cacheNotice = "Hidden ${bulkKeys.size} catalog(s). Hidden catalogs stay searchable."
                                        }
                                        if (
                                            prefs.catalogConfig.orderedKeys.isNotEmpty() ||
                                            prefs.catalogConfig.hiddenKeys.isNotEmpty() ||
                                            prefs.catalogConfig.customNames.isNotEmpty()
                                        ) {
                                            BulkActionChip(label = "Reset Order", icon = Icons.Rounded.Refresh) {
                                                viewModel.saveCatalogConfig(CatalogOrganizer.resetOrganization(prefs.catalogConfig))
                                                catalogFilterQuery = ""
                                                catalogAddonFilter = null
                                                cacheNotice = "Catalog order, visibility & names reset."
                                            }
                                        }
                                    }

                                    ObsidianSectionCard {
                                        if (filteredCatalogs.isEmpty()) {
                                            Text(
                                                "No catalogs match \"$catalogFilterQuery\"",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MythosColors.TextMuted,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                                                textAlign = TextAlign.Center,
                                            )
                                        } else {
                                            filteredCatalogs.forEachIndexed { localIdx, ref ->
                                                val globalIdx = indexByKey[ref.key] ?: localIdx
                                                val isFirst = globalIdx <= 0
                                                val isLast = globalIdx >= allCatalogKeys.lastIndex
                                                val isVisible = ref.key !in prefs.catalogConfig.hiddenKeys
                                                val displayTitle = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                                val hasCustomName = prefs.catalogConfig.customNames.containsKey(ref.key)
                                                val badges = buildList {
                                                    add(ref.addonName)
                                                    add(ref.type.uppercase())
                                                    if (ref.supportsSearch) add("Search")
                                                    if (ref.requiresExtra) add("Filter")
                                                }.joinToString(" · ")
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (isVisible) tokens.accent.copy(alpha = 0.16f) else MythosColors.Mist)
                                                                .padding(horizontal = 7.dp, vertical = 4.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = "#${globalIdx + 1}",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                                color = if (isVisible) tokens.accent else MythosColors.TextMuted,
                                                            )
                                                        }
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                                        ) {
                                                            Text(
                                                                text = displayTitle,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = if (isVisible) Color.White else MythosColors.TextMuted,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = if (hasCustomName) "$badges · renamed" else badges,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MythosColors.TextMuted,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (isVisible) tokens.accent.copy(alpha = 0.18f) else MythosColors.Mist)
                                                                .border(
                                                                    0.75.dp,
                                                                    if (isVisible) tokens.accent.copy(alpha = 0.45f) else MythosColors.HairlineSubtle,
                                                                    RoundedCornerShape(8.dp),
                                                                )
                                                                .clickable {
                                                                    val toggled = CatalogOrganizer.toggleVisible(ref.key, prefs.catalogConfig)
                                                                    viewModel.saveCatalogConfig(toggled)
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                if (isVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                                                contentDescription = if (isVisible) "Hide catalog" else "Show catalog",
                                                                tint = if (isVisible) tokens.accent else MythosColors.TextMuted,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        CatalogOrderButton(label = "Top", enabled = !isFirst) {
                                                            viewModel.saveCatalogConfig(
                                                                CatalogOrganizer.moveToTop(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(Icons.Rounded.ArrowUpward, "Move Up", enabled = !isFirst) {
                                                            viewModel.saveCatalogConfig(
                                                                CatalogOrganizer.moveUp(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(Icons.Rounded.ArrowDownward, "Move Down", enabled = !isLast) {
                                                            viewModel.saveCatalogConfig(
                                                                CatalogOrganizer.moveDown(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                            )
                                                        }
                                                        CatalogOrderButton(label = "Bottom", enabled = !isLast) {
                                                            viewModel.saveCatalogConfig(
                                                                CatalogOrganizer.moveToBottom(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(Icons.Rounded.Edit, "Rename", enabled = true) {
                                                            renameCatalogDraft = prefs.catalogConfig.customNames[ref.key] ?: ref.originalName
                                                            renamingCatalog = ref
                                                        }
                                                    }
                                                }
                                                if (localIdx < filteredCatalogs.lastIndex) {
                                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Changes sync immediately to Home and Discover. Disabled addons keep their saved position, and hidden catalogs remain searchable in Search.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                            item {
                                val hasTmdbKey = prefs.tmdbApiKey.isNotBlank()
                                Spacer(Modifier.height(10.dp))
                                SettingSectionLabel("Upgraded TMDB Catalogs (Optional · Off by Default)")
                                ObsidianSectionCard {
                                    if (!hasTmdbKey) {
                                        Text(
                                            "Add your own TMDB API key in Settings → Integrations to enable optional high-resolution TMDB catalogs.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextMuted,
                                            modifier = Modifier.padding(vertical = 8.dp),
                                        )
                                    }
                                    UpgradedCatalogPreset.entries.forEachIndexed { idx, preset ->
                                        val isOn = preset.key in prefs.enabledUpgradedCatalogs
                                        ToggleRow(
                                            title = preset.title,
                                            checked = isOn,
                                            showDivider = idx < UpgradedCatalogPreset.entries.lastIndex,
                                        ) { enabled ->
                                            if (enabled && !hasTmdbKey) {
                                                cacheNotice = "Add your TMDB API key in Integrations first."
                                            } else {
                                                viewModel.toggleUpgradedCatalog(preset.key, enabled)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                val hasTmdbKey = prefs.tmdbApiKey.isNotBlank()
                                Spacer(Modifier.height(10.dp))
                                SettingSectionLabel("Custom TMDB Catalogs (${prefs.customCatalogs.size})")
                                ObsidianSectionCard {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            "Add any TMDB List, Collection, or Genre ID as its own separate Home rail.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextMuted,
                                        )
                                        SegmentedSettingBlock(
                                            title = "Catalog Type",
                                            options = CustomCatalogKind.entries,
                                            selected = customCatalogKind,
                                            labelOf = { it.label },
                                            showDivider = false,
                                        ) { customCatalogKind = it }
                                        MythosInputField(
                                            value = customCatalogName,
                                            onValueChange = { customCatalogName = it },
                                            placeholder = "Rail title (e.g. Sci-Fi Favorites)",
                                        )
                                        MythosInputField(
                                            value = customCatalogId,
                                            onValueChange = { raw -> customCatalogId = raw.filter(Char::isDigit) },
                                            placeholder = customCatalogKind.hint,
                                        )
                                        Button(
                                            onClick = {
                                                val cleanName = customCatalogName.trim()
                                                val cleanId = customCatalogId.trim()
                                                when {
                                                    !hasTmdbKey -> cacheNotice = "Add your TMDB API key in Integrations first."
                                                    cleanName.isBlank() || cleanId.isBlank() -> cacheNotice = "Enter both a title and numeric TMDB ID."
                                                    else -> {
                                                        viewModel.addCustomCatalog(
                                                            CustomCatalogSpec(
                                                                id = "${customCatalogKind.name.lowercase()}_$cleanId",
                                                                name = cleanName.take(48),
                                                                kind = customCatalogKind,
                                                                tmdbId = cleanId,
                                                            ),
                                                        )
                                                        customCatalogName = ""
                                                        customCatalogId = ""
                                                        cacheNotice = "Added custom catalog \"$cleanName\"."
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = Color.White,
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text("Add Custom Catalog", fontWeight = FontWeight.SemiBold)
                                        }

                                        if (prefs.customCatalogs.isNotEmpty()) {
                                            HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                            prefs.customCatalogs.forEachIndexed { idx, spec ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            spec.name,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            "${spec.kind.label} · ID ${spec.tmdbId}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MythosColors.TextMuted,
                                                        )
                                                    }
                                                    TextButton(onClick = { viewModel.removeCustomCatalog(spec.id) }) {
                                                        Text("Remove", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                                if (idx < prefs.customCatalogs.lastIndex) {
                                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                }
                SettingsCategory.PLAYBACK -> {
                    item {
                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                            val playbackSubs = listOf(
                                SettingsCategory.PLAYBACK_PLAYER,
                                SettingsCategory.STREAMS,
                                SettingsCategory.PLAYBACK_UP_NEXT,
                                SettingsCategory.PLAYBACK_SKIP,
                                SettingsCategory.PLAYBACK_INTERFACE,
                                SettingsCategory.AUDIO,
                                SettingsCategory.SUBTITLES,
                                SettingsCategory.PLAYBACK_BUFFER,
                            )
                            playbackSubs.forEachIndexed { idx, sub ->
                                NuvioNavigationRow(
                                    title = sub.title,
                                    description = sub.description,
                                    icon = sub.icon,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(sub) },
                                )
                                if (idx < playbackSubs.lastIndex) {
                                    NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_PLAYER -> {
                    item {
                        NuvioSettingsSection(title = "Decoder & Playback", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Decoder Engine", DecoderMode.entries, prefs.player.decoderMode, { it.shortLabel }) { viewModel.setDecoderMode(it) }
                                    SegmentedSettingBlock("Seek Precision", SeekPrecision.entries, prefs.player.seekPrecision, { it.shortLabel }) { viewModel.setSeekPrecision(it) }
                                    SegmentedSettingBlock("Default Speed", listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f), prefs.defaultPlaybackSpeed, { "${it}×" }) { viewModel.setDefaultSpeed(it) }
                                    SegmentedSettingBlock("Default Aspect / Resize", listOf(0, 1, 2), prefs.defaultResizeMode, { when (it) { 1 -> "Crop"; 2 -> "Fill"; else -> "Fit" } }, showDivider = false) { viewModel.setResizeMode(it) }
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Behavior & Privacy", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Start Player in Landscape", prefs.player.defaultLandscapeLock) { viewModel.toggleDefaultLandscapeLock(it) }
                                    ToggleRow("Auto Picture-in-Picture on Leave", prefs.player.autoPipOnMinimize) { viewModel.toggleAutoPip(it) }
                                    SegmentedSettingBlock("Watched Threshold", listOf(80, 85, 90, 95, 98), prefs.player.watchedThresholdPercent, { "$it%" }) { viewModel.setWatchedThreshold(it) }
                                    ToggleRow("Private Viewing (No History)", prefs.player.privateViewing) { viewModel.togglePrivateViewing(it) }
                                    SettingRow("External Player App", prefs.player.externalPlayerPackage ?: "System Chooser", showDivider = false) { showExtPlayerPicker = true }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.STREAMS -> {
                    item {
                        NuvioSettingsSection(title = "Smart Ranking & Auto-Play", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Smart Stream Ranking", prefs.smartSortingEnabled) { viewModel.toggleSmartSort(it) }
                                    ToggleRow("Hide CAM / TS Low Quality", prefs.hideLowQualityStreams) { viewModel.toggleHideLowQuality(it) }
                                    SegmentedSettingBlock("Default Stream Sort", StreamSortMode.entries, prefs.defaultStreamSortMode, { it.name.replace("_", " ") }) { viewModel.setDefaultStreamSort(it) }
                                    SegmentedSettingBlock("Max Resolution Cap", MaxResolutionCap.entries, prefs.maxResolutionCap, { it.label }) { viewModel.setMaxResCap(it) }
                                    ToggleRow("Save Data on Mobile Network", prefs.saveDataOnCellular) { viewModel.toggleSaveDataCellular(it) }
                                    ToggleRow("Smart Auto-Play (Best Match)", prefs.smartAutoPlay) { viewModel.toggleSmartAutoPlay(it) }
                                    ToggleRow("Fall Back to Next Source", prefs.fallbackToNextSource, showDivider = false) { viewModel.toggleFallbackNext(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_UP_NEXT -> {
                    item {
                        NuvioSettingsSection(title = "Next Episode Prompt", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Show Next Episode Card", prefs.player.nextEpisodePromptEnabled) { viewModel.toggleNextEpisodePrompt(it) }
                                    ToggleRow("Auto-Play Next Episode (10s Countdown)", prefs.player.autoPlayNextEpisode) { viewModel.toggleAutoPlayNextEpisode(it) }
                                    SegmentedSettingBlock("Next Episode Trigger Mode", NextEpisodeThresholdMode.entries, prefs.player.nextEpisodeThresholdMode, { it.label }) { viewModel.setNextEpisodeThresholdMode(it) }
                                    if (prefs.player.nextEpisodeThresholdMode == NextEpisodeThresholdMode.PERCENTAGE) {
                                        SegmentedSettingBlock("Fallback Threshold (%)", listOf(90, 93, 95, 97, 98, 99), prefs.player.nextEpisodeThresholdPercent, { "$it%" }, showDivider = false) { viewModel.setNextEpisodeThresholdPercent(it) }
                                    } else {
                                        SegmentedSettingBlock("Fallback Threshold (Minutes Left)", listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f), prefs.player.nextEpisodeThresholdMinutes, { "${it}m" }, showDivider = false) { viewModel.setNextEpisodeThresholdMinutes(it) }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_SKIP -> {
                    item {
                        NuvioSettingsSection(title = "Skip Intro, Recap & Credits", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Auto-Detect Intro / Recap / Outro (TheIntroDB + IntroDB + AniSkip)", prefs.player.skipIntroEnabled) { viewModel.toggleSkipIntroEnabled(it) }
                                    ToggleRow("Auto-Skip Intro", prefs.player.autoSkipIntro) { viewModel.toggleAutoSkipIntro(it) }
                                    ToggleRow("Auto-Skip Recap", prefs.player.autoSkipRecap) { viewModel.toggleAutoSkipRecap(it) }
                                    ToggleRow("Auto-Skip Outro / Credits", prefs.player.autoSkipOutro) { viewModel.toggleAutoSkipOutro(it) }
                                    ToggleRow("Manual Skip Button When No Data Exists", prefs.player.manualSkipFallbackEnabled, showDivider = !prefs.player.manualSkipFallbackEnabled) { viewModel.toggleManualSkipFallback(it) }
                                    if (prefs.player.manualSkipFallbackEnabled) {
                                        SegmentedSettingBlock("Manual Skip Jump", listOf(15, 30, 60, 85, 120), prefs.player.skipIntroOffsetSec, { "${it}s" }, showDivider = false) { viewModel.setSkipIntroOffset(it) }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_INTERFACE -> {
                    item {
                        NuvioSettingsSection(title = "Controls & Overlay", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val speedEnabledInToolbar = PlayerToolbarLayout
                                            .decode(prefs.player.toolbarLayoutEncoded)
                                            .let { PlayerToolbarButton.SPEED in it.visibleButtons || PlayerToolbarButton.SPEED in it.overflowButtons }
                                        val isCleanActive = !prefs.player.glassButtons && prefs.player.showSkipButtons && speedEnabledInToolbar && prefs.player.showEndTime
                                        val isGlassActive = prefs.player.glassButtons
                                        Text(
                                            text = "Nuvio Clean",
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isCleanActive) Color.Black else Color.White,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isCleanActive) Color.White else MythosColors.Mist)
                                                .border(0.75.dp, if (isCleanActive) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                                                .clickable {
                                                    viewModel.toggleGlassControls(false)
                                                    viewModel.toggleShowSkip(true)
                                                    viewModel.toggleShowSpeedRail(true, prefs.player.toolbarLayoutEncoded)
                                                    viewModel.toggleShowEndTime(true)
                                                    viewModel.toggleQualityChipsOnPause(true)
                                                    viewModel.toggleBufferedRange(true)
                                                    cacheNotice = "Applied Nuvio Clean player preset."
                                                }
                                                .padding(vertical = 9.dp),
                                        )
                                        Text(
                                            text = "Frosted Glass",
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isGlassActive) Color.Black else Color.White,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isGlassActive) Color.White else MythosColors.Mist)
                                                .border(0.75.dp, if (isGlassActive) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(10.dp))
                                                .clickable {
                                                    viewModel.toggleGlassControls(true)
                                                    viewModel.toggleShowSkip(true)
                                                    viewModel.toggleShowSpeedRail(true, prefs.player.toolbarLayoutEncoded)
                                                    viewModel.toggleShowEndTime(true)
                                                    viewModel.toggleQualityChipsOnPause(true)
                                                    viewModel.toggleBufferedRange(true)
                                                    cacheNotice = "Applied Frosted Glass player preset."
                                                }
                                                .padding(vertical = 9.dp),
                                        )
                                    }
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    ToggleRow("Glass Backgrounds on Controls", prefs.player.glassButtons) { viewModel.toggleGlassControls(it) }
                                    ToggleRow("Show Skip Buttons (-/+, Intro/Recap/Outro)", prefs.player.showSkipButtons) { viewModel.toggleShowSkip(it) }
                                    val speedInToolbar = remember(prefs.player.toolbarLayoutEncoded) {
                                        PlayerToolbarLayout.decode(prefs.player.toolbarLayoutEncoded)
                                            .entries.firstOrNull { it.button == PlayerToolbarButton.SPEED }
                                            ?.placement != PlayerToolbarPlacement.HIDDEN
                                    }
                                    ToggleRow("Show Speed Control in Toolbar", speedInToolbar) {
                                        viewModel.toggleShowSpeedRail(it, prefs.player.toolbarLayoutEncoded)
                                    }
                                    ToggleRow("Show Quality Badges in Overlay", prefs.player.showQualityChipsOnPause) { viewModel.toggleQualityChipsOnPause(it) }
                                    ToggleRow("Show Buffered Range on Seekbar", prefs.player.showBufferedRange) { viewModel.toggleBufferedRange(it) }
                                    ToggleRow("Show 'Ends at' Clock Time", prefs.player.showEndTime) { viewModel.toggleShowEndTime(it) }
                                    ToggleRow("Show Title Logo in Player", prefs.player.showTitleLogo) { viewModel.toggleShowTitleLogo(it) }
                                    ToggleRow("Avoid Notch & Rounded Corners", prefs.player.avoidNotchAndCorners) { viewModel.toggleAvoidNotch(it) }
                                    SegmentedSettingBlock("Bottom Toolbar Alignment", PlayerBarAlignment.entries, prefs.player.toolbarAlignment, { it.label }) { viewModel.setToolbarAlignment(it) }
                                    SegmentedSettingBlock("Controls Auto-Hide", listOf(3, 4, 6, 8, 10, 12), prefs.player.controlsAutoHideSec, { "${it}s" }, showDivider = false) { viewModel.setControlsAutoHideSec(it) }
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Touch Gestures", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Double-Tap Left/Right Seek", prefs.player.doubleTapSeekEnabled) { viewModel.toggleDoubleTapSeek(it) }
                                    SegmentedSettingBlock("Double-Tap / Skip Step", listOf(5, 10, 15, 20, 30), prefs.player.doubleTapSeekSec, { "${it}s" }) { viewModel.setDoubleTapSeekSec(it) }
                                    ToggleRow("Press-and-Hold 2× Speed Boost", prefs.player.holdToSpeedEnabled) { viewModel.toggleHoldToSpeed(it) }
                                    ToggleRow("Side Swipe Brightness / Volume", prefs.player.sideGesturesEnabled) { viewModel.toggleSideGestures(it) }
                                    ToggleRow("Horizontal Swipe-to-Seek", prefs.player.swipeToSeek, showDivider = false) { viewModel.toggleSwipeToSeek(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.AUDIO -> {
                    item {
                        NuvioSettingsSection(title = "Audio & Dialogue Enhancement", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Night Mode Dialogue Lift", NightModeLevel.entries, prefs.player.nightMode, { it.name.lowercase().replaceFirstChar(Char::uppercase) }) { viewModel.setNightMode(it) }
                                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Default Volume Boost", style = MaterialTheme.typography.titleMedium)
                                            Text("${volBoostDraft.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = tokens.accent)
                                        }
                                        Slider(
                                            value = volBoostDraft,
                                            onValueChange = { volBoostDraft = it },
                                            onValueChangeFinished = { viewModel.setVolumeBoost(volBoostDraft.roundToInt()) },
                                            valueRange = 100f..200f,
                                            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent),
                                        )
                                        Text("Values above 100% apply LoudnessEnhancer DSP boost.", style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
                                    }
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    ToggleRow("Skip Silence (Audio)", prefs.player.skipSilence) { viewModel.toggleSkipSilence(it) }
                                    val langs = listOf("en", "bn", "hi", "ja", "ko", "es", "fr", "de", "ar")
                                    SegmentedSettingBlock("Preferred Audio Language", langs, prefs.preferredAudioLanguage, { it.uppercase() }) { viewModel.setPreferredAudio(it) }
                                    val secLangs = listOf("", "en", "bn", "hi", "ja", "ko", "es", "fr")
                                    SegmentedSettingBlock("Secondary Audio Language", secLangs, prefs.secondaryAudioLanguage, { it.ifBlank { "Off" }.uppercase() }, showDivider = false) { viewModel.setSecondaryAudio(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.SUBTITLES -> {
                    item {
                        SubtitleLivePreview(
                            fontFamily = prefs.subtitles.fontFamily,
                            fontSizeSp = subFontDraft,
                            textColor = Color(prefs.subtitles.textColorArgb),
                            textOpacity = subTextOpacityDraft,
                            bgOpacity = subOpacityDraft,
                            perLine = prefs.subtitles.backgroundPerLine,
                            edgeStyle = prefs.subtitles.edgeStyle,
                            shadowStrength = subShadowDraft,
                        )
                    }
                    item {
                        NuvioSettingsSection(title = "Typography & Appearance", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Font Family", SubtitleFontFamily.entries, prefs.subtitles.fontFamily, { it.label }) { viewModel.updateSubtitles(prefs.subtitles.copy(fontFamily = it)) }
                                    SegmentedColorSettingBlock(
                                        title = "Text Color",
                                        options = SubtitleTextColor.entries,
                                        selected = SubtitleTextColor.entries.firstOrNull { it.argb == prefs.subtitles.textColorArgb } ?: SubtitleTextColor.WHITE,
                                        labelOf = { it.label },
                                        colorOf = { Color(it.argb) },
                                    ) { viewModel.updateSubtitles(prefs.subtitles.copy(textColorArgb = it.argb)) }
                                    SegmentedSettingBlock("Edge Style", SubtitleEdgeStyle.entries, prefs.subtitles.edgeStyle, { it.label }) { viewModel.updateSubtitles(prefs.subtitles.copy(edgeStyle = it)) }
                                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                        SliderHeader("Font Size (up to 60sp)", "${subFontDraft.roundToInt()} sp")
                                        Slider(value = subFontDraft, onValueChange = { subFontDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(fontSizeSp = subFontDraft)) }, valueRange = 12f..60f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                        SliderHeader("Text Opacity (HDR comfort)", "${(subTextOpacityDraft * 100).roundToInt()}%")
                                        Slider(value = subTextOpacityDraft, onValueChange = { subTextOpacityDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(textOpacity = subTextOpacityDraft)) }, valueRange = 0.2f..1f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                        SliderHeader("Background Opacity", "${(subOpacityDraft * 100).roundToInt()}%")
                                        Slider(value = subOpacityDraft, onValueChange = { subOpacityDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundOpacity = subOpacityDraft)) }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                        SliderHeader("Bottom Offset", "${(subOffsetDraft * 100).roundToInt()}%")
                                        Slider(value = subOffsetDraft, onValueChange = { subOffsetDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(bottomPaddingFraction = subOffsetDraft)) }, valueRange = 0.02f..0.30f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                        SliderHeader("Edge / Shadow Strength", "${(subShadowDraft * 100).roundToInt()}%")
                                        Slider(value = subShadowDraft, onValueChange = { subShadowDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(shadowStrength = subShadowDraft)) }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                    }
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    ToggleRow("Per-Line Background Box", prefs.subtitles.backgroundPerLine) { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundPerLine = it)) }
                                    val subLangs = listOf("", "en", "bn", "hi", "ja", "ko", "es", "fr")
                                    SegmentedSettingBlock("Preferred Subtitle Language", subLangs, prefs.subtitles.preferredLanguage, { it.ifBlank { "Off" }.uppercase() }, showDivider = false) { viewModel.updateSubtitles(prefs.subtitles.copy(preferredLanguage = it)) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_BUFFER -> {
                    item {
                        NuvioSettingsSection(title = "Buffer & Transport", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Buffer & Cache Profile", BufferProfile.entries, prefs.player.bufferProfile, { it.shortLabel }) { viewModel.setBufferProfile(it) }
                                    SegmentedSettingBlock("HTTP Transport", TransportMode.entries, prefs.player.transportMode, { it.shortLabel }, showDivider = false) { viewModel.setTransportMode(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.DOWNLOADS -> {
                    item {
                        NuvioSettingsSection(title = "Offline Storage", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Wi-Fi Only Downloads",
                                    description = "Pause offline downloads when on cellular data.",
                                    checked = prefs.wifiOnlyDownloads,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleWifiOnlyDownloads(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ByoKeyField("Download Subfolder (under Movies/)", subfolderDraft, prefs.downloadSubfolder, "MYTHOS", { subfolderDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.saveDownloadSubfolder(cleaned)
                                        cacheNotice = "Download folder updated."
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS -> {
                    item {
                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                            val subIntegrations = listOf(
                                SettingsCategory.INTEGRATIONS_WEBDAV,
                                SettingsCategory.INTEGRATIONS_JELLYFIN,
                                SettingsCategory.INTEGRATIONS_TMDB,
                                SettingsCategory.LIVETV_NETWORK,
                            )
                            subIntegrations.forEachIndexed { idx, sub ->
                                NuvioNavigationRow(
                                    title = sub.title,
                                    description = "${sub.description} (${dynamicSummary(sub)})",
                                    icon = sub.icon,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(sub) },
                                )
                                if (idx < subIntegrations.lastIndex) {
                                    NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_WEBDAV -> {
                    item {
                        NuvioSettingsSection(title = "Self-Hosted Cloud (Library → Cloud)", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(
                                    modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("WebDAV Server", style = MaterialTheme.typography.titleMedium)
                                        StatusTag(configured = prefs.webDavUrl.isNotBlank(), accent = tokens.accent)
                                    }
                                    MythosInputField(value = webDavUrl, onValueChange = { webDavUrl = it }, placeholder = "https://cloud.example.com/dav")
                                    MythosInputField(value = webDavUser, onValueChange = { webDavUser = it }, placeholder = "Username")
                                    MythosInputField(value = webDavPass, onValueChange = { webDavPass = it }, placeholder = "Password", visualTransformation = PasswordVisualTransformation())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Button(
                                            onClick = {
                                                val trimmed = webDavUrl.trim()
                                                if (trimmed.isNotEmpty() && !CatalogOrganizer.isHttpUrl(trimmed)) {
                                                    cacheNotice = "Invalid WebDAV URL: must start with http:// or https://"
                                                } else {
                                                    viewModel.saveWebDav(trimmed, webDavUser.trim(), webDavPass)
                                                    cacheNotice = if (trimmed.isBlank()) "WebDAV cleared." else "WebDAV settings saved."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                                            shape = RoundedCornerShape(10.dp),
                                        ) { Text("Save WebDAV") }
                                        if (webDavUrl.isNotBlank() || prefs.webDavUrl.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    webDavUrl = ""; webDavUser = ""; webDavPass = ""
                                                    viewModel.saveWebDav("", "", "")
                                                    cacheNotice = "WebDAV cleared."
                                                },
                                            ) { Text("Clear", color = MythosColors.TextSecondary) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_JELLYFIN -> {
                    item {
                        NuvioSettingsSection(title = "Self-Hosted Cloud (Library → Cloud)", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(
                                    modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Jellyfin / Emby Server", style = MaterialTheme.typography.titleMedium)
                                        StatusTag(configured = prefs.jellyfinUrl.isNotBlank(), accent = tokens.accent)
                                    }
                                    MythosInputField(value = jfUrl, onValueChange = { jfUrl = it }, placeholder = "https://media.example.com")
                                    MythosInputField(value = jfUserId, onValueChange = { jfUserId = it }, placeholder = "User ID")
                                    MythosInputField(value = jfToken, onValueChange = { jfToken = it }, placeholder = "Access Token", visualTransformation = PasswordVisualTransformation())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Button(
                                            onClick = {
                                                val trimmed = jfUrl.trim()
                                                if (trimmed.isNotEmpty() && !CatalogOrganizer.isHttpUrl(trimmed)) {
                                                    cacheNotice = "Invalid Jellyfin URL: must start with http:// or https://"
                                                } else {
                                                    viewModel.saveJellyfin(trimmed, jfUserId.trim(), jfToken.trim())
                                                    cacheNotice = if (trimmed.isBlank()) "Jellyfin cleared." else "Jellyfin settings saved."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                                            shape = RoundedCornerShape(10.dp),
                                        ) { Text("Save Jellyfin") }
                                        if (jfUrl.isNotBlank() || prefs.jellyfinUrl.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    jfUrl = ""; jfUserId = ""; jfToken = ""
                                                    viewModel.saveJellyfin("", "", "")
                                                    cacheNotice = "Jellyfin cleared."
                                                },
                                            ) { Text("Clear", color = MythosColors.TextSecondary) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_TMDB -> {
                    item {
                        NuvioSettingsSection(title = "Metadata Enrichment", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ByoKeyField(
                                        label = "TMDB API Key / Read Access Token",
                                        value = tmdbDraft,
                                        storedValue = prefs.tmdbApiKey,
                                        placeholder = "Paste TMDB v3 API key or v4 Read Access Token",
                                        onValueChange = { tmdbDraft = it },
                                        showDivider = false,
                                        helperText = "Optional BYO key (strict HTTPS). Fills missing backdrop, logo, cast photos, overview, collections & recommendations when addons lack data or fail TLS.",
                                    ) { cleaned ->
                                        viewModel.saveTmdbKey(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "TMDB enrichment disabled (key cleared)." else "TMDB enrichment enabled!"
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LIVETV_NETWORK -> {
                    item {
                        NuvioSettingsSection(title = "Encrypted DNS & EPG", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("DNS over HTTPS (DoH)", DohProvider.entries, prefs.dohProvider, { it.label }) { viewModel.setDoh(it) }
                                    ToggleRow("Allow Unverified Image Certs (Images Only)", prefs.allowUnverifiedImageTls) { viewModel.toggleAllowUnverifiedImageTls(it) }
                                    ToggleRow("EPG Auto-Detect (M3U / Xtream)", prefs.epgAutoDetect) { viewModel.toggleEpgAutoDetect(it) }
                                    ByoKeyField("Custom XMLTV EPG URL", epgDraft, prefs.customEpgUrl, "https://.../epg.xml.gz", { epgDraft = it }) { cleaned ->
                                        val trimmed = cleaned.trim()
                                        if (trimmed.isNotEmpty() && !CatalogOrganizer.isHttpUrl(trimmed)) {
                                            cacheNotice = "Invalid EPG URL: must start with http:// or https://"
                                        } else {
                                            viewModel.saveCustomEpgUrl(trimmed)
                                            cacheNotice = if (trimmed.isBlank()) "Custom EPG URL cleared." else "Custom EPG URL saved."
                                        }
                                    }
                                    SettingRow("Manage Live TV Playlists & Providers", "Open", showDivider = false) { onOpenLiveTv() }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.TRACKING -> {
                    item {
                        NuvioSettingsSection(title = "Tracking Services (Local Keys)", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ByoKeyField(
                                        label = "Trakt Client ID",
                                        value = traktDraft,
                                        storedValue = prefs.traktClientId,
                                        placeholder = "Paste Trakt Client ID",
                                        onValueChange = { traktDraft = it },
                                        helperText = "Stored locally on device — reserved for upcoming Trakt sync.",
                                    ) { cleaned ->
                                        viewModel.saveTraktClientId(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "Trakt Client ID cleared." else "Trakt Client ID saved locally."
                                    }
                                    ByoKeyField(
                                        label = "AniList Access Token",
                                        value = anilistDraft,
                                        storedValue = prefs.anilistToken,
                                        placeholder = "Paste AniList token",
                                        onValueChange = { anilistDraft = it },
                                        helperText = "Stored locally on device — reserved for upcoming AniList sync.",
                                    ) { cleaned ->
                                        viewModel.saveAnilistToken(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "AniList token cleared." else "AniList token saved locally."
                                    }
                                    ByoKeyField(
                                        label = "WeTrakr API Key",
                                        value = wetrakrDraft,
                                        storedValue = prefs.wetrakrKey,
                                        placeholder = "Paste WeTrakr key",
                                        onValueChange = { wetrakrDraft = it },
                                        helperText = "Stored locally on device — reserved for upcoming WeTrakr sync.",
                                    ) { cleaned ->
                                        viewModel.saveWetrakrKey(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "WeTrakr key cleared." else "WeTrakr key saved locally."
                                    }
                                    ByoKeyField(
                                        label = "PublicMetaDB Key",
                                        value = pmdbDraft,
                                        storedValue = prefs.publicMetaDbKey,
                                        placeholder = "Paste PublicMetaDB key",
                                        onValueChange = { pmdbDraft = it },
                                        showDivider = false,
                                        helperText = "Stored locally on device — reserved for upcoming PublicMetaDB sync.",
                                    ) { cleaned ->
                                        viewModel.savePublicMetaDbKey(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "PublicMetaDB key cleared." else "PublicMetaDB key saved locally."
                                    }
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Privacy", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Private Viewing",
                                    description = "Watch without adding items to local history.",
                                    checked = prefs.player.privateViewing,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.togglePrivateViewing(it) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.ADVANCED -> {
                    item {
                        NuvioSettingsSection(title = "Maintenance & Diagnostics", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Clear Subtitle & Image Cache",
                                    description = "Currently using $cacheSizeLabel",
                                    icon = Icons.Rounded.DeleteSweep,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = {
                                        ioScope.launch {
                                            val (freedMb, nextLabel) = withContext(Dispatchers.IO) {
                                                val before = computeCacheSizeBytes(context)
                                                val subDir = File(context.cacheDir, "mythos_subs")
                                                runCatching {
                                                    subDir.deleteRecursively()
                                                    val loader = SingletonImageLoader.get(context)
                                                    loader.memoryCache?.clear()
                                                    loader.diskCache?.clear()
                                                }
                                                val after = computeCacheSizeBytes(context)
                                                val freed = ((before - after).coerceAtLeast(0L) / (1024.0 * 1024.0))
                                                freed to formatBytesLabel(after)
                                            }
                                            cacheSizeLabel = nextLabel
                                            cacheNotice = "Cache cleared (${String.format(Locale.US, "%.1f", freedMb)} MB freed)."
                                        }
                                    },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Last Crash Log",
                                    description = if (crashLogText != null) "Tap to view, copy or clear saved report." else "No crash recorded on this device.",
                                    icon = Icons.Rounded.BugReport,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onClick = { showCrashLogDialog = true },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Reset All Preferences",
                                    description = "Keep installed addons and watch history.",
                                    icon = Icons.Rounded.Refresh,
                                    accent = Color(0xFFFF6B6B),
                                    isTablet = isTablet,
                                    onClick = { showResetConfirm = true },
                                )
                            }
                        }
                    }
                    item {
                        NuvioSettingsSection(title = "Active Configuration Check", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SettingRow("Theme & Glass", "${prefs.accentTheme.label} · ${prefs.glassIntensity.label}")
                                    SettingRow("Catalogs", "$shownCatalogCount visible / ${orderedCatalogs.size} total")
                                    SettingRow("Search & Discover", "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}")
                                    SettingRow("Decoder / Buffer / DNS", "${prefs.player.decoderMode.shortLabel} · ${prefs.player.bufferProfile.shortLabel} · ${prefs.dohProvider.label.substringBefore(" ")}")
                                    SettingRow("Metadata Source", if (prefs.tmdbApiKey.isNotBlank()) "Addons + TMDB enrichment (active)" else "Installed addons only (add TMDB key)")
                                    SettingRow("Self-Hosted Cloud", "${listOf(prefs.webDavUrl, prefs.jellyfinUrl).count { it.isNotBlank() }} / 2 configured", showDivider = false)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.ABOUT -> {
                    item {
                        NuvioSettingsSection(title = "About MYTHOS", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SettingRow("Version", "${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})")
                                    SettingRow("Playback Stack", "Media3 1.11.1 + NextLib 0.19 (FFmpeg, AV1, libass)")
                                    SettingRow("Licenses", "App: MIT · FFmpeg: GPL-3.0")
                                    SettingRow("Catalog Source", "User-installed HTTP/HTTPS Stremio v3 addons only", showDivider = false)
                                }
                            }
                        }
                    }
                    item {
                        NuvioSettingsFooter(accent = tokens.accent)
                    }
                }
            }
        }
    }

    // === Root & Two-Pane Tablet Scaffold ===
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (isTablet) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(260.dp)
                        .fillMaxHeight()
                        .padding(top = 24.dp),
                ) {
                    Text(
                        text = "Settings",
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 18.dp),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                    Spacer(Modifier.height(10.dp))
                    SettingsGroup.entries.forEach { group ->
                        NuvioSidebarItem(
                            label = group.label,
                            icon = group.icon,
                            selected = selectedGroup == group,
                            accent = tokens.accent,
                            onClick = {
                                selectedGroup = group
                                selectedCategory = null
                                layoutStreamsOrigin = false
                                searchQuery = ""
                            },
                        )
                    }
                }
                VerticalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = selectedCategory,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tabletSettingsDetail",
                    ) { activeCat ->
                        if (activeCat != null) {
                            renderCategoryContent(activeCat)
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 40.dp,
                                    end = 40.dp,
                                    top = 24.dp,
                                    bottom = layout.bottomContentPadding,
                                ),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                item {
                                    Text(
                                        text = selectedGroup.label,
                                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                }
                                item {
                                    MythosInputField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = "Search settings...",
                                        shape = RoundedCornerShape(16.dp),
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = if (searchQuery.isNotEmpty()) {
                                            {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Clear",
                                                    tint = MythosColors.TextMuted,
                                                    modifier = Modifier.size(18.dp).clickable { searchQuery = "" },
                                                )
                                            }
                                        } else null,
                                    )
                                }
                                if (searchQuery.isNotBlank()) {
                                    item {
                                        if (searchMatches.isEmpty()) {
                                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                                Text(
                                                    "No settings matching \"$searchQuery\"",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MythosColors.TextMuted,
                                                    modifier = Modifier.padding(20.dp),
                                                )
                                            }
                                        } else {
                                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                                searchMatches.forEachIndexed { idx, cat ->
                                                    NuvioNavigationRow(
                                                        title = cat.title,
                                                        description = pageBreadcrumb(cat),
                                                        icon = cat.icon,
                                                        accent = tokens.accent,
                                                        isTablet = true,
                                                        onClick = { navigateTo(cat) },
                                                    )
                                                    if (idx < searchMatches.lastIndex) {
                                                        NuvioGroupDivider(isTablet = true)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    item {
                                        renderGroupCard(
                                            group = selectedGroup,
                                            showProfileCardFirst = selectedGroup == SettingsGroup.YOU,
                                        )
                                    }
                                    if (selectedGroup == SettingsGroup.SYSTEM) {
                                        item { NuvioSettingsFooter(accent = tokens.accent) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = selectedCategory,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "phoneSettingsNav",
                modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
            ) { activeCat ->
                if (activeCat != null) {
                    renderCategoryContent(activeCat)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = layout.edgePadding,
                            end = layout.edgePadding,
                            top = 18.dp,
                            bottom = layout.bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        item {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        item {
                            MythosInputField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Search settings...",
                                shape = RoundedCornerShape(16.dp),
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(18.dp)) },
                                trailingIcon = if (searchQuery.isNotEmpty()) {
                                    {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Clear",
                                            tint = MythosColors.TextMuted,
                                            modifier = Modifier.size(18.dp).clickable { searchQuery = "" },
                                        )
                                    }
                                } else null,
                            )
                        }
                        if (searchQuery.isNotBlank()) {
                            item {
                                if (searchMatches.isEmpty()) {
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        Text(
                                            "No settings matching \"$searchQuery\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MythosColors.TextMuted,
                                            modifier = Modifier.padding(20.dp),
                                        )
                                    }
                                } else {
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        searchMatches.forEachIndexed { idx, cat ->
                                            NuvioNavigationRow(
                                                title = cat.title,
                                                description = pageBreadcrumb(cat),
                                                icon = cat.icon,
                                                accent = tokens.accent,
                                                isTablet = false,
                                                onClick = { navigateTo(cat) },
                                            )
                                            if (idx < searchMatches.lastIndex) {
                                                NuvioGroupDivider(isTablet = false)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            SettingsGroup.entries.forEach { group ->
                                item(key = group.name) {
                                    renderGroupCard(
                                        group = group,
                                        showProfileCardFirst = group == SettingsGroup.YOU,
                                    )
                                }
                            }
                            item {
                                NuvioSettingsFooter(accent = tokens.accent)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleLivePreview(
    fontFamily: SubtitleFontFamily,
    fontSizeSp: Float,
    textColor: Color,
    textOpacity: Float,
    bgOpacity: Float,
    perLine: Boolean,
    edgeStyle: SubtitleEdgeStyle,
    shadowStrength: Float = 0.65f,
) {
    val fam = when (fontFamily) {
        SubtitleFontFamily.SANS_SERIF -> FontFamily.SansSerif
        SubtitleFontFamily.SERIF -> FontFamily.Serif
        SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
        SubtitleFontFamily.DEFAULT -> FontFamily.Default
    }
    val clampedShadow = shadowStrength.coerceIn(0f, 1f)
    val shadow = if (edgeStyle == SubtitleEdgeStyle.DROP_SHADOW || edgeStyle == SubtitleEdgeStyle.OUTLINE) {
        Shadow(
            color = Color.Black.copy(alpha = clampedShadow),
            offset = Offset(1.5f, 1.5f),
            blurRadius = if (edgeStyle == SubtitleEdgeStyle.DROP_SHADOW) (2f + clampedShadow * 8f) else (1f + clampedShadow * 2f),
        )
    } else null
    val previewSp = fontSizeSp.coerceIn(13f, 28f).sp
    val previewBg = Color.Black.copy(alpha = bgOpacity.coerceIn(0f, 1f))
    val previewStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = fam,
        fontSize = previewSp,
        lineHeight = previewSp * 1.25f,
        fontWeight = FontWeight.Medium,
        shadow = shadow,
    )
    val previewFg = textColor.copy(alpha = textOpacity.coerceIn(0.2f, 1f))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF202634), Color(0xFF10121A), Color(0xFF251A24)),
                ),
            )
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (perLine) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf("Live Subtitle Preview", "\"We'll meet beneath the stars.\"").forEach { line ->
                    Text(
                        text = line,
                        textAlign = TextAlign.Center,
                        style = previewStyle,
                        color = previewFg,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(previewBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        } else {
            Text(
                text = "Live Subtitle Preview\n\"We'll meet beneath the stars.\"",
                textAlign = TextAlign.Center,
                style = previewStyle,
                color = previewFg,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(previewBg)
                    .padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
    }
}

private fun computeCacheSizeBytes(context: Context): Long = runCatching {
    val dirs = listOf(File(context.cacheDir, "mythos_subs")) +
        context.cacheDir.listFiles()?.filter { it.name.contains("image") }.orEmpty()
    dirs.sumOf { d -> if (d.exists()) d.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L }
}.getOrDefault(0L)

private fun formatBytesLabel(bytes: Long): String =
    if (bytes >= 1024L * 1024L) "${String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0))} MB"
    else "${bytes / 1024L} KB"

private fun computeCacheSizeLabel(context: Context): String = formatBytesLabel(computeCacheSizeBytes(context))

private fun queryVideoPlayers(context: Context): List<Pair<String, String>> = runCatching {
    val pm = context.packageManager
    val probe = Intent(Intent.ACTION_VIEW).apply { setDataAndType("https://example.invalid/v.mp4".toUri(), "video/*") }
    pm.queryIntentActivities(probe, 0)
        .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
        .distinctBy { it.second }
        .sortedBy { it.first }
}.getOrDefault(emptyList())

@Composable
private fun SliderHeader(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text(value, style = MaterialTheme.typography.labelMedium, color = LocalMythosTokens.current.accent)
    }
}

@Composable
private fun <T> SegmentedSettingBlock(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    showDivider: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 11.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { opt ->
                val isSel = opt == selected
                Text(
                    text = labelOf(opt),
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium),
                    color = if (isSel) Color.Black else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color.White else MythosColors.Mist)
                        .border(0.75.dp, if (isSel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun HubStatusChip(
    label: String,
    accent: Color,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium),
        color = if (highlighted) Color.White else MythosColors.TextSecondary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) accent.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.36f))
            .border(
                0.75.dp,
                if (highlighted) accent.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun BulkActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MythosColors.Mist)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
    }
}

@Composable
private fun CatalogOrderButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = if (enabled) Color.White else MythosColors.TextMuted.copy(alpha = 0.4f),
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) MythosColors.Mist else Color.Transparent)
            .border(0.75.dp, if (enabled) MythosColors.HairlineSubtle else Color.White.copy(alpha = 0.04f), RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun CatalogOrderIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (enabled) MythosColors.Mist else Color.Transparent)
            .border(0.75.dp, if (enabled) MythosColors.HairlineSubtle else Color.White.copy(alpha = 0.04f), RoundedCornerShape(7.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) Color.White else MythosColors.TextMuted.copy(alpha = 0.35f),
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun StatusTag(configured: Boolean, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (configured) accent.copy(alpha = 0.16f) else MythosColors.Mist)
            .border(0.75.dp, if (configured) accent.copy(alpha = 0.42f) else MythosColors.HairlineSubtle, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        if (configured) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
        }
        Text(
            text = if (configured) "Configured" else "Not set",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = if (configured) accent else MythosColors.TextMuted,
        )
    }
}

@Composable
private fun <T> SegmentedColorSettingBlock(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    colorOf: (T) -> Color,
    showDivider: Boolean = true,
    onSelect: (T) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 11.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { opt ->
                val isSel = opt == selected
                val swatch = colorOf(opt)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) Color.White else MythosColors.Mist)
                        .border(0.75.dp, if (isSel) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(0.75.dp, if (isSel) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.35f), CircleShape),
                    )
                    Text(
                        text = labelOf(opt),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium),
                        color = if (isSel) Color.Black else Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun ByoKeyField(
    label: String,
    value: String,
    storedValue: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    showDivider: Boolean = true,
    helperText: String? = null,
    onSave: (String) -> Unit,
) {
    val tokens = LocalMythosTokens.current
    val isDirty = value.trim() != storedValue.trim()
    val isSaved = storedValue.isNotBlank() && !isDirty
    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
            when {
                isDirty -> Text(
                    "Unsaved",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFF5C518),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFF5C518).copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                isSaved -> StatusTag(configured = true, accent = tokens.accent)
            }
        }
        if (!helperText.isNullOrBlank()) {
            Text(helperText, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted)
        }
        MythosInputField(value = value, onValueChange = onValueChange, placeholder = placeholder)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { onSave(value.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(if (storedValue.isBlank()) "Save" else "Update")
            }
            if (value.isNotBlank() || storedValue.isNotBlank()) {
                TextButton(
                    onClick = {
                        onValueChange("")
                        onSave("")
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
private fun SettingSectionLabel(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
        color = MythosColors.TextMuted,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingRow(title: String, value: String, showDivider: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(top = 13.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(end = 10.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(13.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, showDivider: Boolean = true, onToggle: (Boolean) -> Unit) {
    val tokens = LocalMythosTokens.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = tokens.accent,
                    checkedBorderColor = tokens.accent,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                    uncheckedTrackColor = MythosColors.Mist,
                    uncheckedBorderColor = MythosColors.HairlineSubtle,
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

