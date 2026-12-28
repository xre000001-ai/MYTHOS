package app.mythos.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class AppLanguageOption(val code: String, val label: String) {
    ENGLISH("en", "English"),
    BANGLA("bn", "বাংলা (Bangla)"),
    HINDI("hi", "हिन्दी (Hindi)"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    ARABIC("ar", "العربية"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
}

@Serializable
enum class AppFontOption(val label: String) {
    DEFAULT("Default"),
    INTER("Clean Sans"),
    SERIF("Editorial Serif"),
    MONO("Monospace"),
}

@Serializable
enum class CwCardStyle(val label: String) {
    CARD("Card"),
    WIDE("Wide"),
    POSTER("Poster"),
}

@Serializable
enum class CwClickAction(val label: String) {
    OPEN_STREAM("Open Stream"),
    OPEN_DETAILS("Open Details"),
    DETAILS_UPCOMING("Details (Upcoming)"),
}

@Serializable
enum class CwSortMode(val label: String) {
    DEFAULT("Default"),
    STREAMING("Streaming Style"),
    SPLIT_UPCOMING("Separate Upcoming"),
}

@Serializable
enum class CardDepthEdge(val label: String) {
    SUBTLE("Subtle"),
    BALANCED("Balanced"),
    BOLD("Bold"),
}

@Serializable
enum class CardDepthSheen(val label: String) {
    OFF("Off"),
    SOFT("Soft"),
    BRIGHT("Bright"),
}

@Serializable
enum class CardDepthCoverage(val label: String) {
    TOP("Top only"),
    HALF("Half"),
    FULL("Full outline"),
}

@Serializable
enum class StreamBadgePosition(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom"),
}

@Serializable
enum class MetaBackgroundMode(val label: String) {
    /** The film's backdrop only where it belongs: sharp, at the top of the page. */
    NORMAL("Normal"),

    /** The backdrop blurred and stretched behind the whole page (Nuvio's Cinematic). */
    CINEMATIC("Cinematic"),

    /** The page painted with the artwork's own colour, pulled a little way out of black. */
    DOMINANT_COLOR("Dominant Color"),
}

@Serializable
enum class StreamAutoSelectMode(val label: String) {
    MANUAL("Manual"),
    FIRST_STREAM("First Source"),
    REGEX("Regex Match"),
}

@Serializable
enum class PlayerPreferenceMode(val label: String) {
    INTERNAL("Internal"),
    EXTERNAL("External"),
}

@Serializable
enum class DecoderPriorityMode(val label: String) {
    AUTO("Auto"),
    PREFER_DEVICE("Prefer Device"),
    DEVICE_ONLY("Device Only"),
    PREFER_APP("Prefer FFmpeg"),
}

@Serializable
enum class DownmixChannels(val label: String) {
    STEREO("Stereo (2.0)"),
    SURROUND_5_1("Surround (5.1)"),
}

@Serializable
enum class RewatchTrackMode(val label: String) {
    OFF("Off"),
    SEMI_AUTO("Semi-automatic"),
    AUTO("Automatic"),
}

@Serializable
enum class AnimeIdPreference(val label: String) {
    IMDB("IMDB"),
    MAL("MyAnimeList"),
    KITSU("Kitsu"),
    TVDB("TVDB"),
}

@Serializable
enum class UpdateChannelOption(val label: String) {
    STABLE("Stable"),
    BETA("Beta"),
}

@Serializable
enum class CollectionViewMode(val label: String) {
    TABS("Tabbed Grid"),
    ROWS("Rows"),
    FOLLOW_LAYOUT("Follow Layout"),
}

@Serializable
enum class CollectionTileShape(val label: String) {
    POSTER("Poster"),
    SQUARE("Square"),
    WIDE("Landscape"),
}

/**
 * Global poster shape policy for addon catalogs, Discover, Collection folder contents,
 * Library & Details rails.
 *
 * [AUTO] (default) respects each addon catalog's declared `posterShape` (`poster`, `square`,
 * `landscape`), whereas [POSTER], [SQUARE], and [WIDE] explicitly override every card.
 */
@Serializable
enum class GlobalPosterShapeMode(val label: String) {
    AUTO("Auto (Addon)"),
    POSTER("Poster 2:3"),
    SQUARE("Square 1:1"),
    WIDE("Landscape 16:9"),
}

@Serializable
enum class CollectionTmdbSourceType(val label: String, val placeholder: String) {
    PUBLIC_LIST("List", "TMDB list ID or URL (e.g. 8504994)"),
    PRODUCTION("Company", "Company ID or URL (e.g. 420 Marvel)"),
    NETWORK("Network", "Network ID or URL (e.g. 213 Netflix, 49 HBO)"),
    COLLECTION("Collection", "Collection ID or URL (e.g. 10 Star Wars)"),
    PERSON("Person", "Actor/Person ID or URL (e.g. 31)"),
    DIRECTOR("Director", "Director Person ID or URL (e.g. 525)"),
    CUSTOM("Discover", "Optional genre IDs (e.g. 28,878) or leave blank with filters"),
}

@Serializable
data class TmdbCollectionFilters(
    val withGenres: String? = null,
    val withoutGenres: String? = null,
    val releaseDateGte: String? = null,
    val releaseDateLte: String? = null,
    val voteAverageGte: Double? = null,
    val voteAverageLte: Double? = null,
    val voteCountGte: Int? = null,
    val withOriginalLanguage: String? = null,
    val withOriginCountry: String? = null,
    val withKeywords: String? = null,
    val withoutKeywords: String? = null,
    val withCompanies: String? = null,
    val withoutCompanies: String? = null,
    val withNetworks: String? = null,
    val year: Int? = null,
    val watchRegion: String? = null,
    val withWatchProviders: String? = null,
    val withoutWatchProviders: String? = null,
)

@Serializable
data class MythosCollectionAddonSource(
    val addonId: String,
    val type: String,
    val catalogId: String,
    val genre: String? = null,
) {
    val key: String
        get() = "${addonId.trim()}::${type.trim().lowercase()}::${catalogId.trim()}"
}

@Serializable
enum class DownloadResolutionOption(val label: String) {
    AUTO("Auto"),
    HD_720("720p"),
    FHD_1080("1080p"),
    UHD_4K("4K"),
}

@Serializable
enum class TrackingSourceOption(val label: String) {
    LOCAL("MYTHOS Local"),
    TRAKT("Trakt"),
    MDBLIST("MDBList"),
    ANILIST("AniList"),
}

@Serializable
data class MythosCollectionTmdbSource(
    val id: String,
    val type: CollectionTmdbSourceType = CollectionTmdbSourceType.PUBLIC_LIST,
    val value: String = "",
    val title: String = "",
    val mediaType: String = "",
    val sortBy: String = "",
    val sortHow: String = "",
    val filters: TmdbCollectionFilters? = null,
)

@Serializable
data class MythosCollectionFolder(
    val id: String,
    val name: String,
    val tileShape: CollectionTileShape = CollectionTileShape.POSTER,
    val hideTitle: Boolean = false,
    val coverEmoji: String = "",
    val coverImageUrl: String = "",
    val focusGifUrl: String = "",
    val focusGifEnabled: Boolean = true,
    val heroBackdropUrl: String = "",
    val heroVideoUrl: String = "",
    val titleLogoUrl: String = "",
    val catalogKeys: List<String> = emptyList(),
    val addonSources: List<MythosCollectionAddonSource> = emptyList(),
    val tmdbSources: List<MythosCollectionTmdbSource> = emptyList(),
) {
    fun resolvedAddonSources(): List<MythosCollectionAddonSource> {
        if (addonSources.isNotEmpty()) return addonSources
        return catalogKeys.mapNotNull { raw ->
            val clean = raw.trim()
            if (clean.isEmpty()) return@mapNotNull null
            val norm = clean.replace("::", ":")
            val parts = norm.split(":")
            if (parts.size >= 3) {
                MythosCollectionAddonSource(
                    addonId = parts[0].trim(),
                    type = parts[1].trim(),
                    catalogId = parts.drop(2).joinToString(":").trim(),
                )
            } else {
                MythosCollectionAddonSource(addonId = "", type = "", catalogId = clean)
            }
        }
    }
}

@Serializable
data class MythosCollectionSpec(
    val id: String,
    val name: String,
    val viewMode: CollectionViewMode = CollectionViewMode.TABS,
    val tileShape: CollectionTileShape = CollectionTileShape.POSTER,
    val showAllTab: Boolean = true,
    val pinAboveCatalogs: Boolean = false,
    val hideTitle: Boolean = false,
    val focusGlowEnabled: Boolean = true,
    val coverEmoji: String = "",
    val coverImageUrl: String = "",
    val backdropImageUrl: String = "",
    val coverGifUrl: String = "",
    val showGifWhenConfigured: Boolean = false,
    val genreFilter: String = "",
    val folders: List<MythosCollectionFolder> = emptyList(),
)

/**
 * Full NuvioMobile-Enhanced settings parity model persisted as a single JSON blob
 * in DataStore alongside MYTHOS's existing preference keys (zero DB migration).
 */
@Serializable
data class NuvioExtendedSettings(
    // === Appearance ===
    val appLanguage: AppLanguageOption = AppLanguageOption.ENGLISH,
    val appFont: AppFontOption = AppFontOption.DEFAULT,

    // === Layout: Home ===
    val showHeroSection: Boolean = true,
    val heroTrailerPlayback: Boolean = false,
    val heroTrailerStartUnmuted: Boolean = false,
    val heroTrailerStartDelaySec: Int = 2,
    val showCatalogType: Boolean = false,
    val hideUnreleasedContent: Boolean = false,
    val keepHomeFocused: Boolean = false,
    val followAddonsOrder: Boolean = false,

    // === Layout: Continue Watching ===
    val showContinueWatching: Boolean = true,
    val cwCardStyle: CwCardStyle = CwCardStyle.CARD,
    val cwUseEpisodeThumbnails: Boolean = true,
    val cwUseEpisodeThumbnailsCalendar: Boolean = true,
    val cwNextUpFromFurthest: Boolean = false,
    val cwShowUnairedNextUp: Boolean = false,
    val cwShowPremieres: Boolean = true,
    val cwBlurUnwatched: Boolean = false,
    val cwBlurCalendar: Boolean = false,
    val cwClickAction: CwClickAction = CwClickAction.OPEN_DETAILS,
    val cwSortMode: CwSortMode = CwSortMode.DEFAULT,
    val cwResumePromptOnLaunch: Boolean = false,

    // === Layout: Poster Card Style ===
    val posterCornerRadiusDp: Int = 12,
    val posterWidthDp: Int = 124,
    val posterHideLabels: Boolean = false,
    val posterLandscapeEnabled: Boolean = false,
    val posterShapeMode: CollectionTileShape = CollectionTileShape.POSTER,
    val globalPosterShapeMode: GlobalPosterShapeMode = GlobalPosterShapeMode.AUTO,
    val landscapeBackdropWithLogo: Boolean = false,
    val posterShowInLibraryBadge: Boolean = true,
    val cardDepthEnabled: Boolean = true,
    val cardDepthEdge: CardDepthEdge = CardDepthEdge.SUBTLE,
    val cardDepthSheen: CardDepthSheen = CardDepthSheen.SOFT,
    val cardDepthCoverage: CardDepthCoverage = CardDepthCoverage.TOP,
    val customPosterSourceUrl: String = "",
    val customPosterOnHome: Boolean = true,
    val customPosterOnCw: Boolean = false,
    val customPosterOnLibrary: Boolean = true,
    val customPosterOnSearch: Boolean = true,
    val customPosterOnDetails: Boolean = false,

    // === Layout: Streams Display ===
    val streamSizeBadges: Boolean = false,
    val streamBadgePosition: StreamBadgePosition = StreamBadgePosition.TOP,
    val streamBadgesInPlayer: Boolean = false,
    val streamBackgroundMode: MetaBackgroundMode = MetaBackgroundMode.CINEMATIC,
    val streamShowAddonLogo: Boolean = true,
    val streamBadgeRuleUrl: String = "",
    val streamBadgeRuleUrls: List<String> = emptyList(),
    val streamBadgeExclusiveGroups: Boolean = false,
    val streamBadgeDisabledRemoteIds: List<String> = emptyList(),
    val streamBadgeMaxPerStream: Int = 12,
    val customBadgeRulesJson: String = "",

    // === Layout: Detail Page ===
    val metaBackgroundMode: MetaBackgroundMode = MetaBackgroundMode.CINEMATIC,
    val metaPosterTransition: Boolean = true,
    val metaHeroTrailerPlayback: Boolean = false,
    val metaTrailerStartUnmuted: Boolean = false,
    val metaTrailerStartDelaySec: Int = 2,
    val metaTabLayout: Boolean = false,
    val metaShowShuffle: Boolean = true,
    val metaBlurUnwatchedEpisodes: Boolean = false,

    // === Layout: Navigation Bar ===
    /** Translucent glass pills instead of solid black ones. */
    val navDockTransparent: Boolean = false,
    /**
     * The bar's own measurements, all in dp, all with the values the dock was drawn at before these
     * were adjustable. Nothing has to be migrated: an install that never opens this screen reads
     * exactly the dock it had.
     */
    val navDockHeightDp: Int = 64,
    val navOrbSizeDp: Int = 64,
    /** How far the orb's top edge rises above the pills. Negative sinks it into the bar. */
    val navOrbLiftDp: Int = 17,
    val navDockGapDp: Int = 52,
    /** Share of the width the bar occupies, 70..100 percent. This is what stops it stretching edge
     *  to edge on a tall phone. */
    val navDockWidthPercent: Int = 100,
    val navDockCornerDp: Int = 32,
    val navDockLabels: Boolean = true,
    /** Index into DockOrbTone.ALL. */
    val navOrbToneIndex: Int = 0,

    // === AI (opened from the dock orb) ===
    val aiProvider: String = "OPENAI",
    val aiModel: String = "",
    val aiOpenAiKey: String = "",
    val aiGeminiKey: String = "",
    val aiAnthropicKey: String = "",
    val aiOpenRouterKey: String = "",
    val aiCustomBaseUrl: String = "",
    /**
     * Let the assistant read the live web before it answers: the app fetches the pages itself, so
     * it works on every provider rather than only the ones that offer a search tool.
     */
    val aiWebResearch: Boolean = true,
    /**
     * Google Custom Search: the only sanctioned way to get Google's *own* web results, and it needs
     * a key of the user's rather than one baked into the app. Both fields are optional — without
     * them the assistant searches Google's news index, Bing, Wikipedia and IMDb instead.
     */
    val aiGoogleSearchKey: String = "",
    /** The Programmable Search engine id (`cx`) that key is allowed to query. */
    val aiGoogleSearchCx: String = "",
    val aiCustomKey: String = "",
    /**
     * Provider and model used by search, kept apart from the panel's own choice: reading a rough
     * query is a cheap, frequent job and is often better done by a small fast model than by the one
     * that writes long answers. Blank means "automatic" — the panel's provider, its own ladder.
     */
    val aiSearchProvider: String = "",
    val aiSearchModel: String = "",

    // === Playback: Player ===
    val playerPreference: PlayerPreferenceMode = PlayerPreferenceMode.INTERNAL,
    val externalForwardSubtitles: Boolean = true,
    val externalSendSkipSegments: Boolean = false,
    val autoSwitchEngineOnError: Boolean = true,

    // === Playback: Stream Selection ===
    val reuseLastLink: Boolean = false,
    val lastLinkCacheHours: Int = 24,
    val autoStreamSelectionMode: StreamAutoSelectMode = StreamAutoSelectMode.MANUAL,
    val streamRegexPattern: String = "",
    val fallbackMaxSources: Int = 3,
    val fallbackStartupTimeoutSec: Int = 20,
    val streamSelectionTimeoutSec: Int = 15,

    // === Playback: Up Next ===
    val autoPlayNextFallback: Boolean = true,
    val stillWatchingEnabled: Boolean = false,
    val stillWatchingThreshold: Int = 3,
    val preferBingeGroup: Boolean = true,
    val reuseBingeGroup: Boolean = true,
    val preloadNextEpisode: Boolean = false,

    // === Playback: Skip Segments ===
    val skipIntroTimingOffsetSec: Int = 0,
    val animeSkipEnabled: Boolean = false,
    val animeSkipClientId: String = "",
    val introSubmitEnabled: Boolean = false,
    val introDbApiKey: String = "",

    // === Playback: Interface ===
    val showChapters: Boolean = true,
    val showChapterTitle: Boolean = true,
    val pauseOverlayEnabled: Boolean = true,
    val loadingOverlayEnabled: Boolean = true,
    val movieRecommendationsEnabled: Boolean = true,
    val seekBarThumbnailsEnabled: Boolean = false,
    val seekBarThumbnailsMobileData: Boolean = false,
    val rememberBrightness: Boolean = false,
    val holdSpeedMultiplier: Float = 2.0f,

    // === Playback: Audio ===
    val rememberAudioDelayPerDevice: Boolean = false,
    val audioDownmixEnabled: Boolean = false,
    val audioDownmixChannels: DownmixChannels = DownmixChannels.STEREO,
    val audioDownmixMaintainVolume: Boolean = true,

    // === Playback: Subtitles ===
    val subtitleBold: Boolean = false,
    val subtitleOutlineEnabled: Boolean = true,
    val subtitleOutlineColorArgb: Long = 0xFF000000,
    val subtitleBackgroundColorArgb: Long = 0xFF000000,
    val subtitleSecondaryLanguage: String = "",
    val subtitleStripSdh: Boolean = false,
    val subtitleUseForced: Boolean = true,
    val subtitlePreferredOnly: Boolean = false,
    val subtitleLiftWithControls: Boolean = true,
    val subtitleAutoShowOnRewind: Boolean = false,
    val subtitleAutoShowOnMute: Boolean = false,

    // === Playback: Video ===
    val decoderPriority: DecoderPriorityMode = DecoderPriorityMode.AUTO,
    val dv7ToHevcFallback: Boolean = true,
    val tunneledPlayback: Boolean = false,
    val audioPassthrough: Boolean = false,
    val animeUpscaleEnabled: Boolean = false,
    val animeLineSharpenEnabled: Boolean = false,

    // === Playback: Buffer & Cache ===
    val customBuffersEnabled: Boolean = false,
    val customMinBufferSec: Int = 12,
    val customMaxBufferSec: Int = 90,
    val customStartBufferMs: Int = 1200,
    val customRebufferMs: Int = 2500,
    val customBackBufferSec: Int = 30,
    val customTargetBufferMb: Int = 64,
    val vodDiskCacheEnabled: Boolean = false,
    val vodDiskCacheAutoSize: Boolean = true,
    val vodDiskCacheSizeMb: Int = 512,

    // === Integrations: TMDB Enrichment Modules ===
    val tmdbEnabled: Boolean = true,
    val tmdbOriginalTitleLanguage: Boolean = false,
    val tmdbPreferredLanguage: String = "en-US",
    val tmdbModuleTrailers: Boolean = true,
    val tmdbModuleArtwork: Boolean = true,
    val tmdbModuleBasicInfo: Boolean = true,
    val tmdbModuleDetails: Boolean = true,
    val tmdbModuleCredits: Boolean = true,
    val tmdbModuleProductions: Boolean = true,
    val tmdbModuleNetworks: Boolean = true,
    val tmdbModuleEpisodes: Boolean = true,
    val tmdbModuleEpisodeRatings: Boolean = true,
    val tmdbModuleSeasonPosters: Boolean = true,
    val tmdbModuleMoreLikeThis: Boolean = true,
    val tmdbModuleCollections: Boolean = true,

    // === Integrations: MDBList & OMDb ===
    val mdbListEnabled: Boolean = false,
    val mdbListUseOnHero: Boolean = false,
    val mdbListApiKey: String = "",
    val omdbApiKey: String = "",

    // === Downloads ===
    val smartDownloadsAutoNext: Boolean = false,
    val smartDownloadsAutoDelete: Boolean = false,
    val downloadPreferredResolution: DownloadResolutionOption = DownloadResolutionOption.AUTO,
    val downloadsBackgroundMode: Boolean = true,

    // === Ratings ===
    val showOverallRatings: Boolean = true,
    val showEpisodeRatings: Boolean = true,
    val showRatingMap: Boolean = true,

    // === Tracking ===
    val inAppRatingEnabled: Boolean = false,
    val rewatchTrackMode: RewatchTrackMode = RewatchTrackMode.OFF,
    val animeIdPreference: AnimeIdPreference = AnimeIdPreference.IMDB,
    val trackingLibrarySource: TrackingSourceOption = TrackingSourceOption.LOCAL,
    val trackingProgressSource: TrackingSourceOption = TrackingSourceOption.LOCAL,
    val trackingRecommendationsSource: TrackingSourceOption = TrackingSourceOption.LOCAL,
    val trackingCwWindowDays: Int = 90,
    val trackingShowComments: Boolean = false,

    // === Collections (Content & Discovery) ===
    val collections: List<MythosCollectionSpec> = emptyList(),

    // === Notifications ===
    val episodeReleaseAlertsEnabled: Boolean = false,

    // === Advanced ===
    val rememberLastProfile: Boolean = true,
    val backupIncludeSensitive: Boolean = false,

    // === About ===
    val updateChannel: UpdateChannelOption = UpdateChannelOption.STABLE,
) {
    /**
     * Global catalog card shape mode:
     * - [GlobalPosterShapeMode.AUTO] (default): honors each addon catalog's declared `posterShape`
     *   (`poster` / `square` / `landscape`) while preserving legacy `posterLandscapeEnabled` / `landscapeGrid`
     *   backups that explicitly opted into Landscape.
     * - Explicit [POSTER] / [SQUARE] / [WIDE]: overrides every card across all screens.
     */
    fun effectiveGlobalPosterShape(legacyLandscapeGrid: Boolean = false): GlobalPosterShapeMode = when {
        globalPosterShapeMode != GlobalPosterShapeMode.AUTO -> globalPosterShapeMode
        posterShapeMode == CollectionTileShape.SQUARE -> GlobalPosterShapeMode.SQUARE
        posterShapeMode == CollectionTileShape.WIDE -> GlobalPosterShapeMode.WIDE
        posterLandscapeEnabled || legacyLandscapeGrid -> GlobalPosterShapeMode.WIDE
        else -> GlobalPosterShapeMode.AUTO
    }

    /**
     * Resolves a single card's rendered shape from [effectiveGlobalPosterShape] and the
     * addon/item's declared [PosterShape].
     */
    fun resolveCardShape(
        declaredShape: PosterShape,
        legacyLandscapeGrid: Boolean = false,
    ): CollectionTileShape = when (effectiveGlobalPosterShape(legacyLandscapeGrid)) {
        GlobalPosterShapeMode.POSTER -> CollectionTileShape.POSTER
        GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
        GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
        GlobalPosterShapeMode.AUTO -> when (declaredShape) {
            PosterShape.LANDSCAPE -> CollectionTileShape.WIDE
            PosterShape.SQUARE -> CollectionTileShape.SQUARE
            PosterShape.POSTER -> CollectionTileShape.POSTER
        }
    }

    /**
     * Legacy concrete tile shape helper kept for previews/callers that require a non-Auto enum.
     */
    fun effectivePosterShape(legacyLandscapeGrid: Boolean = false): CollectionTileShape = when (
        effectiveGlobalPosterShape(legacyLandscapeGrid)
    ) {
        GlobalPosterShapeMode.SQUARE -> CollectionTileShape.SQUARE
        GlobalPosterShapeMode.WIDE -> CollectionTileShape.WIDE
        GlobalPosterShapeMode.POSTER, GlobalPosterShapeMode.AUTO -> CollectionTileShape.POSTER
    }
}

/**
 * Full portable JSON backup payload mirroring NuvioMobile-Enhanced SettingsConfigTransfer.
 */
@Serializable
data class MythosSettingsBackup(
    val schemaVersion: Int = 1,
    val exportedFromVersion: String = "",
    val includesSensitiveKeys: Boolean = false,
    val accentThemeId: String = "vermilion",
    val backgroundMode: String = "AMOLED",
    val glassIntensity: String = "BALANCED",
    val heroStyle: String = "FULL_BLEED",
    val heroAutoAdvance: Boolean = true,
    val dynamicBackground: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val landscapeGrid: Boolean = false,
    val appBackgroundUrl: String = "",
    val navBarPosition: String = "BOTTOM",
    val showLiveTvInDock: Boolean = false,
    val cwShowTitle: Boolean = true,
    val cwShowBadge: Boolean = true,
    val searchGroupingMode: String = "UNIFIED",
    val discoverDefaultLayout: String = "ROWS",
    val recentSearchesEnabled: Boolean = true,
    val iconActionRow: Boolean = true,
    val showDownloadButton: Boolean = true,
    val smartSortingEnabled: Boolean = true,
    val showStreamSearchBar: Boolean = true,
    val hideLowQualityStreams: Boolean = true,
    val maxResolutionCap: String = "AUTO",
    val saveDataOnCellular: Boolean = true,
    val defaultStreamSortMode: String = "PROVIDER_ORDER",
    val smartAutoPlay: Boolean = false,
    val fallbackToNextSource: Boolean = true,
    val preferredAudioLanguage: String = "en",
    val secondaryAudioLanguage: String = "",
    val wifiOnlyDownloads: Boolean = true,
    val smartDownloads: Boolean = false,
    val downloadSubfolder: String = "MYTHOS",
    val dohProvider: String = "SYSTEM",
    val allowUnverifiedImageTls: Boolean = true,
    val epgAutoDetect: Boolean = true,
    val customEpgUrl: String = "",
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultResizeMode: Int = 0,
    val catalogConfig: CatalogOrganizationConfig = CatalogOrganizationConfig(),
    val player: PlayerControlConfig = PlayerControlConfig(),
    val subtitles: SubtitleStyleConfig = SubtitleStyleConfig(),
    val extended: NuvioExtendedSettings = NuvioExtendedSettings(),
    // Sensitive credentials — omitted when includesSensitiveKeys == false
    val tmdbApiKey: String = "",
    val traktClientId: String = "",
    val anilistToken: String = "",
    val wetrakrKey: String = "",
    val publicMetaDbKey: String = "",
    val webDavUrl: String = "",
    val webDavUsername: String = "",
    val webDavPassword: String = "",
    val jellyfinUrl: String = "",
    val jellyfinUserId: String = "",
    val jellyfinAccessToken: String = "",
)

object NuvioExtendedSettingsCodec {
    /** Pretty JSON used for clipboard copy and exported backup files. */
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }

    /** Compact JSON used for fast DataStore persistence. */
    private val storageJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Volatile private var cached: Pair<String, NuvioExtendedSettings>? = null

    fun encodeOrNull(settings: NuvioExtendedSettings): String? =
        runCatching { storageJson.encodeToString(NuvioExtendedSettings.serializer(), settings) }
            .onSuccess { encoded ->
                cached = encoded to settings
            }
            .getOrNull()

    fun encode(settings: NuvioExtendedSettings): String = encodeOrNull(settings).orEmpty()

    fun decode(raw: String?): NuvioExtendedSettings {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return NuvioExtendedSettings()
        val snap = cached
        if (snap != null && snap.first == clean) return snap.second
        return runCatching { storageJson.decodeFromString(NuvioExtendedSettings.serializer(), clean) }
            .onSuccess { decoded ->
                cached = clean to decoded
            }
            .getOrDefault(NuvioExtendedSettings())
    }
}
