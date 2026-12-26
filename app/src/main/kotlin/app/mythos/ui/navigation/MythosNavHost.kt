package app.mythos.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.mythos.core.designsystem.components.DockDestination
import app.mythos.core.designsystem.components.FloatingNavDock
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.MythosEasyTouch
import app.mythos.core.designsystem.components.MythosPillDock
import app.mythos.data.EasyTouchShortcuts
import app.mythos.core.designsystem.components.MythosSideRail
import app.mythos.core.designsystem.theme.LocalMythosLayout
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.model.NavBarPosition
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.data.ActivePlaybackSession
import app.mythos.data.PlaybackSessionStore
import app.mythos.ui.addons.AddonsScreen
import app.mythos.ui.plugins.PluginsScreen
import app.mythos.ui.details.DetailsScreen
import app.mythos.ui.details.DetailsViewModel
import app.mythos.ui.discover.DiscoverScreen
import app.mythos.ui.home.CollectionFolderScreen
import app.mythos.ui.home.HomeScreen
import app.mythos.ui.library.LibraryScreen
import app.mythos.ui.livetv.LiveTvScreen
import app.mythos.ui.player.PlayerScreen
import app.mythos.ui.profiles.ProfilesScreen
import app.mythos.ui.profiles.ProfilesViewModel
import app.mythos.ui.settings.SettingsScreen
import app.mythos.ui.streams.StreamsScreen
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class NavSessionViewModel @Inject constructor(
    private val sessionStore: PlaybackSessionStore,
) : ViewModel() {
    fun currentSourceAddonId(): String = sessionStore.current?.sourceAddonId.orEmpty()

    fun setDirectSession(
        title: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        mediaType: String = "movie",
    ) {
        sessionStore.current = ActivePlaybackSession(
            title = title,
            streamUrl = url,
            headers = headers,
            mediaType = mediaType,
        )
    }
}

object MythosRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val ADDONS = "addons"
    const val PLUGINS = "plugins"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LIVE_TV = "livetv"
    const val PROFILES = "profiles"
    const val COLLECTION_FOLDER = "collection/{collectionId}/{folderId}"
    const val DETAILS = "details/{type}/{mediaId}?autoSources={autoSources}&episode={episode}&sourceAddon={sourceAddon}"
    const val STREAMS = "streams/{type}/{mediaId}?streamId={streamId}&label={label}&season={season}&episodeNum={episodeNum}&restart={restart}&autoPlay={autoPlay}"
    const val PLAYER = "player"
}

@Composable
fun MythosNavHost(
    prefs: MythosAppPreferences,
    isInPipMode: Boolean = false,
    onEnterPip: () -> Unit,
    onPlayerActiveChanged: (Boolean) -> Unit,
    navSessionViewModel: NavSessionViewModel = hiltViewModel(),
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: MythosRoutes.HOME
    val layout = LocalMythosLayout.current

    // Home has no dock any more: the Easy Touch handle covers navigation there. When Easy Touch is
    // enabled (default) it replaces the bottom dock on every screen; the dock stays available as an
    // option in Settings > Layout & Navigation.
    val dockRoutes = buildSet {
        add(MythosRoutes.SEARCH)
        add(MythosRoutes.ADDONS)
        add(MythosRoutes.LIBRARY)
        add(MythosRoutes.SETTINGS)
        if (prefs.showLiveTvInDock) add(MythosRoutes.LIVE_TV)
    }
    // Easy Touch replaces *both* navigation surfaces when it is on - phones lose the dock and
    // expanded tablets lose the side rail, so no bar is left behind on Search/Addons/Library/Settings.
    // Turning the setting off restores the rail on tablets and the dock on phones.
    val easyTouchNav = prefs.extended.easyTouchNav
    val showSideRail = layout.useSideRail && route in dockRoutes && !easyTouchNav
    val showDock = route in dockRoutes && !easyTouchNav && !showSideRail

    LaunchedEffect(route) {
        onPlayerActiveChanged(route == MythosRoutes.PLAYER)
    }

    val destinations = remember(prefs.showLiveTvInDock) {
        buildList {
            add(DockDestination(MythosRoutes.HOME, "Home", Icons.Rounded.Home))
            add(DockDestination(MythosRoutes.SEARCH, "Search", Icons.Rounded.Search))
            if (prefs.showLiveTvInDock) {
                add(DockDestination(MythosRoutes.LIVE_TV, "Live", Icons.Rounded.LiveTv, badgeDot = true))
            }
            add(DockDestination(MythosRoutes.ADDONS, "Addons", Icons.Rounded.Extension))
            add(DockDestination(MythosRoutes.LIBRARY, "Library", Icons.Rounded.Bookmark))
            add(DockDestination(MythosRoutes.SETTINGS, "Settings", Icons.Rounded.Settings))
        }
    }

    // Easy Touch: dock items are always present; anything else here can be pinned by the user.
    val easyTouchCandidates = remember {
        listOf(
            DockDestination(MythosRoutes.HOME, "Home", Icons.Rounded.Home),
            DockDestination(MythosRoutes.SEARCH, "Search", Icons.Rounded.Search),
            DockDestination(MythosRoutes.LIVE_TV, "Live TV", Icons.Rounded.LiveTv),
            DockDestination(MythosRoutes.ADDONS, "Addons", Icons.Rounded.Extension),
            DockDestination(MythosRoutes.LIBRARY, "Library", Icons.Rounded.Bookmark),
            DockDestination(MythosRoutes.PLUGINS, "Plugins", Icons.Rounded.Widgets),
            DockDestination(MythosRoutes.PROFILES, "Profiles", Icons.Rounded.Person),
            DockDestination(MythosRoutes.SETTINGS, "Settings", Icons.Rounded.Settings),
        )
    }
    val easyTouchContext = LocalContext.current
    var pinnedShortcuts by remember { mutableStateOf(EasyTouchShortcuts.pinned(easyTouchContext)) }

    var homeReselectTick by remember { mutableIntStateOf(0) }
    var easyTouchOpenTick by remember { mutableIntStateOf(0) }
    var searchReselectTick by remember { mutableIntStateOf(0) }

    fun navigateTab(dest: String) {
        val currentRoute = navController.currentBackStackEntry?.destination?.route ?: route
        if (dest == currentRoute) {
            when (dest) {
                MythosRoutes.HOME -> homeReselectTick++
                MythosRoutes.SEARCH -> searchReselectTick++
            }
            return
        }
        val startDestId = runCatching { navController.graph.findStartDestination().id }.getOrNull()
        if (dest == MythosRoutes.HOME) {
            // Always unwind cleanly back to the root HOME destination while saving the leaving tab's
            // state (so Search keeps its exact query, filters, expanded grid, and scroll offset).
            val popped = if (startDestId != null) {
                navController.popBackStack(startDestId, inclusive = false, saveState = true)
            } else {
                navController.popBackStack(MythosRoutes.HOME, inclusive = false, saveState = true)
            }
            if (!popped) {
                navController.navigate(MythosRoutes.HOME) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            return
        }
        navController.navigate(dest) {
            if (startDestId != null) {
                popUpTo(startDestId) { saveState = true }
            } else {
                popUpTo(MythosRoutes.HOME) { saveState = true }
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openDetails(
        type: String,
        id: String,
        autoSources: Boolean = false,
        episodeId: String = "",
        sourceAddonId: String = "",
    ) {
        val epParam = if (episodeId.isNotBlank()) "&episode=${Uri.encode(episodeId)}" else ""
        val srcParam = if (sourceAddonId.isNotBlank()) "&sourceAddon=${Uri.encode(sourceAddonId)}" else ""
        navController.navigate("details/${Uri.encode(type)}/${Uri.encode(id)}?autoSources=$autoSources$epParam$srcParam")
    }

    fun openStreams(
        type: String,
        mediaId: String,
        streamId: String,
        label: String,
        seasonNumber: Int = -1,
        episodeNumber: Int = -1,
        restart: Boolean = false,
        autoPlay: Boolean = false,
    ) {
        val routeUrl = "streams/${Uri.encode(type)}/${Uri.encode(mediaId)}" +
            "?streamId=${Uri.encode(streamId)}" +
            "&label=${Uri.encode(label)}" +
            "&season=$seasonNumber" +
            "&episodeNum=$episodeNumber" +
            "&restart=$restart" +
            "&autoPlay=$autoPlay"
        navController.navigate(routeUrl) { launchSingleTop = true }
    }

    val topDockModifier = if (showDock && !showSideRail && prefs.navBarPosition == NavBarPosition.TOP) {
        Modifier
            .statusBarsPadding()
            .padding(top = 72.dp)
            .consumeWindowInsets(WindowInsets.statusBars)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalMythosTokens.current.canvasColor),
    ) {
        val context = LocalContext.current
        val bgRequest = remember(prefs.appBackgroundUrl) {
            ImageUrlUpgrader.upgrade(
                prefs.appBackgroundUrl.takeIf { it.isNotBlank() },
                preferHighResBackdrop = true,
                preferOriginalBackdrop = false,
            )?.let {
                ImageRequest.Builder(context)
                    .data(it)
                    .size(1920, 1080)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .build()
            }
        }
        if (bgRequest != null && route != MythosRoutes.PLAYER) {
            AsyncImage(
                model = bgRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.24f),
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            if (showSideRail) {
                MythosSideRail(
                    destinations = destinations,
                    currentRoute = route,
                    onSelect = { navigateTab(it) },
                    modifier = Modifier
                        .zIndex(20f)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                )
            }

            val profilesVm: ProfilesViewModel = hiltViewModel()
            val allProfiles by profilesVm.profiles.collectAsStateWithLifecycle()
            var promptedProfileOnLaunch by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(allProfiles.size, prefs.extended.rememberLastProfile) {
                if (!promptedProfileOnLaunch && !prefs.extended.rememberLastProfile && allProfiles.size > 1 && route != MythosRoutes.PROFILES) {
                    promptedProfileOnLaunch = true
                    navController.navigate(MythosRoutes.PROFILES) { launchSingleTop = true }
                }
            }

            NavHost(
                navController = navController,
                startDestination = MythosRoutes.HOME,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(topDockModifier),
                enterTransition = { fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) },
                exitTransition = { fadeOut(animationSpec = tween(150)) },
            ) {
                composable(MythosRoutes.HOME) {
                    HomeScreen(
                        prefs = prefs,
                        homeReselectTick = homeReselectTick,
                        onOpenDetails = { type, id, auto, sourceAddon -> openDetails(type, id, auto, sourceAddonId = sourceAddon) },
                        onOpenAddons = { navigateTab(MythosRoutes.ADDONS) },
                        onOpenCollectionFolder = { colId, folId ->
                            navController.navigate("collection/${Uri.encode(colId)}/${Uri.encode(folId)}") {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = { navigateTab(MythosRoutes.SETTINGS) },
                    )
                }
                composable(
                    route = MythosRoutes.COLLECTION_FOLDER,
                    arguments = listOf(
                        navArgument("collectionId") { type = NavType.StringType },
                        navArgument("folderId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val colId = entry.arguments?.getString("collectionId").orEmpty()
                    val folId = entry.arguments?.getString("folderId").orEmpty()
                    CollectionFolderScreen(
                        collectionId = colId,
                        folderId = folId,
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenDetails = { type, id, sourceAddon -> openDetails(type, id, false, sourceAddonId = sourceAddon) },
                    )
                }
                composable(MythosRoutes.SEARCH) {
                    DiscoverScreen(
                        prefs = prefs,
                        searchReselectTick = searchReselectTick,
                        onOpenDetails = { type, id, sourceAddon -> openDetails(type, id, false, sourceAddonId = sourceAddon) },
                        onOpenAddons = { navigateTab(MythosRoutes.ADDONS) },
                    )
                }
                composable(MythosRoutes.ADDONS) {
                    AddonsScreen(
                        onOpenPlugins = { navController.navigate(MythosRoutes.PLUGINS) { launchSingleTop = true } },
                    )
                }
                composable(MythosRoutes.PLUGINS) {
                    PluginsScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(MythosRoutes.LIVE_TV) {
                    LiveTvScreen(
                        prefs = prefs,
                        onPlayChannel = { name, url, headers ->
                            navSessionViewModel.setDirectSession(name, url, headers, mediaType = "live")
                            navController.navigate(MythosRoutes.PLAYER) { launchSingleTop = true }
                        },
                    )
                }
                composable(MythosRoutes.LIBRARY) {
                    LibraryScreen(
                        prefs = prefs,
                        onOpenDetails = { type, id -> openDetails(type, id, false) },
                        onPlayDirect = { title, url, headers ->
                            navSessionViewModel.setDirectSession(title, url, headers, mediaType = "movie")
                            navController.navigate(MythosRoutes.PLAYER) { launchSingleTop = true }
                        },
                    )
                }
                composable(MythosRoutes.PROFILES) {
                    ProfilesScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(MythosRoutes.SETTINGS) {
                    SettingsScreen(
                        prefs = prefs,
                        onOpenLiveTv = { navController.navigate(MythosRoutes.LIVE_TV) { launchSingleTop = true } },
                        onOpenProfiles = { navController.navigate(MythosRoutes.PROFILES) { launchSingleTop = true } },
                        onOpenAddons = { navigateTab(MythosRoutes.ADDONS) },
                        onOpenPlugins = { navController.navigate(MythosRoutes.PLUGINS) { launchSingleTop = true } },
                        onOpenCollectionFolder = { colId, folId ->
                            navController.navigate("collection/${Uri.encode(colId)}/${Uri.encode(folId)}") {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(
                    route = MythosRoutes.DETAILS,
                    arguments = listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("mediaId") { type = NavType.StringType },
                        navArgument("autoSources") { type = NavType.BoolType; defaultValue = false },
                        navArgument("episode") { type = NavType.StringType; defaultValue = "" },
                        navArgument("sourceAddon") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val type = entry.arguments?.getString("type") ?: "movie"
                    val mediaId = entry.arguments?.getString("mediaId").orEmpty()
                    val autoSources = entry.arguments?.getBoolean("autoSources") ?: false
                    val autoEpisodeId = entry.arguments?.getString("episode").orEmpty()
                    val sourceAddonId = entry.arguments?.getString("sourceAddon").orEmpty()
                    DetailsScreen(
                        mediaId = mediaId,
                        mediaType = type,
                        autoOpenSources = autoSources,
                        autoEpisodeId = autoEpisodeId,
                        sourceAddonId = sourceAddonId,
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenStreams = { streamId, label, seasonNum, episodeNum, restart, autoPlay ->
                            openStreams(
                                type = type,
                                mediaId = mediaId,
                                streamId = streamId,
                                label = label,
                                seasonNumber = seasonNum,
                                episodeNumber = episodeNum,
                                restart = restart,
                                autoPlay = autoPlay,
                            )
                        },
                        onOpenDetails = { nextType, nextId -> openDetails(nextType, nextId, false) },
                    )
                }
                composable(
                    route = MythosRoutes.STREAMS,
                    arguments = listOf(
                        navArgument("type") { type = NavType.StringType },
                        navArgument("mediaId") { type = NavType.StringType },
                        navArgument("streamId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("label") { type = NavType.StringType; defaultValue = "" },
                        navArgument("season") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("episodeNum") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("restart") { type = NavType.BoolType; defaultValue = false },
                        navArgument("autoPlay") { type = NavType.BoolType; defaultValue = false },
                    ),
                ) { entry ->
                    val type = entry.arguments?.getString("type") ?: "movie"
                    val mediaId = entry.arguments?.getString("mediaId").orEmpty()
                    val streamId = entry.arguments?.getString("streamId").orEmpty()
                    val label = entry.arguments?.getString("label").orEmpty()
                    val seasonNum = entry.arguments?.getInt("season") ?: -1
                    val episodeNum = entry.arguments?.getInt("episodeNum") ?: -1
                    val restart = entry.arguments?.getBoolean("restart") ?: false
                    val autoPlay = entry.arguments?.getBoolean("autoPlay") ?: false
                    val detailsEntry = remember(entry) {
                        runCatching { navController.getBackStackEntry(MythosRoutes.DETAILS) }.getOrNull()
                    }
                    if (detailsEntry == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        val sharedViewModel: DetailsViewModel = hiltViewModel(detailsEntry)
                        StreamsScreen(
                            mediaId = mediaId,
                            mediaType = type,
                            streamId = streamId,
                            label = label,
                            seasonNumber = seasonNum,
                            episodeNumber = episodeNum,
                            startFromBeginning = restart,
                            autoPlay = autoPlay,
                            prefs = prefs,
                            viewModel = sharedViewModel,
                            onBack = { navController.popBackStack() },
                            onOpenPlayer = { navController.navigate(MythosRoutes.PLAYER) { launchSingleTop = true } },
                        )
                    }
                }
                composable(route = MythosRoutes.PLAYER) {
                    PlayerScreen(
                        prefs = prefs,
                        isInPipMode = isInPipMode,
                        onBack = { navController.popBackStack() },
                        onEnterPip = onEnterPip,
                        onPlayNextEpisode = { nextMediaId, nextMediaType, nextEpisodeVideoId ->
                            val originAddon = navSessionViewModel.currentSourceAddonId()
                            val srcParam = if (originAddon.isNotBlank()) "&sourceAddon=${Uri.encode(originAddon)}" else ""
                            navController.popBackStack(MythosRoutes.PLAYER, inclusive = true)
                            navController.navigate(
                                "details/${Uri.encode(nextMediaType)}/${Uri.encode(nextMediaId)}?autoSources=true&episode=${Uri.encode(nextEpisodeVideoId)}$srcParam",
                            ) {
                                popUpTo(MythosRoutes.DETAILS) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
        }

        if (showDock && !showSideRail) {
            val dockMod = if (prefs.navBarPosition == NavBarPosition.TOP) {
                Modifier.align(Alignment.TopCenter).statusBarsPadding().zIndex(20f)
            } else {
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().zIndex(20f)
            }
            if (prefs.navBarPosition == NavBarPosition.TOP) {
                FloatingNavDock(
                    destinations = destinations,
                    currentRoute = route,
                    onSelect = { navigateTab(it) },
                    modifier = dockMod,
                    floating = prefs.extended.navFloatingBar,
                    cornerRadiusDp = prefs.extended.navCornerRadiusDp,
                    blurRadiusDp = prefs.extended.navBlurRadiusDp,
                    tintOpacity = prefs.extended.navTintOpacity,
                    edgeHighlight = prefs.extended.navEdgeHighlight,
                    glowEnabled = prefs.extended.navBarGlow,
                    liquidGlass = prefs.extended.liquidGlassTabBar,
                )
            } else {
                // Minimised pill dock: two black pills split around a raised azure orb. The orb opens
                // the same quick-action panel Easy Touch uses.
                MythosPillDock(
                    destinations = destinations,
                    currentRoute = route,
                    onSelect = { navigateTab(it) },
                    onCenterAction = { easyTouchOpenTick++ },
                    modifier = dockMod,
                )
            }
        }

        // Easy-Touch style floating navigation handle for phones: a small circular bubble on the
        // screen edge that expands into the same destinations as the dock. Hidden on the player so it
        // never sits on top of playback controls.
        if (route != MythosRoutes.PLAYER) {
            val pinnedItems = easyTouchCandidates.filter { it.route in pinnedShortcuts }
            val addableItems = easyTouchCandidates.filter { candidate ->
                candidate.route !in pinnedShortcuts && destinations.none { it.route == candidate.route }
            }
            MythosEasyTouch(
                destinations = destinations,
                currentRoute = route,
                onSelect = { navigateTab(it) },
                extraDestinations = pinnedItems,
                addableDestinations = addableItems,
                onToggleExtra = { candidate ->
                    pinnedShortcuts = EasyTouchShortcuts.toggle(easyTouchContext, candidate.route)
                },
                // Long-press: hand over to the app's real Search tab (full content search, not an
                // action filter). Bumping the reselect tick focuses the field and raises the keypad.
                onOpenSearch = {
                    searchReselectTick++
                    if (route != MythosRoutes.SEARCH) navigateTab(MythosRoutes.SEARCH)
                },
                // The pill dock's centre orb pops this same panel; the floating handle is hidden
                // whenever the dock or the side rail is on screen.
                openPanelTick = easyTouchOpenTick,
                showHandle = !showDock && !showSideRail,
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(19f)
                    .navigationBarsPadding(),
            )
        }
    }
}
