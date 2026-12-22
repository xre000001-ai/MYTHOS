package app.mythos.ui.settings

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ViewCarousel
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mythos.BuildConfig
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
import app.mythos.core.model.CollectionFolder
import app.mythos.core.model.CollectionFolderSource
import app.mythos.core.model.CollectionOrganizer
import app.mythos.core.model.CollectionSourceKind
import app.mythos.core.model.CustomCatalogKind
import app.mythos.core.model.CustomCatalogSpec
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DiscoverLayoutMode
import app.mythos.core.model.DohProvider
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.HomeCollection
import app.mythos.core.model.MaxResolutionCap
import app.mythos.core.model.NavBarPosition
import app.mythos.core.model.NextEpisodeThresholdMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.PlayerToolbarButton
import app.mythos.core.model.PlayerToolbarLayout
import app.mythos.core.model.PlayerToolbarPlacement
import app.mythos.core.model.PosterShape
import app.mythos.core.model.RailStyle
import app.mythos.core.model.SearchGroupingMode
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.SubtitleFontFamily
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.model.SubtitleTextColor
import app.mythos.core.model.TransportMode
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

private enum class SettingsGroup(val label: String) {
    PERSONALIZATION("Personalization"),
    PLAYBACK("Playback & Media"),
    SOURCES("Sources & Network"),
    SYSTEM("System"),
}

private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val group: SettingsGroup,
    val searchKeywords: String,
) {
    APPEARANCE(
        title = "Appearance & Layout",
        icon = Icons.Rounded.Palette,
        group = SettingsGroup.PERSONALIZATION,
        searchKeywords = "accent theme color swatch glass hero style auto advance dynamic background underline landscape grid navigation bar dock live tv continue watching title badge wallpaper",
    ),
    CATALOGS(
        title = "Home & Catalogs",
        icon = Icons.Rounded.ViewCarousel,
        group = SettingsGroup.PERSONALIZATION,
        searchKeywords = "catalog organize reorder move top bottom up down hide all show all rename rail row home discover curated backdrop hero limit max items addon preview filter",
    ),
    SEARCH(
        title = "Search & Discover",
        icon = Icons.Rounded.Search,
        group = SettingsGroup.PERSONALIZATION,
        searchKeywords = "search discover unified per addon grouping recent history clear browse rows catalog grid top result",
    ),
    PLAYER(
        title = "Player & Controls",
        icon = Icons.Rounded.PlayCircle,
        group = SettingsGroup.PLAYBACK,
        searchKeywords = "decoder engine ffmpeg hardware software seek precision buffer cache http transport speed aspect resize landscape lock glass controls nuvio clean frosted preset skip buttons double tap hold 2x speed rail side gestures brightness volume swipe ends at title logo notch auto hide bar alignment skip intro pip watched threshold private viewing external player",
    ),
    AUDIO(
        title = "Audio & DSP",
        icon = Icons.Rounded.GraphicEq,
        group = SettingsGroup.PLAYBACK,
        searchKeywords = "night mode dialogue lift volume boost loudness preferred audio language secondary skip silence dsp",
    ),
    SUBTITLES(
        title = "Subtitles & Styling",
        icon = Icons.Rounded.Subtitles,
        group = SettingsGroup.PLAYBACK,
        searchKeywords = "font family sans serif monospace color swatch opacity edge shadow outline size background per line bottom offset preferred language preview",
    ),
    STREAMS(
        title = "Details & Smart Streams",
        icon = Icons.Rounded.AutoAwesome,
        group = SettingsGroup.PLAYBACK,
        searchKeywords = "icon action row download button smart sorting ranking search bar cam ts low quality default sort resolution cap cellular mobile data auto play fallback next source",
    ),
    DOWNLOADS(
        title = "Downloads",
        icon = Icons.Rounded.Download,
        group = SettingsGroup.SOURCES,
        searchKeywords = "wifi only download subfolder folder storage movies",
    ),
    LIVETV_NETWORK(
        title = "Live TV & Network",
        icon = Icons.Rounded.LiveTv,
        group = SettingsGroup.SOURCES,
        searchKeywords = "dns https doh cloudflare quad9 adguard epg xmltv auto detect playlist xtream stalker",
    ),
    INTEGRATIONS(
        title = "Cloud & Integrations",
        icon = Icons.Rounded.Cloud,
        group = SettingsGroup.SOURCES,
        searchKeywords = "webdav jellyfin emby tmdb trakt anilist wetrakr publicmetadb api key token cloud",
    ),
    ABOUT(
        title = "Storage & About",
        icon = Icons.Rounded.Info,
        group = SettingsGroup.SYSTEM,
        searchKeywords = "cache clear reset preferences diagnostics status check version media3 nextlib ffmpeg license source",
    ),
}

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
    fun addCustomCatalog(spec: CustomCatalogSpec) = viewModelScope.launch { repo.addCustomCatalog(spec) }
    fun removeCustomCatalog(id: String) = viewModelScope.launch { repo.removeCustomCatalog(id) }
    fun saveHomeCollections(items: List<HomeCollection>) = viewModelScope.launch { repo.saveHomeCollections(items) }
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
 * Organized NuvioMobile-Enhanced Profile + Settings Hub:
 * unified Profile Insights card at top, instant search filter, responsive 2-column
 * category grid on wide screens, and clean segmented sub-pages for every control.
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
    val tokens = LocalMythosTokens.current
    val layout = LocalMythosLayout.current

    val catalogRefs by viewModel.catalogRefs.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val savedCount by viewModel.savedCount.collectAsStateWithLifecycle()
    val watchedCount by viewModel.watchedCount.collectAsStateWithLifecycle()
    val minutesWatched by viewModel.minutesWatched.collectAsStateWithLifecycle()
    val avgRating by viewModel.avgRating.collectAsStateWithLifecycle()

    LaunchedEffect(prefs.activeProfileId) {
        viewModel.syncProfile(prefs.activeProfileId)
    }

    var selectedCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showExtPlayerPicker by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var renamingCatalog by remember { mutableStateOf<CatalogRef?>(null) }
    var renameCatalogDraft by remember { mutableStateOf("") }
    var catalogFilterQuery by remember { mutableStateOf("") }
    var catalogAddonFilter by remember { mutableStateOf<String?>(null) }
    var customCatalogName by remember { mutableStateOf("") }
    var customCatalogId by remember { mutableStateOf("") }
    var customCatalogKind by remember { mutableStateOf(CustomCatalogKind.LIST) }
    var customCatalogStyle by remember { mutableStateOf(RailStyle.POSTER) }
    var newCollectionTitle by remember { mutableStateOf("") }
    var newCollectionPinned by remember { mutableStateOf(false) }
    var addingFolderCollectionId by remember { mutableStateOf<String?>(null) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }
    var cacheSizeLabel by remember { mutableStateOf("Calculating...") }
    val ioScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        cacheSizeLabel = withContext(Dispatchers.IO) { computeCacheSizeLabel(context) }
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

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    val activeProfile = profiles.firstOrNull { it.id == prefs.activeProfileId }
    val profileName = activeProfile?.name ?: prefs.activeProfileId.replaceFirstChar { it.uppercase() }
    val profileColor = activeProfile?.avatarColorHex?.let { Color(it) } ?: tokens.accent
    val watchTimeText = remember(minutesWatched) {
        if (minutesWatched >= 60) "${minutesWatched / 60}h ${minutesWatched % 60}m" else "${minutesWatched}m"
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

    fun categorySummary(cat: SettingsCategory): String = when (cat) {
        SettingsCategory.APPEARANCE -> "${prefs.accentTheme.label} · ${prefs.glassIntensity.label} · ${prefs.heroStyle.label}"
        SettingsCategory.CATALOGS -> {
            if (orderedCatalogs.isEmpty()) "Reorder, hide & rename addon catalogs"
            else {
                val hidden = orderedCatalogs.count { it.key in prefs.catalogConfig.hiddenKeys }
                val shown = orderedCatalogs.size - hidden
                "$shown shown · $hidden hidden"
            }
        }
        SettingsCategory.SEARCH -> "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}${if (prefs.recentSearchesEnabled) " · ${prefs.recentSearches.size} recent" else " · History off"}"
        SettingsCategory.PLAYER -> "${prefs.player.decoderMode.shortLabel} · ${prefs.player.doubleTapSeekSec}s tap · ${prefs.player.controlsAutoHideSec}s hide · ${prefs.player.toolbarAlignment.label}"
        SettingsCategory.AUDIO -> "Night: ${prefs.player.nightMode.label} · Boost ${prefs.player.volumeBoostPercent}% · ${prefs.preferredAudioLanguage.uppercase()}"
        SettingsCategory.SUBTITLES -> "${prefs.subtitles.fontFamily.label} · ${prefs.subtitles.fontSizeSp.roundToInt()}sp · ${(prefs.subtitles.textOpacity * 100).roundToInt()}% · ${prefs.subtitles.preferredLanguage.ifBlank { "Off" }.uppercase()}"
        SettingsCategory.STREAMS -> "${prefs.defaultStreamSortMode.name.replace("_", " ")} · Cap ${prefs.maxResolutionCap.label}${if (prefs.smartAutoPlay) " · Auto-Play" else ""}"
        SettingsCategory.DOWNLOADS -> "${if (prefs.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} · ${prefs.downloadSubfolder}"
        SettingsCategory.LIVETV_NETWORK -> "DNS: ${prefs.dohProvider.label} · EPG ${if (prefs.epgAutoDetect) "Auto" else "Manual"}"
        SettingsCategory.INTEGRATIONS -> {
            val connected = listOf(prefs.webDavUrl, prefs.jellyfinUrl, prefs.traktClientId, prefs.anilistToken, prefs.wetrakrKey, prefs.publicMetaDbKey).count { it.isNotBlank() }
            if (connected == 0) "WebDAV, Jellyfin, Trakt, AniList & more" else "$connected service(s) configured"
        }
        SettingsCategory.ABOUT -> "v${BuildConfig.VERSION_NAME} · Cache $cacheSizeLabel · Media3 + FFmpeg"
    }

    renamingCatalog?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingCatalog = null },
            containerColor = tokens.surfaceColor,
            title = { Text("Rename Catalog") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${target.addonName} · Original: ${target.originalName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                    MythosInputField(
                        value = renameCatalogDraft,
                        onValueChange = { renameCatalogDraft = it },
                        placeholder = target.originalName,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCatalogConfig(
                            CatalogOrganizer.rename(target.key, renameCatalogDraft, prefs.catalogConfig),
                        )
                        renamingCatalog = null
                        cacheNotice = if (renameCatalogDraft.isBlank()) "Restored original catalog name." else "Catalog renamed."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (prefs.catalogConfig.customNames.containsKey(target.key)) {
                        TextButton(
                            onClick = {
                                viewModel.saveCatalogConfig(
                                    CatalogOrganizer.rename(target.key, "", prefs.catalogConfig),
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
            containerColor = tokens.surfaceColor,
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
            containerColor = tokens.surfaceColor,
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

    addingFolderCollectionId?.let { targetColId ->
        val targetCol = prefs.homeCollections.firstOrNull { it.id == targetColId }
        if (targetCol != null) {
            AddCollectionFolderDialog(
                collectionTitle = targetCol.title,
                availableCatalogs = orderedCatalogs,
                hasTmdbKey = prefs.tmdbApiKey.isNotBlank(),
                accent = tokens.accent,
                surfaceColor = tokens.surfaceColor,
                mistColor = tokens.mistColor,
                onDismiss = { addingFolderCollectionId = null },
                onSave = { newFolder ->
                    val beforeCount = targetCol.folders.size
                    val updated = CollectionOrganizer.addFolder(prefs.homeCollections, targetColId, newFolder)
                    val afterCount = updated.firstOrNull { it.id == targetColId }?.folders?.size ?: beforeCount
                    addingFolderCollectionId = null
                    if (afterCount > beforeCount) {
                        viewModel.saveHomeCollections(updated)
                        cacheNotice = "Added folder \"${newFolder.title}\" to ${targetCol.title}."
                    } else {
                        cacheNotice = "Maximum of 40 folders reached in ${targetCol.title}."
                    }
                },
            )
        } else {
            addingFolderCollectionId = null
        }
    }

    val filteredCategories = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) SettingsCategory.entries
        else SettingsCategory.entries.filter {
            it.title.lowercase().contains(q) || it.searchKeywords.contains(q)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "settingsCategoryNav",
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .statusBarsPadding(),
        ) { activeCat ->
            if (activeCat == null) {
                // === PROFILE & SETTINGS HUB ===
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = layout.edgePadding,
                        end = layout.edgePadding,
                        top = 14.dp,
                        bottom = layout.bottomContentPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Settings", style = MaterialTheme.typography.displaySmall)
                                Text(
                                    "Profile insights, player controls & preferences",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextMuted,
                                )
                            }
                            Text(
                                "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.accent.copy(alpha = 0.14f))
                                    .border(0.75.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }

                    // NuvioMobile-Enhanced Profile Insights Hero Card
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            profileColor.copy(alpha = 0.24f),
                                            tokens.surfaceColor,
                                            tokens.surfaceColor,
                                        ),
                                    ),
                                )
                                .border(0.75.dp, MythosColors.HairlineStrong, RoundedCornerShape(18.dp))
                                .clickable { onOpenProfiles() }
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(profileColor, profileColor.copy(alpha = 0.55f)),
                                                ),
                                            )
                                            .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = profileName.take(1).uppercase(),
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                                            color = Color.White,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profileName,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Active Profile · Tap to switch or edit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text("Profiles", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                InsightStatTile("Watched", watchedCount.toString(), Modifier.weight(1f))
                                InsightStatTile("Time", watchTimeText, Modifier.weight(1f))
                                InsightStatTile("Library", savedCount.toString(), Modifier.weight(1f))
                                InsightStatTile("Avg Rating", if (avgRating > 0f) String.format(Locale.US, "%.1f", avgRating) else "—", Modifier.weight(1f))
                            }

                            // Compact live status strip mirroring NuvioMobile-Enhanced hub quick summary
                            val activeAddonCount = remember(orderedCatalogs) { orderedCatalogs.map { it.addonId }.distinct().size }
                            val shownCatalogCount = remember(orderedCatalogs, prefs.catalogConfig) {
                                orderedCatalogs.count { it.key !in prefs.catalogConfig.hiddenKeys }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HubStatusChip(
                                    label = "$activeAddonCount addons · $shownCatalogCount catalogs",
                                    accent = tokens.accent,
                                    onClick = { selectedCategory = SettingsCategory.CATALOGS },
                                )
                                HubStatusChip(
                                    label = "Search: ${prefs.searchGroupingMode.label}",
                                    accent = tokens.accent,
                                    onClick = { selectedCategory = SettingsCategory.SEARCH },
                                )
                                HubStatusChip(
                                    label = "Decoder: ${prefs.player.decoderMode.shortLabel}",
                                    accent = tokens.accent,
                                    onClick = { selectedCategory = SettingsCategory.PLAYER },
                                )
                                HubStatusChip(
                                    label = "DNS: ${prefs.dohProvider.label.substringBefore(" ")}",
                                    accent = tokens.accent,
                                    onClick = { selectedCategory = SettingsCategory.LIVETV_NETWORK },
                                )
                            }
                        }
                    }

                    // Instant Settings Search
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MythosInputField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = "Search settings (decoder, subtitles, skip, dns)…",
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MythosColors.TextMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MythosColors.Mist)
                                        .clickable { searchQuery = "" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    cacheNotice?.let { note ->
                        item {
                            Text(note, style = MaterialTheme.typography.labelSmall, color = tokens.accent)
                        }
                    }

                    if (filteredCategories.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("No settings match \"$searchQuery\"", style = MaterialTheme.typography.bodyMedium, color = MythosColors.TextMuted)
                            }
                        }
                    } else {
                        val isSearching = searchQuery.isNotBlank()
                        if (isSearching) {
                            item {
                                SettingSectionLabel("Matching Categories (${filteredCategories.size})")
                            }
                            if (layout.isMediumOrWider) {
                                items(filteredCategories.chunked(2), key = { pair -> "cat_s_${pair.joinToString("_") { it.name }}" }) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        pair.forEach { cat ->
                                            SettingsCategoryCard(
                                                category = cat,
                                                summary = categorySummary(cat),
                                                accent = tokens.accent,
                                                onClick = { selectedCategory = cat },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            } else {
                                items(filteredCategories, key = { "s_${it.name}" }) { cat ->
                                    SettingsCategoryCard(
                                        category = cat,
                                        summary = categorySummary(cat),
                                        accent = tokens.accent,
                                        onClick = { selectedCategory = cat },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        } else {
                            SettingsGroup.entries.forEach { group ->
                                val groupItems = filteredCategories.filter { it.group == group }
                                if (groupItems.isNotEmpty()) {
                                    item(key = "grp_${group.name}") {
                                        SettingSectionLabel(group.label)
                                    }
                                    if (layout.isMediumOrWider) {
                                        items(groupItems.chunked(2), key = { pair -> "cat_row_${pair.joinToString("_") { it.name }}" }) { pair ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                pair.forEach { cat ->
                                                    SettingsCategoryCard(
                                                        category = cat,
                                                        summary = categorySummary(cat),
                                                        accent = tokens.accent,
                                                        onClick = { selectedCategory = cat },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    } else {
                                        items(groupItems, key = { it.name }) { cat ->
                                            SettingsCategoryCard(
                                                category = cat,
                                                summary = categorySummary(cat),
                                                accent = tokens.accent,
                                                onClick = { selectedCategory = cat },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // === CATEGORY DETAIL VIEW ===
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = layout.edgePadding,
                        end = layout.edgePadding,
                        top = 12.dp,
                        bottom = layout.bottomContentPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MythosColors.Mist)
                                    .border(0.75.dp, MythosColors.HairlineSubtle, CircleShape)
                                    .clickable { selectedCategory = null },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeCat.title, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(categorySummary(activeCat), style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    cacheNotice?.let { note ->
                        item {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = tokens.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tokens.accent.copy(alpha = 0.14f))
                                    .border(0.75.dp, tokens.accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            )
                        }
                    }

                    when (activeCat) {
                        SettingsCategory.APPEARANCE -> {
                            item {
                                SettingSectionLabel("Theme & Surfaces")
                                ObsidianSectionCard {
                                    SegmentedSettingBlock(
                                        title = "Background Surface",
                                        options = BackgroundMode.entries,
                                        selected = prefs.backgroundMode,
                                        labelOf = { it.label },
                                    ) { viewModel.setBackgroundMode(it) }
                                    SegmentedColorSettingBlock(
                                        title = "Accent Theme",
                                        options = AccentTheme.entries,
                                        selected = prefs.accentTheme,
                                        labelOf = { it.label.substringBefore(" ") },
                                        colorOf = { Color(it.primaryHex) },
                                    ) { viewModel.setAccent(it) }
                                    SegmentedSettingBlock("Glass UI Mode", GlassUiIntensity.entries, prefs.glassIntensity, { it.label }) { viewModel.setGlass(it) }
                                    SegmentedSettingBlock("Hero Style", HeroStyle.entries, prefs.heroStyle, { it.label }) { viewModel.setHeroStyle(it) }
                                    ToggleRow("Hero Auto-Advance", prefs.heroAutoAdvance) { viewModel.toggleHeroAutoAdvance(it) }
                                    ToggleRow("Dynamic Hero Background Tint", prefs.dynamicBackground) { viewModel.toggleDynamicBg(it) }
                                    ToggleRow("Catalog Rail Accent Underline", prefs.catalogAccentUnderline, showDivider = false) { viewModel.toggleAccentUnderline(it) }
                                }
                            }
                            item {
                                SettingSectionLabel("Navigation & Home Cards")
                                ObsidianSectionCard {
                                    SegmentedSettingBlock("Nav Bar Position (Phone)", NavBarPosition.entries, prefs.navBarPosition, { it.label }) { viewModel.setNavPosition(it) }
                                    ToggleRow("Landscape Catalog Grid (16:9)", prefs.landscapeGrid) { viewModel.toggleLandscapeGrid(it) }
                                    ToggleRow("Show Live TV Tab in Dock", prefs.showLiveTvInDock) { viewModel.toggleLiveTvInDock(it) }
                                    ToggleRow("Continue Watching: Show Title", prefs.cwShowTitle) { viewModel.toggleCwShowTitle(it) }
                                    ToggleRow("Continue Watching: Show Badge", prefs.cwShowBadge) { viewModel.toggleCwShowBadge(it) }
                                    ByoKeyField("App Background Image URL", appBgDraft, prefs.appBackgroundUrl, "https://.../bg.jpg (optional)", { appBgDraft = it }, showDivider = false) { cleaned ->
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

                        SettingsCategory.CATALOGS -> {
                            item {
                                SettingSectionLabel("Home & Hero Behavior")
                                ObsidianSectionCard {
                                    ToggleRow("Hero: Widescreen Backdrops Only", prefs.catalogConfig.heroBackdropsOnly) { enabled ->
                                        viewModel.saveCatalogConfig(prefs.catalogConfig.copy(heroBackdropsOnly = enabled))
                                    }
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
                                                val styleTag = when (CatalogOrganizer.resolveStyle(ref.key, prefs.catalogConfig)) {
                                                    RailStyle.TOP_RANKED -> " · 1-2-3"
                                                    RailStyle.WIDE_SHOWCASE -> " · 16:9"
                                                    else -> ""
                                                }
                                                Text(
                                                    text = "${idx + 1}. $title$styleTag",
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
                                            prefs.catalogConfig.customNames.isNotEmpty() ||
                                            prefs.catalogConfig.railStyles.isNotEmpty()
                                        ) {
                                            BulkActionChip(label = "Reset All", icon = Icons.Rounded.Refresh) {
                                                viewModel.saveCatalogConfig(CatalogOrganizer.resetOrganization(prefs.catalogConfig))
                                                catalogFilterQuery = ""
                                                catalogAddonFilter = null
                                                cacheNotice = "Catalog order, styles, visibility & names reset."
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
                                            val vaultStyles = listOf(
                                                RailStyle.POSTER to "Poster",
                                                RailStyle.TOP_RANKED to "Ranked 1-2-3",
                                                RailStyle.WIDE_SHOWCASE to "Wide 16:9",
                                            )
                                            filteredCatalogs.forEachIndexed { localIdx, ref ->
                                                val globalIdx = indexByKey[ref.key] ?: localIdx
                                                val isFirst = globalIdx <= 0
                                                val isLast = globalIdx >= allCatalogKeys.lastIndex
                                                val isVisible = ref.key !in prefs.catalogConfig.hiddenKeys
                                                val displayTitle = CatalogOrganizer.resolveTitle(ref, prefs.catalogConfig)
                                                val currentStyle = CatalogOrganizer.resolveStyle(ref.key, prefs.catalogConfig)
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
                                                                .background(if (isVisible) tokens.accent.copy(alpha = 0.16f) else tokens.mistColor)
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
                                                                .background(if (isVisible) tokens.accent.copy(alpha = 0.18f) else tokens.mistColor)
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
                                                    // Stylish Vault Template selector for this catalog
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        vaultStyles.forEach { (styleOpt, styleLabel) ->
                                                            val isSelectedStyle = currentStyle == styleOpt
                                                            HubStatusChip(
                                                                label = styleLabel,
                                                                accent = if (isSelectedStyle) tokens.accent else MythosColors.TextMuted,
                                                                highlighted = isSelectedStyle,
                                                                onClick = {
                                                                    viewModel.saveCatalogConfig(
                                                                        CatalogOrganizer.setRailStyle(ref.key, styleOpt, prefs.catalogConfig),
                                                                    )
                                                                },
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
                                        "Pick a vault display style (Poster, Ranked 1-2-3, or Wide 16:9) for any installed catalog. Changes apply immediately to Home and Discover.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                            item {
                                Spacer(Modifier.height(10.dp))
                                SettingSectionLabel("Collection Vaults — Folder Hubs (${prefs.homeCollections.size})")
                                ObsidianSectionCard {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            "Create Nuvio-style Home shelves with clickable folder tiles. Each folder groups one or more installed addon catalogs (and optional TMDB IDs).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextMuted,
                                        )
                                        MythosInputField(
                                            value = newCollectionTitle,
                                            onValueChange = { newCollectionTitle = it },
                                            placeholder = "Collection row title (e.g. Streaming Vault)",
                                        )
                                        ToggleRow(
                                            title = "Pin above catalog rails",
                                            checked = newCollectionPinned,
                                            showDivider = false,
                                        ) { newCollectionPinned = it }
                                        Button(
                                            onClick = {
                                                val clean = newCollectionTitle.trim()
                                                if (clean.isBlank()) {
                                                    cacheNotice = "Enter a collection title first."
                                                } else {
                                                    val next = CollectionOrganizer.addCollection(
                                                        existing = prefs.homeCollections,
                                                        title = clean,
                                                        pinToTop = newCollectionPinned,
                                                    )
                                                    if (next.size == prefs.homeCollections.size) {
                                                        cacheNotice = "Maximum of 24 collections reached."
                                                    } else {
                                                        viewModel.saveHomeCollections(next)
                                                        newCollectionTitle = ""
                                                        newCollectionPinned = false
                                                        cacheNotice = "Created collection \"$clean\"."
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
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Create Collection", fontWeight = FontWeight.SemiBold)
                                        }

                                        if (prefs.homeCollections.isNotEmpty()) {
                                            HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                            prefs.homeCollections.forEachIndexed { colIdx, col ->
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(tokens.surfaceColor)
                                                        .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(12.dp))
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.CollectionsBookmark,
                                                            contentDescription = null,
                                                            tint = tokens.accent,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                col.title,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = Color.White,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                "${col.folders.size} folder${if (col.folders.size == 1) "" else "s"}" +
                                                                    if (col.pinToTop) " · Pinned Top" else "",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MythosColors.TextMuted,
                                                            )
                                                        }
                                                        CatalogOrderIconButton(
                                                            Icons.Rounded.PushPin,
                                                            if (col.pinToTop) "Unpin" else "Pin to top",
                                                            enabled = true,
                                                        ) {
                                                            viewModel.saveHomeCollections(
                                                                CollectionOrganizer.togglePinToTop(prefs.homeCollections, col.id),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(Icons.Rounded.ArrowUpward, "Move Up", enabled = colIdx > 0) {
                                                            viewModel.saveHomeCollections(
                                                                CollectionOrganizer.moveCollection(prefs.homeCollections, col.id, -1),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(
                                                            Icons.Rounded.ArrowDownward,
                                                            "Move Down",
                                                            enabled = colIdx < prefs.homeCollections.lastIndex,
                                                        ) {
                                                            viewModel.saveHomeCollections(
                                                                CollectionOrganizer.moveCollection(prefs.homeCollections, col.id, +1),
                                                            )
                                                        }
                                                        CatalogOrderIconButton(Icons.Rounded.DeleteOutline, "Delete", enabled = true) {
                                                            viewModel.saveHomeCollections(
                                                                CollectionOrganizer.removeCollection(prefs.homeCollections, col.id),
                                                            )
                                                        }
                                                    }

                                                    if (col.folders.isNotEmpty()) {
                                                        col.folders.forEachIndexed { fIdx, fld ->
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .background(tokens.mistColor.copy(alpha = 0.55f))
                                                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            ) {
                                                                Text(
                                                                    text = fld.coverEmoji?.takeIf { it.isNotBlank() } ?: "📁",
                                                                    fontSize = 14.sp,
                                                                )
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(
                                                                        fld.title,
                                                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                                        color = Color.White,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Text(
                                                                        "${fld.tileShape.name.lowercase().replaceFirstChar(Char::uppercase)} · ${fld.sources.size} source${if (fld.sources.size == 1) "" else "s"}",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MythosColors.TextMuted,
                                                                    )
                                                                }
                                                                CatalogOrderIconButton(Icons.Rounded.ArrowUpward, "Move Folder Up", enabled = fIdx > 0) {
                                                                    viewModel.saveHomeCollections(
                                                                        CollectionOrganizer.moveFolder(prefs.homeCollections, col.id, fld.id, -1),
                                                                    )
                                                                }
                                                                CatalogOrderIconButton(
                                                                    Icons.Rounded.ArrowDownward,
                                                                    "Move Folder Down",
                                                                    enabled = fIdx < col.folders.lastIndex,
                                                                ) {
                                                                    viewModel.saveHomeCollections(
                                                                        CollectionOrganizer.moveFolder(prefs.homeCollections, col.id, fld.id, +1),
                                                                    )
                                                                }
                                                                CatalogOrderIconButton(Icons.Rounded.Close, "Remove Folder", enabled = true) {
                                                                    viewModel.saveHomeCollections(
                                                                        CollectionOrganizer.removeFolder(prefs.homeCollections, col.id, fld.id),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }

                                                    BulkActionChip(label = "Add Folder", icon = Icons.Rounded.Add) {
                                                        addingFolderCollectionId = col.id
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                val hasTmdbKey = prefs.tmdbApiKey.isNotBlank()
                                val vaultStyles = listOf(
                                    RailStyle.POSTER to "Poster",
                                    RailStyle.TOP_RANKED to "Ranked 1-2-3",
                                    RailStyle.WIDE_SHOWCASE to "Wide 16:9",
                                )
                                Spacer(Modifier.height(10.dp))
                                SettingSectionLabel("Custom Vault Collections (${prefs.customCatalogs.size})")
                                ObsidianSectionCard {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            if (hasTmdbKey) {
                                                "Add your own TMDB List, Collection, or Genre ID as a styled Home vault rail."
                                            } else {
                                                "Optional: add your own TMDB API key in Integrations to install custom TMDB List, Collection, or Genre ID vaults."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MythosColors.TextMuted,
                                        )
                                        SegmentedSettingBlock(
                                            title = "Source Type",
                                            options = CustomCatalogKind.entries,
                                            selected = customCatalogKind,
                                            labelOf = { it.label },
                                            showDivider = false,
                                        ) { customCatalogKind = it }
                                        SegmentedSettingBlock(
                                            title = "Vault Style",
                                            options = vaultStyles.map { it.first },
                                            selected = customCatalogStyle,
                                            labelOf = { opt -> vaultStyles.first { it.first == opt }.second },
                                            showDivider = false,
                                        ) { customCatalogStyle = it }
                                        MythosInputField(
                                            value = customCatalogName,
                                            onValueChange = { customCatalogName = it },
                                            placeholder = "Vault title (e.g. Sci-Fi Favorites)",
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
                                                        val newSpec = CustomCatalogSpec(
                                                            id = "${customCatalogKind.name.lowercase()}_$cleanId",
                                                            name = cleanName.take(48),
                                                            kind = customCatalogKind,
                                                            tmdbId = cleanId,
                                                            style = customCatalogStyle,
                                                        )
                                                        viewModel.addCustomCatalog(newSpec)
                                                        if (prefs.catalogConfig.railStyles.containsKey(newSpec.railKey)) {
                                                            viewModel.saveCatalogConfig(
                                                                prefs.catalogConfig.copy(
                                                                    railStyles = prefs.catalogConfig.railStyles - newSpec.railKey,
                                                                ),
                                                            )
                                                        }
                                                        customCatalogName = ""
                                                        customCatalogId = ""
                                                        cacheNotice = "Added custom vault \"$cleanName\"."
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
                                            Text("Add Custom Vault", fontWeight = FontWeight.SemiBold)
                                        }

                                        if (prefs.customCatalogs.isNotEmpty()) {
                                            HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                            prefs.customCatalogs.forEachIndexed { idx, spec ->
                                                val effectiveStyle = prefs.catalogConfig.railStyles[spec.railKey] ?: spec.style
                                                Column(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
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
                                                        TextButton(
                                                            onClick = {
                                                                viewModel.removeCustomCatalog(spec.id)
                                                                if (prefs.catalogConfig.railStyles.containsKey(spec.railKey)) {
                                                                    viewModel.saveCatalogConfig(
                                                                        prefs.catalogConfig.copy(
                                                                            railStyles = prefs.catalogConfig.railStyles - spec.railKey,
                                                                        ),
                                                                    )
                                                                }
                                                            },
                                                        ) {
                                                            Text("Remove", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                                                        }
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        vaultStyles.forEach { (styleOpt, styleLabel) ->
                                                            val sel = effectiveStyle == styleOpt
                                                            HubStatusChip(
                                                                label = styleLabel,
                                                                accent = if (sel) tokens.accent else MythosColors.TextMuted,
                                                                highlighted = sel,
                                                                onClick = {
                                                                    // Store explicit override so vaults created as Ranked/Wide can switch back to Poster.
                                                                    viewModel.saveCatalogConfig(
                                                                        prefs.catalogConfig.copy(
                                                                            railStyles = prefs.catalogConfig.railStyles + (spec.railKey to styleOpt),
                                                                        ),
                                                                    )
                                                                },
                                                            )
                                                        }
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

                        SettingsCategory.SEARCH -> {
                            item {
                                SettingSectionLabel("Search Layout & Grouping")
                                ObsidianSectionCard {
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
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Unified mode shows a cinematic Top Result hero card plus merged Movies & Series rows (Nuvio Enhanced style). Per Addon keeps each addon's catalog separated.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MythosColors.TextMuted,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            item {
                                SettingSectionLabel("Search History")
                                ObsidianSectionCard {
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

                        SettingsCategory.PLAYER -> {
                            item {
                                SettingSectionLabel("Playback Engine")
                                ObsidianSectionCard {
                                    SegmentedSettingBlock("Decoder Engine", DecoderMode.entries, prefs.player.decoderMode, { it.shortLabel }) { viewModel.setDecoderMode(it) }
                                    SegmentedSettingBlock("Seek Precision", SeekPrecision.entries, prefs.player.seekPrecision, { it.shortLabel }) { viewModel.setSeekPrecision(it) }
                                    SegmentedSettingBlock("Buffer & Cache Profile", BufferProfile.entries, prefs.player.bufferProfile, { it.shortLabel }) { viewModel.setBufferProfile(it) }
                                    SegmentedSettingBlock("HTTP Transport", TransportMode.entries, prefs.player.transportMode, { it.shortLabel }) { viewModel.setTransportMode(it) }
                                    SegmentedSettingBlock("Default Speed", listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f), prefs.defaultPlaybackSpeed, { "${it}×" }) { viewModel.setDefaultSpeed(it) }
                                    SegmentedSettingBlock("Default Aspect / Resize", listOf(0, 1, 2), prefs.defaultResizeMode, { when (it) { 1 -> "Crop"; 2 -> "Fill"; else -> "Fit" } }, showDivider = false) { viewModel.setResizeMode(it) }
                                }
                            }
                            item {
                                SettingSectionLabel("Player Interface (Nuvio Enhanced)")
                                ObsidianSectionCard {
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
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isCleanActive) Color.White else MythosColors.Mist)
                                                .border(0.75.dp, if (isCleanActive) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.toggleGlassControls(false)
                                                    viewModel.toggleShowSkip(true)
                                                    viewModel.toggleShowSpeedRail(true, prefs.player.toolbarLayoutEncoded)
                                                    viewModel.toggleShowEndTime(true)
                                                    viewModel.toggleQualityChipsOnPause(true)
                                                    viewModel.toggleBufferedRange(true)
                                                    cacheNotice = "Applied Nuvio Clean player preset."
                                                }
                                                .padding(vertical = 8.dp),
                                        )
                                        Text(
                                            text = "Frosted Glass",
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isGlassActive) Color.Black else Color.White,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isGlassActive) Color.White else MythosColors.Mist)
                                                .border(0.75.dp, if (isGlassActive) Color.White else MythosColors.HairlineSubtle, RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.toggleGlassControls(true)
                                                    viewModel.toggleShowSkip(true)
                                                    viewModel.toggleShowSpeedRail(true, prefs.player.toolbarLayoutEncoded)
                                                    viewModel.toggleShowEndTime(true)
                                                    viewModel.toggleQualityChipsOnPause(true)
                                                    viewModel.toggleBufferedRange(true)
                                                    cacheNotice = "Applied Frosted Glass player preset."
                                                }
                                                .padding(vertical = 8.dp),
                                        )
                                    }
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    ToggleRow("Start Player in Landscape", prefs.player.defaultLandscapeLock) { viewModel.toggleDefaultLandscapeLock(it) }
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
                            item {
                                SettingSectionLabel("Skip Intro, Credits & Next Episode")
                                ObsidianSectionCard {
                                    ToggleRow("Auto-Detect Intro / Recap / Outro (TheIntroDB + IntroDB + AniSkip)", prefs.player.skipIntroEnabled) { viewModel.toggleSkipIntroEnabled(it) }
                                    ToggleRow("Auto-Skip Intro", prefs.player.autoSkipIntro) { viewModel.toggleAutoSkipIntro(it) }
                                    ToggleRow("Auto-Skip Recap", prefs.player.autoSkipRecap) { viewModel.toggleAutoSkipRecap(it) }
                                    ToggleRow("Auto-Skip Outro / Credits", prefs.player.autoSkipOutro) { viewModel.toggleAutoSkipOutro(it) }
                                    ToggleRow("Show Next Episode Card", prefs.player.nextEpisodePromptEnabled) { viewModel.toggleNextEpisodePrompt(it) }
                                    ToggleRow("Auto-Play Next Episode (10s Countdown)", prefs.player.autoPlayNextEpisode) { viewModel.toggleAutoPlayNextEpisode(it) }
                                    SegmentedSettingBlock("Next Episode Trigger Mode", NextEpisodeThresholdMode.entries, prefs.player.nextEpisodeThresholdMode, { it.label }) { viewModel.setNextEpisodeThresholdMode(it) }
                                    if (prefs.player.nextEpisodeThresholdMode == NextEpisodeThresholdMode.PERCENTAGE) {
                                        SegmentedSettingBlock("Fallback Threshold (%)", listOf(90, 93, 95, 97, 98, 99), prefs.player.nextEpisodeThresholdPercent, { "$it%" }) { viewModel.setNextEpisodeThresholdPercent(it) }
                                    } else {
                                        SegmentedSettingBlock("Fallback Threshold (Minutes Left)", listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f), prefs.player.nextEpisodeThresholdMinutes, { "${it}m" }) { viewModel.setNextEpisodeThresholdMinutes(it) }
                                    }
                                    ToggleRow("Manual Skip Button When No Data Exists", prefs.player.manualSkipFallbackEnabled, showDivider = !prefs.player.manualSkipFallbackEnabled) { viewModel.toggleManualSkipFallback(it) }
                                    if (prefs.player.manualSkipFallbackEnabled) {
                                        SegmentedSettingBlock("Manual Skip Jump", listOf(15, 30, 60, 85, 120), prefs.player.skipIntroOffsetSec, { "${it}s" }, showDivider = false) { viewModel.setSkipIntroOffset(it) }
                                    }
                                }
                            }
                            item {
                                SettingSectionLabel("Touch Gestures")
                                ObsidianSectionCard {
                                    ToggleRow("Double-Tap Left/Right Seek", prefs.player.doubleTapSeekEnabled) { viewModel.toggleDoubleTapSeek(it) }
                                    SegmentedSettingBlock("Double-Tap / Skip Step", listOf(5, 10, 15, 20, 30), prefs.player.doubleTapSeekSec, { "${it}s" }) { viewModel.setDoubleTapSeekSec(it) }
                                    ToggleRow("Press-and-Hold 2× Speed Boost", prefs.player.holdToSpeedEnabled) { viewModel.toggleHoldToSpeed(it) }
                                    ToggleRow("Side Swipe Brightness / Volume", prefs.player.sideGesturesEnabled) { viewModel.toggleSideGestures(it) }
                                    ToggleRow("Horizontal Swipe-to-Seek", prefs.player.swipeToSeek, showDivider = false) { viewModel.toggleSwipeToSeek(it) }
                                }
                            }
                            item {
                                SettingSectionLabel("Behavior & Privacy")
                                ObsidianSectionCard {
                                    ToggleRow("Auto Picture-in-Picture on Leave", prefs.player.autoPipOnMinimize) { viewModel.toggleAutoPip(it) }
                                    SegmentedSettingBlock("Watched Threshold", listOf(80, 85, 90, 95, 98), prefs.player.watchedThresholdPercent, { "$it%" }) { viewModel.setWatchedThreshold(it) }
                                    ToggleRow("Private Viewing (No History)", prefs.player.privateViewing) { viewModel.togglePrivateViewing(it) }
                                    SettingRow("External Player App", prefs.player.externalPlayerPackage ?: "System Chooser", showDivider = false) { showExtPlayerPicker = true }
                                }
                            }
                        }

                        SettingsCategory.AUDIO -> {
                            item {
                                SettingSectionLabel("Audio & Dialogue Enhancement")
                                ObsidianSectionCard {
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
                                SettingSectionLabel("Typography & Appearance")
                                ObsidianSectionCard {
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

                        SettingsCategory.STREAMS -> {
                            item {
                                SettingSectionLabel("Details Page & Smart Ranking")
                                ObsidianSectionCard {
                                    ToggleRow("Icon Action Row on Details", prefs.iconActionRow) { viewModel.toggleIconActionRow(it) }
                                    ToggleRow("Show Download Button on Details", prefs.showDownloadButton) { viewModel.toggleShowDownloadButton(it) }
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

                        SettingsCategory.DOWNLOADS -> {
                            item {
                                SettingSectionLabel("Offline Storage")
                                ObsidianSectionCard {
                                    ToggleRow("Wi-Fi Only Downloads", prefs.wifiOnlyDownloads) { viewModel.toggleWifiOnlyDownloads(it) }
                                    ByoKeyField("Download Subfolder (under Movies/)", subfolderDraft, prefs.downloadSubfolder, "MYTHOS", { subfolderDraft = it }, showDivider = false) { cleaned ->
                                        viewModel.saveDownloadSubfolder(cleaned)
                                        cacheNotice = "Download folder updated."
                                    }
                                }
                            }
                        }

                        SettingsCategory.LIVETV_NETWORK -> {
                            item {
                                SettingSectionLabel("Encrypted DNS & EPG")
                                ObsidianSectionCard {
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

                        SettingsCategory.INTEGRATIONS -> {
                            item {
                                SettingSectionLabel("Self-Hosted Cloud (Library → Cloud)")
                                ObsidianSectionCard {
                                    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                shape = RoundedCornerShape(8.dp),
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
                                    HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
                                    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                                shape = RoundedCornerShape(8.dp),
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
                            item {
                                SettingSectionLabel("BYO API Keys & Tracking")
                                ObsidianSectionCard {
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

                        SettingsCategory.ABOUT -> {
                            item {
                                SettingSectionLabel("Maintenance")
                                ObsidianSectionCard {
                                    SettingRow("Clear Subtitle & Image Cache", cacheSizeLabel) {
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
                                    }
                                    SettingRow("Reset All Preferences", "Keep addons & history", showDivider = false) { showResetConfirm = true }
                                }
                            }
                            item {
                                SettingSectionLabel("Active Configuration Check")
                                ObsidianSectionCard {
                                    SettingRow("Theme & Glass", "${prefs.accentTheme.label} · ${prefs.glassIntensity.label}")
                                    SettingRow("Catalogs", "${orderedCatalogs.count { it.key !in prefs.catalogConfig.hiddenKeys }} visible / ${orderedCatalogs.size} total")
                                    SettingRow("Search & Discover", "${prefs.searchGroupingMode.label} · ${prefs.discoverDefaultLayout.label}")
                                    SettingRow("Decoder / Buffer / DNS", "${prefs.player.decoderMode.shortLabel} · ${prefs.player.bufferProfile.shortLabel} · ${prefs.dohProvider.label.substringBefore(" ")}")
                                    SettingRow("Metadata Source", if (prefs.tmdbApiKey.isNotBlank()) "Addons + TMDB enrichment (active)" else "Installed addons only (add TMDB key)")
                                    SettingRow("Self-Hosted Cloud", "${listOf(prefs.webDavUrl, prefs.jellyfinUrl).count { it.isNotBlank() }} / 2 configured", showDivider = false)
                                }
                            }
                            item {
                                SettingSectionLabel("About MYTHOS")
                                ObsidianSectionCard {
                                    SettingRow("Version", "${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})")
                                    SettingRow("Playback Stack", "Media3 1.11.1 + NextLib 0.19 (FFmpeg, AV1, libass)")
                                    SettingRow("Licenses", "App: MIT · FFmpeg: GPL-3.0")
                                    SettingRow("Catalog Source", "User-installed HTTP/HTTPS Stremio v3 addons only", showDivider = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(0.75.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(vertical = 9.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, softWrap = false)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MythosColors.TextMuted, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SettingsCategoryCard(
    category: SettingsCategory,
    summary: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LocalMythosTokens.current.surfaceColor)
            .border(0.75.dp, MythosColors.HairlineSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(0.75.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(category.icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(category.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(summary, style = MaterialTheme.typography.labelSmall, color = MythosColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MythosColors.TextMuted, modifier = Modifier.size(20.dp))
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
        color = LocalMythosTokens.current.accent,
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
                    uncheckedTrackColor = tokens.mistColor,
                    uncheckedBorderColor = MythosColors.HairlineSubtle,
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        if (showDivider) HorizontalDivider(color = MythosColors.HairlineSubtle, thickness = 0.5.dp)
    }
}

@Composable
private fun AddCollectionFolderDialog(
    collectionTitle: String,
    availableCatalogs: List<CatalogRef>,
    hasTmdbKey: Boolean,
    accent: Color,
    surfaceColor: Color,
    mistColor: Color,
    onDismiss: () -> Unit,
    onSave: (CollectionFolder) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var coverUrl by remember { mutableStateOf("") }
    var coverEmoji by remember { mutableStateOf("") }
    var tileShape by remember { mutableStateOf(PosterShape.SQUARE) }
    var hideTitle by remember { mutableStateOf(false) }
    var selectedCatalogKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var addTmdbSource by remember { mutableStateOf(false) }
    var tmdbKind by remember { mutableStateOf(CustomCatalogKind.LIST) }
    var tmdbId by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = surfaceColor,
        title = {
            Column {
                Text("Add Folder", style = MaterialTheme.typography.headlineSmall)
                Text(collectionTitle, style = MaterialTheme.typography.labelSmall, color = accent)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MythosInputField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    placeholder = "Folder title (e.g. Action, Anime, Classics)",
                )
                SegmentedSettingBlock(
                    title = "Tile Shape",
                    options = listOf(PosterShape.SQUARE, PosterShape.POSTER, PosterShape.LANDSCAPE),
                    selected = tileShape,
                    labelOf = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
                    showDivider = false,
                ) { tileShape = it }
                MythosInputField(
                    value = coverUrl,
                    onValueChange = { coverUrl = it; validationError = null },
                    placeholder = "Optional cover image URL (https://…)",
                )
                MythosInputField(
                    value = coverEmoji,
                    onValueChange = { coverEmoji = it.take(8).trimEnd(Char::isHighSurrogate) },
                    placeholder = "Optional emoji (e.g. 🔥 or 🎬)",
                )
                ToggleRow(title = "Hide title under tile", checked = hideTitle, showDivider = false) {
                    hideTitle = it
                }

                if (availableCatalogs.isNotEmpty()) {
                    Text(
                        "Link Addon Catalogs (${selectedCatalogKeys.size} selected)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableCatalogs.forEach { ref ->
                            val selected = ref.key in selectedCatalogKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) accent.copy(alpha = 0.18f) else mistColor.copy(alpha = 0.50f))
                                    .border(
                                        0.75.dp,
                                        if (selected) accent.copy(alpha = 0.65f) else MythosColors.HairlineSubtle,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable {
                                        selectedCatalogKeys = if (selected) selectedCatalogKeys - ref.key else selectedCatalogKeys + ref.key
                                        validationError = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        ref.originalName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${ref.addonName} · ${ref.type.uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MythosColors.TextMuted,
                                    )
                                }
                                Text(
                                    if (selected) "✓" else "+",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) accent else MythosColors.TextMuted,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        "No addon catalogs available yet. Install an addon or link a TMDB ID below.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MythosColors.TextMuted,
                    )
                }

                ToggleRow(
                    title = "Also link a TMDB List / Collection / Genre",
                    checked = addTmdbSource,
                    showDivider = false,
                ) { addTmdbSource = it }

                if (addTmdbSource) {
                    if (!hasTmdbKey) {
                        Text(
                            "Requires your BYO TMDB API key in Settings → Integrations.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFB454),
                        )
                    }
                    SegmentedSettingBlock(
                        title = "TMDB Type",
                        options = CustomCatalogKind.entries,
                        selected = tmdbKind,
                        labelOf = { it.label },
                        showDivider = false,
                    ) { tmdbKind = it }
                    MythosInputField(
                        value = tmdbId,
                        onValueChange = { raw -> tmdbId = raw.filter(Char::isDigit); validationError = null },
                        placeholder = tmdbKind.hint,
                    )
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF6B6B))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanTitle = title.trim()
                    val sources = mutableListOf<CollectionFolderSource>()
                    availableCatalogs.filter { it.key in selectedCatalogKeys }.forEach { ref ->
                        sources += CollectionFolderSource(
                            kind = CollectionSourceKind.ADDON_CATALOG,
                            addonId = ref.addonId,
                            type = ref.type,
                            catalogId = ref.catalogId,
                            genre = ref.defaultGenre,
                            label = ref.originalName,
                        )
                    }
                    if (addTmdbSource && tmdbId.isNotBlank()) {
                        val srcKind = when (tmdbKind) {
                            CustomCatalogKind.LIST -> CollectionSourceKind.TMDB_LIST
                            CustomCatalogKind.COLLECTION -> CollectionSourceKind.TMDB_COLLECTION
                            CustomCatalogKind.GENRE_MOVIE -> CollectionSourceKind.TMDB_GENRE_MOVIE
                            CustomCatalogKind.GENRE_TV -> CollectionSourceKind.TMDB_GENRE_TV
                        }
                        sources += CollectionFolderSource(
                            kind = srcKind,
                            tmdbId = tmdbId.trim(),
                            label = cleanTitle.ifBlank { tmdbKind.label },
                        )
                    }
                    when {
                        cleanTitle.isBlank() -> validationError = "Enter a folder title."
                        coverUrl.isNotBlank() && !CollectionOrganizer.isValidCoverUrl(coverUrl) ->
                            validationError = "Cover image URL must start with http:// or https://."
                        sources.isEmpty() -> validationError = "Select at least one addon catalog or enter a TMDB ID."
                        else -> onSave(
                            CollectionFolder(
                                id = CollectionOrganizer.newId("fld"),
                                title = cleanTitle,
                                coverImageUrl = coverUrl.trim().takeIf(CollectionOrganizer::isValidCoverUrl),
                                coverEmoji = coverEmoji.trim().takeIf { it.isNotEmpty() },
                                tileShape = tileShape,
                                hideTitle = hideTitle,
                                sources = sources,
                            ),
                        )
                    }
                },
            ) {
                Text("Save Folder", color = accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
