package app.mythos.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import app.mythos.core.designsystem.components.ImageUrlUpgrader
import app.mythos.core.designsystem.components.DockOrbTone
import app.mythos.core.designsystem.components.MythosPillDock
import app.mythos.ui.ai.AiProvidersScreen
import app.mythos.ai.AiChatViewModel
import app.mythos.ai.domain.AiProviders
import app.mythos.ui.ai.AiAzure
import app.mythos.ui.ai.AiModelPickerSheet
import app.mythos.ui.ai.MythosAiPanel
import app.mythos.core.designsystem.theme.LocalMythosTokens
import app.mythos.core.designsystem.theme.MythosColors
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
    const val AI_PROVIDERS = "ai-providers"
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

    // Every top-level route shows the bottom pill dock. Addons/Plugins are reached from Settings, so
    // they are dock routes (dock visible) but not dock tabs.
    val dockRoutes = buildSet {
        add(MythosRoutes.HOME)
        add(MythosRoutes.SEARCH)
        add(MythosRoutes.ADDONS)
        add(MythosRoutes.LIBRARY)
        add(MythosRoutes.SETTINGS)
        if (prefs.showLiveTvInDock) add(MythosRoutes.LIVE_TV)
    }
    // Phones get the minimised pill dock, expanded tablets get the side rail. One navigation
    // surface, no floating bubble.
    val showDock = route in dockRoutes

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
            add(DockDestination(MythosRoutes.LIBRARY, "Library", Icons.Rounded.Bookmark))
            add(DockDestination(MythosRoutes.SETTINGS, "Settings", Icons.Rounded.Settings))
        }
    }

    var homeReselectTick by remember { mutableIntStateOf(0) }
    var showAiSheet by remember { mutableStateOf(false) }
    // A title page's orb: held down, it asks which provider and model answers.
    var showModelSheet by remember { mutableStateOf(false) }
    // A question handed over from a title's page, asked once the panel is up.
    var pendingPrompt by remember { mutableStateOf<String?>(null) }
    // The same instance the panel uses, so a provider picked here is the provider that answers.
    val aiViewModel: AiChatViewModel = hiltViewModel()
    val aiState by aiViewModel.state.collectAsStateWithLifecycle()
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
                    .fillMaxHeight(),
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
                        onOpenAiProviders = {
                            navController.navigate(MythosRoutes.AI_PROVIDERS) { launchSingleTop = true }
                        },
                    )
                }
                composable(MythosRoutes.ADDONS) {
                    AddonsScreen(
                        onBack = { navController.popBackStack() },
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
                        onOpenAiProviders = { navController.navigate(MythosRoutes.AI_PROVIDERS) { launchSingleTop = true } },
                        onOpenCollectionFolder = { colId, folId ->
                            navController.navigate("collection/${Uri.encode(colId)}/${Uri.encode(folId)}") {
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable(MythosRoutes.AI_PROVIDERS) {
                    AiProvidersScreen(onBack = { navController.popBackStack() })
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
                        onAskAi = { prompt ->
                            pendingPrompt = prompt
                            showAiSheet = true
                        },
                        onChooseModel = {
                            // A key that has never been asked for its models has an empty list:
                            // fetch it as the sheet opens instead of showing "no models" to
                            // someone who does have a key.
                            AiProviders.all
                                .filter { aiState.isKeyed(it.id) && !aiState.isLive(it.id) }
                                .forEach { aiViewModel.refreshModels(it, silent = true) }
                            showModelSheet = true
                        },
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

        if (showAiSheet) {
            MythosAiPanel(
                onDismiss = { showAiSheet = false },
                initialPrompt = pendingPrompt,
                onInitialPromptSent = { pendingPrompt = null },
            )
        }

        // Held down: which provider, and which of its models. The same sheet the search page uses,
        // and the panel's own state, so the pick is what answers the next message.
        if (showModelSheet) {
            AiModelPickerSheet(
                providers = AiProviders.all.filter { aiState.isKeyed(it.id) },
                modelsFor = { id ->
                    aiState.modelsFor(id).filter { model ->
                        aiState.infoFor(id, model)?.isTextChat ?: true
                    }
                },
                selectedProviderId = aiState.providerId,
                selectedModel = aiState.model,
                loading = aiState.keyed.any { aiState.isLoading(it) },
                accent = AiAzure,
                title = "Model",
                onPick = { spec, model ->
                    aiViewModel.chooseModel(spec, model)
                    showModelSheet = false
                },
                onDismiss = { showModelSheet = false },
                // No key on this device: the sheet says so, and this is the way out of it.
                onAddKey = {
                    showModelSheet = false
                    navController.navigate(MythosRoutes.AI_PROVIDERS) { launchSingleTop = true }
                },
            )
        }

        if (showDock) {
            MythosPillDock(
                // Both Addons and Plugins are opened from Settings, so the orb is the only thing
                // in the middle: tapping it opens the AI panel and never a content page.
                destinations = destinations.filter {
                    it.route != MythosRoutes.ADDONS && it.route != MythosRoutes.PLUGINS
                },
                currentRoute = route,
                onSelect = { navigateTab(it) },
                onCenterAction = { showAiSheet = true },
                transparent = prefs.extended.navDockTransparent,
                // Everything the Navigation Bar screen can change. The defaults are this dock as it
                // was before the screen existed, so an untouched install draws the same bar.
                pillHeight = prefs.extended.navDockHeightDp.dp,
                orbSize = prefs.extended.navOrbSizeDp.dp,
                orbLift = prefs.extended.navOrbLiftDp.dp,
                gap = prefs.extended.navDockGapDp.dp,
                cornerRadius = prefs.extended.navDockCornerDp.dp,
                widthFraction = prefs.extended.navDockWidthPercent / 100f,
                labels = prefs.extended.navDockLabels,
                orbTone = DockOrbTone.byIndex(prefs.extended.navOrbToneIndex),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .zIndex(20f),
            )
        }

    }
}
