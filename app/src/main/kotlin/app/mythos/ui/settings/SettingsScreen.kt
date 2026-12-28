package app.mythos.ui.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.Code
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
import androidx.compose.runtime.key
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.designsystem.components.DockOrbTone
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
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosStrings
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
import app.mythos.core.model.InternalPlayerEngine
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.DiscoverLayoutMode
import app.mythos.core.model.DohProvider
import app.mythos.core.model.DownloadResolutionOption
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.TrackingSourceOption
import app.mythos.core.model.AnimeIdPreference
import app.mythos.core.model.AppFontOption
import app.mythos.core.model.AppLanguageOption
import app.mythos.core.model.StreamBadgePosition
import app.mythos.core.model.CwCardStyle
import app.mythos.core.model.CwClickAction
import app.mythos.core.model.CwSortMode
import app.mythos.core.model.MetaBackgroundMode
import app.mythos.core.model.RewatchTrackMode
import app.mythos.core.model.DownmixChannels
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.PlayerPreferenceMode
import app.mythos.core.model.StreamAutoSelectMode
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
                        supportsGenre = cat.supportsGenre(),
                        requiresGenreOnly = cat.requiresGenreOnly(),
                        genres = cat.genreOptions(),
                        defaultGenre = cat.requiredGenreDefault() ?: cat.requiredExtraDefaults().entries
                            .firstOrNull { it.key.equals("genre", true) }?.value,
                        manifestId = addon.manifest.id,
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
    fun setInternalPlayerEngine(e: InternalPlayerEngine) = viewModelScope.launch { repo.setInternalPlayerEngine(e) }
    fun setMpvHardwareDecodeMode(m: MpvHardwareDecodeMode) = viewModelScope.launch { repo.setMpvHardwareDecodeMode(m) }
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
    fun updateExtended(transform: (NuvioExtendedSettings) -> NuvioExtendedSettings) {
        viewModelScope.launch { repo.updateExtended(transform) }
    }
    fun toggleMovieRecommendations(v: Boolean) = viewModelScope.launch { repo.setMovieRecommendations(v) }
    suspend fun exportBackupJson(includeSensitive: Boolean): String = repo.exportBackupJson(BuildConfig.VERSION_NAME, includeSensitive)
    suspend fun importBackupJson(rawJson: String): Result<Int> = repo.importBackupJson(rawJson)
    fun resetAll() = viewModelScope.launch { repo.resetAll() }
}

/**
 * Full NuvioMobile-Enhanced Settings screen ported onto MYTHOS preferences & ViewModel:
 * 72/84dp profile card with accent ring, 5 rounded grouped cards (You / Look / Watch / Services / System),
 * indented text-aligned dividers, collapsible Theme picker, nested Playback & Integrations sub-pages,
 * instant cross-page search, two-pane tablet sidebar, and local crash log viewer.
 */
/**
 * The background modes a stream list can use. Dominant Color paints the page one flat colour, which
 * is right for a detail page and wrong for a dense list of links.
 */
private val STREAM_BACKGROUND_MODES = listOf(MetaBackgroundMode.NORMAL, MetaBackgroundMode.CINEMATIC)

@OptIn(ExperimentalLayoutApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun SettingsScreen(
    prefs: MythosAppPreferences,
    onOpenLiveTv: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenAddons: () -> Unit = {},
    onOpenPlugins: () -> Unit = {},
    onOpenAiProviders: () -> Unit = {},
    onOpenCollectionFolder: (collectionId: String, folderId: String) -> Unit = { _, _ -> },
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalMythosTokens.current
    val strings = LocalMythosStrings.current
    val layout = LocalMythosLayout.current
    val focusManager = LocalFocusManager.current
    val isTablet = layout.isExpanded
    val phoneRootListState = rememberLazyListState()
    val tabletRootListState = rememberLazyListState()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scrollBottomPadding = layout.bottomContentPadding + navBarBottomPadding + 16.dp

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
    var phoneFilterGroup by rememberSaveable { mutableStateOf<SettingsGroup?>(null) }
    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var layoutStreamsOrigin by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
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

    val ext = prefs.extended
    var streamRegexDraft by remember(ext.streamRegexPattern) { mutableStateOf(ext.streamRegexPattern) }
    var animeSkipClientDraft by remember(ext.animeSkipClientId) { mutableStateOf(ext.animeSkipClientId) }
    var introDbKeyDraft by remember(ext.introDbApiKey) { mutableStateOf(ext.introDbApiKey) }
    var mdbListKeyDraft by remember(ext.mdbListApiKey) { mutableStateOf(ext.mdbListApiKey) }
    var omdbKeyDraft by remember(ext.omdbApiKey) { mutableStateOf(ext.omdbApiKey) }
    var tmdbLangDraft by remember(ext.tmdbPreferredLanguage) { mutableStateOf(ext.tmdbPreferredLanguage) }
    var secSubLangDraft by remember(ext.subtitleSecondaryLanguage) { mutableStateOf(ext.subtitleSecondaryLanguage) }
    var volBoostDraft by remember(prefs.player.volumeBoostPercent) { mutableFloatStateOf(prefs.player.volumeBoostPercent.toFloat()) }
    var subFontDraft by remember(prefs.subtitles.fontSizeSp) { mutableFloatStateOf(prefs.subtitles.fontSizeSp) }
    var subTextOpacityDraft by remember(prefs.subtitles.textOpacity) { mutableFloatStateOf(prefs.subtitles.textOpacity) }
    var subOpacityDraft by remember(prefs.subtitles.backgroundOpacity) { mutableFloatStateOf(prefs.subtitles.backgroundOpacity) }
    var subOffsetDraft by remember(prefs.subtitles.bottomPaddingFraction) { mutableFloatStateOf(prefs.subtitles.bottomPaddingFraction) }
    var subShadowDraft by remember(prefs.subtitles.shadowStrength) { mutableFloatStateOf(prefs.subtitles.shadowStrength) }
    var subBlurDraft by remember(prefs.subtitles.outlineBlurRadius) { mutableFloatStateOf(prefs.subtitles.outlineBlurRadius) }

    fun navigateTo(cat: SettingsCategory?, fromLayoutStreams: Boolean = false) {
        focusManager.clearFocus()
        layoutStreamsOrigin = (cat == SettingsCategory.STREAMS && fromLayoutStreams)
        selectedCategory = cat
        if (cat != null) {
            selectedGroup = if (layoutStreamsOrigin) SettingsGroup.LOOK else cat.group
        }
    }

    fun navigateBack() {
        focusManager.clearFocus()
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
        return if (parent != null) "${parent.localizedTitle(strings)} › ${cat.localizedTitle(strings)}" else cat.group.localizedLabel(strings)
    }

    fun dynamicSummary(cat: SettingsCategory): String = when (cat) {
        SettingsCategory.ACCOUNT -> "$watchedCount watched · $watchTimeText · $savedCount saved"
        SettingsCategory.APPEARANCE -> "${prefs.accentTheme.label.substringBefore(" ")} · ${prefs.backgroundMode.label} · ${prefs.glassIntensity.label}"
        SettingsCategory.LAYOUT -> "Home, streams, detail page, and navigation bar."
        SettingsCategory.HERO -> {
            val src = CatalogOrganizer.heroSources(prefs.catalogConfig)
            val srcText = if (src.isEmpty()) "Automatic source" else "${src.size} catalog${if (src.size == 1) "" else "s"}"
            "$srcText · ${CatalogOrganizer.heroItemLimit(prefs.catalogConfig)} titles · " +
                if (prefs.heroAutoAdvance) "every ${CatalogOrganizer.heroAdvanceSeconds(prefs.catalogConfig)}s" else "manual"
        }
        SettingsCategory.LAYOUT_HOME -> "${prefs.heroStyle.label}${if (prefs.catalogConfig.heroBackdropsOnly) " · Backdrops" else ""}${if (prefs.catalogConfig.maxItemsPerRail > 0) " · ${prefs.catalogConfig.maxItemsPerRail}/rail" else ""}"
        SettingsCategory.LAYOUT_CW -> "${ext.cwCardStyle.label} · ${ext.cwSortMode.label}"
        SettingsCategory.LAYOUT_POSTER -> "${ext.effectiveGlobalPosterShape(prefs.landscapeGrid).label} · ${ext.posterCornerRadiusDp}dp · Depth ${if (ext.cardDepthEnabled) ext.cardDepthSheen.label else "off"}"
        SettingsCategory.LAYOUT_DETAILS -> "Icon row ${if (prefs.iconActionRow) "on" else "off"} · Download ${if (prefs.showDownloadButton) "on" else "off"}"
        SettingsCategory.LAYOUT_NAV -> "${if (prefs.extended.navDockTransparent) "Transparent" else "Solid"} dock · ${prefs.extended.navDockWidthPercent}% wide · orb ${prefs.extended.navOrbSizeDp}dp ${DockOrbTone.byIndex(prefs.extended.navOrbToneIndex).label} · Live TV tab ${if (prefs.showLiveTvInDock) "shown" else "hidden"}"
        SettingsCategory.CONTENT_DISCOVERY -> "Manage search, addons, Live TV and home catalogs."
        SettingsCategory.SEARCH -> "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}${if (prefs.recentSearchesEnabled) " · ${prefs.recentSearches.size} recent" else " · History off"}"
        SettingsCategory.CATALOGS -> "$shownCatalogCount visible / ${orderedCatalogs.size} catalogs · ${prefs.customCatalogs.size} custom"
        SettingsCategory.COLLECTIONS -> "${ext.collections.size} collection(s) · ${ext.collections.sumOf { it.folders.size }} folder(s)"
        SettingsCategory.PLAYBACK -> "Player, subtitles, audio, skip and auto-play."
        SettingsCategory.PLAYBACK_PLAYER -> "${prefs.player.decoderMode.shortLabel} · ${prefs.defaultPlaybackSpeed}× · ${prefs.player.seekPrecision.shortLabel}"
        SettingsCategory.STREAMS -> "${prefs.defaultStreamSortMode.name.replace("_", " ")} · Max ${prefs.maxResolutionCap.label}${if (prefs.smartAutoPlay) " · Auto-play" else ""}"
        SettingsCategory.PLAYBACK_UP_NEXT -> "Card ${if (prefs.player.nextEpisodePromptEnabled) "on" else "off"} · Auto-play ${if (prefs.player.autoPlayNextEpisode) "on" else "off"}"
        SettingsCategory.PLAYBACK_SKIP -> "Detect ${if (prefs.player.skipIntroEnabled) "on" else "off"} · Intro ${if (prefs.player.autoSkipIntro) "auto" else "manual"}"
        SettingsCategory.PLAYBACK_INTERFACE -> "${if (prefs.player.glassButtons) "Frosted Glass" else "Nuvio Clean"} · ${prefs.player.controlsAutoHideSec}s hide · ${prefs.player.toolbarAlignment.label}"
        SettingsCategory.AUDIO -> "${prefs.preferredAudioLanguage.uppercase()} · Boost ${prefs.player.volumeBoostPercent}% · ${prefs.player.nightMode.name.lowercase().replaceFirstChar(Char::uppercase)}"
        SettingsCategory.SUBTITLES -> "${prefs.subtitles.fontFamily.label} · ${prefs.subtitles.fontSizeSp.roundToInt()}sp · ${prefs.subtitles.edgeStyle.label}"
        SettingsCategory.PLAYBACK_VIDEO -> "${ext.decoderPriority.label} · DV7 ${if (ext.dv7ToHevcFallback) "fallback" else "off"}"
        SettingsCategory.PLAYBACK_BUFFER -> "${prefs.player.bufferProfile.shortLabel} · ${prefs.player.transportMode.shortLabel}${if (ext.vodDiskCacheEnabled) " · Disk cache" else ""}"
        SettingsCategory.DOWNLOADS -> "${if (prefs.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} · Movies/${prefs.downloadSubfolder.ifBlank { "MYTHOS" }}"
        SettingsCategory.INTEGRATIONS -> {
            val n = listOf(prefs.webDavUrl, prefs.jellyfinUrl, prefs.tmdbApiKey, ext.mdbListApiKey, ext.omdbApiKey).count { it.isNotBlank() }
            "$n / 5 services configured · DoH ${prefs.dohProvider.label.substringBefore(" ")}"
        }
        SettingsCategory.INTEGRATIONS_WEBDAV -> if (prefs.webDavUrl.isNotBlank()) "Configured" else "Not configured"
        SettingsCategory.INTEGRATIONS_JELLYFIN -> if (prefs.jellyfinUrl.isNotBlank()) "Configured" else "Not configured"
        SettingsCategory.INTEGRATIONS_TMDB -> if (prefs.tmdbApiKey.isNotBlank() && ext.tmdbEnabled) "Active" else "Addons only"
        SettingsCategory.INTEGRATIONS_MDBLIST -> if (ext.mdbListEnabled && ext.mdbListApiKey.isNotBlank()) "Active" else "Off"
        SettingsCategory.INTEGRATIONS_OMDB -> if (ext.omdbApiKey.isNotBlank()) "Configured" else "Not configured"
        SettingsCategory.LIVETV_NETWORK -> "DoH ${prefs.dohProvider.label.substringBefore(" ")} · EPG ${if (prefs.epgAutoDetect) "auto" else "manual"}"
        SettingsCategory.TRACKING -> {
            val n = listOf(prefs.traktClientId, prefs.anilistToken, prefs.wetrakrKey, prefs.publicMetaDbKey).count { it.isNotBlank() }
            "$n / 4 keys saved locally"
        }
        SettingsCategory.NOTIFICATIONS -> if (ext.episodeReleaseAlertsEnabled) "Alerts on" else "Alerts off"
        SettingsCategory.ADVANCED -> "Cache $cacheSizeLabel · ${if (crashLogText != null) "Crash log saved" else "No crashes"}"
        SettingsCategory.DEBUG_LOGS -> if (crashLogText != null) "Crash report available" else "No logs"
        SettingsCategory.ABOUT -> "v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}) · Media3 + MPV"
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
        val players = remember { queryVideoPlayers(context).distinctBy { it.second } }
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
    fun renderGroupCard(group: SettingsGroup, showGroupHeader: Boolean = false) {
        // No profile card on top of the list. Which profile is active is a fact about the account,
        // and it is stated once, inside Account, instead of in front of every category.
        val groupItems = remember(group) {
            SettingsCategory.entries.filter { it.parent == null && it.group == group }.sortedBy { it.rootOrder }
        }
        val cardContent: @Composable () -> Unit = {
            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                groupItems.forEachIndexed { idx, cat ->
                    val statusBadge = when (cat) {
                        SettingsCategory.ABOUT -> "v${BuildConfig.VERSION_NAME}"
                        SettingsCategory.NOTIFICATIONS -> if (ext.episodeReleaseAlertsEnabled) "On" else null
                        SettingsCategory.PLAYBACK -> if (ext.animeUpscaleEnabled || ext.animeLineSharpenEnabled) "Anime ON" else null
                        SettingsCategory.INTEGRATIONS -> {
                            val active = listOf(
                                prefs.webDavUrl.isNotBlank(),
                                prefs.jellyfinUrl.isNotBlank(),
                                prefs.tmdbApiKey.isNotBlank(),
                                ext.mdbListApiKey.isNotBlank(),
                                ext.omdbApiKey.isNotBlank(),
                            ).count { it }
                            if (active > 0) "$active active" else null
                        }
                        else -> null
                    }
                    NuvioNavigationRow(
                        title = cat.localizedTitle(strings),
                        description = cat.description,
                        icon = cat.icon,
                        isTablet = isTablet,
                        badge = statusBadge,
                        onClick = { navigateTo(cat) },
                    )
                    if (idx < groupItems.lastIndex) {
                        NuvioGroupDivider(isTablet = isTablet)
                    }
                }
            }
        }
        if (showGroupHeader) {
            NuvioSettingsSection(title = group.localizedLabel(strings), isTablet = isTablet) {
                cardContent()
            }
        } else {
            cardContent()
        }
    }

    @Composable
    fun renderCategoryContent(activeCat: SettingsCategory) {
        val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
        val horizPad = if (isTablet) {
            // 760dp readable column, centred: (screen - 760) / 2, never tighter than 36dp.
            ((screenWidthDp - 760.dp) / 2).coerceAtLeast(36.dp)
        } else {
            layout.edgePadding
        }
        val catListState = rememberLazyListState()
        val addonGroups = remember(orderedCatalogs) {
            orderedCatalogs.map { it.addonId to it.addonName }.distinctBy { it.first }
        }
        val shownCatalogs = remember(orderedCatalogs, prefs.catalogConfig) {
            orderedCatalogs.filter { it.key !in prefs.catalogConfig.hiddenKeys }
        }
        val filteredCatalogs = remember(orderedCatalogs, prefs.catalogConfig, catalogFilterQuery, catalogAddonFilter) {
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
        // Tablet polish: keep setting rows readable on big screens by capping the content column
        // and centring it with generous gutters instead of stretching rows edge to edge.
        LazyColumn(
            state = catListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizPad,
                end = horizPad,
                top = if (isTablet) 24.dp else 16.dp,
                bottom = scrollBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(if (isTablet) 20.dp else 16.dp),
        ) {
            item(key = "header_${activeCat.name}") {
                NuvioPageHeader(
                    title = activeCat.localizedTitle(strings),
                    subtitle = pageBreadcrumb(activeCat),
                    isTablet = isTablet,
                    onBack = { navigateBack() },
                )
            }

            when (activeCat) {
                SettingsCategory.ACCOUNT -> {
                    item(key = "account_0") {
                        NuvioProfileCard(
                            profileName = profileName,
                            profileColor = profileColor,
                            subtitle = "Active Profile · Tap to switch or edit",
                            accent = tokens.accent,
                            isTablet = isTablet,
                            onClick = onOpenProfiles,
                        )
                    }
                    item(key = "account_1") {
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
                    item(key = "account_2") {
                        NuvioSettingsSection(title = "Quick Status", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Installed Addons & Catalogs",
                                    description = "$activeAddonCount addons · $shownCatalogCount visible catalogs",
                                    icon = Icons.Rounded.Extension,
                                    isTablet = isTablet,
                                    onClick = onOpenAddons,
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Manage Profiles",
                                    description = "${profiles.size} profile${if (profiles.size == 1) "" else "s"} on this device",
                                    icon = Icons.Rounded.People,
                                    isTablet = isTablet,
                                    onClick = onOpenProfiles,
                                )

                            }
                        }
                    }
                }

                SettingsCategory.APPEARANCE -> {
                    item(key = "appearance_0") {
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
                    item(key = "appearance_1") {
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
                    item(key = "appearance_2") {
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
                                    ) { viewModel.setGlass(it) }
                                    ToggleRow("AMOLED Black", prefs.backgroundMode == BackgroundMode.AMOLED) { on ->
                                        viewModel.setBackgroundMode(if (on) BackgroundMode.AMOLED else BackgroundMode.DEEP_DARK)
                                    }
                                    ToggleRow("Liquid Glass Effects", prefs.glassIntensity != GlassUiIntensity.OFF, showDivider = false) { on ->
                                        viewModel.setGlass(if (on) GlassUiIntensity.BALANCED else GlassUiIntensity.OFF)
                                    }
                                }
                            }
                        }
                    }
                    item(key = "appearance_3") {
                        NuvioSettingsSection(title = strings.languageAndFont, isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    NuvioChipGroup("App Language", AppLanguageOption.entries, ext.appLanguage, { it.label }, tokens.accent) { v ->
                                        viewModel.updateExtended { it.copy(appLanguage = v) }
                                    }
                                    NuvioChipGroup("App Font", AppFontOption.entries, ext.appFont, { it.label }, tokens.accent, showDivider = false) { v ->
                                        viewModel.updateExtended { it.copy(appFont = v) }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT -> {
                    item(key = "layout_home_cards") {
                        NuvioSettingsSection(title = "Home & Cards", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Home Layout",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_HOME),
                                    icon = Icons.Rounded.Home,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_HOME) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Continue Watching",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_CW),
                                    icon = Icons.Rounded.ViewStream,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_CW) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Poster Card Style",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_POSTER),
                                    icon = SettingsCategory.LAYOUT_POSTER.icon,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_POSTER) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Dynamic Artwork Background",
                                    description = "Tint Home background from the featured hero artwork.",
                                    checked = prefs.dynamicBackground,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleDynamicBg(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow(
                                    title = "Catalog Rail Accent Underline",
                                    description = "Subtle accent bar below Home catalog headers.",
                                    checked = prefs.catalogAccentUnderline,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleAccentUnderline(it) },
                                )
                            }
                        }
                    }
                    item(key = "layout_screens_nav") {
                        NuvioSettingsSection(title = "Screens & Navigation", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Streams & Badges",
                                    description = "Custom stream badge rules, background mode and sorting.",
                                    icon = Icons.Rounded.AutoAwesome,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.STREAMS, fromLayoutStreams = true) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Detail Page",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_DETAILS),
                                    icon = Icons.Rounded.Tune,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_DETAILS) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Navigation Bar",
                                    description = dynamicSummary(SettingsCategory.LAYOUT_NAV),
                                    icon = Icons.Rounded.ViewCarousel,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.LAYOUT_NAV) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.HERO -> {
                    item(key = "hero_billboard") {
                        NuvioSettingsSection(title = "Billboard", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Show Hero Section", ext.showHeroSection) { v ->
                                        viewModel.updateExtended { it.copy(showHeroSection = v) }
                                    }
                                    SegmentedSettingBlock("Hero Style", HeroStyle.entries, prefs.heroStyle, { it.label }) { viewModel.setHeroStyle(it) }
                                    // How many titles the billboard is allowed to rotate through. The
                                    // old build always took six, with no way to ask for fewer or more.
                                    val storedHeroItems = CatalogOrganizer.heroItemLimit(prefs.catalogConfig)
                                    SegmentedSettingBlock(
                                        "Titles in Rotation",
                                        // Whatever is stored stays selectable, so a value clamped from
                                        // an old config never leaves the track with nothing lit.
                                        (listOf(3, 4, 5, 6, 8, 10, 12) + storedHeroItems).distinct().sorted(),
                                        storedHeroItems,
                                        { "$it" },
                                    ) { v -> viewModel.saveCatalogConfig(prefs.catalogConfig.copy(heroItemLimit = v)) }
                                    ToggleRow("Auto-Advance", prefs.heroAutoAdvance) { viewModel.toggleHeroAutoAdvance(it) }
                                    if (prefs.heroAutoAdvance) {
                                        val storedAdvance = CatalogOrganizer.heroAdvanceSeconds(prefs.catalogConfig)
                                        SegmentedSettingBlock(
                                            "Advance Every",
                                            (listOf(3, 5, 7, 10, 15) + storedAdvance).distinct().sorted(),
                                            storedAdvance,
                                            { "${it}s" },
                                        ) { v -> viewModel.saveCatalogConfig(prefs.catalogConfig.copy(heroAdvanceSeconds = v)) }
                                    }
                                    ToggleRow("Widescreen Backdrops Only", prefs.catalogConfig.heroBackdropsOnly, showDivider = false) { enabled ->
                                        viewModel.saveCatalogConfig(prefs.catalogConfig.copy(heroBackdropsOnly = enabled))
                                    }
                                }
                            }
                        }
                    }
                    item(key = "hero_trailer") {
                        NuvioSettingsSection(title = "Trailer Behind The Billboard", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Hero Trailer Playback", ext.heroTrailerPlayback) { v -> viewModel.updateExtended { it.copy(heroTrailerPlayback = v) } }
                                    ToggleRow("Start Trailer With Sound", ext.heroTrailerStartUnmuted) { v -> viewModel.updateExtended { it.copy(heroTrailerStartUnmuted = v) } }
                                    SegmentedSettingBlock("Trailer Start Delay", listOf(1, 2, 3, 5, 8), ext.heroTrailerStartDelaySec, { "${it}s" }, showDivider = false) { v ->
                                        viewModel.updateExtended { it.copy(heroTrailerStartDelaySec = v) }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "hero_tint") {
                        NuvioSettingsSection(title = "Ambience", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Dynamic Hero Background Tint", prefs.dynamicBackground, showDivider = false) { viewModel.toggleDynamicBg(it) }
                                }
                            }
                        }
                    }
                    val heroChosen = CatalogOrganizer.heroSources(prefs.catalogConfig)
                    item(key = "hero_source_header") {
                        NuvioSettingsSection(
                            title = "Hero Source",
                            isTablet = isTablet,
                            badge = if (heroChosen.isEmpty()) "Automatic" else "${heroChosen.size} selected",
                        ) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Automatic first: the app samples every catalog on Home itself.
                                    HeroSourceRow(
                                        title = "Automatic",
                                        subtitle = "Take titles from every catalog, widescreen art first",
                                        selected = heroChosen.isEmpty(),
                                        accent = tokens.accent,
                                        isTablet = isTablet,
                                        icon = Icons.Rounded.AutoAwesome,
                                    ) {
                                        viewModel.saveCatalogConfig(CatalogOrganizer.clearHeroSources(prefs.catalogConfig))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = if (isTablet) 18.dp else 14.dp)
                                            .height(0.6.dp)
                                            .background(Color.White.copy(alpha = 0.07f)),
                                    )
                                    Text(
                                        text = "Or feed the billboard from catalogs you choose — more than one is allowed.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = if (isTablet) 18.dp else 14.dp, vertical = 10.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = if (isTablet) 14.dp else 10.dp)
                                            .padding(bottom = 8.dp),
                                    ) {
                                        MythosInputField(
                                            value = catalogFilterQuery,
                                            onValueChange = { catalogFilterQuery = it },
                                            placeholder = "Filter catalogs by name or addon…",
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(16.dp))
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    itemsIndexed(
                        items = orderedCatalogs.filter { ref ->
                            catalogFilterQuery.isBlank() || run {
                                val q = catalogFilterQuery.trim().lowercase()
                                CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig).lowercase().contains(q) ||
                                    ref.addonName.lowercase().contains(q) ||
                                    ref.originalName.lowercase().contains(q)
                            }
                        },
                        key = { _, ref -> "hero_src_${ref.key}" },
                    ) { _, ref ->
                        HeroSourceRow(
                            title = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig),
                            subtitle = "${ref.addonName} · ${CatalogOrganizer.typeLabel(ref.type)}",
                            selected = ref.key in heroChosen,
                            accent = tokens.accent,
                            isTablet = isTablet,
                        ) {
                            viewModel.saveCatalogConfig(CatalogOrganizer.toggleHeroSource(ref.key, prefs.catalogConfig))
                        }
                    }
                    if (heroChosen.isNotEmpty()) {
                        item(key = "hero_source_clear") {
                            BulkActionChip(label = "Back to Automatic", icon = Icons.Rounded.AutoAwesome) {
                                viewModel.saveCatalogConfig(CatalogOrganizer.clearHeroSources(prefs.catalogConfig))
                                cacheNotice = "Hero billboard is back on automatic selection."
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_HOME -> {
                    item(key = "layout_home_1") {
                        NuvioSettingsSection(title = "Catalog Rails & Cards", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Catalog Rail Accent Underline", prefs.catalogAccentUnderline) { viewModel.toggleAccentUnderline(it) }
                                    ToggleRow("Landscape Catalog Grid (16:9)", ext.effectiveGlobalPosterShape(prefs.landscapeGrid) == app.mythos.core.model.GlobalPosterShapeMode.WIDE) { on ->
                                        viewModel.toggleLandscapeGrid(on)
                                        viewModel.updateExtended {
                                            it.copy(
                                                globalPosterShapeMode = if (on) app.mythos.core.model.GlobalPosterShapeMode.WIDE else app.mythos.core.model.GlobalPosterShapeMode.AUTO,
                                                posterShapeMode = if (on) app.mythos.core.model.CollectionTileShape.WIDE else app.mythos.core.model.CollectionTileShape.POSTER,
                                                posterLandscapeEnabled = on,
                                            )
                                        }
                                    }
                                    ToggleRow("Collection Folders: Show Type Suffix", ext.showCatalogType) { v -> viewModel.updateExtended { it.copy(showCatalogType = v) } }
                                    ToggleRow("Hide Unreleased Content", ext.hideUnreleasedContent) { v -> viewModel.updateExtended { it.copy(hideUnreleasedContent = v) } }
                                    ToggleRow("Keep Home Focused", ext.keepHomeFocused) { v -> viewModel.updateExtended { it.copy(keepHomeFocused = v) } }
                                    ToggleRow("Follow Addons Order", ext.followAddonsOrder) { v -> viewModel.updateExtended { it.copy(followAddonsOrder = v) } }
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
                    item(key = "layout_cw_0") {
                        NuvioSettingsSection(title = "Card Display", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow("Show Continue Watching", "Display the Continue Watching rail on Home.", ext.showContinueWatching, tokens.accent, isTablet) { v -> viewModel.updateExtended { it.copy(showContinueWatching = v) } }
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow("Show Title on Card", "Display movie or series title below Continue Watching artwork.", prefs.cwShowTitle, tokens.accent, isTablet) { viewModel.toggleCwShowTitle(it) }
                                NuvioPlainDivider(isTablet = isTablet)
                                NuvioSwitchRow("Show Badge on Card", "Display episode or progress badges on Continue Watching cards.", prefs.cwShowBadge, tokens.accent, isTablet) { viewModel.toggleCwShowBadge(it) }
                                NuvioPlainDivider(isTablet = isTablet)
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    NuvioChipGroup("Card Style", CwCardStyle.entries, ext.cwCardStyle, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(cwCardStyle = v) } }
                                    NuvioChipGroup("On Select", CwClickAction.entries, ext.cwClickAction, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(cwClickAction = v) } }
                                    NuvioChipGroup("Sort Order", CwSortMode.entries, ext.cwSortMode, { it.label }, tokens.accent, showDivider = false) { v -> viewModel.updateExtended { it.copy(cwSortMode = v) } }
                                }
                            }
                        }
                    }
                    item(key = "layout_cw_1") {
                        NuvioSettingsSection(title = "Episodes & Spoilers", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Prefer Episode Thumbnails", ext.cwUseEpisodeThumbnails) { v -> viewModel.updateExtended { it.copy(cwUseEpisodeThumbnails = v) } }
                                    ToggleRow("Calendar Episode Thumbnails", ext.cwUseEpisodeThumbnailsCalendar) { v -> viewModel.updateExtended { it.copy(cwUseEpisodeThumbnailsCalendar = v) } }
                                    ToggleRow("Next Up From Furthest Episode", ext.cwNextUpFromFurthest) { v -> viewModel.updateExtended { it.copy(cwNextUpFromFurthest = v) } }
                                    ToggleRow("Show Unaired Next Up", ext.cwShowUnairedNextUp) { v -> viewModel.updateExtended { it.copy(cwShowUnairedNextUp = v) } }
                                    ToggleRow("Show Premieres", ext.cwShowPremieres) { v -> viewModel.updateExtended { it.copy(cwShowPremieres = v) } }
                                    ToggleRow("Blur Unwatched Thumbnails", ext.cwBlurUnwatched) { v -> viewModel.updateExtended { it.copy(cwBlurUnwatched = v) } }
                                    ToggleRow("Blur Calendar Thumbnails", ext.cwBlurCalendar) { v -> viewModel.updateExtended { it.copy(cwBlurCalendar = v) } }
                                    ToggleRow("Resume Prompt on Launch", ext.cwResumePromptOnLaunch, showDivider = false) { v -> viewModel.updateExtended { it.copy(cwResumePromptOnLaunch = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_POSTER -> {
                    item(key = "layout_poster_0") {
                        NuvioPosterCustomizationContent(
                            ext = ext,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            legacyLandscapeGrid = prefs.landscapeGrid,
                            onLandscapeFlagChanged = viewModel::toggleLandscapeGrid,
                            onUpdate = viewModel::updateExtended,
                            onNotice = { cacheNotice = it },
                        )
                    }
                }

                SettingsCategory.LAYOUT_DETAILS -> {
                    item(key = "layout_details_0") {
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
                                NuvioPlainDivider(isTablet = isTablet)
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    NuvioChipGroup("Background Mode", MetaBackgroundMode.entries, ext.metaBackgroundMode, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(metaBackgroundMode = v) } }
                                    Text(
                                        text = "Normal: the artwork stays where it belongs, sharp at the top of the page. " +
                                            "Cinematic: the same artwork, blurred and stretched behind the whole page. " +
                                            "Dominant Color: the page painted with the artwork's own colour.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                    )
                                    ToggleRow("Poster Transition Animation", ext.metaPosterTransition) { v -> viewModel.updateExtended { it.copy(metaPosterTransition = v) } }
                                    ToggleRow("Blur Unwatched Episodes", ext.metaBlurUnwatchedEpisodes) { v -> viewModel.updateExtended { it.copy(metaBlurUnwatchedEpisodes = v) } }
                                    ToggleRow("Tab Layout", ext.metaTabLayout) { v -> viewModel.updateExtended { it.copy(metaTabLayout = v) } }
                                    ToggleRow("Shuffle Episode Button", ext.metaShowShuffle) { v -> viewModel.updateExtended { it.copy(metaShowShuffle = v) } }
                                    ToggleRow("Detail Hero Trailer Playback", ext.metaHeroTrailerPlayback) { v -> viewModel.updateExtended { it.copy(metaHeroTrailerPlayback = v) } }
                                    ToggleRow("Start Trailer With Sound", ext.metaTrailerStartUnmuted) { v -> viewModel.updateExtended { it.copy(metaTrailerStartUnmuted = v) } }
                                    SegmentedSettingBlock("Trailer Start Delay", listOf(1, 2, 3, 5, 8), ext.metaTrailerStartDelaySec, { "${it}s" }, showDivider = false) { v ->
                                        viewModel.updateExtended { it.copy(metaTrailerStartDelaySec = v) }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LAYOUT_NAV -> {
                    item(key = "layout_nav_0") {
                        NuvioSettingsSection(title = "Navigation Bar", isTablet = isTablet) {
                            NavDockTuningCard(
                                ext = ext,
                                accent = tokens.accent,
                                isTablet = isTablet,
                                surfaceColor = tokens.surfaceColor,
                                showLiveTv = prefs.showLiveTvInDock,
                                onUpdate = viewModel::updateExtended,
                            )
                            Spacer(Modifier.height(12.dp))
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    // One dock for every device — no top bar, no side rail, no floating
                                    // handle. What is left is the finish, and the bar's own size.
                                    SegmentedSettingBlock(
                                        title = "Dock Finish",
                                        options = listOf(false, true), // solid, transparent
                                        selected = ext.navDockTransparent,
                                        labelOf = { transparent -> if (transparent) "Transparent" else "Solid" },
                                    ) { v -> viewModel.updateExtended { it.copy(navDockTransparent = v) } }
                                    ToggleRow("Show Live TV Tab", prefs.showLiveTvInDock) { viewModel.toggleLiveTvInDock(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.CONTENT_DISCOVERY -> {
                    item(key = "content_discovery_0") {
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
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.SEARCH) },
                                )
                            }
                        }
                    }
                    item(key = "content_discovery_1") {
                        NuvioSettingsSection(title = "Sources", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Addons",
                                    description = "$activeAddonCount installed addon${if (activeAddonCount == 1) "" else "s"} · Manage Stremio v3 addons",
                                    icon = Icons.Rounded.Extension,
                                    isTablet = isTablet,
                                    onClick = onOpenAddons,
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "JS Plugins",
                                    description = "Nuvio QuickJS scraper repositories & local providers",
                                    icon = Icons.Rounded.Code,
                                    isTablet = isTablet,
                                    onClick = onOpenPlugins,
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Live TV",
                                    description = "Open IPTV playlists, Xtream & Stalker providers.",
                                    icon = Icons.Rounded.LiveTv,
                                    isTablet = isTablet,
                                    onClick = onOpenLiveTv,
                                )

                            }
                        }
                    }
                    item(key = "content_discovery_2") {
                        NuvioSettingsSection(title = "Home", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Catalogs",
                                    description = dynamicSummary(SettingsCategory.CATALOGS),
                                    icon = Icons.Rounded.ViewCarousel,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.CATALOGS) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Collections",
                                    description = dynamicSummary(SettingsCategory.COLLECTIONS),
                                    icon = SettingsCategory.COLLECTIONS.icon,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.COLLECTIONS) },
                                )
                            }
                        }
                    }
                }

                SettingsCategory.COLLECTIONS -> {
                    item(key = "collections_0") {
                        NuvioCollectionsContent(
                            ext = ext,
                            orderedCatalogs = orderedCatalogs,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onUpdate = viewModel::updateExtended,
                            onNotice = { cacheNotice = it },
                            onOpenFolder = onOpenCollectionFolder,
                        )
                    }
                }

                SettingsCategory.SEARCH -> {
                    item(key = "search_0") {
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
                    item(key = "search_1") {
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
                            val cardPad = if (isTablet) 20.dp else 16.dp

                            if (shownCatalogs.isNotEmpty()) {
                                item(key = "catalogs_preview") {
                                    NuvioSettingsSection(
                                        title = "Live Home Rail Preview",
                                        isTablet = isTablet,
                                        badge = "${shownCatalogs.size} active",
                                    ) {
                                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                            FlowRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = cardPad, vertical = 14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                shownCatalogs.take(8).forEachIndexed { idx, ref ->
                                                    val title = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                                    Text(
                                                        text = "${idx + 1}. $title",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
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
                                    }
                                }
                            }

                            item(key = "catalogs_controls") {
                                NuvioSettingsSection(
                                    title = "Addon Catalog Order",
                                    isTablet = isTablet,
                                    badge = "${shownCatalogs.size} shown · ${orderedCatalogs.size - shownCatalogs.size} hidden",
                                ) {
                                    if (orderedCatalogs.isEmpty()) {
                                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = cardPad, vertical = 22.dp),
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
                                                    shape = RoundedCornerShape(10.dp),
                                                ) {
                                                    Text("Open Addons")
                                                }
                                            }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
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
                                                            .size(38.dp)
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
                                                FlowRow(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    verticalArrangement = Arrangement.spacedBy(7.dp),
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
                                            // Every per-catalog switch, with its all-on / all-off pair
                                            // beside it: one catalog at a time, or the whole list at once.
                                            BulkSwitchRow(
                                                title = "Catalogs on Home",
                                                allOn = bulkKeys.isNotEmpty() && bulkKeys.none { it in prefs.catalogConfig.hiddenKeys },
                                                onAllOn = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.showAll(bulkKeys, prefs.catalogConfig))
                                                    cacheNotice = "Shown ${bulkKeys.size} catalog(s)."
                                                },
                                                onAllOff = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.hideAll(bulkKeys, prefs.catalogConfig))
                                                    cacheNotice = "Hidden ${bulkKeys.size} catalog(s). Hidden catalogs stay searchable."
                                                },
                                            )
                                            BulkSwitchRow(
                                                title = "Row titles",
                                                allOn = bulkKeys.isNotEmpty() && bulkKeys.none { it in prefs.catalogConfig.hiddenTitleKeys },
                                                onAllOn = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllTitles(bulkKeys, true, prefs.catalogConfig))
                                                    cacheNotice = "Row titles on for ${bulkKeys.size} catalog(s)."
                                                },
                                                onAllOff = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllTitles(bulkKeys, false, prefs.catalogConfig))
                                                    cacheNotice = "Row titles off for ${bulkKeys.size} catalog(s)."
                                                },
                                            )
                                            BulkSwitchRow(
                                                title = "Names under posters",
                                                allOn = bulkKeys.isNotEmpty() && bulkKeys.none { it in prefs.catalogConfig.hiddenLabelKeys },
                                                onAllOn = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllLabels(bulkKeys, true, prefs.catalogConfig))
                                                    cacheNotice = "Poster names on for ${bulkKeys.size} catalog(s)."
                                                },
                                                onAllOff = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllLabels(bulkKeys, false, prefs.catalogConfig))
                                                    cacheNotice = "Poster names off for ${bulkKeys.size} catalog(s)."
                                                },
                                            )
                                            BulkSwitchRow(
                                                title = "Hero pool",
                                                allOn = bulkKeys.isNotEmpty() &&
                                                    CatalogOrganizer.heroSources(prefs.catalogConfig).containsAll(bulkKeys),
                                                onAllOn = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllHeroSources(bulkKeys, true, prefs.catalogConfig))
                                                    cacheNotice = "All ${bulkKeys.size} catalog(s) feed the hero."
                                                },
                                                onAllOff = {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.setAllHeroSources(bulkKeys, false, prefs.catalogConfig))
                                                    cacheNotice = "Hero is back on automatic selection."
                                                },
                                            )
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                if (
                                                    prefs.catalogConfig.orderedKeys.isNotEmpty() ||
                                                    prefs.catalogConfig.hiddenKeys.isNotEmpty() ||
                                                    prefs.catalogConfig.customNames.isNotEmpty() ||
                                                    prefs.catalogConfig.hiddenTitleKeys.isNotEmpty() ||
                                                    prefs.catalogConfig.hiddenLabelKeys.isNotEmpty() ||
                                                    CatalogOrganizer.heroSources(prefs.catalogConfig).isNotEmpty()
                                                ) {
                                                    BulkActionChip(label = "Reset Order", icon = Icons.Rounded.Refresh) {
                                                        viewModel.saveCatalogConfig(CatalogOrganizer.resetOrganization(prefs.catalogConfig))
                                                        catalogFilterQuery = ""
                                                        catalogAddonFilter = null
                                                        cacheNotice = "Catalog order, visibility, titles, poster names, hero & renames reset."
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (orderedCatalogs.isNotEmpty() && filteredCatalogs.isEmpty()) {
                                item(key = "catalogs_no_match") {
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        Text(
                                            "No catalogs match \"$catalogFilterQuery\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MythosColors.TextMuted,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = cardPad, vertical = 20.dp),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(filteredCatalogs, key = { _, ref -> "catalog_row_${ref.key}" }) { localIdx, ref ->
                                    val globalIdx = indexByKey[ref.key] ?: localIdx
                                    val isFirst = globalIdx <= 0
                                    val isLast = globalIdx >= allCatalogKeys.lastIndex
                                    val isVisible = ref.key !in prefs.catalogConfig.hiddenKeys
                                    val titleOn = CatalogOrganizer.titleShown(ref.key, prefs.catalogConfig)
                                    val namesOn = CatalogOrganizer.labelShown(ref.key, prefs.catalogConfig)
                                    val isHeroSource = ref.key in CatalogOrganizer.heroSources(prefs.catalogConfig)
                                    val displayTitle = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                    val hasCustomName = prefs.catalogConfig.customNames.containsKey(ref.key)
                                    val badges = buildList {
                                        add(ref.addonName)
                                        add(CatalogOrganizer.typeLabel(ref.type))
                                        if (ref.supportsSearch) add("Search")
                                        if (ref.requiresExtra) add("Filter")
                                    }.joinToString(" · ")
                                    NuvioSettingsCard(
                                        surfaceColor = tokens.surfaceColor,
                                        modifier = Modifier.animateItem(),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = cardPad, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(if (isVisible) tokens.accent.copy(alpha = 0.16f) else MythosColors.Mist)
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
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
                                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                                        .size(34.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(if (isVisible) tokens.accent.copy(alpha = 0.18f) else MythosColors.Mist)
                                                        .border(
                                                            0.75.dp,
                                                            if (isVisible) tokens.accent.copy(alpha = 0.45f) else MythosColors.HairlineSubtle,
                                                            RoundedCornerShape(9.dp),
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
                                            // The three per-catalog switches, as pills that read as
                                            // switches: filled in the accent when on, quiet when off.
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                CatalogPillToggle(
                                                    label = "Row title",
                                                    on = titleOn,
                                                    accent = tokens.accent,
                                                ) {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.toggleTitle(ref.key, prefs.catalogConfig))
                                                }
                                                CatalogPillToggle(
                                                    label = "Names",
                                                    on = namesOn,
                                                    accent = tokens.accent,
                                                ) {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.toggleLabel(ref.key, prefs.catalogConfig))
                                                }
                                                CatalogPillToggle(
                                                    label = "Hero",
                                                    on = isHeroSource,
                                                    accent = tokens.accent,
                                                    icon = Icons.Rounded.AutoAwesome,
                                                ) {
                                                    viewModel.saveCatalogConfig(CatalogOrganizer.toggleHeroSource(ref.key, prefs.catalogConfig))
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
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
                                                CatalogOrderButton(label = "Top", enabled = !isFirst) {
                                                    viewModel.saveCatalogConfig(
                                                        CatalogOrganizer.moveToTop(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                    )
                                                }
                                                CatalogOrderButton(label = "Bottom", enabled = !isLast) {
                                                    viewModel.saveCatalogConfig(
                                                        CatalogOrganizer.moveToBottom(allCatalogKeys, ref.key, prefs.catalogConfig),
                                                    )
                                                }
                                                Spacer(Modifier.weight(1f))
                                                CatalogOrderIconButton(Icons.Rounded.Edit, "Rename", enabled = true) {
                                                    renameCatalogDraft = prefs.catalogConfig.customNames[ref.key] ?: ref.originalName
                                                    renamingCatalog = ref
                                                }
                                            }
                                            Text(
                                                text = buildString {
                                                    append(if (isVisible) "Shown on Home" else "Hidden — still searchable")
                                                    append(" · Row title ")
                                                    append(if (titleOn) "on" else "off")
                                                    append(" · Names ")
                                                    append(if (namesOn) "on" else "off")
                                                    if (isHeroSource) append(" · In hero pool")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MythosColors.TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }

                            if (orderedCatalogs.isNotEmpty()) {
                                item(key = "catalogs_hero_note") {
                                    val heroKeys = CatalogOrganizer.heroSources(prefs.catalogConfig)
                                    val heroName = if (heroKeys.isEmpty()) {
                                        "Automatic — the best artwork from every catalog"
                                    } else {
                                        orderedCatalogs
                                            .filter { it.key in heroKeys }
                                            .map { CatalogOrganizer.resolveTitle(it, prefs.catalogConfig) }
                                            .take(3)
                                            .joinToString(", ")
                                            .ifEmpty { "Automatic — the chosen catalogs are no longer installed" }
                                    }
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = cardPad, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                "Hero billboard",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MythosColors.TextMuted,
                                            )
                                            Text(
                                                heroName,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (heroKeys.isEmpty()) Color.White else tokens.accent,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "Press Hero on any catalog row above to add it to the billboard pool; several can feed it. Full control — titles in rotation, speed and source — lives in Settings › Hero Billboard.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MythosColors.TextMuted,
                                            )
                                        }
                                    }
                                }
                                item(key = "catalogs_sync_note") {
                                    Text(
                                        "Changes sync immediately to Home and Discover. Disabled addons keep their saved position, and hidden catalogs remain searchable in Search. A row whose title is off keeps its posters — only the heading goes; names off hides the show name under each poster.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    )
                                }
                            }
                            item(key = "catalogs_upgraded_tmdb") {
                                val hasTmdbKey = prefs.tmdbApiKey.isNotBlank()
                                NuvioSettingsSection(
                                    title = "Upgraded TMDB Catalogs",
                                    isTablet = isTablet,
                                    badge = if (hasTmdbKey) "Optional" else "Key needed",
                                ) {
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        Column(modifier = Modifier.padding(horizontal = cardPad, vertical = 6.dp)) {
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
                                }
                            }
                            item(key = "catalogs_custom_tmdb") {
                                val hasTmdbKey = prefs.tmdbApiKey.isNotBlank()
                                NuvioSettingsSection(
                                    title = "Custom TMDB Catalogs",
                                    isTablet = isTablet,
                                    badge = "${prefs.customCatalogs.size}",
                                ) {
                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = cardPad, vertical = 14.dp),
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
                }
                SettingsCategory.PLAYBACK -> {
                    item(key = "playback_core") {
                        NuvioSettingsSection(title = "Core, Video & Anime Shaders", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                val coreSubs = listOf(
                                    SettingsCategory.PLAYBACK_PLAYER,
                                    SettingsCategory.PLAYBACK_VIDEO,
                                    SettingsCategory.PLAYBACK_BUFFER,
                                )
                                coreSubs.forEachIndexed { idx, sub ->
                                    val badge = when (sub) {
                                        SettingsCategory.PLAYBACK_VIDEO -> if (ext.animeUpscaleEnabled || ext.animeLineSharpenEnabled) "Anime ON" else null
                                        SettingsCategory.PLAYBACK_BUFFER -> prefs.player.bufferProfile.shortLabel
                                        SettingsCategory.PLAYBACK_PLAYER -> prefs.player.decoderMode.shortLabel
                                        else -> null
                                    }
                                    NuvioNavigationRow(
                                        title = sub.title,
                                        description = sub.description,
                                        icon = sub.icon,
                                        isTablet = isTablet,
                                        badge = badge,
                                        onClick = { navigateTo(sub) },
                                    )
                                    if (idx < coreSubs.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                    item(key = "playback_audio_sub") {
                        NuvioSettingsSection(title = "Audio & Subtitles", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                val asSubs = listOf(
                                    SettingsCategory.AUDIO,
                                    SettingsCategory.SUBTITLES,
                                )
                                asSubs.forEachIndexed { idx, sub ->
                                    val badge = when (sub) {
                                        SettingsCategory.SUBTITLES -> "${prefs.subtitles.fontSizeSp.roundToInt()}sp"
                                        else -> null
                                    }
                                    NuvioNavigationRow(
                                        title = sub.title,
                                        description = sub.description,
                                        icon = sub.icon,
                                        isTablet = isTablet,
                                        badge = badge,
                                        onClick = { navigateTo(sub) },
                                    )
                                    if (idx < asSubs.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                    item(key = "playback_flow") {
                        NuvioSettingsSection(title = "Streams, Up Next & Controls", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                val flowSubs = listOf(
                                    SettingsCategory.STREAMS,
                                    SettingsCategory.PLAYBACK_UP_NEXT,
                                    SettingsCategory.PLAYBACK_SKIP,
                                    SettingsCategory.PLAYBACK_INTERFACE,
                                )
                                val inlineCount = remember(ext.customBadgeRulesJson) {
                                    app.mythos.core.sources.remote.CustomStreamBadgeRules.decodeUserRules(ext.customBadgeRulesJson).count { it.enabled }
                                }
                                val packCount = remember(ext.streamBadgeRuleUrl, ext.streamBadgeRuleUrls) {
                                    app.mythos.core.sources.remote.CustomStreamBadgeRules.effectivePackUrls(
                                        ext.streamBadgeRuleUrl,
                                        ext.streamBadgeRuleUrls,
                                    ).size
                                }
                                flowSubs.forEachIndexed { idx, sub ->
                                    val badge = when (sub) {
                                        SettingsCategory.STREAMS -> when {
                                            packCount > 0 && inlineCount > 0 -> "$packCount pack · $inlineCount rule"
                                            packCount > 0 -> if (packCount == 1) "1 pack" else "$packCount packs"
                                            inlineCount > 0 -> if (inlineCount == 1) "1 rule" else "$inlineCount rules"
                                            else -> null
                                        }
                                        else -> null
                                    }
                                    NuvioNavigationRow(
                                        title = sub.title,
                                        description = sub.description,
                                        icon = sub.icon,
                                        isTablet = isTablet,
                                        badge = badge,
                                        onClick = { navigateTo(sub) },
                                    )
                                    if (idx < flowSubs.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_PLAYER -> {
                    item(key = "playback_player_0") {
                        NuvioSettingsSection(title = "Decoder & Playback", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Player Engine (Nuvio Dual)", InternalPlayerEngine.entries, prefs.player.internalPlayerEngine, { it.shortLabel }) { viewModel.setInternalPlayerEngine(it) }
                                    SegmentedSettingBlock("MPV HW Decode", MpvHardwareDecodeMode.entries, prefs.player.mpvHardwareDecodeMode, { it.shortLabel }) { viewModel.setMpvHardwareDecodeMode(it) }
                                    SegmentedSettingBlock("Exo Decoder Mode", DecoderMode.entries, prefs.player.decoderMode, { it.shortLabel }) { viewModel.setDecoderMode(it) }
                                    SegmentedSettingBlock("Seek Precision", SeekPrecision.entries, prefs.player.seekPrecision, { it.shortLabel }) { viewModel.setSeekPrecision(it) }
                                    SegmentedSettingBlock("Default Speed", listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f), prefs.defaultPlaybackSpeed, { "${it}×" }) { viewModel.setDefaultSpeed(it) }
                                    SegmentedSettingBlock("Default Aspect / Resize", listOf(0, 1, 2), prefs.defaultResizeMode, { when (it) { 1 -> "Crop"; 2 -> "Fill"; else -> "Fit" } }, showDivider = false) { viewModel.setResizeMode(it) }
                                }
                            }
                        }
                    }
                    item(key = "playback_player_1") {
                        NuvioSettingsSection(title = "Behavior & Privacy", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Start Player in Landscape", prefs.player.defaultLandscapeLock) { viewModel.toggleDefaultLandscapeLock(it) }
                                    ToggleRow("Auto Picture-in-Picture on Leave", prefs.player.autoPipOnMinimize) { viewModel.toggleAutoPip(it) }
                                    SegmentedSettingBlock("Watched Threshold", listOf(80, 85, 90, 95, 98), prefs.player.watchedThresholdPercent, { "$it%" }) { viewModel.setWatchedThreshold(it) }
                                    ToggleRow("Private Viewing (No History)", prefs.player.privateViewing) { viewModel.togglePrivateViewing(it) }
                                    NuvioChipGroup("Player Preference", PlayerPreferenceMode.entries, ext.playerPreference, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(playerPreference = v) } }
                                    ToggleRow("Forward Subtitles to External Player", ext.externalForwardSubtitles) { v -> viewModel.updateExtended { it.copy(externalForwardSubtitles = v) } }
                                    ToggleRow("Send Intro & Outro Timestamps", ext.externalSendSkipSegments) { v -> viewModel.updateExtended { it.copy(externalSendSkipSegments = v) } }
                                    ToggleRow("Auto-Switch Engine on Error", ext.autoSwitchEngineOnError) { v -> viewModel.updateExtended { it.copy(autoSwitchEngineOnError = v) } }
                                    SettingRow("External Player App", prefs.player.externalPlayerPackage ?: "System Chooser", showDivider = false) { showExtPlayerPicker = true }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.STREAMS -> {
                    item(key = "streams_custom_badges") {
                        NuvioSettingsSection(title = "Custom Stream Badges", isTablet = isTablet) {
                            CustomStreamBadgesEditor(
                                ext = ext,
                                accent = tokens.accent,
                                surfaceColor = tokens.surfaceColor,
                                isTablet = isTablet,
                                onUpdate = { viewModel.updateExtended(it) },
                                onNotice = { cacheNotice = it },
                            )
                        }
                    }
                    item(key = "streams_1") {
                        NuvioSettingsSection(title = "Stream Card Display", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Show Stream Search Bar", prefs.showStreamSearchBar) { viewModel.toggleShowStreamSearchBar(it) }
                                    NuvioChipGroup("Custom Badge Position", StreamBadgePosition.entries, ext.streamBadgePosition, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(streamBadgePosition = v) } }
                                    ToggleRow("Show Custom Badges in Player", ext.streamBadgesInPlayer) { v -> viewModel.updateExtended { it.copy(streamBadgesInPlayer = v) } }
                                    // The stream list carries dense text over a picture, so it offers the two modes
                                    // that make sense there — a blurred wash or nothing. Nuvio's stream list is the same.
                                    NuvioChipGroup(
                                        "Background Mode",
                                        STREAM_BACKGROUND_MODES,
                                        ext.streamBackgroundMode,
                                        { it.label },
                                        tokens.accent,
                                    ) { v -> viewModel.updateExtended { it.copy(streamBackgroundMode = v) } }
                                    ToggleRow("Show Addon Logo", ext.streamShowAddonLogo, showDivider = false) { v -> viewModel.updateExtended { it.copy(streamShowAddonLogo = v) } }
                                }
                            }
                        }
                    }
                    item(key = "streams_0") {
                        NuvioSettingsSection(title = "Sorting & Quality Rules", isTablet = isTablet) {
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
                    item(key = "streams_2") {
                        NuvioSettingsSection(title = "Auto-Play & Reuse", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Reuse Last Link", ext.reuseLastLink) { v -> viewModel.updateExtended { it.copy(reuseLastLink = v) } }
                                    SegmentedSettingBlock("Last Link Cache Duration", listOf(1, 6, 12, 24, 72), ext.lastLinkCacheHours, { "${it}h" }) { v -> viewModel.updateExtended { it.copy(lastLinkCacheHours = v) } }
                                    NuvioChipGroup("Auto Stream Selection", StreamAutoSelectMode.entries, ext.autoStreamSelectionMode, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(autoStreamSelectionMode = v) } }
                                    ByoKeyField("Regex Pattern", streamRegexDraft, ext.streamRegexPattern, "e.g. 2160p|HEVC|REMUX", { streamRegexDraft = it }) { cleaned ->
                                        viewModel.updateExtended { it.copy(streamRegexPattern = cleaned) }
                                        cacheNotice = if (cleaned.isBlank()) "Regex filter cleared." else "Regex filter saved."
                                    }
                                    SegmentedSettingBlock("Sources to Try on Failure", listOf(1, 2, 3, 5), ext.fallbackMaxSources, { "$it" }) { v -> viewModel.updateExtended { it.copy(fallbackMaxSources = v) } }
                                    SegmentedSettingBlock("Startup Timeout", listOf(5, 10, 15, 20, 25, 40), ext.fallbackStartupTimeoutSec, { "${it}s" }) { v -> viewModel.updateExtended { it.copy(fallbackStartupTimeoutSec = v) } }
                                    SegmentedSettingBlock("Stream Selection Timeout", listOf(4, 8, 12, 20, 30), ext.streamSelectionTimeoutSec, { "${it}s" }, showDivider = false) { v -> viewModel.updateExtended { it.copy(streamSelectionTimeoutSec = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_UP_NEXT -> {
                    item(key = "playback_up_next_0") {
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
                    item(key = "playback_up_next_1") {
                        NuvioSettingsSection(title = "Binge & Preloading", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Fallback When Binge Fails", ext.autoPlayNextFallback) { v -> viewModel.updateExtended { it.copy(autoPlayNextFallback = v) } }
                                    ToggleRow("Are You Still Watching?", ext.stillWatchingEnabled) { v -> viewModel.updateExtended { it.copy(stillWatchingEnabled = v) } }
                                    SegmentedSettingBlock("Still Watching Episode Threshold", listOf(2, 3, 4, 5, 8), ext.stillWatchingThreshold, { "$it eps" }) { v -> viewModel.updateExtended { it.copy(stillWatchingThreshold = v) } }
                                    ToggleRow("Prefer Binge Group", ext.preferBingeGroup) { v -> viewModel.updateExtended { it.copy(preferBingeGroup = v) } }
                                    ToggleRow("Reuse Binge Group", ext.reuseBingeGroup) { v -> viewModel.updateExtended { it.copy(reuseBingeGroup = v) } }
                                    ToggleRow("Preload Next Episode Sources", ext.preloadNextEpisode, showDivider = false) { v -> viewModel.updateExtended { it.copy(preloadNextEpisode = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_SKIP -> {
                    item(key = "playback_skip_0") {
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
                    item(key = "playback_skip_1") {
                        NuvioSettingsSection(title = "Timing & Skip Providers", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Skip Intro Timing Offset", listOf(-5, -2, 0, 2, 5), ext.skipIntroTimingOffsetSec, { if (it > 0) "+${it}s" else "${it}s" }) { v -> viewModel.updateExtended { it.copy(skipIntroTimingOffsetSec = v) } }
                                    ToggleRow("Anime Skip Provider", ext.animeSkipEnabled) { v -> viewModel.updateExtended { it.copy(animeSkipEnabled = v) } }
                                    ByoKeyField("AnimeSkip Client ID", animeSkipClientDraft, ext.animeSkipClientId, "Optional AnimeSkip client ID", { animeSkipClientDraft = it }) { cleaned ->
                                        viewModel.updateExtended { it.copy(animeSkipClientId = cleaned) }
                                        cacheNotice = "AnimeSkip client ID updated."
                                    }
                                    ToggleRow("Enable Intro Submission", ext.introSubmitEnabled) { v -> viewModel.updateExtended { it.copy(introSubmitEnabled = v) } }
                                    ByoKeyField("IntroDB API Key", introDbKeyDraft, ext.introDbApiKey, "Optional IntroDB API key", { introDbKeyDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.updateExtended { it.copy(introDbApiKey = cleaned) }
                                        cacheNotice = "IntroDB API key updated."
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_INTERFACE -> {
                    item(key = "playback_interface_0") {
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
                    item(key = "playback_interface_1") {
                        NuvioSettingsSection(title = "Touch Gestures", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Double-Tap Left/Right Seek", prefs.player.doubleTapSeekEnabled) { viewModel.toggleDoubleTapSeek(it) }
                                    SegmentedSettingBlock("Double-Tap / Skip Step", listOf(5, 10, 15, 20, 30), prefs.player.doubleTapSeekSec, { "${it}s" }) { viewModel.setDoubleTapSeekSec(it) }
                                    ToggleRow("Press-and-Hold 2× Speed Boost", prefs.player.holdToSpeedEnabled) { viewModel.toggleHoldToSpeed(it) }
                                    ToggleRow("Side Swipe Brightness / Volume", prefs.player.sideGesturesEnabled) { viewModel.toggleSideGestures(it) }
                                    ToggleRow("Horizontal Swipe-to-Seek", prefs.player.swipeToSeek) { viewModel.toggleSwipeToSeek(it) }
                                    SegmentedSettingBlock("Hold-to-Speed Multiplier", listOf(1.5f, 2.0f, 2.5f, 3.0f), ext.holdSpeedMultiplier, { "${it}×" }) { v -> viewModel.updateExtended { it.copy(holdSpeedMultiplier = v) } }
                                    ToggleRow("Remember Brightness", ext.rememberBrightness, showDivider = false) { v -> viewModel.updateExtended { it.copy(rememberBrightness = v) } }
                                }
                            }
                        }
                    }
                    item(key = "playback_interface_2") {
                        NuvioSettingsSection(title = "Chapters & Overlays", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Show Chapters", ext.showChapters) { v -> viewModel.updateExtended { it.copy(showChapters = v) } }
                                    ToggleRow("Show Chapter Title", ext.showChapterTitle) { v -> viewModel.updateExtended { it.copy(showChapterTitle = v) } }
                                    ToggleRow("Pause Overlay", ext.pauseOverlayEnabled) { v -> viewModel.updateExtended { it.copy(pauseOverlayEnabled = v) } }
                                    ToggleRow("Loading Overlay", ext.loadingOverlayEnabled) { v -> viewModel.updateExtended { it.copy(loadingOverlayEnabled = v) } }
                                    ToggleRow("Movie Recommendations on End", prefs.player.movieRecommendations && ext.movieRecommendationsEnabled) { on ->
                                        viewModel.toggleMovieRecommendations(on)
                                        viewModel.updateExtended { it.copy(movieRecommendationsEnabled = on) }
                                    }
                                    ToggleRow("Seek Bar Thumbnails", ext.seekBarThumbnailsEnabled) { v -> viewModel.updateExtended { it.copy(seekBarThumbnailsEnabled = v) } }
                                    ToggleRow("Seek Bar Thumbnails on Mobile", ext.seekBarThumbnailsMobileData, showDivider = false) { v -> viewModel.updateExtended { it.copy(seekBarThumbnailsMobileData = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.AUDIO -> {
                    item(key = "audio_0") {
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
                                    SegmentedSettingBlock("Secondary Audio Language", secLangs, prefs.secondaryAudioLanguage, { it.ifBlank { "Off" }.uppercase() }) { viewModel.setSecondaryAudio(it) }
                                    ToggleRow("Remember Audio Delay per Device", ext.rememberAudioDelayPerDevice, showDivider = false) { v -> viewModel.updateExtended { it.copy(rememberAudioDelayPerDevice = v) } }
                                }
                            }
                        }
                    }
                    item(key = "audio_1") {
                        NuvioSettingsSection(title = "Channel Downmix", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Enable Downmix", ext.audioDownmixEnabled) { v -> viewModel.updateExtended { it.copy(audioDownmixEnabled = v) } }
                                    NuvioChipGroup("Number of Channels", DownmixChannels.entries, ext.audioDownmixChannels, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(audioDownmixChannels = v) } }
                                    ToggleRow("Maintain Volume on Downmix", ext.audioDownmixMaintainVolume, showDivider = false) { v -> viewModel.updateExtended { it.copy(audioDownmixMaintainVolume = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.SUBTITLES -> {
                    item(key = "subtitles_0") {
                        SubtitleLivePreview(
                            fontFamily = prefs.subtitles.fontFamily,
                            fontSizeSp = subFontDraft,
                            textColor = Color(prefs.subtitles.textColorArgb),
                            textOpacity = subTextOpacityDraft,
                            bgOpacity = subOpacityDraft,
                            perLine = prefs.subtitles.backgroundPerLine,
                            edgeStyle = prefs.subtitles.edgeStyle,
                            shadowStrength = subShadowDraft,
                            bold = ext.subtitleBold,
                            outlineEnabled = ext.subtitleOutlineEnabled,
                            outlineColor = Color(ext.subtitleOutlineColorArgb),
                            outlineBlurRadius = subBlurDraft,
                        )
                    }
                    item(key = "subtitles_1") {
                        NuvioSettingsSection(title = "Typography & Appearance", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Font Family", SubtitleFontFamily.entries, prefs.subtitles.fontFamily, { it.label }) { viewModel.updateSubtitles(prefs.subtitles.copy(fontFamily = it)) }
                                    SegmentedColorSettingBlock(
                                        title = "Text Color",
                                        options = SubtitleTextColor.entries.filter { it != SubtitleTextColor.BLACK },
                                        selected = SubtitleTextColor.entries.firstOrNull { it != SubtitleTextColor.BLACK && it.argb == prefs.subtitles.textColorArgb } ?: SubtitleTextColor.WHITE,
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
                                        SliderHeader("Outline / Shadow Blur Radius", "${String.format(Locale.US, "%.1f", subBlurDraft)} px")
                                        Slider(value = subBlurDraft, onValueChange = { subBlurDraft = it }, onValueChangeFinished = { viewModel.updateSubtitles(prefs.subtitles.copy(outlineBlurRadius = subBlurDraft)) }, valueRange = 0f..8f, colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent))
                                    }
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    ToggleRow("Per-Line Background Box", prefs.subtitles.backgroundPerLine) { viewModel.updateSubtitles(prefs.subtitles.copy(backgroundPerLine = it)) }
                                    val subLangs = listOf("", "en", "bn", "hi", "ja", "ko", "es", "fr")
                                    SegmentedSettingBlock("Preferred Subtitle Language", subLangs, prefs.subtitles.preferredLanguage, { it.ifBlank { "Off" }.uppercase() }, showDivider = false) { viewModel.updateSubtitles(prefs.subtitles.copy(preferredLanguage = it)) }
                                }
                            }
                        }
                    }
                    item(key = "subtitles_2") {
                        NuvioSettingsSection(title = "Extra Styling & Behavior", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Bold Subtitles", ext.subtitleBold) { v -> viewModel.updateExtended { it.copy(subtitleBold = v) } }
                                    ToggleRow("Subtitle Outline", ext.subtitleOutlineEnabled) { v -> viewModel.updateExtended { it.copy(subtitleOutlineEnabled = v) } }
                                    SegmentedColorSettingBlock(
                                        title = "Outline Color",
                                        options = SubtitleTextColor.entries,
                                        selected = SubtitleTextColor.entries.firstOrNull { it.argb == ext.subtitleOutlineColorArgb } ?: SubtitleTextColor.BLACK,
                                        labelOf = { it.label },
                                        colorOf = { Color(it.argb) },
                                    ) { c -> viewModel.updateExtended { it.copy(subtitleOutlineColorArgb = c.argb) } }
                                    SegmentedColorSettingBlock(
                                        title = "Background Color",
                                        options = SubtitleTextColor.entries,
                                        selected = SubtitleTextColor.entries.firstOrNull { it.argb == ext.subtitleBackgroundColorArgb } ?: SubtitleTextColor.BLACK,
                                        labelOf = { it.label },
                                        colorOf = { Color(it.argb) },
                                    ) { c -> viewModel.updateExtended { it.copy(subtitleBackgroundColorArgb = c.argb) } }
                                    ByoKeyField("Secondary Subtitle Language (ISO)", secSubLangDraft, ext.subtitleSecondaryLanguage, "e.g. bn, hi, es (blank = off)", { secSubLangDraft = it }) { cleaned ->
                                        viewModel.updateExtended { it.copy(subtitleSecondaryLanguage = cleaned.lowercase()) }
                                        cacheNotice = "Secondary subtitle language saved."
                                    }
                                    ToggleRow("Strip SDH Subtitles", ext.subtitleStripSdh) { v -> viewModel.updateExtended { it.copy(subtitleStripSdh = v) } }
                                    ToggleRow("Use Forced Subtitles", ext.subtitleUseForced) { v -> viewModel.updateExtended { it.copy(subtitleUseForced = v) } }
                                    ToggleRow("Show Only Preferred Languages", ext.subtitlePreferredOnly) { v -> viewModel.updateExtended { it.copy(subtitlePreferredOnly = v) } }
                                    ToggleRow("Lift Subtitles With Controls", ext.subtitleLiftWithControls) { v -> viewModel.updateExtended { it.copy(subtitleLiftWithControls = v) } }
                                    ToggleRow("Auto-Show on Rewind", ext.subtitleAutoShowOnRewind) { v -> viewModel.updateExtended { it.copy(subtitleAutoShowOnRewind = v) } }
                                    ToggleRow("Auto-Show on Mute", ext.subtitleAutoShowOnMute, showDivider = false) { v -> viewModel.updateExtended { it.copy(subtitleAutoShowOnMute = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_VIDEO -> {
                    item(key = "playback_video_0") {
                        NuvioVideoSettingsContent(
                            ext = ext,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onUpdate = viewModel::updateExtended,
                        )
                    }
                }

                SettingsCategory.PLAYBACK_BUFFER -> {
                    item(key = "playback_buffer_0") {
                        NuvioSettingsSection(title = "Buffer & Transport", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("Buffer & Cache Profile", BufferProfile.entries, prefs.player.bufferProfile, { it.shortLabel }) { viewModel.setBufferProfile(it) }
                                    SegmentedSettingBlock("HTTP Transport", TransportMode.entries, prefs.player.transportMode, { it.shortLabel }, showDivider = false) { viewModel.setTransportMode(it) }
                                }
                            }
                        }
                    }
                    item(key = "playback_buffer_1") {
                        NuvioSettingsSection(title = "Custom Playback Buffers", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Enable Custom Buffers", ext.customBuffersEnabled, showDivider = ext.customBuffersEnabled) { v -> viewModel.updateExtended { it.copy(customBuffersEnabled = v) } }
                                    if (ext.customBuffersEnabled) {
                                        SegmentedSettingBlock("Minimum Buffer", listOf(5, 10, 15, 30, 60), ext.customMinBufferSec, { "${it}s" }) { v -> viewModel.updateExtended { it.copy(customMinBufferSec = v) } }
                                        SegmentedSettingBlock("Maximum Buffer", listOf(30, 60, 120, 180, 300), ext.customMaxBufferSec, { "${it}s" }) { v -> viewModel.updateExtended { it.copy(customMaxBufferSec = v) } }
                                        SegmentedSettingBlock("Start Playback Buffer", listOf(1000, 1200, 2000, 3000, 5000), ext.customStartBufferMs, { "${it}ms" }) { v -> viewModel.updateExtended { it.copy(customStartBufferMs = v) } }
                                        SegmentedSettingBlock("Buffer After Stall", listOf(1500, 2500, 4000, 6000, 8000), ext.customRebufferMs, { "${it}ms" }) { v -> viewModel.updateExtended { it.copy(customRebufferMs = v) } }
                                        SegmentedSettingBlock("Back Buffer", listOf(0, 15, 30, 60, 120), ext.customBackBufferSec, { "${it}s" }) { v -> viewModel.updateExtended { it.copy(customBackBufferSec = v) } }
                                        SegmentedSettingBlock("Target Buffer Size", listOf(64, 128, 256, 512), ext.customTargetBufferMb, { "${it} MB" }, showDivider = false) { v -> viewModel.updateExtended { it.copy(customTargetBufferMb = v) } }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "playback_buffer_2") {
                        NuvioSettingsSection(title = "VOD Disk Cache", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Enable VOD Disk Cache", ext.vodDiskCacheEnabled) { v -> viewModel.updateExtended { it.copy(vodDiskCacheEnabled = v) } }
                                    ToggleRow("Automatic Cache Size", ext.vodDiskCacheAutoSize, showDivider = !ext.vodDiskCacheAutoSize) { v -> viewModel.updateExtended { it.copy(vodDiskCacheAutoSize = v) } }
                                    if (!ext.vodDiskCacheAutoSize) {
                                        SegmentedSettingBlock("Disk Cache Size", listOf(512, 1024, 2048, 4096), ext.vodDiskCacheSizeMb, { "${it} MB" }, showDivider = false) { v -> viewModel.updateExtended { it.copy(vodDiskCacheSizeMb = v) } }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.DOWNLOADS -> {
                    item(key = "downloads_0") {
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
                                NuvioSwitchRow(
                                    title = "Smart Downloads",
                                    description = "Saved preference for automatic next-episode downloads on Wi-Fi.",
                                    checked = prefs.smartDownloads,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { viewModel.toggleSmartDownloads(it) },
                                )
                                NuvioPlainDivider(isTablet = isTablet)
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Auto-Download Next Episode", ext.smartDownloadsAutoNext) { v -> viewModel.updateExtended { it.copy(smartDownloadsAutoNext = v) } }
                                    ToggleRow("Auto-Delete Watched Downloads", ext.smartDownloadsAutoDelete) { v -> viewModel.updateExtended { it.copy(smartDownloadsAutoDelete = v) } }
                                    NuvioChipGroup("Preferred Resolution", DownloadResolutionOption.entries, ext.downloadPreferredResolution, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(downloadPreferredResolution = v) } }
                                    ToggleRow("Background Downloads", ext.downloadsBackgroundMode) { v -> viewModel.updateExtended { it.copy(downloadsBackgroundMode = v) } }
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
                    item(key = "integrations_cloud") {
                        NuvioSettingsSection(title = "Cloud Media Servers", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                val cloudSubs = listOf(
                                    SettingsCategory.INTEGRATIONS_WEBDAV,
                                    SettingsCategory.INTEGRATIONS_JELLYFIN,
                                )
                                cloudSubs.forEachIndexed { idx, sub ->
                                    val badge = when (sub) {
                                        SettingsCategory.INTEGRATIONS_WEBDAV -> if (prefs.webDavUrl.isNotBlank()) "Connected" else null
                                        SettingsCategory.INTEGRATIONS_JELLYFIN -> if (prefs.jellyfinUrl.isNotBlank()) "Connected" else null
                                        else -> null
                                    }
                                    NuvioNavigationRow(
                                        title = sub.title,
                                        description = sub.description,
                                        icon = sub.icon,
                                        isTablet = isTablet,
                                        badge = badge,
                                        onClick = { navigateTo(sub) },
                                    )
                                    if (idx < cloudSubs.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                    item(key = "integrations_ai") {
                        NuvioSettingsSection(title = "AI & API Keys", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "AI Providers",
                                    description = "Groq, Gemini, Z.ai, Cerebras, OpenRouter, OpenAI, Claude — keys, models and usage for the orb.",
                                    icon = Icons.Rounded.AutoAwesome,
                                    isTablet = isTablet,
                                    onClick = onOpenAiProviders,
                                )
                            }
                        }
                    }
                    item(key = "integrations_meta") {
                        NuvioSettingsSection(title = "Metadata, Ratings & Network", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                val metaSubs = listOf(
                                    SettingsCategory.INTEGRATIONS_TMDB,
                                    SettingsCategory.INTEGRATIONS_MDBLIST,
                                    SettingsCategory.INTEGRATIONS_OMDB,
                                    SettingsCategory.LIVETV_NETWORK,
                                )
                                metaSubs.forEachIndexed { idx, sub ->
                                    val badge = when (sub) {
                                        SettingsCategory.INTEGRATIONS_TMDB -> if (prefs.tmdbApiKey.isNotBlank()) "Ready" else null
                                        SettingsCategory.INTEGRATIONS_MDBLIST -> if (ext.mdbListApiKey.isNotBlank()) "Ready" else null
                                        SettingsCategory.INTEGRATIONS_OMDB -> if (ext.omdbApiKey.isNotBlank()) "Ready" else null
                                        else -> null
                                    }
                                    NuvioNavigationRow(
                                        title = sub.title,
                                        description = sub.description,
                                        icon = sub.icon,
                                        isTablet = isTablet,
                                        badge = badge,
                                        onClick = { navigateTo(sub) },
                                    )
                                    if (idx < metaSubs.lastIndex) NuvioGroupDivider(isTablet = isTablet)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_WEBDAV -> {
                    item(key = "integrations_webdav_0") {
                        NuvioSettingsSection(title = "WebDAV Connection", isTablet = isTablet) {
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
                    item(key = "integrations_jellyfin_0") {
                        NuvioSettingsSection(title = "Jellyfin / Emby Connection", isTablet = isTablet) {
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
                    item(key = "integrations_tmdb_0") {
                        NuvioSettingsSection(title = "Metadata Enrichment", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Enable TMDB Enrichment", ext.tmdbEnabled) { v -> viewModel.updateExtended { it.copy(tmdbEnabled = v) } }
                                    ByoKeyField(
                                        label = "TMDB API Key / Read Access Token",
                                        value = tmdbDraft,
                                        storedValue = prefs.tmdbApiKey,
                                        placeholder = "Paste TMDB v3 API key or v4 Read Access Token",
                                        onValueChange = { tmdbDraft = it },
                                        helperText = "Optional BYO key (strict HTTPS). Fills missing backdrop, logo, cast photos, overview, collections & recommendations when addons lack data or fail TLS.",
                                    ) { cleaned ->
                                        viewModel.saveTmdbKey(cleaned)
                                        cacheNotice = if (cleaned.isBlank()) "TMDB enrichment disabled (key cleared)." else "TMDB enrichment enabled!"
                                    }
                                    ToggleRow("Use Original Language", ext.tmdbOriginalTitleLanguage) { v -> viewModel.updateExtended { it.copy(tmdbOriginalTitleLanguage = v) } }
                                    ByoKeyField("Preferred Language Code", tmdbLangDraft, ext.tmdbPreferredLanguage, "e.g. en, bn, hi, ja", { tmdbLangDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.updateExtended { it.copy(tmdbPreferredLanguage = cleaned.lowercase().ifBlank { "en" }) }
                                        cacheNotice = "TMDB language saved."
                                    }
                                }
                            }
                        }
                    }
                    item(key = "integrations_tmdb_1") {
                        NuvioSettingsSection(title = "TMDB Data Modules", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Trailers", ext.tmdbModuleTrailers) { v -> viewModel.updateExtended { it.copy(tmdbModuleTrailers = v) } }
                                    ToggleRow("Artwork & Logos", ext.tmdbModuleArtwork) { v -> viewModel.updateExtended { it.copy(tmdbModuleArtwork = v) } }
                                    ToggleRow("Basic Info", ext.tmdbModuleBasicInfo) { v -> viewModel.updateExtended { it.copy(tmdbModuleBasicInfo = v) } }
                                    ToggleRow("Details", ext.tmdbModuleDetails) { v -> viewModel.updateExtended { it.copy(tmdbModuleDetails = v) } }
                                    ToggleRow("Cast & Crew Credits", ext.tmdbModuleCredits) { v -> viewModel.updateExtended { it.copy(tmdbModuleCredits = v) } }
                                    ToggleRow("Production Companies", ext.tmdbModuleProductions) { v -> viewModel.updateExtended { it.copy(tmdbModuleProductions = v) } }
                                    ToggleRow("Networks", ext.tmdbModuleNetworks) { v -> viewModel.updateExtended { it.copy(tmdbModuleNetworks = v) } }
                                    ToggleRow("Episodes", ext.tmdbModuleEpisodes) { v -> viewModel.updateExtended { it.copy(tmdbModuleEpisodes = v) } }
                                    ToggleRow("Episode Ratings", ext.tmdbModuleEpisodeRatings) { v -> viewModel.updateExtended { it.copy(tmdbModuleEpisodeRatings = v) } }
                                    ToggleRow("Season Posters", ext.tmdbModuleSeasonPosters) { v -> viewModel.updateExtended { it.copy(tmdbModuleSeasonPosters = v) } }
                                    ToggleRow("More Like This", ext.tmdbModuleMoreLikeThis) { v -> viewModel.updateExtended { it.copy(tmdbModuleMoreLikeThis = v) } }
                                    ToggleRow("Collections", ext.tmdbModuleCollections, showDivider = false) { v -> viewModel.updateExtended { it.copy(tmdbModuleCollections = v) } }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_MDBLIST -> {
                    item(key = "integrations_mdblist_0") {
                        NuvioSettingsSection(title = "MDBList Ratings", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Enable MDBList Ratings", ext.mdbListEnabled) { v -> viewModel.updateExtended { it.copy(mdbListEnabled = v) } }
                                    ToggleRow("Use Ratings on Hero", ext.mdbListUseOnHero) { v -> viewModel.updateExtended { it.copy(mdbListUseOnHero = v) } }
                                    ByoKeyField("MDBList API Key", mdbListKeyDraft, ext.mdbListApiKey, "Paste personal MDBList API key", { mdbListKeyDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.updateExtended { it.copy(mdbListApiKey = cleaned) }
                                        cacheNotice = if (cleaned.isBlank()) "MDBList key cleared." else "MDBList key saved locally."
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.INTEGRATIONS_OMDB -> {
                    item(key = "integrations_omdb_0") {
                        NuvioSettingsSection(title = "OMDb Ratings", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ByoKeyField("Personal OMDb API Key", omdbKeyDraft, ext.omdbApiKey, "Paste personal OMDb API key", { omdbKeyDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.updateExtended { it.copy(omdbApiKey = cleaned) }
                                        cacheNotice = if (cleaned.isBlank()) "OMDb key cleared." else "OMDb key saved locally."
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.LIVETV_NETWORK -> {
                    item(key = "livetv_network_0") {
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
                    item(key = "tracking_0") {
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
                    item(key = "tracking_1") {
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
                    item(key = "tracking_2") {
                        NuvioSettingsSection(title = "Ratings", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("Overall Ratings", ext.showOverallRatings) { v -> viewModel.updateExtended { it.copy(showOverallRatings = v) } }
                                    ToggleRow("Episode Ratings", ext.showEpisodeRatings) { v -> viewModel.updateExtended { it.copy(showEpisodeRatings = v) } }
                                    ToggleRow("Rating Map", ext.showRatingMap, showDivider = false) { v -> viewModel.updateExtended { it.copy(showRatingMap = v) } }
                                }
                            }
                        }
                    }
                    item(key = "tracking_3") {
                        NuvioSettingsSection(title = "Sources & Window", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    NuvioChipGroup("Library Source", TrackingSourceOption.entries, ext.trackingLibrarySource, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(trackingLibrarySource = v) } }
                                    NuvioChipGroup("Watch Progress Source", TrackingSourceOption.entries, ext.trackingProgressSource, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(trackingProgressSource = v) } }
                                    NuvioChipGroup("More Like This Source", TrackingSourceOption.entries, ext.trackingRecommendationsSource, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(trackingRecommendationsSource = v) } }
                                    SegmentedSettingBlock("Continue Watching Window", listOf(30, 60, 90, 180, 0), ext.trackingCwWindowDays, { if (it == 0) "All" else "${it}d" }) { v -> viewModel.updateExtended { it.copy(trackingCwWindowDays = v) } }
                                    ToggleRow("Show Comments", ext.trackingShowComments, showDivider = false) { v -> viewModel.updateExtended { it.copy(trackingShowComments = v) } }
                                }
                            }
                        }
                    }
                    item(key = "tracking_4") {
                        NuvioSettingsSection(title = "Tracking Preferences", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    ToggleRow("In-App Rating Prompt", ext.inAppRatingEnabled) { v -> viewModel.updateExtended { it.copy(inAppRatingEnabled = v) } }
                                    NuvioChipGroup("Track Rewatches", RewatchTrackMode.entries, ext.rewatchTrackMode, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(rewatchTrackMode = v) } }
                                    NuvioChipGroup("Anime ID Preference", AnimeIdPreference.entries, ext.animeIdPreference, { it.label }, tokens.accent) { v -> viewModel.updateExtended { it.copy(animeIdPreference = v) } }
                                    SegmentedSettingBlock("Watched Threshold", listOf(80, 85, 90, 95, 98), prefs.player.watchedThresholdPercent, { "$it%" }, showDivider = false) { viewModel.setWatchedThreshold(it) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.NOTIFICATIONS -> {
                    item(key = "notifications_0") {
                        NuvioNotificationsContent(
                            ext = ext,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onUpdate = viewModel::updateExtended,
                            onNotice = { cacheNotice = it },
                        )
                    }
                }

                SettingsCategory.ADVANCED -> {
                    item(key = "advanced_0") {
                        NuvioSettingsSection(title = "Startup", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioSwitchRow(
                                    title = "Remember Last Profile",
                                    description = "Open directly into the last active profile on app launch.",
                                    checked = ext.rememberLastProfile,
                                    accent = tokens.accent,
                                    isTablet = isTablet,
                                    onCheckedChange = { v -> viewModel.updateExtended { it.copy(rememberLastProfile = v) } },
                                )
                            }
                        }
                    }
                    item(key = "advanced_1") {
                        NuvioSettingsSection(title = "Network", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SegmentedSettingBlock("DNS-over-HTTPS Provider", DohProvider.entries, prefs.dohProvider, { it.label.substringBefore(" ") }, showDivider = false) { viewModel.setDoh(it) }
                                }
                            }
                        }
                    }
                    item(key = "advanced_2") {
                        NuvioBackupSection(
                            ext = ext,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onUpdate = viewModel::updateExtended,
                            onExportJson = { viewModel.exportBackupJson(ext.backupIncludeSensitive) },
                            onImportJson = { raw -> viewModel.importBackupJson(raw) },
                            onNotice = { cacheNotice = it },
                        )
                    }
                    item(key = "advanced_3") {
                        NuvioSettingsSection(title = "Cache & Maintenance", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Clear Subtitle & Image Cache",
                                    description = "Currently using $cacheSizeLabel",
                                    icon = Icons.Rounded.DeleteSweep,
                                    isTablet = isTablet,
                                    onClick = {
                                        ioScope.launch {
                                            val (freedMb, nextLabel) = withContext(Dispatchers.IO) {
                                                val before = computeCacheSizeBytes(context)
                                                runCatching {
                                                    File(context.cacheDir, "mythos_subs").deleteRecursively()
                                                    File(context.cacheDir, "mythos_http_cache").deleteRecursively()
                                                    context.cacheDir.listFiles { f ->
                                                        f.name.startsWith("mythos_home_snapshot") &&
                                                            (f.name.endsWith(".json") || f.name.endsWith(".json.tmp"))
                                                    }?.forEach { it.delete() }
                                                    val vodDir = File(context.cacheDir, "mythos_vod_cache")
                                                    if (vodDir.exists() && !androidx.media3.datasource.cache.SimpleCache.isCacheFolderLocked(vodDir)) {
                                                        vodDir.deleteRecursively()
                                                    }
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
                                    title = "Clear Metadata Cache",
                                    description = "Clears HTTP response cache, Home snapshots, and cached artwork.",
                                    icon = Icons.Rounded.DeleteSweep,
                                    isTablet = isTablet,
                                    onClick = {
                                        ioScope.launch {
                                            val (freedMb, nextLabel) = withContext(Dispatchers.IO) {
                                                val before = computeCacheSizeBytes(context)
                                                runCatching {
                                                    File(context.cacheDir, "mythos_http_cache").deleteRecursively()
                                                    context.cacheDir.listFiles { f ->
                                                        f.name.startsWith("mythos_home_snapshot") &&
                                                            (f.name.endsWith(".json") || f.name.endsWith(".json.tmp"))
                                                    }?.forEach { it.delete() }
                                                    SingletonImageLoader.get(context).diskCache?.clear()
                                                }
                                                val after = computeCacheSizeBytes(context)
                                                val freed = ((before - after).coerceAtLeast(0L) / (1024.0 * 1024.0))
                                                freed to formatBytesLabel(after)
                                            }
                                            cacheSizeLabel = nextLabel
                                            cacheNotice = "Metadata cache cleared (${String.format(Locale.US, "%.1f", freedMb)} MB freed)."
                                        }
                                    },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Reset All Preferences",
                                    description = "Keep installed addons and watch history.",
                                    icon = Icons.Rounded.Refresh,
                                    isTablet = isTablet,
                                    onClick = { showResetConfirm = true },
                                )
                            }
                        }
                    }
                    item(key = "advanced_4") {
                        NuvioSettingsSection(title = "Debugging", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                NuvioNavigationRow(
                                    title = "Debug Logs",
                                    description = if (crashLogText != null) "Crash report available — tap to inspect, copy or clear." else "No logs captured on this device.",
                                    icon = Icons.Rounded.BugReport,
                                    isTablet = isTablet,
                                    onClick = { navigateTo(SettingsCategory.DEBUG_LOGS) },
                                )
                                NuvioGroupDivider(isTablet = isTablet)
                                NuvioNavigationRow(
                                    title = "Quick Crash Popup",
                                    description = if (crashLogText != null) "Open crash report dialog." else "No crash recorded.",
                                    icon = Icons.Rounded.BugReport,
                                    isTablet = isTablet,
                                    onClick = { showCrashLogDialog = true },
                                )
                            }
                        }
                    }
                    item(key = "advanced_5") {
                        NuvioSettingsSection(title = "Active Configuration Check", isTablet = isTablet) {
                            NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                Column(modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = 4.dp)) {
                                    SettingRow("Theme & Glass", "${prefs.accentTheme.label} · ${prefs.glassIntensity.label}")
                                    SettingRow("Catalogs", "$shownCatalogCount visible / ${orderedCatalogs.size} total")
                                    SettingRow("Search & Discover", "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}")
                                    SettingRow("Decoder / Buffer / DNS", "${prefs.player.decoderMode.shortLabel} · ${prefs.player.bufferProfile.shortLabel} · ${prefs.dohProvider.label.substringBefore(" ")}")
                                    SettingRow("Metadata Source", if (prefs.tmdbApiKey.isNotBlank() && ext.tmdbEnabled) "Addons + TMDB enrichment (active)" else "Installed addons only (add TMDB key)")
                                    SettingRow("Ratings Keys", "MDBList: ${if (ext.mdbListApiKey.isNotBlank()) "set" else "off"} · OMDb: ${if (ext.omdbApiKey.isNotBlank()) "set" else "off"}")
                                    SettingRow("Self-Hosted Cloud", "${listOf(prefs.webDavUrl, prefs.jellyfinUrl).count { it.isNotBlank() }} / 2 configured", showDivider = false)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.DEBUG_LOGS -> {
                    item(key = "debug_logs_0") {
                        NuvioDebugLogsContent(
                            crashLogText = crashLogText,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onCleared = { crashLogText = null },
                            onNotice = { cacheNotice = it },
                        )
                    }
                }

                SettingsCategory.ABOUT -> {
                    item(key = "about_0") {
                        NuvioAboutContent(
                            ext = ext,
                            accent = tokens.accent,
                            surfaceColor = tokens.surfaceColor,
                            isTablet = isTablet,
                            onUpdate = viewModel::updateExtended,
                            onNotice = { cacheNotice = it },
                        )
                    }
                }
            }
        }
    }

    // === Root & Two-Pane Tablet Scaffold ===
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent).statusBarsPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (isTablet) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(232.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF090A0D))
                        .padding(top = 22.dp, bottom = 16.dp),
                ) {
                    Text(
                        text = strings.settingsTitle,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 14.dp),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = Color.White,
                    )
                    SettingsGroup.entries.forEach { group ->
                        NuvioSidebarItem(
                            label = group.localizedLabel(strings),
                            icon = group.icon,
                            selected = selectedGroup == group,
                            accent = tokens.accent,
                            onClick = {
                                selectedGroup = group
                                selectedCategory = null
                                layoutStreamsOrigin = false
                                searchQuery = ""
                                showSearch = false
                            },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                    )
                }
                VerticalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedContent(
                        targetState = selectedCategory,
                        contentKey = { it },
                        transitionSpec = {
                            (fadeIn(tween(180)) togetherWith fadeOut(tween(120))).using(null)
                        },
                        label = "tabletSettingsDetail",
                    ) { activeCat ->
                        if (activeCat != null) {
                            key(activeCat) { renderCategoryContent(activeCat) }
                        } else {
                            LazyColumn(
                                state = tabletRootListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 36.dp,
                                    end = 36.dp,
                                    top = 22.dp,
                                    bottom = scrollBottomPadding,
                                ),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                item(key = "tablet_header") {
                                    Row(
                                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = selectedGroup.localizedLabel(strings),
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontSize = 24.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.4).sp,
                                            ),
                                            color = Color.White,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (showSearch || searchQuery.isNotBlank()) Color.White.copy(alpha = 0.16f)
                                                    else Color.White.copy(alpha = 0.06f),
                                                )
                                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                                .clickable {
                                                    showSearch = !showSearch
                                                    if (!showSearch) searchQuery = ""
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                                contentDescription = strings.searchPlaceholder,
                                                tint = Color.White.copy(alpha = 0.80f),
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                                item(key = "tablet_search") {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = showSearch || searchQuery.isNotBlank(),
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut(),
                                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                                    ) {
                                        MythosInputField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = strings.searchPlaceholder,
                                            shape = CircleShape,
                                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(17.dp)) },
                                            trailingIcon = if (searchQuery.isNotEmpty()) {
                                                {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = strings.clear,
                                                        tint = MythosColors.TextMuted,
                                                        modifier = Modifier.size(17.dp).clickable { searchQuery = "" },
                                                    )
                                                }
                                            } else null,
                                        )
                                    }
                                }
                                if (searchQuery.isNotBlank()) {
                                    item(key = "tablet_search_results") {
                                        Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                                            NuvioSettingsSection(
                                                title = "Results",
                                                isTablet = true,
                                                badge = "${searchMatches.size}",
                                            ) {
                                                if (searchMatches.isEmpty()) {
                                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                                        Text(
                                                            "No settings matching \"$searchQuery\"",
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MythosColors.TextMuted,
                                                            modifier = Modifier.padding(18.dp),
                                                        )
                                                    }
                                                } else {
                                                    NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                                        searchMatches.forEachIndexed { idx, cat ->
                                                            NuvioNavigationRow(
                                                                title = cat.localizedTitle(strings),
                                                                description = pageBreadcrumb(cat),
                                                                icon = cat.icon,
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
                                        }
                                    }
                                } else {
                                    item(key = "tablet_group_${selectedGroup.name}") {
                                        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                                            renderGroupCard(group = selectedGroup)
                                        }
                                    }
                                    if (selectedGroup == SettingsGroup.SYSTEM) {
                                        item(key = "tablet_footer") { NuvioSettingsFooter() }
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
                contentKey = { it },
                transitionSpec = {
                    (fadeIn(tween(180)) togetherWith fadeOut(tween(120))).using(null)
                },
                label = "phoneSettingsNav",
                modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
            ) { activeCat ->
                if (activeCat != null) {
                    key(activeCat) { renderCategoryContent(activeCat) }
                } else {
                    val visibleGroups = remember(phoneFilterGroup) {
                        phoneFilterGroup?.let { listOf(it) } ?: SettingsGroup.entries
                    }
                    LazyColumn(
                        state = phoneRootListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = layout.edgePadding,
                            end = layout.edgePadding,
                            top = 14.dp,
                            bottom = scrollBottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "phone_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column {
                                        Text(
                                            text = strings.settingsTitle,
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.5).sp,
                                            ),
                                            color = Color.White,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "v${BuildConfig.VERSION_NAME}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                            color = Color.White.copy(alpha = 0.36f),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (showSearch || searchQuery.isNotBlank()) Color.White.copy(alpha = 0.16f)
                                                    else Color.White.copy(alpha = 0.06f),
                                                )
                                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
                                                .clickable {
                                                    showSearch = !showSearch
                                                    if (!showSearch) searchQuery = ""
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                                contentDescription = strings.searchPlaceholder,
                                                tint = Color.White.copy(alpha = 0.80f),
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }

                                AnimatedVisibility(
                                    visible = showSearch || searchQuery.isNotBlank(),
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut(),
                                ) {
                                    MythosInputField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = strings.searchPlaceholder,
                                        shape = CircleShape,
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(17.dp)) },
                                        trailingIcon = if (searchQuery.isNotEmpty()) {
                                            {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = strings.clear,
                                                    tint = MythosColors.TextMuted,
                                                    modifier = Modifier.size(16.dp).clickable { searchQuery = "" },
                                                )
                                            }
                                        } else null,
                                    )
                                }

                                // Organized quick-filter pills for zero-scroll category jump
                                if (searchQuery.isBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val allSel = phoneFilterGroup == null
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (allSel) Color.White else Color.White.copy(alpha = 0.05f))
                                                .clickable { phoneFilterGroup = null }
                                                .padding(horizontal = 13.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = "All",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = if (allSel) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = if (allSel) Color(0xFF0A0A0C) else MythosColors.TextSecondary,
                                            )
                                        }
                                        SettingsGroup.entries.forEach { group ->
                                            val sel = phoneFilterGroup == group
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (sel) Color.White else Color.White.copy(alpha = 0.05f))
                                                    .clickable { phoneFilterGroup = group }
                                                    .padding(horizontal = 13.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    text = group.localizedLabel(strings),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 12.sp,
                                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                                    ),
                                                    color = if (sel) Color(0xFF0A0A0C) else MythosColors.TextSecondary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (searchQuery.isNotBlank()) {
                            item(key = "phone_search_results") {
                                NuvioSettingsSection(
                                    title = "Results",
                                    isTablet = false,
                                    badge = "${searchMatches.size}",
                                ) {
                                    if (searchMatches.isEmpty()) {
                                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                            Text(
                                                "No settings matching \"$searchQuery\"",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MythosColors.TextMuted,
                                                modifier = Modifier.padding(18.dp),
                                            )
                                        }
                                    } else {
                                        NuvioSettingsCard(surfaceColor = tokens.surfaceColor) {
                                            searchMatches.forEachIndexed { idx, cat ->
                                                NuvioNavigationRow(
                                                    title = cat.localizedTitle(strings),
                                                    description = pageBreadcrumb(cat),
                                                    icon = cat.icon,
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
                            }
                        } else {
                            visibleGroups.forEach { group ->
                                item(key = group.name) {
                                    renderGroupCard(
                                        group = group,
                                        showGroupHeader = phoneFilterGroup == null,
                                    )
                                }
                            }
                            if (phoneFilterGroup == null || phoneFilterGroup == SettingsGroup.SYSTEM) {
                                item(key = "phone_footer") {
                                    NuvioSettingsFooter()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating toast notice — NEVER shifts LazyColumn indices or jumps scroll position!
        val activeNotice = cacheNotice
        AnimatedVisibility(
            visible = activeNotice != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp)
                .padding(bottom = layout.bottomContentPadding.coerceAtLeast(24.dp)),
        ) {
            val lum = tokens.accent.red * 0.299f + tokens.accent.green * 0.587f + tokens.accent.blue * 0.114f
            Text(
                text = activeNotice.orEmpty(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (lum > 0.6f) Color.Black else Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.accent.copy(alpha = 0.94f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 11.dp),
            )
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
    bold: Boolean = false,
    outlineEnabled: Boolean = true,
    outlineColor: Color = Color.Black,
    outlineBlurRadius: Float = 0f,
) {
    val fam = when (fontFamily) {
        SubtitleFontFamily.SANS_SERIF -> FontFamily.SansSerif
        SubtitleFontFamily.SERIF -> FontFamily.Serif
        SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
        SubtitleFontFamily.DEFAULT -> FontFamily.Default
    }
    val clampedShadow = shadowStrength.coerceIn(0f, 1f)
    val clampedBlur = outlineBlurRadius.coerceIn(0f, 8f)
    val shadow = if (outlineEnabled && (edgeStyle == SubtitleEdgeStyle.DROP_SHADOW || edgeStyle == SubtitleEdgeStyle.OUTLINE)) {
        Shadow(
            color = outlineColor.copy(alpha = clampedShadow),
            offset = Offset(1.5f, 1.5f),
            blurRadius = if (edgeStyle == SubtitleEdgeStyle.DROP_SHADOW) (2f + clampedShadow * 8f + clampedBlur * 1.5f) else (1f + clampedShadow * 2f + clampedBlur * 1.2f),
        )
    } else null
    val previewSp = fontSizeSp.coerceIn(13f, 28f).sp
    val previewBg = Color.Black.copy(alpha = bgOpacity.coerceIn(0f, 1f))
    val previewStyle = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = fam,
        fontSize = previewSp,
        lineHeight = previewSp * 1.25f,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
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
    val entries = context.cacheDir.listFiles { f ->
        f.name == "mythos_subs" ||
            f.name == "mythos_http_cache" ||
            f.name == "mythos_vod_cache" ||
            f.name.contains("image") ||
            (f.name.startsWith("mythos_home_snapshot") && (f.name.endsWith(".json") || f.name.endsWith(".json.tmp")))
    }.orEmpty()
    entries.sumOf { entry ->
        when {
            entry.isFile -> entry.length()
            entry.isDirectory -> entry.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            else -> 0L
        }
    }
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
    val accent = LocalMythosTokens.current.accent
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
            color = Color.White,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
        )
        NuvioValuePill(text = value, accent = accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SegmentedSettingBlock(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    showDivider: Boolean = true,
    onSelect: (T) -> Unit,
) {
    val accent = LocalMythosTokens.current.accent
    val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
    val onAccent = if (lum > 0.62f) Color(0xFF0A0B0E) else Color.White
    val fitsSingleTrack = options.size in 2..4 && options.all { labelOf(it).length <= 12 }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 13.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
            color = Color.White,
        )
        Spacer(Modifier.height(10.dp))
        if (fitsSingleTrack) {
            NuvioSegmentedTrack(
                options = options,
                selected = selected,
                labelOf = labelOf,
                accent = accent,
                onSelect = onSelect,
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                options.forEach { opt ->
                    val isSel = opt == selected
                    Text(
                        text = labelOf(opt),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSel) onAccent else MythosColors.TextSecondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSel) accent else Color.White.copy(alpha = 0.055f))
                            .border(
                                0.6.dp,
                                if (isSel) accent else Color.White.copy(alpha = 0.09f),
                                CircleShape,
                            )
                            .clickable { onSelect(opt) }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(13.dp))
        if (showDivider) HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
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

/** A per-catalog switch drawn as a pill: filled in the accent when on, quiet outline when off. */
@Composable
private fun CatalogPillToggle(
    label: String,
    on: Boolean,
    accent: Color,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    // Easing the colours keeps a tap from feeling like a jump cut.
    val bg by animateColorAsState(
        targetValue = if (on) accent.copy(alpha = 0.18f) else MythosColors.Mist,
        animationSpec = tween(160),
        label = "pillBg",
    )
    val stroke by animateColorAsState(
        targetValue = if (on) accent.copy(alpha = 0.55f) else MythosColors.HairlineSubtle,
        animationSpec = tween(160),
        label = "pillStroke",
    )
    val fg by animateColorAsState(
        targetValue = if (on) accent else MythosColors.TextMuted,
        animationSpec = tween(160),
        label = "pillFg",
    )
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(0.75.dp, stroke, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * "All on / All off" for one per-catalog switch, on the same line as its name, so the bulk switches
 * read as a small table instead of a row of loose chips.
 */
@Composable
private fun BulkSwitchRow(
    title: String,
    allOn: Boolean,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit,
) {
    val accent = LocalMythosTokens.current.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CatalogPillToggle(label = "All on", on = allOn, accent = accent, onClick = onAllOn)
        CatalogPillToggle(label = "All off", on = !allOn, accent = accent, onClick = onAllOff)
    }
}

/**
 * One catalog (or "Automatic") in the hero pool picker: a full-width row that reads as a switch,
 * with the check mark filled in the accent when the catalog feeds the billboard.
 */
@Composable
private fun HeroSourceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    isTablet: Boolean,
    icon: ImageVector = Icons.Rounded.ViewCarousel,
    onToggle: () -> Unit,
) {
    val rowBg by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(160),
        label = "heroRowBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) accent else Color.White.copy(alpha = 0.34f),
        animationSpec = tween(160),
        label = "heroRowIcon",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .background(rowBg)
            .padding(
                horizontal = if (isTablet) 18.dp else 14.dp,
                vertical = if (isTablet) 12.dp else 11.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = if (selected) accent.copy(alpha = 0.85f) else MythosColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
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

@OptIn(ExperimentalLayoutApi::class)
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
    val accent = LocalMythosTokens.current.accent
    val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
    val onAccent = if (lum > 0.58f) Color.Black else Color.White
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        Spacer(Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            options.forEach { opt ->
                val isSel = opt == selected
                val swatch = colorOf(opt)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSel) accent else Color.White.copy(alpha = 0.055f))
                        .border(0.6.dp, if (isSel) accent else Color.White.copy(alpha = 0.09f), CircleShape)
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(0.75.dp, if (isSel) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.35f), CircleShape),
                    )
                    Text(
                        text = labelOf(opt),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSel) onAccent else MythosColors.TextSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(13.dp))
        if (showDivider) HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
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
    val strings = LocalMythosStrings.current
    val focusManager = LocalFocusManager.current
    val isDirty = value.trim() != storedValue.trim()
    val isSaved = storedValue.isNotBlank() && !isDirty
    val accentLum = tokens.accent.red * 0.299f + tokens.accent.green * 0.587f + tokens.accent.blue * 0.114f
    val onAccent = if (accentLum > 0.62f) Color(0xFF0A0B0E) else Color.White
    Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                color = Color.White,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            when {
                isDirty -> Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFF5C518).copy(alpha = 0.14f))
                        .border(0.6.dp, Color(0xFFF5C518).copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFF5C518)))
                    Text(
                        "Unsaved",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = Color(0xFFFDE68A),
                    )
                }
                isSaved -> StatusTag(configured = true, accent = tokens.accent)
            }
        }
        if (!helperText.isNullOrBlank()) {
            Text(helperText, style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp), color = MythosColors.TextMuted)
        }
        MythosInputField(value = value, onValueChange = onValueChange, placeholder = placeholder)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSave(value.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = onAccent),
                shape = CircleShape,
            ) {
                Text(if (storedValue.isBlank()) strings.save else strings.update, fontWeight = FontWeight.SemiBold)
            }
            if (value.isNotBlank() || storedValue.isNotBlank()) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        onValueChange("")
                        onSave("")
                    },
                ) {
                    Text(strings.clear, color = MythosColors.TextSecondary)
                }
            }
        }
        if (showDivider) HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
    }
}

@Composable
private fun SettingRow(title: String, value: String, showDivider: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(top = 13.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                color = Color.White,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = MythosColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(13.dp))
        if (showDivider) HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, showDivider: Boolean = true, onToggle: (Boolean) -> Unit) {
    val tokens = LocalMythosTokens.current
    val accentLum = tokens.accent.red * 0.299f + tokens.accent.green * 0.587f + tokens.accent.blue * 0.114f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(top = 7.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                color = Color.White,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = if (accentLum > 0.68f) Color(0xFF0A0B0E) else Color.White,
                    checkedTrackColor = tokens.accent,
                    checkedBorderColor = tokens.accent,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                    uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                    uncheckedBorderColor = Color.White.copy(alpha = 0.14f),
                ),
            )
        }
        Spacer(Modifier.height(5.dp))
        if (showDivider) HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 0.5.dp)
    }
}

