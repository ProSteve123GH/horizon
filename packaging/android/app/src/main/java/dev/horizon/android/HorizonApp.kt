package dev.horizon.android

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.horizon.android.data.ThemePreference
import dev.horizon.android.feature.content.ContentScreen
import dev.horizon.android.feature.install.InstallScreen
import dev.horizon.android.feature.library.LibraryScreen
import dev.horizon.android.feature.library.LogsScreen
import dev.horizon.android.feature.play.PlayScreen
import dev.horizon.android.feature.settings.SettingsScreen
import dev.horizon.android.feature.worlds.WorldsScreen

/** The launcher's five top-level destinations, in bar and rail order. */
private enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    PLAY("play", "Play", Icons.Filled.PlayArrow),
    WORLDS("worlds", "Worlds", Icons.Filled.Place),
    CONTENT("content", "Content", Icons.Filled.ShoppingCart),
    LIBRARY("library", "Library", Icons.Filled.List),
    SETTINGS("settings", "Settings", Icons.Filled.Settings),
}

/** The Install screen, reached from Play (when the game files are missing) and Settings. */
private const val INSTALL = "play/install"

/** The full log, reached from Library. */
private const val LOGS = "library/logs"

/**
 * The launcher shell: five tabs, a bottom bar in portrait and a rail in landscape.
 *
 * @param theme The stored theme preference, passed to Settings.
 * @param onThemeChange Saves a newly chosen theme; MainActivity applies it to the window.
 */
@Composable
fun HorizonApp(theme: ThemePreference, onThemeChange: (ThemePreference) -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // A detail route ("play/install") keeps the tab it belongs to selected.
    val selected = Destination.entries
        .firstOrNull { it.route == currentRoute?.substringBefore('/') }
        ?: Destination.PLAY

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Five tabs need a window's width: use a rail when the window is wider than tall.
        val landscape = maxWidth > maxHeight
        Scaffold(
            bottomBar = {
                if (!landscape) {
                    NavigationBar {
                        for (destination in Destination.entries) {
                            NavigationBarItem(
                                selected = destination == selected,
                                onClick = { navController.navigateToTab(destination.route) },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                label = { Text(destination.label) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (landscape) {
                    // The scaffold already pads for the system bars: no second inset here.
                    NavigationRail(
                        Modifier.fillMaxHeight(),
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    ) {
                        for (destination in Destination.entries) {
                            NavigationRailItem(
                                selected = destination == selected,
                                onClick = { navController.navigateToTab(destination.route) },
                                icon = { Icon(destination.icon, contentDescription = null) },
                                label = { Text(destination.label) },
                                alwaysShowLabel = false,
                            )
                        }
                    }
                }
                HorizonNavHost(navController, theme, onThemeChange, Modifier.weight(1f))
            }
        }
    }
}

/** The routes: the five tabs, plus Install under Play and the log under Library. */
@Composable
private fun HorizonNavHost(
    navController: NavHostController,
    theme: ThemePreference,
    onThemeChange: (ThemePreference) -> Unit,
    modifier: Modifier = Modifier,
) {
    // NavHost remembers its builder: capturing the theme itself would rebuild the graph (and
    // reset the back stack) whenever it changes. The State objects keep their identity.
    val currentTheme = rememberUpdatedState(theme)
    val currentOnThemeChange = rememberUpdatedState(onThemeChange)
    NavHost(
        navController = navController,
        startDestination = Destination.PLAY.route,
        modifier = modifier,
    ) {
        composable(Destination.PLAY.route) {
            PlayScreen(onInstall = { navController.navigate(INSTALL) { launchSingleTop = true } })
        }
        composable(Destination.WORLDS.route) { WorldsScreen() }
        composable(Destination.CONTENT.route) { ContentScreen() }
        composable(Destination.LIBRARY.route) {
            LibraryScreen(onOpenLogs = { navController.navigate(LOGS) { launchSingleTop = true } })
        }
        composable(Destination.SETTINGS.route) {
            SettingsScreen(
                theme = currentTheme.value,
                onThemeChange = { currentOnThemeChange.value(it) },
                onOpenInstall = { navController.navigate(INSTALL) { launchSingleTop = true } },
            )
        }
        composable(INSTALL) { InstallScreen() }
        composable(LOGS) { LogsScreen(onBack = { navController.popBackStack() }) }
    }
}

/**
 * Moves to a tab: the back stack holds one copy of each screen, and returning to a tab restores
 * its saved state instead of piling another copy on the stack.
 */
private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
