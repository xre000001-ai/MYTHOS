package app.mythos.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.AddonStreamRetryConfig
import app.mythos.core.model.BackgroundMode
import app.mythos.core.model.BufferProfile
import app.mythos.core.model.CatalogOrganizationConfig
import app.mythos.core.model.CatalogOrganizer
import app.mythos.core.model.CustomCatalogSpec
import app.mythos.core.model.DecoderMode
import app.mythos.core.model.DiscoverLayoutMode
import app.mythos.core.model.DohProvider
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.InternalPlayerEngine
import app.mythos.core.model.MaxResolutionCap
import app.mythos.core.model.MpvHardwareDecodeMode
import app.mythos.core.model.NavBarPosition
import app.mythos.core.model.MythosSettingsBackup
import app.mythos.core.model.NextEpisodeThresholdMode
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.NuvioExtendedSettings
import app.mythos.core.model.NuvioExtendedSettingsCodec
import app.mythos.core.model.PlayerBarAlignment
import app.mythos.core.model.PlayerControlConfig
import app.mythos.core.model.SearchGroupingMode
import app.mythos.core.model.SeekPrecision
import app.mythos.core.model.StreamSortMode
import app.mythos.core.model.SubtitleEdgeStyle
import app.mythos.core.model.SubtitleFontFamily
import app.mythos.core.model.SubtitleStyleConfig
import app.mythos.core.model.TransportMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One process-wide DataStore for app preferences.
 *
 * The stock `preferencesDataStore(name = ...)` delegate hands out a fresh instance per Context and
 * assumes `files/datastore` already exists. On some devices (seen on Android 11 tablets) the very
 * first read races the directory creation and blows up with
 * `FileNotFoundException: .../datastore/mythos_prefs.preferences_pb: ENOENT`, which crashes the app
 * on the main thread before the UI can even draw.
 *
 * This keeps a single lazily-created instance, creates the directory up front, replaces a corrupt
 * file with empty preferences, and lets the reads below degrade to defaults instead of crashing.
 */
private val dataStoreLock = Any()
private var sharedDataStore: DataStore<Preferences>? = null

private fun Context.mythosStore(): DataStore<Preferences> = synchronized(dataStoreLock) {
    sharedDataStore?.let { return it }
    val appContext = applicationContext
    val datastoreDir = File(appContext.filesDir, "datastore")
    if (!datastoreDir.exists()) datastoreDir.mkdirs()
    val store = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = {
            val dir = File(appContext.filesDir, "datastore")
            if (!dir.exists()) dir.mkdirs()
            File(dir, "mythos_prefs.preferences_pb")
        },
    )
    sharedDataStore = store
    store
}

private val Context.mythosDataStore: DataStore<Preferences>
    get() = mythosStore()

data class MythosAppPreferences(
    // Appearance & Home
    val accentTheme: AccentTheme = AccentTheme.CRIMSON,
    val backgroundMode: BackgroundMode = BackgroundMode.AMOLED,
    val glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    val heroStyle: HeroStyle = HeroStyle.FULL_BLEED,
    val heroAutoAdvance: Boolean = true,
    val dynamicBackground: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val landscapeGrid: Boolean = false,
    val appBackgroundUrl: String = "",
    val navBarPosition: NavBarPosition = NavBarPosition.BOTTOM,
    val showLiveTvInDock: Boolean = false,
    val cwShowTitle: Boolean = true,
    val cwShowBadge: Boolean = true,
    val catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
    val enabledUpgradedCatalogs: Set<String> = emptySet(),
    val customCatalogs: List<CustomCatalogSpec> = emptyList(),
    val addonOrder: List<String> = emptyList(),
    val addonStreamRetryConfigs: Map<String, AddonStreamRetryConfig> = emptyMap(),

    // Search & Discover
    val searchGroupingMode: SearchGroupingMode = SearchGroupingMode.UNIFIED,
    val discoverDefaultLayout: DiscoverLayoutMode = DiscoverLayoutMode.ROWS,
    val recentSearchesEnabled: Boolean = true,
    val recentSearches: List<String> = emptyList(),

    // Details & Streams
    val iconActionRow: Boolean = true,
    val showDownloadButton: Boolean = true,
    val smartSortingEnabled: Boolean = true,
    val showStreamSearchBar: Boolean = true,
    val hideLowQualityStreams: Boolean = true,
    val maxResolutionCap: MaxResolutionCap = MaxResolutionCap.AUTO,
    val saveDataOnCellular: Boolean = true,
    val defaultStreamSortMode: StreamSortMode = StreamSortMode.PROVIDER_ORDER,
    val smartAutoPlay: Boolean = false,
    val fallbackToNextSource: Boolean = true,
    val preferredAudioLanguage: String = "en",
    val secondaryAudioLanguage: String = "",

    // Downloads
    val wifiOnlyDownloads: Boolean = true,
    val smartDownloads: Boolean = false,
    val downloadSubfolder: String = "MYTHOS",

    // Network & Live TV
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val allowUnverifiedImageTls: Boolean = true,
    val epgAutoDetect: Boolean = true,
    val customEpgUrl: String = "",

    // Profiles & BYO Integrations
    val activeProfileId: String = "default",
    val tmdbApiKey: String = "",
    val traktClientId: String = "",
    val anilistToken: String = "",
    val wetrakrKey: String = "",
    val publicMetaDbKey: String = "",

    // Self-Hosted Cloud
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val jellyfinUrl: String = "",
    val jellyfinUserId: String = "",
    val jellyfinAccessToken: String = "",

    // Player & Subtitles
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultResizeMode: Int = 0, // 0=Fit, 1=Crop/Zoom, 2=Fill
    val player: PlayerControlConfig = PlayerControlConfig(),
    val subtitles: SubtitleStyleConfig = SubtitleStyleConfig(),
    val extended: NuvioExtendedSettings = NuvioExtendedSettings(),
)

@Singleton
class MythosPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val ACCENT = stringPreferencesKey("accent_theme")
        val BACKGROUND_MODE = stringPreferencesKey("background_mode")
        val GLASS = stringPreferencesKey("glass_intensity")
        val HERO_STYLE = stringPreferencesKey("hero_style")
        val HERO_AUTO_ADVANCE = booleanPreferencesKey("hero_auto_advance")
        val DYNAMIC_BG = booleanPreferencesKey("dynamic_bg")
        val ACCENT_UNDERLINE = booleanPreferencesKey("catalog_accent_underline")
        val LANDSCAPE_GRID = booleanPreferencesKey("landscape_grid")
        val APP_BG_URL = stringPreferencesKey("app_background_url")
        val NAV_POS = stringPreferencesKey("nav_bar_position")
        val SHOW_LIVETV_DOCK = booleanPreferencesKey("show_livetv_dock")
        val CW_SHOW_TITLE = booleanPreferencesKey("cw_show_title")
        val CW_SHOW_BADGE = booleanPreferencesKey("cw_show_badge")
        val CATALOG_CONFIG = stringPreferencesKey("catalog_organization_config")
        val UPGRADED_CATALOGS = stringPreferencesKey("enabled_upgraded_catalogs")
        val CUSTOM_CATALOGS = stringPreferencesKey("custom_tmdb_catalogs_json")
        val ADDON_ORDER = stringPreferencesKey("installed_addon_order_json")
        val ADDON_STREAM_RETRY_CONFIGS = stringPreferencesKey("addon_stream_retry_configs_json")
        val SEARCH_GROUPING = stringPreferencesKey("search_grouping_mode")
        val DISCOVER_LAYOUT = stringPreferencesKey("discover_default_layout")
        val RECENT_SEARCHES_ENABLED = booleanPreferencesKey("recent_searches_enabled")
        val RECENT_SEARCHES_JSON = stringPreferencesKey("recent_searches_json")

        val ICON_ACTION_ROW = booleanPreferencesKey("icon_action_row")
        val SHOW_DL_BUTTON = booleanPreferencesKey("show_download_button")
        val SMART_SORT = booleanPreferencesKey("smart_sorting_enabled")
        val SHOW_STREAM_SEARCH = booleanPreferencesKey("show_stream_search_bar")
        val HIDE_LOW_QUALITY = booleanPreferencesKey("hide_low_quality_streams")
        val MAX_RES_CAP = stringPreferencesKey("max_resolution_cap")
        val SAVE_DATA_CELL = booleanPreferencesKey("save_data_cellular")
        val DEFAULT_STREAM_SORT = stringPreferencesKey("default_stream_sort")
        val SMART_AUTOPLAY = booleanPreferencesKey("smart_auto_play")
        val FALLBACK_NEXT = booleanPreferencesKey("fallback_next_source")
        val PREF_AUDIO_LANG = stringPreferencesKey("preferred_audio_lang")
        val SEC_AUDIO_LANG = stringPreferencesKey("secondary_audio_lang")

        val WIFI_ONLY_DL = booleanPreferencesKey("wifi_only_downloads")
        val SMART_DL = booleanPreferencesKey("smart_downloads")
        val DL_SUBFOLDER = stringPreferencesKey("download_subfolder")

        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val ALLOW_UNVERIFIED_IMAGE_TLS = booleanPreferencesKey("allow_unverified_image_tls")
        val EPG_AUTO_DETECT = booleanPreferencesKey("epg_auto_detect")
        val CUSTOM_EPG_URL = stringPreferencesKey("custom_epg_url")

        val ACTIVE_PROFILE = stringPreferencesKey("active_profile_id")
        val TMDB_KEY = stringPreferencesKey("tmdb_api_key")
        val TRAKT_CLIENT_ID = stringPreferencesKey("trakt_client_id")
        val ANILIST_TOKEN = stringPreferencesKey("anilist_token")
        val WETRAKR_KEY = stringPreferencesKey("wetrakr_key")
        val PMDB_KEY = stringPreferencesKey("public_meta_db_key")

        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USER = stringPreferencesKey("webdav_username")
        val WEBDAV_PASS = stringPreferencesKey("webdav_password")
        val JELLYFIN_URL = stringPreferencesKey("jellyfin_url")
        val JELLYFIN_USER_ID = stringPreferencesKey("jellyfin_user_id")
        val JELLYFIN_TOKEN = stringPreferencesKey("jellyfin_access_token")

        // Player & Audio
        val GLASS_CONTROLS = booleanPreferencesKey("player_glass_controls")
        val SHOW_SKIP_BUTTONS = booleanPreferencesKey("player_show_skip_buttons")
        val SHOW_END_TIME = booleanPreferencesKey("player_show_end_time")
        val SHOW_TITLE_LOGO = booleanPreferencesKey("player_show_title_logo")
        val SWIPE_SEEK = booleanPreferencesKey("player_swipe_to_seek")
        val AVOID_NOTCH = booleanPreferencesKey("player_avoid_notch")
        val AUTO_PIP = booleanPreferencesKey("player_auto_pip")
        val SKIP_INTRO_ENABLED = booleanPreferencesKey("player_skip_intro_enabled")
        val AUTO_SKIP_INTRO = booleanPreferencesKey("player_auto_skip_intro")
        val AUTO_SKIP_RECAP = booleanPreferencesKey("player_auto_skip_recap")
        val AUTO_SKIP_OUTRO = booleanPreferencesKey("player_auto_skip_outro")
        val MANUAL_SKIP_FALLBACK = booleanPreferencesKey("player_manual_skip_fallback")
        val SKIP_INTRO_SEC = intPreferencesKey("player_skip_intro_sec")
        val NEXT_EP_PROMPT = booleanPreferencesKey("player_next_ep_prompt")
        val AUTO_PLAY_NEXT_EP = booleanPreferencesKey("player_auto_play_next_ep")
        val NEXT_EP_THRESHOLD_MODE = stringPreferencesKey("player_next_ep_threshold_mode")
        val NEXT_EP_THRESHOLD_PCT = intPreferencesKey("player_next_ep_threshold_pct")
        val NEXT_EP_THRESHOLD_MIN = floatPreferencesKey("player_next_ep_threshold_min")
        val WATCHED_THRESHOLD = intPreferencesKey("watched_threshold_pct")
        val PRIVATE_VIEWING = booleanPreferencesKey("private_viewing")
        val MOVIE_RECS = booleanPreferencesKey("movie_recommendations")
        val NIGHT_MODE = stringPreferencesKey("night_mode_level")
        val VOLUME_BOOST = intPreferencesKey("player_volume_boost")
        val EXT_PLAYER_PKG = stringPreferencesKey("external_player_pkg")
        val DEFAULT_SPEED = floatPreferencesKey("player_default_speed")
        val DEFAULT_RESIZE = intPreferencesKey("player_default_resize")
        val INTERNAL_PLAYER_ENGINE = stringPreferencesKey("internal_player_engine")
        val MPV_HWDEC_MODE = stringPreferencesKey("mpv_hwdec_mode")
        val DECODER_MODE = stringPreferencesKey("player_decoder_mode")
        val SEEK_PRECISION = stringPreferencesKey("player_seek_precision")
        val BUFFER_PROFILE = stringPreferencesKey("player_buffer_profile")
        val TRANSPORT_MODE = stringPreferencesKey("player_transport_mode")
        val SKIP_SILENCE = booleanPreferencesKey("player_skip_silence")
        val DEFAULT_LANDSCAPE_LOCK = booleanPreferencesKey("player_default_landscape_lock")
        val DOUBLE_TAP_ENABLED = booleanPreferencesKey("player_double_tap_enabled")
        val DOUBLE_TAP_SEC = intPreferencesKey("player_double_tap_sec")
        val HOLD_SPEED_ENABLED = booleanPreferencesKey("player_hold_speed_enabled")
        val SIDE_GESTURES_ENABLED = booleanPreferencesKey("player_side_gestures_enabled")
        val SHOW_SPEED_RAIL = booleanPreferencesKey("player_show_speed_rail")
        val SHOW_QUALITY_CHIPS = booleanPreferencesKey("player_show_quality_chips")
        val SHOW_BUFFERED_RANGE = booleanPreferencesKey("player_show_buffered_range")
        val AUTO_HIDE_SEC = intPreferencesKey("player_controls_auto_hide_sec")
        val TOOLBAR_ALIGNMENT = stringPreferencesKey("player_toolbar_alignment")
        val TOOLBAR_LAYOUT = stringPreferencesKey("player_toolbar_layout")

        // Subtitles
        val SUB_FONT_SP = floatPreferencesKey("sub_font_sp")
        val SUB_TEXT_COLOR = stringPreferencesKey("sub_text_color")
        val SUB_TEXT_OPACITY = floatPreferencesKey("sub_text_opacity")
        val SUB_FONT_FAMILY = stringPreferencesKey("sub_font_family")
        val SUB_EDGE_STYLE = stringPreferencesKey("sub_edge_style")
        val SUB_BG_ALPHA = floatPreferencesKey("sub_bg_alpha")
        val SUB_PER_LINE = booleanPreferencesKey("sub_per_line")
        val SUB_SHADOW = floatPreferencesKey("sub_shadow")
        val SUB_OUTLINE_BLUR = floatPreferencesKey("sub_outline_blur")
        val SUB_BOTTOM_FRAC = floatPreferencesKey("sub_bottom_frac")
        val SUB_PREF_LANG = stringPreferencesKey("sub_pref_lang")
        val NUVIO_EXTENDED = stringPreferencesKey("nuvio_extended_settings_json")
    }

    val preferences: Flow<MythosAppPreferences> = context.mythosDataStore.data
        .catch { error ->
            // A transient IO failure (missing/corrupt store) must never take the app down: fall back
            // to defaults for this emission and let the next write recreate the file.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { p ->
        MythosAppPreferences(
            accentTheme = AccentTheme.entries.firstOrNull { it.id == p[Keys.ACCENT] } ?: AccentTheme.CRIMSON,
            backgroundMode = BackgroundMode.entries.firstOrNull { it.name == p[Keys.BACKGROUND_MODE] } ?: BackgroundMode.AMOLED,
            glassIntensity = GlassUiIntensity.entries.firstOrNull { it.name == p[Keys.GLASS] } ?: GlassUiIntensity.BALANCED,
            heroStyle = HeroStyle.entries.firstOrNull { it.name == p[Keys.HERO_STYLE] } ?: HeroStyle.FULL_BLEED,
            heroAutoAdvance = p[Keys.HERO_AUTO_ADVANCE] ?: true,
            dynamicBackground = p[Keys.DYNAMIC_BG] ?: true,
            catalogAccentUnderline = p[Keys.ACCENT_UNDERLINE] ?: false,
            landscapeGrid = p[Keys.LANDSCAPE_GRID] ?: false,
            appBackgroundUrl = p[Keys.APP_BG_URL] ?: "",
            navBarPosition = NavBarPosition.entries.firstOrNull { it.name == p[Keys.NAV_POS] } ?: NavBarPosition.BOTTOM,
            showLiveTvInDock = p[Keys.SHOW_LIVETV_DOCK] ?: false,
            cwShowTitle = p[Keys.CW_SHOW_TITLE] ?: true,
            cwShowBadge = p[Keys.CW_SHOW_BADGE] ?: true,
            catalogConfig = CatalogOrganizer.decode(p[Keys.CATALOG_CONFIG]),
            enabledUpgradedCatalogs = decodeStringSet(p[Keys.UPGRADED_CATALOGS]),
            customCatalogs = decodeCustomCatalogs(p[Keys.CUSTOM_CATALOGS]),
            addonOrder = decodeStringList(p[Keys.ADDON_ORDER]),
            addonStreamRetryConfigs = decodeAddonStreamRetryConfigs(p[Keys.ADDON_STREAM_RETRY_CONFIGS]),
            searchGroupingMode = SearchGroupingMode.entries.firstOrNull { it.name == p[Keys.SEARCH_GROUPING] } ?: SearchGroupingMode.UNIFIED,
            discoverDefaultLayout = DiscoverLayoutMode.entries.firstOrNull { it.name == p[Keys.DISCOVER_LAYOUT] } ?: DiscoverLayoutMode.ROWS,
            recentSearchesEnabled = p[Keys.RECENT_SEARCHES_ENABLED] ?: true,
            recentSearches = CatalogOrganizer.decodeRecentSearches(p[Keys.RECENT_SEARCHES_JSON]),
            iconActionRow = p[Keys.ICON_ACTION_ROW] ?: true,
            showDownloadButton = p[Keys.SHOW_DL_BUTTON] ?: true,
            smartSortingEnabled = p[Keys.SMART_SORT] ?: true,
            showStreamSearchBar = p[Keys.SHOW_STREAM_SEARCH] ?: true,
            hideLowQualityStreams = p[Keys.HIDE_LOW_QUALITY] ?: true,
            maxResolutionCap = MaxResolutionCap.entries.firstOrNull { it.name == p[Keys.MAX_RES_CAP] } ?: MaxResolutionCap.AUTO,
            saveDataOnCellular = p[Keys.SAVE_DATA_CELL] ?: true,
            defaultStreamSortMode = StreamSortMode.entries.firstOrNull { it.name == p[Keys.DEFAULT_STREAM_SORT] } ?: StreamSortMode.PROVIDER_ORDER,
            smartAutoPlay = p[Keys.SMART_AUTOPLAY] ?: false,
            fallbackToNextSource = p[Keys.FALLBACK_NEXT] ?: true,
            preferredAudioLanguage = p[Keys.PREF_AUDIO_LANG] ?: "en",
            secondaryAudioLanguage = p[Keys.SEC_AUDIO_LANG] ?: "",
            wifiOnlyDownloads = p[Keys.WIFI_ONLY_DL] ?: true,
            smartDownloads = p[Keys.SMART_DL] ?: false,
            downloadSubfolder = p[Keys.DL_SUBFOLDER]?.ifBlank { "MYTHOS" } ?: "MYTHOS",
            dohProvider = DohProvider.entries.firstOrNull { it.name == p[Keys.DOH_PROVIDER] } ?: DohProvider.SYSTEM,
            allowUnverifiedImageTls = p[Keys.ALLOW_UNVERIFIED_IMAGE_TLS] ?: true,
            epgAutoDetect = p[Keys.EPG_AUTO_DETECT] ?: true,
            customEpgUrl = p[Keys.CUSTOM_EPG_URL] ?: "",
            activeProfileId = p[Keys.ACTIVE_PROFILE] ?: "default",
            tmdbApiKey = p[Keys.TMDB_KEY] ?: "",
            traktClientId = p[Keys.TRAKT_CLIENT_ID] ?: "",
            anilistToken = p[Keys.ANILIST_TOKEN] ?: "",
            wetrakrKey = p[Keys.WETRAKR_KEY] ?: "",
            publicMetaDbKey = p[Keys.PMDB_KEY] ?: "",
            webDavUrl = p[Keys.WEBDAV_URL] ?: "",
            webDavUsername = p[Keys.WEBDAV_USER] ?: "",
            webDavPassword = p[Keys.WEBDAV_PASS] ?: "",
            jellyfinUrl = p[Keys.JELLYFIN_URL] ?: "",
            jellyfinUserId = p[Keys.JELLYFIN_USER_ID] ?: "",
            jellyfinAccessToken = p[Keys.JELLYFIN_TOKEN] ?: "",
            defaultPlaybackSpeed = (p[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.25f, 3.0f),
            defaultResizeMode = (p[Keys.DEFAULT_RESIZE] ?: 0).coerceIn(0, 2),
            player = PlayerControlConfig(
                glassButtons = p[Keys.GLASS_CONTROLS] ?: true,
                showSkipButtons = p[Keys.SHOW_SKIP_BUTTONS] ?: true,
                showEndTime = p[Keys.SHOW_END_TIME] ?: true,
                showTitleLogo = p[Keys.SHOW_TITLE_LOGO] ?: true,
                swipeToSeek = p[Keys.SWIPE_SEEK] ?: true,
                avoidNotchAndCorners = p[Keys.AVOID_NOTCH] ?: false,
                skipIntroEnabled = p[Keys.SKIP_INTRO_ENABLED] ?: true,
                autoSkipIntro = p[Keys.AUTO_SKIP_INTRO] ?: false,
                autoSkipRecap = p[Keys.AUTO_SKIP_RECAP] ?: false,
                autoSkipOutro = p[Keys.AUTO_SKIP_OUTRO] ?: false,
                manualSkipFallbackEnabled = p[Keys.MANUAL_SKIP_FALLBACK] ?: false,
                skipIntroOffsetSec = (p[Keys.SKIP_INTRO_SEC] ?: 30).coerceIn(10, 300),
                nextEpisodePromptEnabled = p[Keys.NEXT_EP_PROMPT] ?: true,
                autoPlayNextEpisode = p[Keys.AUTO_PLAY_NEXT_EP] ?: false,
                nextEpisodeThresholdMode = NextEpisodeThresholdMode.entries.firstOrNull { it.name == p[Keys.NEXT_EP_THRESHOLD_MODE] } ?: NextEpisodeThresholdMode.PERCENTAGE,
                nextEpisodeThresholdPercent = (p[Keys.NEXT_EP_THRESHOLD_PCT] ?: 97).coerceIn(85, 99),
                nextEpisodeThresholdMinutes = (p[Keys.NEXT_EP_THRESHOLD_MIN] ?: 1.5f).coerceIn(0.5f, 3.5f),
                autoPipOnMinimize = p[Keys.AUTO_PIP] ?: true,
                watchedThresholdPercent = (p[Keys.WATCHED_THRESHOLD] ?: 90).coerceIn(80, 99),
                privateViewing = p[Keys.PRIVATE_VIEWING] ?: false,
                movieRecommendations = p[Keys.MOVIE_RECS] ?: true,
                nightMode = NightModeLevel.entries.firstOrNull { it.name == p[Keys.NIGHT_MODE] } ?: NightModeLevel.OFF,
                volumeBoostPercent = (p[Keys.VOLUME_BOOST] ?: 100).coerceIn(100, 200),
                externalPlayerPackage = p[Keys.EXT_PLAYER_PKG]?.takeIf { it.isNotBlank() },
                internalPlayerEngine = InternalPlayerEngine.entries.firstOrNull { it.name == p[Keys.INTERNAL_PLAYER_ENGINE] } ?: InternalPlayerEngine.AUTO,
                mpvHardwareDecodeMode = MpvHardwareDecodeMode.entries.firstOrNull { it.name == p[Keys.MPV_HWDEC_MODE] } ?: MpvHardwareDecodeMode.LEGACY_DIRECT_COPY,
                decoderMode = DecoderMode.entries.firstOrNull { it.name == p[Keys.DECODER_MODE] } ?: DecoderMode.AUTO,
                seekPrecision = SeekPrecision.entries.firstOrNull { it.name == p[Keys.SEEK_PRECISION] } ?: SeekPrecision.FAST,
                bufferProfile = BufferProfile.entries.firstOrNull { it.name == p[Keys.BUFFER_PROFILE] } ?: BufferProfile.BALANCED,
                transportMode = TransportMode.entries.firstOrNull { it.name == p[Keys.TRANSPORT_MODE] } ?: TransportMode.AUTO,
                skipSilence = p[Keys.SKIP_SILENCE] ?: false,
                defaultLandscapeLock = p[Keys.DEFAULT_LANDSCAPE_LOCK] ?: true,
                doubleTapSeekEnabled = p[Keys.DOUBLE_TAP_ENABLED] ?: true,
                doubleTapSeekSec = (p[Keys.DOUBLE_TAP_SEC] ?: 10).coerceIn(5, 60),
                holdToSpeedEnabled = p[Keys.HOLD_SPEED_ENABLED] ?: true,
                sideGesturesEnabled = p[Keys.SIDE_GESTURES_ENABLED] ?: true,
                showSpeedRail = p[Keys.SHOW_SPEED_RAIL] ?: true,
                showQualityChipsOnPause = p[Keys.SHOW_QUALITY_CHIPS] ?: true,
                showBufferedRange = p[Keys.SHOW_BUFFERED_RANGE] ?: true,
                controlsAutoHideSec = (p[Keys.AUTO_HIDE_SEC] ?: 4).coerceIn(2, 12),
                toolbarAlignment = PlayerBarAlignment.entries.firstOrNull { it.name == p[Keys.TOOLBAR_ALIGNMENT] } ?: PlayerBarAlignment.LEFT,
                toolbarLayoutEncoded = p[Keys.TOOLBAR_LAYOUT] ?: "",
            ),
            subtitles = SubtitleStyleConfig(
                fontSizeSp = (p[Keys.SUB_FONT_SP] ?: 20f).coerceIn(12f, 60f),
                textColorArgb = p[Keys.SUB_TEXT_COLOR]?.toLongOrNull() ?: 0xFFFFFFFFL,
                textOpacity = (p[Keys.SUB_TEXT_OPACITY] ?: 1.0f).coerceIn(0.2f, 1.0f),
                fontFamily = SubtitleFontFamily.entries.firstOrNull { it.name == p[Keys.SUB_FONT_FAMILY] } ?: SubtitleFontFamily.DEFAULT,
                edgeStyle = SubtitleEdgeStyle.entries.firstOrNull { it.name == p[Keys.SUB_EDGE_STYLE] } ?: SubtitleEdgeStyle.DROP_SHADOW,
                backgroundOpacity = (p[Keys.SUB_BG_ALPHA] ?: 0.45f).coerceIn(0f, 1f),
                backgroundPerLine = p[Keys.SUB_PER_LINE] ?: true,
                shadowStrength = (p[Keys.SUB_SHADOW] ?: 0.65f).coerceIn(0f, 1f),
                outlineBlurRadius = (p[Keys.SUB_OUTLINE_BLUR] ?: 2.0f).coerceIn(0f, 8f),
                bottomPaddingFraction = (p[Keys.SUB_BOTTOM_FRAC] ?: 0.08f).coerceIn(0.02f, 0.30f),
                preferredLanguage = p[Keys.SUB_PREF_LANG] ?: "en",
            ),
            extended = NuvioExtendedSettingsCodec.decode(p[Keys.NUVIO_EXTENDED]),
        )
    }

    suspend fun updateExtended(transform: (NuvioExtendedSettings) -> NuvioExtendedSettings) {
        context.mythosDataStore.edit { prefs ->
            val current = NuvioExtendedSettingsCodec.decode(prefs[Keys.NUVIO_EXTENDED])
            val encoded = NuvioExtendedSettingsCodec.encodeOrNull(transform(current))
            if (!encoded.isNullOrBlank()) {
                prefs[Keys.NUVIO_EXTENDED] = encoded
            }
        }
    }

    suspend fun exportBackupJson(versionName: String, includeSensitive: Boolean): String {
        val current = preferences.first()
        val payload = MythosSettingsBackup(
            schemaVersion = 1,
            exportedFromVersion = versionName,
            includesSensitiveKeys = includeSensitive,
            accentThemeId = current.accentTheme.id,
            backgroundMode = current.backgroundMode.name,
            glassIntensity = current.glassIntensity.name,
            heroStyle = current.heroStyle.name,
            heroAutoAdvance = current.heroAutoAdvance,
            dynamicBackground = current.dynamicBackground,
            catalogAccentUnderline = current.catalogAccentUnderline,
            landscapeGrid = current.landscapeGrid,
            appBackgroundUrl = current.appBackgroundUrl,
            navBarPosition = current.navBarPosition.name,
            showLiveTvInDock = current.showLiveTvInDock,
            cwShowTitle = current.cwShowTitle,
            cwShowBadge = current.cwShowBadge,
            searchGroupingMode = current.searchGroupingMode.name,
            discoverDefaultLayout = current.discoverDefaultLayout.name,
            recentSearchesEnabled = current.recentSearchesEnabled,
            iconActionRow = current.iconActionRow,
            showDownloadButton = current.showDownloadButton,
            smartSortingEnabled = current.smartSortingEnabled,
            showStreamSearchBar = current.showStreamSearchBar,
            hideLowQualityStreams = current.hideLowQualityStreams,
            maxResolutionCap = current.maxResolutionCap.name,
            saveDataOnCellular = current.saveDataOnCellular,
            defaultStreamSortMode = current.defaultStreamSortMode.name,
            smartAutoPlay = current.smartAutoPlay,
            fallbackToNextSource = current.fallbackToNextSource,
            preferredAudioLanguage = current.preferredAudioLanguage,
            secondaryAudioLanguage = current.secondaryAudioLanguage,
            wifiOnlyDownloads = current.wifiOnlyDownloads,
            smartDownloads = current.smartDownloads,
            downloadSubfolder = current.downloadSubfolder,
            dohProvider = current.dohProvider.name,
            allowUnverifiedImageTls = current.allowUnverifiedImageTls,
            epgAutoDetect = current.epgAutoDetect,
            customEpgUrl = current.customEpgUrl,
            defaultPlaybackSpeed = current.defaultPlaybackSpeed,
            defaultResizeMode = current.defaultResizeMode,
            catalogConfig = current.catalogConfig,
            player = current.player,
            subtitles = current.subtitles,
            extended = if (includeSensitive) current.extended else current.extended.copy(
                animeSkipClientId = "",
                introDbApiKey = "",
                mdbListApiKey = "",
                omdbApiKey = "",
                // AI provider keys are never exported: they live encrypted in AiKeyStore, and a
                // backup file must not carry them even in the "include sensitive" case.
                aiOpenAiKey = "",
                aiGeminiKey = "",
                aiAnthropicKey = "",
                aiOpenRouterKey = "",
                aiCustomKey = "",
            ),
            tmdbApiKey = if (includeSensitive) current.tmdbApiKey else "",
            traktClientId = if (includeSensitive) current.traktClientId else "",
            anilistToken = if (includeSensitive) current.anilistToken else "",
            wetrakrKey = if (includeSensitive) current.wetrakrKey else "",
            publicMetaDbKey = if (includeSensitive) current.publicMetaDbKey else "",
            webDavUrl = if (includeSensitive) current.webDavUrl else "",
            webDavUsername = if (includeSensitive) current.webDavUsername else "",
            webDavPassword = if (includeSensitive) current.webDavPassword else "",
            jellyfinUrl = if (includeSensitive) current.jellyfinUrl else "",
            jellyfinUserId = if (includeSensitive) current.jellyfinUserId else "",
            jellyfinAccessToken = if (includeSensitive) current.jellyfinAccessToken else "",
        )
        return NuvioExtendedSettingsCodec.json.encodeToString(MythosSettingsBackup.serializer(), payload)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> = try {
        Result.success(importBackupJsonInternal(rawJson))
    } catch (ce: kotlinx.coroutines.CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private suspend fun importBackupJsonInternal(rawJson: String): Int {
        val backup = NuvioExtendedSettingsCodec.json.decodeFromString(MythosSettingsBackup.serializer(), rawJson)
        var restored = 0
        context.mythosDataStore.edit { p ->
            AccentTheme.entries.firstOrNull { it.id == backup.accentThemeId }?.let { p[Keys.ACCENT] = it.id; restored++ }
            BackgroundMode.entries.firstOrNull { it.name == backup.backgroundMode }?.let { p[Keys.BACKGROUND_MODE] = it.name; restored++ }
            GlassUiIntensity.entries.firstOrNull { it.name == backup.glassIntensity }?.let { p[Keys.GLASS] = it.name; restored++ }
            HeroStyle.entries.firstOrNull { it.name == backup.heroStyle }?.let { p[Keys.HERO_STYLE] = it.name; restored++ }
            p[Keys.HERO_AUTO_ADVANCE] = backup.heroAutoAdvance
            p[Keys.DYNAMIC_BG] = backup.dynamicBackground
            p[Keys.ACCENT_UNDERLINE] = backup.catalogAccentUnderline
            p[Keys.LANDSCAPE_GRID] = backup.landscapeGrid
            p[Keys.APP_BG_URL] = backup.appBackgroundUrl.trim()
            NavBarPosition.entries.firstOrNull { it.name == backup.navBarPosition }?.let { p[Keys.NAV_POS] = it.name }
            p[Keys.SHOW_LIVETV_DOCK] = backup.showLiveTvInDock
            p[Keys.CW_SHOW_TITLE] = backup.cwShowTitle
            p[Keys.CW_SHOW_BADGE] = backup.cwShowBadge
            SearchGroupingMode.entries.firstOrNull { it.name == backup.searchGroupingMode }?.let { p[Keys.SEARCH_GROUPING] = it.name }
            DiscoverLayoutMode.entries.firstOrNull { it.name == backup.discoverDefaultLayout }?.let { p[Keys.DISCOVER_LAYOUT] = it.name }
            p[Keys.RECENT_SEARCHES_ENABLED] = backup.recentSearchesEnabled
            p[Keys.ICON_ACTION_ROW] = backup.iconActionRow
            p[Keys.SHOW_DL_BUTTON] = backup.showDownloadButton
            p[Keys.SMART_SORT] = backup.smartSortingEnabled
            p[Keys.SHOW_STREAM_SEARCH] = backup.showStreamSearchBar
            p[Keys.HIDE_LOW_QUALITY] = backup.hideLowQualityStreams
            MaxResolutionCap.entries.firstOrNull { it.name == backup.maxResolutionCap }?.let { p[Keys.MAX_RES_CAP] = it.name }
            p[Keys.SAVE_DATA_CELL] = backup.saveDataOnCellular
            StreamSortMode.entries.firstOrNull { it.name == backup.defaultStreamSortMode }?.let { p[Keys.DEFAULT_STREAM_SORT] = it.name }
            p[Keys.SMART_AUTOPLAY] = backup.smartAutoPlay
            p[Keys.FALLBACK_NEXT] = backup.fallbackToNextSource
            p[Keys.PREF_AUDIO_LANG] = backup.preferredAudioLanguage.trim().lowercase().ifBlank { "en" }
            p[Keys.SEC_AUDIO_LANG] = backup.secondaryAudioLanguage.trim().lowercase()
            p[Keys.WIFI_ONLY_DL] = backup.wifiOnlyDownloads
            p[Keys.SMART_DL] = backup.smartDownloads
            p[Keys.DL_SUBFOLDER] = backup.downloadSubfolder.replace(SAFE_SUBFOLDER_REGEX, "_").ifBlank { "MYTHOS" }
            DohProvider.entries.firstOrNull { it.name == backup.dohProvider }?.let { p[Keys.DOH_PROVIDER] = it.name }
            p[Keys.ALLOW_UNVERIFIED_IMAGE_TLS] = backup.allowUnverifiedImageTls
            p[Keys.EPG_AUTO_DETECT] = backup.epgAutoDetect
            p[Keys.CUSTOM_EPG_URL] = backup.customEpgUrl.trim()
            p[Keys.DEFAULT_SPEED] = backup.defaultPlaybackSpeed.coerceIn(0.25f, 3.0f)
            p[Keys.DEFAULT_RESIZE] = backup.defaultResizeMode.coerceIn(0, 2)
            p[Keys.CATALOG_CONFIG] = CatalogOrganizer.encode(backup.catalogConfig)
            // Player
            val pl = backup.player
            p[Keys.GLASS_CONTROLS] = pl.glassButtons
            p[Keys.SHOW_SKIP_BUTTONS] = pl.showSkipButtons
            p[Keys.SHOW_END_TIME] = pl.showEndTime
            p[Keys.SHOW_TITLE_LOGO] = pl.showTitleLogo
            p[Keys.SWIPE_SEEK] = pl.swipeToSeek
            p[Keys.AVOID_NOTCH] = pl.avoidNotchAndCorners
            p[Keys.SKIP_INTRO_ENABLED] = pl.skipIntroEnabled
            p[Keys.AUTO_SKIP_INTRO] = pl.autoSkipIntro
            p[Keys.AUTO_SKIP_RECAP] = pl.autoSkipRecap
            p[Keys.AUTO_SKIP_OUTRO] = pl.autoSkipOutro
            p[Keys.MANUAL_SKIP_FALLBACK] = pl.manualSkipFallbackEnabled
            p[Keys.SKIP_INTRO_SEC] = pl.skipIntroOffsetSec.coerceIn(10, 300)
            p[Keys.NEXT_EP_PROMPT] = pl.nextEpisodePromptEnabled
            p[Keys.AUTO_PLAY_NEXT_EP] = pl.autoPlayNextEpisode
            p[Keys.NEXT_EP_THRESHOLD_MODE] = pl.nextEpisodeThresholdMode.name
            p[Keys.NEXT_EP_THRESHOLD_PCT] = pl.nextEpisodeThresholdPercent.coerceIn(85, 99)
            p[Keys.NEXT_EP_THRESHOLD_MIN] = pl.nextEpisodeThresholdMinutes.coerceIn(0.5f, 3.5f)
            p[Keys.AUTO_PIP] = pl.autoPipOnMinimize
            p[Keys.WATCHED_THRESHOLD] = pl.watchedThresholdPercent.coerceIn(80, 99)
            p[Keys.PRIVATE_VIEWING] = pl.privateViewing
            p[Keys.MOVIE_RECS] = pl.movieRecommendations
            p[Keys.NIGHT_MODE] = pl.nightMode.name
            p[Keys.VOLUME_BOOST] = pl.volumeBoostPercent.coerceIn(100, 200)
            p[Keys.EXT_PLAYER_PKG] = pl.externalPlayerPackage?.trim().orEmpty()
            p[Keys.INTERNAL_PLAYER_ENGINE] = pl.internalPlayerEngine.name
            p[Keys.MPV_HWDEC_MODE] = pl.mpvHardwareDecodeMode.name
            p[Keys.DECODER_MODE] = pl.decoderMode.name
            p[Keys.SEEK_PRECISION] = pl.seekPrecision.name
            p[Keys.BUFFER_PROFILE] = pl.bufferProfile.name
            p[Keys.TRANSPORT_MODE] = pl.transportMode.name
            p[Keys.SKIP_SILENCE] = pl.skipSilence
            p[Keys.DEFAULT_LANDSCAPE_LOCK] = pl.defaultLandscapeLock
            p[Keys.DOUBLE_TAP_ENABLED] = pl.doubleTapSeekEnabled
            p[Keys.DOUBLE_TAP_SEC] = pl.doubleTapSeekSec.coerceIn(5, 60)
            p[Keys.HOLD_SPEED_ENABLED] = pl.holdToSpeedEnabled
            p[Keys.SIDE_GESTURES_ENABLED] = pl.sideGesturesEnabled
            p[Keys.SHOW_SPEED_RAIL] = pl.showSpeedRail
            p[Keys.SHOW_QUALITY_CHIPS] = pl.showQualityChipsOnPause
            p[Keys.SHOW_BUFFERED_RANGE] = pl.showBufferedRange
            p[Keys.AUTO_HIDE_SEC] = pl.controlsAutoHideSec.coerceIn(2, 12)
            p[Keys.TOOLBAR_ALIGNMENT] = pl.toolbarAlignment.name
            p[Keys.TOOLBAR_LAYOUT] = pl.toolbarLayoutEncoded
            // Subtitles
            val sb = backup.subtitles
            p[Keys.SUB_FONT_SP] = sb.fontSizeSp.coerceIn(12f, 60f)
            p[Keys.SUB_TEXT_COLOR] = sb.textColorArgb.toString()
            p[Keys.SUB_TEXT_OPACITY] = sb.textOpacity.coerceIn(0.2f, 1.0f)
            p[Keys.SUB_FONT_FAMILY] = sb.fontFamily.name
            p[Keys.SUB_EDGE_STYLE] = sb.edgeStyle.name
            p[Keys.SUB_BG_ALPHA] = sb.backgroundOpacity.coerceIn(0f, 1f)
            p[Keys.SUB_PER_LINE] = sb.backgroundPerLine
            p[Keys.SUB_SHADOW] = sb.shadowStrength.coerceIn(0f, 1f)
            p[Keys.SUB_OUTLINE_BLUR] = sb.outlineBlurRadius.coerceIn(0f, 8f)
            p[Keys.SUB_BOTTOM_FRAC] = sb.bottomPaddingFraction.coerceIn(0.02f, 0.30f)
            p[Keys.SUB_PREF_LANG] = sb.preferredLanguage.trim().lowercase()
            // Extended (keep local keys if backup didn't include sensitive keys)
            val prevExt = NuvioExtendedSettingsCodec.decode(p[Keys.NUVIO_EXTENDED])
            val nextExt = if (backup.includesSensitiveKeys) backup.extended else backup.extended.copy(
                animeSkipClientId = prevExt.animeSkipClientId,
                introDbApiKey = prevExt.introDbApiKey,
                mdbListApiKey = prevExt.mdbListApiKey,
                omdbApiKey = prevExt.omdbApiKey,
                aiOpenAiKey = prevExt.aiOpenAiKey,
                aiGeminiKey = prevExt.aiGeminiKey,
                aiAnthropicKey = prevExt.aiAnthropicKey,
                aiOpenRouterKey = prevExt.aiOpenRouterKey,
                aiCustomKey = prevExt.aiCustomKey,
            )
            // Imported backups must never be able to inject AI credentials; keys are device-local.
            val sanitizedExt = nextExt.copy(
                aiOpenAiKey = "",
                aiGeminiKey = "",
                aiAnthropicKey = "",
                aiOpenRouterKey = "",
                aiCustomKey = "",
            )
            p[Keys.NUVIO_EXTENDED] = NuvioExtendedSettingsCodec.encode(sanitizedExt)
            if (backup.includesSensitiveKeys) {
                p[Keys.TMDB_KEY] = backup.tmdbApiKey.trim()
                p[Keys.TRAKT_CLIENT_ID] = backup.traktClientId.trim()
                p[Keys.ANILIST_TOKEN] = backup.anilistToken.trim()
                p[Keys.WETRAKR_KEY] = backup.wetrakrKey.trim()
                p[Keys.PMDB_KEY] = backup.publicMetaDbKey.trim()
                p[Keys.WEBDAV_URL] = backup.webDavUrl.trim()
                p[Keys.WEBDAV_USER] = backup.webDavUsername.trim()
                p[Keys.WEBDAV_PASS] = backup.webDavPassword
                p[Keys.JELLYFIN_URL] = backup.jellyfinUrl.trim()
                p[Keys.JELLYFIN_USER_ID] = backup.jellyfinUserId.trim()
                p[Keys.JELLYFIN_TOKEN] = backup.jellyfinAccessToken.trim()
            }
            restored += 40
        }
        return restored
    }

    suspend fun setAccentTheme(theme: AccentTheme) { context.mythosDataStore.edit { it[Keys.ACCENT] = theme.id } }
    suspend fun setBackgroundMode(mode: BackgroundMode) { context.mythosDataStore.edit { it[Keys.BACKGROUND_MODE] = mode.name } }
    suspend fun setGlassIntensity(intensity: GlassUiIntensity) { context.mythosDataStore.edit { it[Keys.GLASS] = intensity.name } }
    suspend fun setHeroStyle(style: HeroStyle) { context.mythosDataStore.edit { it[Keys.HERO_STYLE] = style.name } }
    suspend fun setHeroAutoAdvance(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.HERO_AUTO_ADVANCE] = enabled } }
    suspend fun setDynamicBackground(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.DYNAMIC_BG] = enabled } }
    suspend fun setCatalogConfig(config: CatalogOrganizationConfig) {
        context.mythosDataStore.edit { it[Keys.CATALOG_CONFIG] = CatalogOrganizer.encode(config) }
    }
    suspend fun setUpgradedCatalogEnabled(key: String, enabled: Boolean) {
        context.mythosDataStore.edit { prefs ->
            val current = decodeStringSet(prefs[Keys.UPGRADED_CATALOGS])
            val next = if (enabled) current + key else current - key
            prefs[Keys.UPGRADED_CATALOGS] = encodeStringSet(next)
        }
    }
    suspend fun addCustomCatalog(spec: CustomCatalogSpec) {
        context.mythosDataStore.edit { prefs ->
            val current = decodeCustomCatalogs(prefs[Keys.CUSTOM_CATALOGS])
            val next = (current.filterNot { it.id == spec.id || it.railKey == spec.railKey } + spec).take(24)
            prefs[Keys.CUSTOM_CATALOGS] = encodeCustomCatalogs(next)
        }
    }
    suspend fun removeCustomCatalog(id: String) {
        context.mythosDataStore.edit { prefs ->
            val current = decodeCustomCatalogs(prefs[Keys.CUSTOM_CATALOGS])
            prefs[Keys.CUSTOM_CATALOGS] = encodeCustomCatalogs(current.filterNot { it.id == id })
        }
    }
    suspend fun setAddonOrder(ids: List<String>) {
        context.mythosDataStore.edit { it[Keys.ADDON_ORDER] = encodeStringList(ids.distinct()) }
    }
    suspend fun setAddonStreamRetryConfig(addonId: String, config: AddonStreamRetryConfig) {
        val cleanId = addonId.trim()
        if (cleanId.isEmpty()) return
        context.mythosDataStore.edit { prefs ->
            val current = decodeAddonStreamRetryConfigs(prefs[Keys.ADDON_STREAM_RETRY_CONFIGS]).toMutableMap()
            if (!config.isEnabled) {
                current.remove(cleanId)
            } else {
                current[cleanId] = config.copy(delaySeconds = config.clampedDelaySeconds)
            }
            prefs[Keys.ADDON_STREAM_RETRY_CONFIGS] = encodeAddonStreamRetryConfigs(current)
        }
    }
    suspend fun setSearchGroupingMode(mode: SearchGroupingMode) {
        context.mythosDataStore.edit { it[Keys.SEARCH_GROUPING] = mode.name }
    }
    suspend fun setDiscoverLayoutMode(mode: DiscoverLayoutMode) {
        context.mythosDataStore.edit { it[Keys.DISCOVER_LAYOUT] = mode.name }
    }
    suspend fun setRecentSearchesEnabled(enabled: Boolean) {
        context.mythosDataStore.edit { it[Keys.RECENT_SEARCHES_ENABLED] = enabled }
    }
    suspend fun recordRecentSearch(query: String) {
        context.mythosDataStore.edit { prefs ->
            val current = CatalogOrganizer.decodeRecentSearches(prefs[Keys.RECENT_SEARCHES_JSON])
            val next = CatalogOrganizer.addRecentSearch(current, query)
            prefs[Keys.RECENT_SEARCHES_JSON] = CatalogOrganizer.encodeRecentSearches(next)
        }
    }
    suspend fun removeRecentSearch(query: String) {
        context.mythosDataStore.edit { prefs ->
            val current = CatalogOrganizer.decodeRecentSearches(prefs[Keys.RECENT_SEARCHES_JSON])
            val next = CatalogOrganizer.removeRecentSearch(current, query)
            prefs[Keys.RECENT_SEARCHES_JSON] = CatalogOrganizer.encodeRecentSearches(next)
        }
    }
    suspend fun clearRecentSearches() {
        context.mythosDataStore.edit { it[Keys.RECENT_SEARCHES_JSON] = "" }
    }
    suspend fun setCatalogAccentUnderline(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.ACCENT_UNDERLINE] = enabled } }
    suspend fun setLandscapeGrid(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.LANDSCAPE_GRID] = enabled } }
    suspend fun setAppBackgroundUrl(url: String) { context.mythosDataStore.edit { it[Keys.APP_BG_URL] = url.trim() } }
    suspend fun setNavBarPosition(pos: NavBarPosition) { context.mythosDataStore.edit { it[Keys.NAV_POS] = pos.name } }
    suspend fun setShowLiveTvInDock(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_LIVETV_DOCK] = enabled } }
    suspend fun setCwShowTitle(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.CW_SHOW_TITLE] = enabled } }
    suspend fun setCwShowBadge(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.CW_SHOW_BADGE] = enabled } }

    suspend fun setIconActionRow(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.ICON_ACTION_ROW] = enabled } }
    suspend fun setShowDownloadButton(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_DL_BUTTON] = enabled } }
    suspend fun setSmartSorting(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SMART_SORT] = enabled } }
    suspend fun setShowStreamSearchBar(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_STREAM_SEARCH] = enabled } }
    suspend fun setHideLowQualityStreams(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.HIDE_LOW_QUALITY] = enabled } }
    suspend fun setMaxResolutionCap(cap: MaxResolutionCap) { context.mythosDataStore.edit { it[Keys.MAX_RES_CAP] = cap.name } }
    suspend fun setSaveDataOnCellular(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SAVE_DATA_CELL] = enabled } }
    suspend fun setDefaultStreamSortMode(mode: StreamSortMode) { context.mythosDataStore.edit { it[Keys.DEFAULT_STREAM_SORT] = mode.name } }
    suspend fun setSmartAutoPlay(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SMART_AUTOPLAY] = enabled } }
    suspend fun setFallbackToNextSource(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.FALLBACK_NEXT] = enabled } }
    suspend fun setPreferredAudioLanguage(lang: String) { context.mythosDataStore.edit { it[Keys.PREF_AUDIO_LANG] = lang.trim().lowercase().ifBlank { "en" } } }
    suspend fun setSecondaryAudioLanguage(lang: String) { context.mythosDataStore.edit { it[Keys.SEC_AUDIO_LANG] = lang.trim().lowercase() } }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.WIFI_ONLY_DL] = enabled } }
    suspend fun setSmartDownloads(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SMART_DL] = enabled } }
    suspend fun setDownloadSubfolder(folder: String) {
        val clean = folder.trim().replace(SAFE_SUBFOLDER_REGEX, "_").ifBlank { "MYTHOS" }
        context.mythosDataStore.edit { it[Keys.DL_SUBFOLDER] = clean }
    }

    suspend fun setDohProvider(provider: DohProvider) { context.mythosDataStore.edit { it[Keys.DOH_PROVIDER] = provider.name } }
    suspend fun setAllowUnverifiedImageTls(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.ALLOW_UNVERIFIED_IMAGE_TLS] = enabled } }
    suspend fun setEpgAutoDetect(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.EPG_AUTO_DETECT] = enabled } }
    suspend fun setCustomEpgUrl(url: String) { context.mythosDataStore.edit { it[Keys.CUSTOM_EPG_URL] = url.trim() } }

    suspend fun setSwipeToSeek(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SWIPE_SEEK] = enabled } }
    suspend fun setAutoPip(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_PIP] = enabled } }
    suspend fun setShowSkipButtons(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_SKIP_BUTTONS] = enabled } }
    suspend fun setShowEndTime(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_END_TIME] = enabled } }
    suspend fun setShowTitleLogo(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_TITLE_LOGO] = enabled } }
    suspend fun setAvoidNotch(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AVOID_NOTCH] = enabled } }
    suspend fun setGlassControls(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.GLASS_CONTROLS] = enabled } }
    suspend fun setMovieRecommendations(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.MOVIE_RECS] = enabled } }
    suspend fun setSkipIntroEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SKIP_INTRO_ENABLED] = enabled } }
    suspend fun setAutoSkipIntro(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_SKIP_INTRO] = enabled } }
    suspend fun setAutoSkipRecap(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_SKIP_RECAP] = enabled } }
    suspend fun setAutoSkipOutro(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_SKIP_OUTRO] = enabled } }
    suspend fun setManualSkipFallbackEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.MANUAL_SKIP_FALLBACK] = enabled } }
    suspend fun setSkipIntroOffset(sec: Int) { context.mythosDataStore.edit { it[Keys.SKIP_INTRO_SEC] = sec.coerceIn(10, 300) } }
    suspend fun setNextEpisodePromptEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.NEXT_EP_PROMPT] = enabled } }
    suspend fun setAutoPlayNextEpisode(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_PLAY_NEXT_EP] = enabled } }
    suspend fun setNextEpisodeThresholdMode(mode: NextEpisodeThresholdMode) { context.mythosDataStore.edit { it[Keys.NEXT_EP_THRESHOLD_MODE] = mode.name } }
    suspend fun setNextEpisodeThresholdPercent(pct: Int) { context.mythosDataStore.edit { it[Keys.NEXT_EP_THRESHOLD_PCT] = pct.coerceIn(85, 99) } }
    suspend fun setNextEpisodeThresholdMinutes(mins: Float) { context.mythosDataStore.edit { it[Keys.NEXT_EP_THRESHOLD_MIN] = mins.coerceIn(0.5f, 3.5f) } }
    suspend fun setWatchedThreshold(percent: Int) { context.mythosDataStore.edit { it[Keys.WATCHED_THRESHOLD] = percent.coerceIn(80, 99) } }
    suspend fun setPrivateViewing(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.PRIVATE_VIEWING] = enabled } }
    suspend fun setNightMode(level: NightModeLevel) { context.mythosDataStore.edit { it[Keys.NIGHT_MODE] = level.name } }
    suspend fun setVolumeBoost(percent: Int) { context.mythosDataStore.edit { it[Keys.VOLUME_BOOST] = percent.coerceIn(100, 200) } }
    suspend fun setExternalPlayerPackage(pkg: String?) { context.mythosDataStore.edit { it[Keys.EXT_PLAYER_PKG] = pkg?.trim().orEmpty() } }
    suspend fun setDefaultSpeed(speed: Float) { context.mythosDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 3.0f) } }
    suspend fun setDefaultResizeMode(mode: Int) { context.mythosDataStore.edit { it[Keys.DEFAULT_RESIZE] = mode.coerceIn(0, 2) } }
    suspend fun setInternalPlayerEngine(engine: InternalPlayerEngine) { context.mythosDataStore.edit { it[Keys.INTERNAL_PLAYER_ENGINE] = engine.name } }
    suspend fun setMpvHardwareDecodeMode(mode: MpvHardwareDecodeMode) { context.mythosDataStore.edit { it[Keys.MPV_HWDEC_MODE] = mode.name } }
    suspend fun setDecoderMode(mode: DecoderMode) { context.mythosDataStore.edit { it[Keys.DECODER_MODE] = mode.name } }
    suspend fun setSeekPrecision(precision: SeekPrecision) { context.mythosDataStore.edit { it[Keys.SEEK_PRECISION] = precision.name } }
    suspend fun setBufferProfile(profile: BufferProfile) { context.mythosDataStore.edit { it[Keys.BUFFER_PROFILE] = profile.name } }
    suspend fun setTransportMode(mode: TransportMode) { context.mythosDataStore.edit { it[Keys.TRANSPORT_MODE] = mode.name } }
    suspend fun setSkipSilence(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SKIP_SILENCE] = enabled } }
    suspend fun setDefaultLandscapeLock(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.DEFAULT_LANDSCAPE_LOCK] = enabled } }
    suspend fun setDoubleTapSeekEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.DOUBLE_TAP_ENABLED] = enabled } }
    suspend fun setDoubleTapSeekSec(sec: Int) { context.mythosDataStore.edit { it[Keys.DOUBLE_TAP_SEC] = sec.coerceIn(5, 60) } }
    suspend fun setHoldToSpeedEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.HOLD_SPEED_ENABLED] = enabled } }
    suspend fun setSideGesturesEnabled(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SIDE_GESTURES_ENABLED] = enabled } }
    suspend fun setShowSpeedRail(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_SPEED_RAIL] = enabled } }
    suspend fun setShowQualityChipsOnPause(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_QUALITY_CHIPS] = enabled } }
    suspend fun setShowBufferedRange(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_BUFFERED_RANGE] = enabled } }
    suspend fun setControlsAutoHideSec(sec: Int) { context.mythosDataStore.edit { it[Keys.AUTO_HIDE_SEC] = sec.coerceIn(2, 12) } }
    suspend fun setToolbarAlignment(alignment: PlayerBarAlignment) { context.mythosDataStore.edit { it[Keys.TOOLBAR_ALIGNMENT] = alignment.name } }
    suspend fun setToolbarLayoutEncoded(encoded: String) { context.mythosDataStore.edit { it[Keys.TOOLBAR_LAYOUT] = encoded } }

    suspend fun setTmdbApiKey(key: String) { context.mythosDataStore.edit { it[Keys.TMDB_KEY] = key.trim() } }
    suspend fun setTraktClientId(id: String) { context.mythosDataStore.edit { it[Keys.TRAKT_CLIENT_ID] = id.trim() } }
    suspend fun setAnilistToken(token: String) { context.mythosDataStore.edit { it[Keys.ANILIST_TOKEN] = token.trim() } }
    suspend fun setWetrakrKey(key: String) { context.mythosDataStore.edit { it[Keys.WETRAKR_KEY] = key.trim() } }
    suspend fun setPublicMetaDbKey(key: String) { context.mythosDataStore.edit { it[Keys.PMDB_KEY] = key.trim() } }

    suspend fun setWebDavConfig(url: String, username: String, password: String) {
        context.mythosDataStore.edit {
            it[Keys.WEBDAV_URL] = url.trim()
            it[Keys.WEBDAV_USER] = username.trim()
            it[Keys.WEBDAV_PASS] = password
        }
    }

    suspend fun setJellyfinConfig(url: String, userId: String, token: String) {
        context.mythosDataStore.edit {
            it[Keys.JELLYFIN_URL] = url.trim()
            it[Keys.JELLYFIN_USER_ID] = userId.trim()
            it[Keys.JELLYFIN_TOKEN] = token.trim()
        }
    }

    suspend fun setActiveProfile(profileId: String) {
        context.mythosDataStore.edit { it[Keys.ACTIVE_PROFILE] = profileId.ifBlank { "default" } }
    }

    suspend fun updateSubtitleStyle(config: SubtitleStyleConfig) {
        context.mythosDataStore.edit {
            it[Keys.SUB_FONT_SP] = config.fontSizeSp.coerceIn(12f, 60f)
            it[Keys.SUB_TEXT_COLOR] = config.textColorArgb.toString()
            it[Keys.SUB_TEXT_OPACITY] = config.textOpacity.coerceIn(0.2f, 1.0f)
            it[Keys.SUB_FONT_FAMILY] = config.fontFamily.name
            it[Keys.SUB_EDGE_STYLE] = config.edgeStyle.name
            it[Keys.SUB_BG_ALPHA] = config.backgroundOpacity.coerceIn(0f, 1f)
            it[Keys.SUB_PER_LINE] = config.backgroundPerLine
            it[Keys.SUB_SHADOW] = config.shadowStrength.coerceIn(0f, 1f)
            it[Keys.SUB_OUTLINE_BLUR] = config.outlineBlurRadius.coerceIn(0f, 8f)
            it[Keys.SUB_BOTTOM_FRAC] = config.bottomPaddingFraction.coerceIn(0.02f, 0.30f)
            it[Keys.SUB_PREF_LANG] = config.preferredLanguage.trim().lowercase()
        }
    }

    suspend fun resetAll() {
        context.mythosDataStore.edit { it.clear() }
    }

    private companion object {
        val SAFE_SUBFOLDER_REGEX = Regex("[^a-zA-Z0-9._-]")
        val jsonCodec = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        fun encodeStringList(items: List<String>): String =
            runCatching {
                jsonCodec.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
                    items,
                )
            }.getOrDefault("")

        fun decodeStringList(raw: String?): List<String> {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return emptyList()
            return runCatching {
                jsonCodec.decodeFromString(
                    kotlinx.serialization.builtins.ListSerializer(kotlinx.serialization.serializer<String>()),
                    clean,
                )
            }.getOrDefault(emptyList())
        }

        fun encodeStringSet(items: Set<String>): String = encodeStringList(items.toList().sorted())

        fun decodeStringSet(raw: String?): Set<String> = decodeStringList(raw).toSet()

        fun encodeCustomCatalogs(items: List<CustomCatalogSpec>): String =
            runCatching { jsonCodec.encodeToString(kotlinx.serialization.builtins.ListSerializer(CustomCatalogSpec.serializer()), items) }.getOrDefault("")

        fun decodeCustomCatalogs(raw: String?): List<CustomCatalogSpec> {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return emptyList()
            return runCatching {
                jsonCodec.decodeFromString(kotlinx.serialization.builtins.ListSerializer(CustomCatalogSpec.serializer()), clean)
            }.getOrDefault(emptyList())
        }

        fun encodeAddonStreamRetryConfigs(items: Map<String, AddonStreamRetryConfig>): String =
            runCatching {
                jsonCodec.encodeToString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        AddonStreamRetryConfig.serializer(),
                    ),
                    items,
                )
            }.getOrDefault("")

        fun decodeAddonStreamRetryConfigs(raw: String?): Map<String, AddonStreamRetryConfig> {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return emptyMap()
            return runCatching {
                jsonCodec.decodeFromString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        AddonStreamRetryConfig.serializer(),
                    ),
                    clean,
                ).mapValues { (_, cfg) ->
                    cfg.copy(delaySeconds = cfg.clampedDelaySeconds)
                }.filterValues { it.isEnabled }
            }.getOrDefault(emptyMap())
        }
    }
}
