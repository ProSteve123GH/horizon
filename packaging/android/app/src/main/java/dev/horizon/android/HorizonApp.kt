package dev.horizon.android

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.horizon.android.feature.home.HomeScreen
import dev.horizon.android.feature.install.InstallScreen

private const val HOME = "home"
private const val INSTALL = "install"

/** The launcher's navigation graph: Home and Install. */
@Composable
fun HorizonApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            // Placeholder bar: Versions, Skins and Settings join Home and Install later.
            NavigationBar {
                NavigationBarItem(
                    selected = currentRoute == HOME,
                    onClick = { navController.navigate(HOME) { launchSingleTop = true } },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Home") },
                )
                NavigationBarItem(
                    selected = currentRoute == INSTALL,
                    onClick = { navController.navigate(INSTALL) { launchSingleTop = true } },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Install") },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(HOME) {
                HomeScreen(
                    onInstall = { navController.navigate(INSTALL) { launchSingleTop = true } },
                )
            }
            composable(INSTALL) { InstallScreen() }
        }
    }
}
