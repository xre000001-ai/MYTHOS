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

object MythosRoutes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val ADDONS = "addons"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LIVE_TV = "livetv"
    const val PROFILES = "profiles"
    const val DETAILS = "details/{type}/{mediaId}"
    const val PLAYER = "player/{title}/{url}"
}

private const val DEFAULT_OPEN_HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"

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

    fun openPlayer(title: String, url: String = DEFAULT_OPEN_HLS) {
        navController.navigate("player/${Uri.encode(title)}/${Uri.encode(url)}")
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
                    onOpenDetails = { type, id -> navController.navigate("details/$type/$id") },
                    onPlay = { title -> openPlayer(title) },
                    onOpenSearch = { navController.navigate(MythosRoutes.SEARCH) },
                    onOpenProfiles = { navController.navigate(MythosRoutes.PROFILES) },
                )
            }
            composable(MythosRoutes.SEARCH) {
                DiscoverScreen(
                    onOpenDetails = { type, id -> navController.navigate("details/$type/$id") },
                )
            }
            composable(MythosRoutes.ADDONS) {
                AddonsScreen()
            }
            composable(MythosRoutes.LIVE_TV) {
                LiveTvScreen(onPlayChannel = { openPlayer("Live TV") })
            }
            composable(MythosRoutes.LIBRARY) {
                LibraryScreen(onOpenDetails = { type, id -> navController.navigate("details/$type/$id") })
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
                ),
            ) { entry ->
                val type = entry.arguments?.getString("type") ?: "movie"
                val mediaId = entry.arguments?.getString("mediaId").orEmpty()
                DetailsScreen(
                    mediaId = mediaId,
                    mediaType = type,
                    onBack = { navController.popBackStack() },
                    onPlayUrl = { title, url -> openPlayer(title, url) },
                    onOpenRelated = { t, id -> navController.navigate("details/$t/$id") },
                )
            }
            composable(
                route = MythosRoutes.PLAYER,
                arguments = listOf(
                    navArgument("title") { type = NavType.StringType },
                    navArgument("url") { type = NavType.StringType },
                ),
            ) { entry ->
                val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
                val url = Uri.decode(entry.arguments?.getString("url").orEmpty()).ifBlank { DEFAULT_OPEN_HLS }
                PlayerScreen(
                    title = title,
                    streamUrl = url,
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
