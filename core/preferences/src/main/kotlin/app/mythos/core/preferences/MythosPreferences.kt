package app.mythos.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.GlassUiIntensity
import app.mythos.core.model.HeroStyle
import app.mythos.core.model.NightModeLevel
import app.mythos.core.model.PlayerControlConfig
import app.mythos.core.model.SubtitleStyleConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.mythosDataStore: DataStore<Preferences> by preferencesDataStore(name = "mythos_prefs")

data class MythosAppPreferences(
    val accentTheme: AccentTheme = AccentTheme.CRIMSON,
    val glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    val heroStyle: HeroStyle = HeroStyle.FULL_BLEED,
    val dynamicBackground: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val heroTrailerAutoplay: Boolean = false,
    val heroTrailerSound: Boolean = false,
    val heroTrailerDelaySec: Int = 2,
    val cwShowTitle: Boolean = true,
    val cwShowBadge: Boolean = true,
    val smartSortingEnabled: Boolean = true,
    val streamSearchBarVisible: Boolean = true,
    val showLiveTvTabWhenConfigured: Boolean = true,
    val activeProfileId: String = "default",
    val tmdbApiKey: String = "",
    val player: PlayerControlConfig = PlayerControlConfig(),
    val subtitles: SubtitleStyleConfig = SubtitleStyleConfig(),
)

@Singleton
class MythosPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ACCENT = stringPreferencesKey("accent_theme")
        val GLASS = stringPreferencesKey("glass_intensity")
        val HERO_STYLE = stringPreferencesKey("hero_style")
        val DYNAMIC_BG = booleanPreferencesKey("dynamic_bg")
        val ACCENT_UNDERLINE = booleanPreferencesKey("catalog_accent_underline")
        val TRAILER_AUTOPLAY = booleanPreferencesKey("hero_trailer_autoplay")
        val TRAILER_SOUND = booleanPreferencesKey("hero_trailer_sound")
        val TRAILER_DELAY = intPreferencesKey("hero_trailer_delay_sec")
        val CW_SHOW_TITLE = booleanPreferencesKey("cw_show_title")
        val CW_SHOW_BADGE = booleanPreferencesKey("cw_show_badge")
        val SMART_SORT = booleanPreferencesKey("smart_sorting_enabled")
        val LIVE_TV_NAV = booleanPreferencesKey("live_tv_nav")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile_id")
        val TMDB_KEY = stringPreferencesKey("tmdb_api_key")

        // Player & Audio
        val GLASS_CONTROLS = booleanPreferencesKey("player_glass_controls")
        val SWIPE_SEEK = booleanPreferencesKey("player_swipe_to_seek")
        val AUTO_PIP = booleanPreferencesKey("player_auto_pip")
        val WATCHED_THRESHOLD = intPreferencesKey("watched_threshold_pct")
        val PRIVATE_VIEWING = booleanPreferencesKey("private_viewing")
        val NIGHT_MODE = stringPreferencesKey("night_mode_level")

        // Subtitles
        val SUB_FONT_SP = floatPreferencesKey("sub_font_sp")
        val SUB_BG_ALPHA = floatPreferencesKey("sub_bg_alpha")
        val SUB_PER_LINE = booleanPreferencesKey("sub_per_line")
        val SUB_SHADOW = floatPreferencesKey("sub_shadow")
        val SUB_OUTLINE_BLUR = floatPreferencesKey("sub_outline_blur")
    }

    val preferences: Flow<MythosAppPreferences> = context.mythosDataStore.data.map { p ->
        MythosAppPreferences(
            accentTheme = AccentTheme.entries.firstOrNull { it.id == p[Keys.ACCENT] } ?: AccentTheme.CRIMSON,
            glassIntensity = GlassUiIntensity.entries.firstOrNull { it.name == p[Keys.GLASS] }
                ?: GlassUiIntensity.BALANCED,
            heroStyle = HeroStyle.entries.firstOrNull { it.name == p[Keys.HERO_STYLE] } ?: HeroStyle.FULL_BLEED,
            dynamicBackground = p[Keys.DYNAMIC_BG] ?: true,
            catalogAccentUnderline = p[Keys.ACCENT_UNDERLINE] ?: false,
            heroTrailerAutoplay = p[Keys.TRAILER_AUTOPLAY] ?: false,
            heroTrailerSound = p[Keys.TRAILER_SOUND] ?: false,
            heroTrailerDelaySec = p[Keys.TRAILER_DELAY] ?: 2,
            cwShowTitle = p[Keys.CW_SHOW_TITLE] ?: true,
            cwShowBadge = p[Keys.CW_SHOW_BADGE] ?: true,
            smartSortingEnabled = p[Keys.SMART_SORT] ?: true,
            showLiveTvTabWhenConfigured = p[Keys.LIVE_TV_NAV] ?: true,
            activeProfileId = p[Keys.ACTIVE_PROFILE] ?: "default",
            tmdbApiKey = p[Keys.TMDB_KEY] ?: "",
            player = PlayerControlConfig(
                glassButtons = p[Keys.GLASS_CONTROLS] ?: true,
                swipeToSeek = p[Keys.SWIPE_SEEK] ?: true,
                autoPipOnMinimize = p[Keys.AUTO_PIP] ?: true,
                watchedThresholdPercent = (p[Keys.WATCHED_THRESHOLD] ?: 90).coerceIn(80, 99),
                privateViewing = p[Keys.PRIVATE_VIEWING] ?: false,
                nightMode = NightModeLevel.entries.firstOrNull { it.name == p[Keys.NIGHT_MODE] }
                    ?: NightModeLevel.OFF,
            ),
            subtitles = SubtitleStyleConfig(
                fontSizeSp = p[Keys.SUB_FONT_SP] ?: 20f,
                backgroundOpacity = p[Keys.SUB_BG_ALPHA] ?: 0.45f,
                backgroundPerLine = p[Keys.SUB_PER_LINE] ?: true,
                shadowStrength = p[Keys.SUB_SHADOW] ?: 0.65f,
                outlineBlurRadius = p[Keys.SUB_OUTLINE_BLUR] ?: 2.0f,
            ),
        )
    }

    suspend fun setAccentTheme(theme: AccentTheme) {
        context.mythosDataStore.edit { it[Keys.ACCENT] = theme.id }
    }

    suspend fun setGlassIntensity(intensity: GlassUiIntensity) {
        context.mythosDataStore.edit { it[Keys.GLASS] = intensity.name }
    }

    suspend fun setDynamicBackground(enabled: Boolean) {
        context.mythosDataStore.edit { it[Keys.DYNAMIC_BG] = enabled }
    }

    suspend fun setWatchedThreshold(percent: Int) {
        context.mythosDataStore.edit { it[Keys.WATCHED_THRESHOLD] = percent.coerceIn(80, 99) }
    }

    suspend fun setPrivateViewing(enabled: Boolean) {
        context.mythosDataStore.edit { it[Keys.PRIVATE_VIEWING] = enabled }
    }

    suspend fun setNightMode(level: NightModeLevel) {
        context.mythosDataStore.edit { it[Keys.NIGHT_MODE] = level.name }
    }

    suspend fun setTmdbApiKey(key: String) {
        context.mythosDataStore.edit { it[Keys.TMDB_KEY] = key.trim() }
    }

    suspend fun setActiveProfile(profileId: String) {
        context.mythosDataStore.edit { it[Keys.ACTIVE_PROFILE] = profileId }
    }

    suspend fun updateSubtitleStyle(config: SubtitleStyleConfig) {
        context.mythosDataStore.edit {
            it[Keys.SUB_FONT_SP] = config.fontSizeSp
            it[Keys.SUB_BG_ALPHA] = config.backgroundOpacity
            it[Keys.SUB_PER_LINE] = config.backgroundPerLine
            it[Keys.SUB_SHADOW] = config.shadowStrength
            it[Keys.SUB_OUTLINE_BLUR] = config.outlineBlurRadius
        }
    }
}
