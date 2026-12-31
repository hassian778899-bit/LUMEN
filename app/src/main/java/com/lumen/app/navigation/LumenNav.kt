package com.lumen.app.navigation

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lumen.app.app.AppContainer
import com.lumen.app.camera.CameraScreen
import com.lumen.app.connectivity.ConnectScreen
import com.lumen.app.display.DisplayScreen
import com.lumen.app.experiments.DiagnosticsScreen
import com.lumen.app.experiments.ExperimentCenterScreen
import com.lumen.app.experiments.FeasibilityScreen
import com.lumen.app.experiments.FlashlightScreen
import com.lumen.app.experiments.HistoryScreen
import com.lumen.app.optics.ProjectionOpticsScreen
import com.lumen.app.ui.screens.HomeScreen
import com.lumen.app.ui.screens.LabHubScreen
import com.lumen.app.ui.screens.SettingsScreen
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenMuted
import com.lumen.app.ui.theme.LumenPurple
import com.lumen.app.ui.theme.LumenSurface
import com.lumen.app.ui.theme.LumenText

sealed class LumenRoute(val route: String) {
    data object Home : LumenRoute("home")
    data object Connect : LumenRoute("connect")
    data object Lab : LumenRoute("lab")
    data object History : LumenRoute("history")
    data object Settings : LumenRoute("settings")
    data object Flashlight : LumenRoute("lab/flashlight")
    data object Camera : LumenRoute("lab/camera")
    data object Display : LumenRoute("lab/display")
    data object Diagnostics : LumenRoute("lab/diagnostics")
    data object Feasibility : LumenRoute("lab/feasibility")
    data object ExperimentCenter : LumenRoute("lab/experiment_center")
    data object ProjectionOptics : LumenRoute("lab/optics")
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(LumenRoute.Home.route, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    BottomTab(LumenRoute.Connect.route, "Connect", Icons.Outlined.Cast, Icons.Rounded.Cast),
    BottomTab(LumenRoute.Lab.route, "Lab", Icons.Outlined.Biotech, Icons.Rounded.Biotech),
    BottomTab(LumenRoute.History.route, "History", Icons.Outlined.History, Icons.Rounded.History)
)

@Composable
fun LumenAppShell(container: AppContainer) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: LumenRoute.Home.route
    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    LaunchedEffect(Unit) {
        container.updateService.checkForUpdates()
    }

    Scaffold(
        containerColor = LumenBlack,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = LumenSurface,
                    tonalElevation = 0.dp
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(LumenRoute.Home.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = LumenPurple,
                                selectedTextColor = LumenText,
                                unselectedIconColor = LumenMuted,
                                unselectedTextColor = LumenMuted,
                                indicatorColor = LumenPurple.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = LumenRoute.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(LumenRoute.Home.route) {
                HomeScreen(
                    diagnosticsService = container.diagnosticsService,
                    repository = container.experimentRepository,
                    updateService = container.updateService,
                    onNavigate = { navController.navigate(it) }
                )
            }
            composable(LumenRoute.Connect.route) {
                ConnectScreen(
                    senderServer = container.senderServer,
                    bluetoothService = container.bluetoothService,
                    usbService = container.usbService,
                    onOpenOptics = { navController.navigate(LumenRoute.ProjectionOptics.route) }
                )
            }
            composable(LumenRoute.Lab.route) {
                LabHubScreen(
                    diagnosticsService = container.diagnosticsService,
                    onOpenExperiment = { navController.navigate(it) }
                )
            }
            composable(LumenRoute.History.route) {
                HistoryScreen(repository = container.experimentRepository)
            }
            composable(LumenRoute.Settings.route) {
                SettingsScreen(
                    updateService = container.updateService,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.Flashlight.route) {
                FlashlightScreen(
                    flashlightService = container.flashlightService,
                    repository = container.experimentRepository,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.Camera.route) {
                CameraScreen(
                    repository = container.experimentRepository,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.Display.route) {
                DisplayScreen(
                    repository = container.experimentRepository,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.Diagnostics.route) {
                DiagnosticsScreen(
                    diagnosticsService = container.diagnosticsService,
                    repository = container.experimentRepository,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.Feasibility.route) {
                FeasibilityScreen(
                    diagnosticsService = container.diagnosticsService,
                    senderServer = container.senderServer,
                    flashlightService = container.flashlightService,
                    repository = container.experimentRepository,
                    onNavigate = { navController.navigate(it) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.ExperimentCenter.route) {
                ExperimentCenterScreen(
                    diagnosticsService = container.diagnosticsService,
                    repository = container.experimentRepository,
                    onNavigate = { navController.navigate(it) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(LumenRoute.ProjectionOptics.route) {
                ProjectionOpticsScreen(
                    senderServer = container.senderServer,
                    onOpenConnect = { navController.navigate(LumenRoute.Connect.route) },
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
