package app.mythos.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.mythos.core.designsystem.components.DockDestination
import app.mythos.core.designsystem.components.FloatingNavDock
import app.mythos.core.designsystem.theme.MythosColors
import app.mythos.core.preferences.MythosAppPreferences
import app.mythos.ui.details.DetailsScreen
import app.mythos.ui.discover.DiscoverScreen
import app.mythos.ui.home.HomeScreen
import app.mythos.ui.home.ShowcaseCatalog
import app.mythos.ui.library.LibraryScreen
import app.mythos.ui.livetv.LiveTvScreen
import app.mythos.ui.player.PlayerScreen
import app.mythos.ui.settings.SettingsScreen

object MythosRoutes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIVE_TV = "livetv"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val DETAILS = "details/{mediaId}"
    const val PLAYER = "player/{mediaId}"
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

    var liveTvConfigured by remember { mutableStateOf(true) }
    val showDock = route in setOf(
        MythosRoutes.HOME,
        MythosRoutes.DISCOVER,
        MythosRoutes.LIVE_TV,
        MythosRoutes.LIBRARY,
        MythosRoutes.SETTINGS,
    )

    LaunchedEffect(route) {
        onPlayerActiveChanged(route.startsWith("player/"))
    }

    val destinations = remember(liveTvConfigured, prefs.showLiveTvTabWhenConfigured) {
        buildList {
            add(DockDestination(MythosRoutes.HOME, "Home", Icons.Rounded.Home))
            add(DockDestination(MythosRoutes.DISCOVER, "Discover", Icons.Rounded.Explore))
            if (liveTvConfigured && prefs.showLiveTvTabWhenConfigured) {
                add(DockDestination(MythosRoutes.LIVE_TV, "Live", Icons.Rounded.LiveTv, badgeDot = true))
            }
            add(DockDestination(MythosRoutes.LIBRARY, "Library", Icons.Rounded.Bookmark))
            add(DockDestination(MythosRoutes.SETTINGS, "Settings", Icons.Rounded.Settings))
        }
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
                    onOpenDetails = { id -> navController.navigate("details/$id") },
                    onPlay = { id -> navController.navigate("player/$id") },
                )
            }
            composable(MythosRoutes.DISCOVER) {
                DiscoverScreen(onOpenDetails = { id -> navController.navigate("details/$id") })
            }
            composable(MythosRoutes.LIVE_TV) {
                LiveTvScreen(onPlayChannel = { navController.navigate("player/live") })
            }
            composable(MythosRoutes.LIBRARY) {
                LibraryScreen(onOpenDetails = { id -> navController.navigate("details/$id") })
            }
            composable(MythosRoutes.SETTINGS) {
                SettingsScreen(
                    prefs = prefs,
                    onToggleLiveTvDemo = { liveTvConfigured = !liveTvConfigured },
                )
            }
            composable(MythosRoutes.DETAILS) { entry ->
                val id = entry.arguments?.getString("mediaId").orEmpty()
                val item = (ShowcaseCatalog.heroes + ShowcaseCatalog.rails.flatMap { it.items })
                    .firstOrNull { it.id == id } ?: ShowcaseCatalog.solstice
                DetailsScreen(
                    item = item,
                    onBack = { navController.popBackStack() },
                    onPlay = { navController.navigate("player/${item.id}") },
                )
            }
            composable(MythosRoutes.PLAYER) { entry ->
                val id = entry.arguments?.getString("mediaId").orEmpty()
                val item = (ShowcaseCatalog.heroes + ShowcaseCatalog.rails.flatMap { it.items })
                    .firstOrNull { it.id == id } ?: ShowcaseCatalog.solstice
                PlayerScreen(
                    title = item.title,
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
