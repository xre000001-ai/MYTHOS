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
    val smartSortingEnabled: Boolean = true,
    val activeProfileId: String = "default",
    val tmdbApiKey: String = "",
    val traktClientId: String = "",
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultResizeMode: Int = 0, // 0=Fit, 1=Zoom/Crop, 2=Fill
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
        val SMART_SORT = booleanPreferencesKey("smart_sorting_enabled")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile_id")
        val TMDB_KEY = stringPreferencesKey("tmdb_api_key")
        val TRAKT_CLIENT_ID = stringPreferencesKey("trakt_client_id")

        // Player & Audio
        val GLASS_CONTROLS = booleanPreferencesKey("player_glass_controls")
        val SHOW_SKIP_BUTTONS = booleanPreferencesKey("player_show_skip_buttons")
        val SWIPE_SEEK = booleanPreferencesKey("player_swipe_to_seek")
        val AUTO_PIP = booleanPreferencesKey("player_auto_pip")
        val SKIP_INTRO_SEC = intPreferencesKey("player_skip_intro_sec")
        val WATCHED_THRESHOLD = intPreferencesKey("watched_threshold_pct")
        val PRIVATE_VIEWING = booleanPreferencesKey("private_viewing")
        val NIGHT_MODE = stringPreferencesKey("night_mode_level")
        val VOLUME_BOOST = intPreferencesKey("player_volume_boost")
        val DEFAULT_SPEED = floatPreferencesKey("player_default_speed")
        val DEFAULT_RESIZE = intPreferencesKey("player_default_resize")

        // Subtitles
        val SUB_FONT_SP = floatPreferencesKey("sub_font_sp")
        val SUB_BG_ALPHA = floatPreferencesKey("sub_bg_alpha")
        val SUB_PER_LINE = booleanPreferencesKey("sub_per_line")
        val SUB_SHADOW = floatPreferencesKey("sub_shadow")
        val SUB_OUTLINE_BLUR = floatPreferencesKey("sub_outline_blur")
        val SUB_BOTTOM_FRAC = floatPreferencesKey("sub_bottom_frac")
    }

    val preferences: Flow<MythosAppPreferences> = context.mythosDataStore.data.map { p ->
        MythosAppPreferences(
            accentTheme = AccentTheme.entries.firstOrNull { it.id == p[Keys.ACCENT] } ?: AccentTheme.CRIMSON,
            glassIntensity = GlassUiIntensity.entries.firstOrNull { it.name == p[Keys.GLASS] } ?: GlassUiIntensity.BALANCED,
            heroStyle = HeroStyle.entries.firstOrNull { it.name == p[Keys.HERO_STYLE] } ?: HeroStyle.FULL_BLEED,
            dynamicBackground = p[Keys.DYNAMIC_BG] ?: true,
            catalogAccentUnderline = p[Keys.ACCENT_UNDERLINE] ?: false,
            smartSortingEnabled = p[Keys.SMART_SORT] ?: true,
            activeProfileId = p[Keys.ACTIVE_PROFILE] ?: "default",
            tmdbApiKey = p[Keys.TMDB_KEY] ?: "",
            traktClientId = p[Keys.TRAKT_CLIENT_ID] ?: "",
            defaultPlaybackSpeed = (p[Keys.DEFAULT_SPEED] ?: 1.0f).coerceIn(0.25f, 3.0f),
            defaultResizeMode = (p[Keys.DEFAULT_RESIZE] ?: 0).coerceIn(0, 2),
            player = PlayerControlConfig(
                glassButtons = p[Keys.GLASS_CONTROLS] ?: true,
                showSkipButtons = p[Keys.SHOW_SKIP_BUTTONS] ?: true,
                swipeToSeek = p[Keys.SWIPE_SEEK] ?: true,
                skipIntroOffsetSec = (p[Keys.SKIP_INTRO_SEC] ?: 85).coerceIn(10, 300),
                autoPipOnMinimize = p[Keys.AUTO_PIP] ?: true,
                watchedThresholdPercent = (p[Keys.WATCHED_THRESHOLD] ?: 90).coerceIn(80, 99),
                privateViewing = p[Keys.PRIVATE_VIEWING] ?: false,
                nightMode = NightModeLevel.entries.firstOrNull { it.name == p[Keys.NIGHT_MODE] } ?: NightModeLevel.OFF,
                volumeBoostPercent = (p[Keys.VOLUME_BOOST] ?: 100).coerceIn(100, 200),
            ),
            subtitles = SubtitleStyleConfig(
                fontSizeSp = (p[Keys.SUB_FONT_SP] ?: 20f).coerceIn(12f, 38f),
                backgroundOpacity = (p[Keys.SUB_BG_ALPHA] ?: 0.45f).coerceIn(0f, 1f),
                backgroundPerLine = p[Keys.SUB_PER_LINE] ?: true,
                shadowStrength = (p[Keys.SUB_SHADOW] ?: 0.65f).coerceIn(0f, 1f),
                outlineBlurRadius = (p[Keys.SUB_OUTLINE_BLUR] ?: 2.0f).coerceIn(0f, 8f),
                bottomPaddingFraction = (p[Keys.SUB_BOTTOM_FRAC] ?: 0.08f).coerceIn(0.02f, 0.30f),
            ),
        )
    }

    suspend fun setAccentTheme(theme: AccentTheme) { context.mythosDataStore.edit { it[Keys.ACCENT] = theme.id } }
    suspend fun setGlassIntensity(intensity: GlassUiIntensity) { context.mythosDataStore.edit { it[Keys.GLASS] = intensity.name } }
    suspend fun setDynamicBackground(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.DYNAMIC_BG] = enabled } }
    suspend fun setCatalogAccentUnderline(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.ACCENT_UNDERLINE] = enabled } }
    suspend fun setSmartSorting(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SMART_SORT] = enabled } }
    suspend fun setSwipeToSeek(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SWIPE_SEEK] = enabled } }
    suspend fun setAutoPip(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.AUTO_PIP] = enabled } }
    suspend fun setShowSkipButtons(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.SHOW_SKIP_BUTTONS] = enabled } }
    suspend fun setGlassControls(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.GLASS_CONTROLS] = enabled } }
    suspend fun setSkipIntroOffset(sec: Int) { context.mythosDataStore.edit { it[Keys.SKIP_INTRO_SEC] = sec.coerceIn(10, 300) } }
    suspend fun setWatchedThreshold(percent: Int) { context.mythosDataStore.edit { it[Keys.WATCHED_THRESHOLD] = percent.coerceIn(80, 99) } }
    suspend fun setPrivateViewing(enabled: Boolean) { context.mythosDataStore.edit { it[Keys.PRIVATE_VIEWING] = enabled } }
    suspend fun setNightMode(level: NightModeLevel) { context.mythosDataStore.edit { it[Keys.NIGHT_MODE] = level.name } }
    suspend fun setVolumeBoost(percent: Int) { context.mythosDataStore.edit { it[Keys.VOLUME_BOOST] = percent.coerceIn(100, 200) } }
    suspend fun setDefaultSpeed(speed: Float) { context.mythosDataStore.edit { it[Keys.DEFAULT_SPEED] = speed.coerceIn(0.25f, 3.0f) } }
    suspend fun setDefaultResizeMode(mode: Int) { context.mythosDataStore.edit { it[Keys.DEFAULT_RESIZE] = mode.coerceIn(0, 2) } }
    suspend fun setTmdbApiKey(key: String) { context.mythosDataStore.edit { it[Keys.TMDB_KEY] = key.trim() } }
    suspend fun setTraktClientId(id: String) { context.mythosDataStore.edit { it[Keys.TRAKT_CLIENT_ID] = id.trim() } }
    suspend fun setActiveProfile(profileId: String) { context.mythosDataStore.edit { it[Keys.ACTIVE_PROFILE] = profileId } }

    suspend fun updateSubtitleStyle(config: SubtitleStyleConfig) {
        context.mythosDataStore.edit {
            it[Keys.SUB_FONT_SP] = config.fontSizeSp.coerceIn(12f, 38f)
            it[Keys.SUB_BG_ALPHA] = config.backgroundOpacity.coerceIn(0f, 1f)
            it[Keys.SUB_PER_LINE] = config.backgroundPerLine
            it[Keys.SUB_SHADOW] = config.shadowStrength.coerceIn(0f, 1f)
            it[Keys.SUB_OUTLINE_BLUR] = config.outlineBlurRadius.coerceIn(0f, 8f)
            it[Keys.SUB_BOTTOM_FRAC] = config.bottomPaddingFraction.coerceIn(0.02f, 0.30f)
        }
    }
}
