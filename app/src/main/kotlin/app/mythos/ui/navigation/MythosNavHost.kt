package app.mythos.ui.navigation

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.mythos.core.designsystem.components.DockDestination
import app.mythos.core.designsystem.components.FloatingNavDock
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.ui.addons.AddonsScreen
import app.mythos.ui.details.DetailsScreen
import app.mythos.ui.discover.DiscoverScreen
import app.mythos.ui.home.HomeScreen
import app.mythos.ui.library.LibraryScreen
import app.mythos.ui.livetv.LiveTvScreen
import app.mythos.ui.player.PlayerScreen
import app.mythos.ui.profiles.ProfilesScreen
import app.mythos.ui.settings.SettingsScreen
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object MythosRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val ADDONS = "addons"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LIVE_TV = "livetv"
    const val PROFILES = "profiles"
    const val DETAILS = "details/{type}/{mediaId}?autoSources={autoSources}"
    const val PLAYER = "player/{title}/{url}?headers={headers}"
}

@Composable
fun MythosNavHost(
    prefs: MythosAppPreferences,
    onEnterPip: () -> Unit,
    onPlayerActiveChanged: (Boolean) -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: MythosRoutes.HOME

    val showDock = route in setOf(
        MythosRoutes.HOME,
        MythosRoutes.SEARCH,
        MythosRoutes.ADDONS,
        MythosRoutes.LIBRARY,
        MythosRoutes.SETTINGS,
    )

    LaunchedEffect(route) {
        onPlayerActiveChanged(route.startsWith("player/"))
    }

    val destinations = remember {
        listOf(
            DockDestination(MythosRoutes.HOME, "Home", Icons.Rounded.Home),
            DockDestination(MythosRoutes.SEARCH, "Search", Icons.Rounded.Search),
            DockDestination(MythosRoutes.ADDONS, "Addons", Icons.Rounded.Extension),
            DockDestination(MythosRoutes.LIBRARY, "My List", Icons.Rounded.Bookmark),
            DockDestination(MythosRoutes.SETTINGS, "Settings", Icons.Rounded.Settings),
        )
    }

    fun openDetails(type: String, id: String, autoSources: Boolean = false) {
        navController.navigate("details/${Uri.encode(type)}/${Uri.encode(id)}?autoSources=$autoSources")
    }

    fun openPlayer(title: String, url: String, headers: Map<String, String> = emptyMap()) {
        val headersJson = Json.encodeToString(headers)
        navController.navigate(
            "player/${Uri.encode(title)}/${Uri.encode(url)}?headers=${Uri.encode(headersJson)}",
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MythosColors.Void),
    ) {
        NavHost(
            navController = navController,
            startDestination = MythosRoutes.HOME,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable(MythosRoutes.HOME) {
                HomeScreen(
                    prefs = prefs,
                    onOpenDetails = { type, id, auto -> openDetails(type, id, auto) },
                    onOpenAddons = {
                        navController.navigate(MythosRoutes.ADDONS) {
                            popUpTo(MythosRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSearch = { navController.navigate(MythosRoutes.SEARCH) },
                    onOpenProfiles = { navController.navigate(MythosRoutes.PROFILES) },
                )
            }
            composable(MythosRoutes.SEARCH) {
                DiscoverScreen(
                    onOpenDetails = { type, id -> openDetails(type, id, false) },
                    onOpenAddons = { navController.navigate(MythosRoutes.ADDONS) },
                )
            }
            composable(MythosRoutes.ADDONS) {
                AddonsScreen()
            }
            composable(MythosRoutes.LIVE_TV) {
                LiveTvScreen(
                    onPlayChannel = { name, url -> openPlayer(name, url) },
                )
            }
            composable(MythosRoutes.LIBRARY) {
                LibraryScreen(onOpenDetails = { type, id -> openDetails(type, id, false) })
            }
            composable(MythosRoutes.PROFILES) {
                ProfilesScreen(onBack = { navController.popBackStack() })
            }
            composable(MythosRoutes.SETTINGS) {
                SettingsScreen(
                    prefs = prefs,
                    onToggleLiveTvDemo = { navController.navigate(MythosRoutes.LIVE_TV) },
                )
            }
            composable(
                route = MythosRoutes.DETAILS,
                arguments = listOf(
                    navArgument("type") { type = NavType.StringType },
                    navArgument("mediaId") { type = NavType.StringType },
                    navArgument("autoSources") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val type = Uri.decode(entry.arguments?.getString("type") ?: "movie")
                val mediaId = Uri.decode(entry.arguments?.getString("mediaId").orEmpty())
                val autoSources = entry.arguments?.getBoolean("autoSources") ?: false
                DetailsScreen(
                    mediaId = mediaId,
                    mediaType = type,
                    autoOpenSources = autoSources,
                    onBack = { navController.popBackStack() },
                    onPlayStream = { title, url, headers -> openPlayer(title, url, headers) },
                )
            }
            composable(
                route = MythosRoutes.PLAYER,
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType },
                    navArgument("url") { type = NavType.StringType },
                    navArgument("headers") { type = NavType.StringType; defaultValue = "{}" },
                ),
            ) { entry ->
                val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                val url = Uri.decode(entry.arguments?.getString("url").orEmpty())
                val rawHeaders = Uri.decode(entry.arguments?.getString("headers") ?: "{}")
                val headers = runCatching { Json.decodeFromString<Map<String, String>>(rawHeaders) }.getOrDefault(emptyMap())
                PlayerScreen(
                    title = title,
                    streamUrl = url,
                    headers = headers,
                    prefs = prefs,
                    onBack = { navController.popBackStack() },
                    onEnterPip = onEnterPip,
                )
            }
        }

        if (showDock) {
            FloatingNavDock(
                destinations = destinations,
                currentRoute = route,
                onSelect = { dest ->
                    if (dest != route) {
                        navController.navigate(dest) {
                            popUpTo(MythosRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            )
        }
    }
}
