package app.mythos.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.BuildConfig
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.designsystem.theme.MythosStrings
import app.mythos.core.model.AccentTheme

internal val NuvioCardShape = RoundedCornerShape(22.dp)
internal val NuvioCompactShape = RoundedCornerShape(14.dp)

/**
 * Exact NuvioMobile-Enhanced root groups (You, Look, Watch, Services, System).
 */
internal enum class SettingsGroup(val label: String, val icon: ImageVector) {
    YOU("You", Icons.Rounded.Person),
    LOOK("Look", Icons.Rounded.Palette),
    WATCH("Watch", Icons.Rounded.PlayArrow),
    SERVICES("Services", Icons.Rounded.Link),
    SYSTEM("System", Icons.Rounded.Settings);

    fun localizedLabel(s: MythosStrings): String = when (this) {
        YOU -> s.groupYou
        LOOK -> s.groupLook
        WATCH -> s.groupWatch
        SERVICES -> s.groupServices
        SYSTEM -> s.groupSystem
    }
}

/**
 * Exact NuvioMobile-Enhanced Settings page hierarchy mapped 1:1 onto MYTHOS preferences.
 */
internal enum class SettingsCategory(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val group: SettingsGroup,
    val searchKeywords: String,
    val parent: SettingsCategory? = null,
    val rootOrder: Int = 99,
) {
    // === YOU ===
    ACCOUNT(
        title = "Account & Insights",
        description = "Watch stats, library summary and active profile.",
        icon = Icons.Rounded.Person,
        group = SettingsGroup.YOU,
        searchKeywords = "account profile insights watched time library rating switch",
        rootOrder = 1,
    ),

    // === LOOK ===
    APPEARANCE(
        title = "Appearance",
        description = "Theme, background surface, wallpaper and glass.",
        icon = Icons.Rounded.Palette,
        group = SettingsGroup.LOOK,
        searchKeywords = "accent theme color swatch background surface amoled obsidian dark glass ui mode wallpaper image url",
        rootOrder = 2,
    ),
    LAYOUT(
        title = "Layout",
        description = "Home, streams, detail page, and navigation bar.",
        icon = Icons.Rounded.Dashboard,
        group = SettingsGroup.LOOK,
        searchKeywords = "layout home continue watching streams detail page navigation bar dock hero poster card grid landscape",
        rootOrder = 3,
    ),
    LAYOUT_HOME(
        title = "Home Layout",
        description = "Hero style, backdrops, rail limit and 16:9 grid.",
        icon = Icons.Rounded.Home,
        group = SettingsGroup.LOOK,
        searchKeywords = "hero style full bleed card auto advance dynamic background tint accent underline landscape catalog grid 16:9 widescreen backdrops max items per rail",
        parent = LAYOUT,
    ),
    LAYOUT_CW(
        title = "Continue Watching",
        description = "Style, thumbnails, sorting and launch prompt.",
        icon = Icons.Rounded.ViewStream,
        group = SettingsGroup.LOOK,
        searchKeywords = "continue watching card style wide poster title badge episode thumbnails blur unwatched unaired premieres click action sort order resume prompt",
        parent = LAYOUT,
    ),
    LAYOUT_POSTER(
        title = "Poster Card Style",
        description = "Corner radius, depth effect and custom poster source.",
        icon = Icons.Rounded.Style,
        group = SettingsGroup.LOOK,
        searchKeywords = "poster card style corner radius depth effect edge sheen coverage custom poster source rpdb home library search details",
        parent = LAYOUT,
    ),
    LAYOUT_DETAILS(
        title = "Detail Page",
        description = "Action row layout and download button on details.",
        icon = Icons.Rounded.Tune,
        group = SettingsGroup.LOOK,
        searchKeywords = "detail page icon action row download button meta screen",
        parent = LAYOUT,
    ),
    LAYOUT_NAV(
        title = "Navigation Bar",
        description = "Bar placement on phones and Live TV tab visibility.",
        icon = Icons.Rounded.ViewCarousel,
        group = SettingsGroup.LOOK,
        searchKeywords = "navigation bar position bottom top phone dock live tv tab",
        parent = LAYOUT,
    ),

    // === WATCH ===
    CONTENT_DISCOVERY(
        title = "Content & Discovery",
        description = "Manage search, addons, Live TV and home catalogs.",
        icon = Icons.Rounded.Explore,
        group = SettingsGroup.WATCH,
        searchKeywords = "content discovery search recent history addons live tv catalogs collections lists",
        rootOrder = 4,
    ),
    SEARCH(
        title = "Search & Discover",
        description = "Grouping mode, default discover view and history.",
        icon = Icons.Rounded.Search,
        group = SettingsGroup.WATCH,
        searchKeywords = "search discover unified per addon grouping recent history clear browse rows catalog grid top result",
        parent = CONTENT_DISCOVERY,
    ),
    CATALOGS(
        title = "Catalogs",
        description = "Reorder, hide, rename and add custom TMDB lists.",
        icon = Icons.Rounded.ViewCarousel,
        group = SettingsGroup.WATCH,
        searchKeywords = "catalog organize reorder move top bottom up down hide all show all rename rail row home discover curated tmdb custom list genre collection",
        parent = CONTENT_DISCOVERY,
    ),
    COLLECTIONS(
        title = "Collections",
        description = "Create custom Home collections, folders, covers and TMDB sources.",
        icon = Icons.Rounded.CollectionsBookmark,
        group = SettingsGroup.WATCH,
        searchKeywords = "collections folders pin above catalogs tile shape poster square wide rows tabs show all tab emoji cover gif url tmdb source public list production network person director export import json",
        parent = CONTENT_DISCOVERY,
    ),
    PLAYBACK(
        title = "Playback",
        description = "Player, subtitles, audio, skip and auto-play.",
        icon = Icons.Rounded.PlayCircle,
        group = SettingsGroup.WATCH,
        searchKeywords = "playback player stream up next skip interface audio subtitles buffer network",
        rootOrder = 5,
    ),
    PLAYBACK_PLAYER(
        title = "Player",
        description = "Decoder engine, seek precision, speed and external app.",
        icon = Icons.Rounded.PlayCircle,
        group = SettingsGroup.WATCH,
        searchKeywords = "decoder engine ffmpeg hardware software seek precision default speed aspect resize landscape lock auto pip watched threshold private viewing external player",
        parent = PLAYBACK,
    ),
    STREAMS(
        title = "Streams & Badges",
        description = "Custom badge rules, sorting, resolution cap and auto-play.",
        icon = Icons.Rounded.AutoAwesome,
        group = SettingsGroup.WATCH,
        searchKeywords = "smart sorting ranking cam ts low quality default sort resolution cap cellular mobile data auto play fallback next source custom stream badges regex keyword rule url",
        parent = PLAYBACK,
    ),
    PLAYBACK_UP_NEXT(
        title = "Up Next",
        description = "Next episode card, auto-play countdown and threshold.",
        icon = Icons.Rounded.SkipNext,
        group = SettingsGroup.WATCH,
        searchKeywords = "next episode up next card auto play countdown trigger mode percentage minutes fallback",
        parent = PLAYBACK,
    ),
    PLAYBACK_SKIP(
        title = "Skip Segments",
        description = "Intro, recap and outro auto-skip and manual jump.",
        icon = Icons.Rounded.FastForward,
        group = SettingsGroup.WATCH,
        searchKeywords = "skip intro recap outro credits theintrodb introdb aniskip manual skip offset jump",
        parent = PLAYBACK,
    ),
    PLAYBACK_INTERFACE(
        title = "Interface",
        description = "Presets, glass controls, toolbar and touch gestures.",
        icon = Icons.Rounded.Tune,
        group = SettingsGroup.WATCH,
        searchKeywords = "nuvio clean frosted glass preset skip buttons speed rail toolbar quality badges buffered range ends at clock title logo notch auto hide alignment double tap hold 2x speed side gestures brightness volume swipe seek",
        parent = PLAYBACK,
    ),
    AUDIO(
        title = "Audio",
        description = "Dialogue lift, volume boost, silence skip and languages.",
        icon = Icons.Rounded.GraphicEq,
        group = SettingsGroup.WATCH,
        searchKeywords = "night mode dialogue lift volume boost loudness preferred audio language secondary skip silence dsp",
        parent = PLAYBACK,
    ),
    SUBTITLES(
        title = "Subtitles",
        description = "Live preview, font, bold, outline, color and behavior.",
        icon = Icons.Rounded.Subtitles,
        group = SettingsGroup.WATCH,
        searchKeywords = "font family sans serif monospace bold color swatch opacity edge shadow outline size background per line bottom offset preferred secondary language sdh forced lift rewind mute preview",
        parent = PLAYBACK,
    ),
    PLAYBACK_VIDEO(
        title = "Video & Anime Shaders",
        description = "Decoder priority, DV7 fallback, passthrough and GLSL anime shaders.",
        icon = Icons.Rounded.VideoSettings,
        group = SettingsGroup.WATCH,
        searchKeywords = "video decoder priority dv7 hevc fallback tunneled playback audio passthrough anime upscale line sharpen glsl shader anime4k cas",
        parent = PLAYBACK,
    ),
    PLAYBACK_BUFFER(
        title = "Buffer and cache",
        description = "Buffer profile, custom buffers, transport and disk cache.",
        icon = Icons.Rounded.Speed,
        group = SettingsGroup.WATCH,
        searchKeywords = "buffer cache profile custom min max start stall back target mb vod disk cache http transport network streaming",
        parent = PLAYBACK,
    ),
    DOWNLOADS(
        title = "Downloads",
        description = "Manage offline folder and Wi-Fi only downloads.",
        icon = Icons.Rounded.Download,
        group = SettingsGroup.WATCH,
        searchKeywords = "wifi only download subfolder folder storage movies offline",
        rootOrder = 6,
    ),

    // === SERVICES ===
    INTEGRATIONS(
        title = "Integrations",
        description = "WebDAV, Jellyfin, TMDB and Live TV network.",
        icon = Icons.Rounded.Hub,
        group = SettingsGroup.SERVICES,
        searchKeywords = "integrations webdav jellyfin emby tmdb live tv dns epg cloud",
        rootOrder = 7,
    ),
    INTEGRATIONS_WEBDAV(
        title = "WebDAV",
        description = "Connect a WebDAV server for Library → Cloud.",
        icon = Icons.Rounded.Cloud,
        group = SettingsGroup.SERVICES,
        searchKeywords = "webdav server url username password cloud",
        parent = INTEGRATIONS,
    ),
    INTEGRATIONS_JELLYFIN(
        title = "Jellyfin / Emby",
        description = "Connect a Jellyfin or Emby server for Library → Cloud.",
        icon = Icons.Rounded.Storage,
        group = SettingsGroup.SERVICES,
        searchKeywords = "jellyfin emby server url user id access token cloud",
        parent = INTEGRATIONS,
    ),
    INTEGRATIONS_TMDB(
        title = "TMDB Enrichment",
        description = "API key, localization and all 12 metadata modules.",
        icon = Icons.Rounded.AutoAwesome,
        group = SettingsGroup.SERVICES,
        searchKeywords = "tmdb api key read access token enrichment metadata backdrop logo cast trailers artwork details credits productions networks episodes ratings season posters collections more like this language",
        parent = INTEGRATIONS,
    ),
    INTEGRATIONS_MDBLIST(
        title = "MDBList Ratings",
        description = "Enable external ratings, hero ratings and API key.",
        icon = Icons.Rounded.Star,
        group = SettingsGroup.SERVICES,
        searchKeywords = "mdblist ratings api key hero external ratings imdb rotten tomatoes",
        parent = INTEGRATIONS,
    ),
    INTEGRATIONS_OMDB(
        title = "OMDb Ratings",
        description = "Personal OMDb API key for ratings enrichment.",
        icon = Icons.Rounded.Star,
        group = SettingsGroup.SERVICES,
        searchKeywords = "omdb ratings api key imdb metacritic",
        parent = INTEGRATIONS,
    ),
    LIVETV_NETWORK(
        title = "Live TV & Network",
        description = "Encrypted DNS (DoH), image TLS and XMLTV EPG.",
        icon = Icons.Rounded.LiveTv,
        group = SettingsGroup.SERVICES,
        searchKeywords = "dns https doh cloudflare quad9 adguard epg xmltv auto detect playlist xtream stalker unverified tls",
        parent = INTEGRATIONS,
    ),
    TRACKING(
        title = "Tracking",
        description = "Trakt, AniList, WeTrakr, PublicMetaDB and privacy.",
        icon = Icons.Rounded.Sync,
        group = SettingsGroup.SERVICES,
        searchKeywords = "tracking trakt client id anilist token wetrakr publicmetadb private viewing history",
        rootOrder = 8,
    ),

    // === SYSTEM ===
    NOTIFICATIONS(
        title = "Notifications",
        description = "Manage episode release alerts and send a test alert.",
        icon = Icons.Rounded.Notifications,
        group = SettingsGroup.SYSTEM,
        searchKeywords = "notifications episode release alerts test notification permission",
        rootOrder = 9,
    ),
    ADVANCED(
        title = "Advanced",
        description = "Startup, DNS, JSON backup, cache and debugging.",
        icon = Icons.Rounded.Build,
        group = SettingsGroup.SYSTEM,
        searchKeywords = "advanced startup remember last profile dns doh backup export import json sensitive cache clear cw metadata debug logs crash log diagnostics reset preferences",
        rootOrder = 10,
    ),
    DEBUG_LOGS(
        title = "Debug Logs",
        description = "Inspect, copy or clear local crash & diagnostic logs.",
        icon = Icons.Rounded.Info,
        group = SettingsGroup.SYSTEM,
        searchKeywords = "debug logs crash report copy clear stack trace",
        parent = ADVANCED,
    ),
    ABOUT(
        title = "About",
        description = "Version, updates, what's new, privacy and licenses.",
        icon = Icons.Rounded.Info,
        group = SettingsGroup.SYSTEM,
        searchKeywords = "about version update channel check updates changelog what's new privacy policy licenses attribution media3 nuvio mpv libmpv ffmpeg mit gpl",
        rootOrder = 11,
    );

    fun localizedTitle(s: MythosStrings): String = when (this) {
        ACCOUNT -> s.catAccount
        APPEARANCE -> s.catAppearance
        LAYOUT -> s.catLayout
        CONTENT_DISCOVERY -> s.catContentDiscovery
        PLAYBACK -> s.catPlayback
        DOWNLOADS -> s.catDownloads
        INTEGRATIONS -> s.catIntegrations
        TRACKING -> s.catTracking
        NOTIFICATIONS -> s.catNotifications
        ADVANCED -> s.catAdvanced
        ABOUT -> s.catAbout
        COLLECTIONS -> s.catCollections
        CATALOGS -> s.catCatalogs
        SEARCH -> s.catSearch
        else -> title
    }
}

@Composable
internal fun NuvioSettingsCard(
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Cohesive 2026 Linear/Nuvio dark-glass elevation: deep translucent fill + razor-thin specular rim.
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF0E1016).copy(alpha = 0.88f).let { base ->
            // Gently blend caller surfaceColor while preserving deep contrast on OLED dark themes.
            Color(
                red = (base.red * 0.55f + surfaceColor.red * 0.45f).coerceIn(0f, 1f),
                green = (base.green * 0.55f + surfaceColor.green * 0.45f).coerceIn(0f, 1f),
                blue = (base.blue * 0.55f + surfaceColor.blue * 0.45f).coerceIn(0f, 1f),
                alpha = 0.94f,
            )
        },
        shape = NuvioCardShape,
        border = BorderStroke(
            0.6.dp,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.13f),
                    Color.White.copy(alpha = 0.045f),
                    Color.White.copy(alpha = 0.025f),
                ),
            ),
        ),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun NuvioValuePill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.5.sp,
            letterSpacing = 0.2.sp,
        ),
        color = accent,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.12f))
            .border(0.6.dp, accent.copy(alpha = 0.30f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/**
 * Modern recessed capsule segmented control used throughout Settings & Badge Studio.
 */
@Composable
internal fun <T> NuvioSegmentedTrack(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    accent: Color,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
    val onAccent = if (lum > 0.62f) Color(0xFF0A0B0E) else Color.White
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { opt ->
            val isSel = opt == selected
            val segBg by animateColorAsState(
                targetValue = if (isSel) accent else Color.Transparent,
                animationSpec = tween(150),
                label = "settingsSegBg",
            )
            val segFg by animateColorAsState(
                targetValue = if (isSel) onAccent else MythosColors.TextSecondary,
                animationSpec = tween(150),
                label = "settingsSegFg",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(segBg)
                    .clickable { onSelect(opt) }
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelOf(opt),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = segFg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun NuvioGroupDivider(isTablet: Boolean) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (isTablet) 76.dp else 70.dp, end = if (isTablet) 20.dp else 16.dp),
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.07f),
    )
}

@Composable
internal fun NuvioPlainDivider(isTablet: Boolean) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = if (isTablet) 20.dp else 16.dp),
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.07f),
    )
}

@Composable
internal fun NuvioSettingsSection(
    title: String,
    isTablet: Boolean,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTablet) 8.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    fontSize = 11.sp,
                ),
                color = MythosColors.TextMuted.copy(alpha = 0.9f),
            )
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                    ),
                    color = MythosColors.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(if (isTablet) 10.dp else 8.dp))
        content()
    }
}

@Composable
internal fun NuvioPageHeader(
    title: String,
    subtitle: String,
    surfaceColor: Color,
    isTablet: Boolean,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onBack),
            color = surfaceColor,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                0.75.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.05f)),
                ),
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        fontSize = 10.sp,
                    ),
                    color = LocalMythosTokens.current.accent.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                style = if (isTablet) MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
                else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 24.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun NuvioProfileCard(
    profileName: String,
    profileColor: Color,
    subtitle: String,
    accent: Color,
    isTablet: Boolean,
    onClick: () -> Unit,
) {
    val avatarSize = if (isTablet) 76.dp else 64.dp
    Surface(
        modifier = Modifier.fillMaxWidth().clip(NuvioCardShape).clickable(onClick = onClick),
        color = LocalMythosTokens.current.surfaceColor,
        shape = NuvioCardShape,
        border = BorderStroke(
            0.75.dp,
            Brush.linearGradient(
                listOf(accent.copy(alpha = 0.35f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.04f)),
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.12f), Color.Transparent),
                    ),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 22.dp else 18.dp, vertical = if (isTablet) 20.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .border(2.dp, Brush.linearGradient(listOf(accent, profileColor.copy(alpha = 0.65f))), CircleShape)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(profileColor, profileColor.copy(alpha = 0.60f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = profileName.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
                Spacer(Modifier.width(if (isTablet) 18.dp else 14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = profileName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                letterSpacing = 0.8.sp,
                            ),
                            color = accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = 0.14f))
                                .border(0.5.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MythosColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    modifier = Modifier.size(30.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    shape = CircleShape,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun NuvioNavigationRow(
    title: String,
    description: String?,
    icon: ImageVector,
    accent: Color,
    isTablet: Boolean,
    enabled: Boolean = true,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val iconSize = if (isTablet) 34.dp else 30.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = if (isTablet) 18.dp else 14.dp,
                vertical = if (isTablet) 11.dp else 9.5.dp,
            )
            .alpha(if (enabled) 1f else 0.48f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(iconSize),
            color = accent.copy(alpha = 0.11f),
            shape = RoundedCornerShape(11.dp),
            border = BorderStroke(0.6.dp, accent.copy(alpha = 0.20f)),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(if (isTablet) 17.dp else 15.dp),
                )
            }
        }
        Spacer(Modifier.width(if (isTablet) 13.dp else 11.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                    color = MythosColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                color = accent,
                maxLines = 1,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.12f))
                    .border(0.5.dp, accent.copy(alpha = 0.32f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MythosColors.TextMuted.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun NuvioSwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    accent: Color,
    isTablet: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(
                horizontal = if (isTablet) 20.dp else 16.dp,
                vertical = if (isTablet) 14.dp else 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
            )
            if (!description.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MythosColors.TextMuted,
                )
            }
        }
        val accentLum = accent.red * 0.299f + accent.green * 0.587f + accent.blue * 0.114f
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (accentLum > 0.72f) Color(0xFF141414) else Color.White,
                checkedTrackColor = accent,
                checkedBorderColor = accent,
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = MythosColors.Mist,
                uncheckedBorderColor = MythosColors.HairlineSubtle,
            ),
        )
    }
}

@Composable
internal fun NuvioSidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val bg = if (selected) accent.copy(alpha = 0.11f) else Color.Transparent
    val chip = if (selected) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f)
    val fg = if (selected) Color.White else MythosColors.TextMuted
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                0.75.dp,
                if (selected) accent.copy(alpha = 0.28f) else Color.Transparent,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (selected) accent else Color.Transparent),
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            modifier = Modifier.size(32.dp),
            color = chip,
            shape = RoundedCornerShape(9.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else fg,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
internal fun AppearanceThemeSelector(
    selectedTheme: AccentTheme,
    isTablet: Boolean,
    onThemeSelected: (AccentTheme) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(if (expanded) 90f else 0f, label = "themeChevron")
    val brush = Brush.linearGradient(listOf(Color(selectedTheme.primaryHex), Color(selectedTheme.secondaryHex)))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = if (isTablet) 16.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (isTablet) 36.dp else 32.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = selectedTheme.label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MythosColors.TextMuted,
                modifier = Modifier.rotate(chevronRotation),
            )
        }
        if (expanded) {
            HorizontalDivider(thickness = 0.5.dp, color = MythosColors.HairlineSubtle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTablet) 20.dp else 16.dp, vertical = if (isTablet) 18.dp else 14.dp),
            ) {
                val cols = if (isTablet) 4 else 3
                val spacing = if (isTablet) 16.dp else 12.dp
                Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                    AccentTheme.entries.chunked(cols).forEach { rowThemes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                        ) {
                            rowThemes.forEach { theme ->
                                val isSel = theme == selectedTheme
                                val primary = Color(theme.primaryHex)
                                val secondary = Color(theme.secondaryHex)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(NuvioCompactShape)
                                        .selectable(selected = isSel, role = Role.RadioButton, onClick = { onThemeSelected(theme) })
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .then(
                                                if (isSel) Modifier.border(2.dp, primary, CircleShape)
                                                else Modifier,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(primary, secondary))),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isSel) {
                                                val lum = primary.red * 0.299f + primary.green * 0.587f + primary.blue * 0.114f
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = if (lum > 0.65f) Color.Black else Color.White,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = theme.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSel) Color.White else MythosColors.TextSecondary,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            repeat(cols - rowThemes.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NuvioSettingsFooter(accent: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "MYTHOS",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, letterSpacing = 3.sp),
            color = accent,
        )
        Text(
            text = "Built for Stremio v3 addons",
            style = MaterialTheme.typography.labelSmall,
            color = MythosColors.TextMuted,
        )
        Text(
            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MythosColors.TextMuted.copy(alpha = 0.72f),
        )
    }
}

@Composable
internal fun InsightStatTile(label: String, value: String, modifier: Modifier = Modifier) {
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

/**
 * Ultra-minimal horizontal group selector for the phone Settings root: one tap switches the
 * whole visible group instead of scrolling five stacked cards. Keeps the root short and calm.
 */
@Composable
internal fun SettingsGroupChips(
    selected: SettingsGroup,
    accent: Color,
    strings: MythosStrings,
    onSelect: (SettingsGroup) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsGroup.entries.forEach { group ->
            val isSel = group == selected
            val bg by animateColorAsState(
                targetValue = if (isSel) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.045f),
                animationSpec = tween(160),
                label = "groupChipBg",
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(bg)
                    .border(
                        0.75.dp,
                        if (isSel) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f),
                        CircleShape,
                    )
                    .clickable { onSelect(group) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    imageVector = group.icon,
                    contentDescription = null,
                    tint = if (isSel) accent else MythosColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = group.localizedLabel(strings),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSel) Color.White else MythosColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}
