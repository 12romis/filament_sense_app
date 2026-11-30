package com.filament.sense.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.filament.sense.ui.events.DeviceEventHost
import com.filament.sense.ui.screen.environment.EnvironmentScreen
import com.filament.sense.ui.screen.power.PowerScreen
import com.filament.sense.ui.screen.settings.CalibrationScreen
import com.filament.sense.ui.screen.settings.DeviceSettingsPage
import com.filament.sense.ui.screen.settings.DeviceSettingsScreen
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.filament.sense.ui.screen.home.HomeScreen
import com.filament.sense.ui.screen.printer.PrinterScreen
import com.filament.sense.ui.screen.scan.ScanScreen
import com.filament.sense.ui.screen.settings.SettingsScreen
import com.filament.sense.ui.screen.spool.SpoolDetailScreen
import com.filament.sense.ui.screen.spools.SpoolCreateScreen
import com.filament.sense.ui.screen.spools.SpoolEditScreen
import com.filament.sense.ui.screen.spools.SpoolListScreen

sealed class Screen(val route: String) {
    object Home       : Screen("home")
    object Scan       : Screen("scan")
    object SpoolList  : Screen("spools")
    object SpoolDetail : Screen("spools/{id}") {
        fun createRoute(id: Int) = "spools/$id"
    }
    object SpoolEdit : Screen("spools/{id}/edit") {
        fun createRoute(id: Int) = "spools/$id/edit"
    }
    object SpoolCreate : Screen("spools/create")
    object Printer     : Screen("printer")
    object Settings    : Screen("settings")
    object DeviceSettings : Screen("settings/device") {
        const val PAGE_ROUTE = "settings/device/{page}"
        fun pageRoute(page: DeviceSettingsPage) = "settings/device/${page.name}"
    }
    object Calibration : Screen("settings/calibration")
    object Environment : Screen("environment")
    object Power : Screen("power")
}

/**
 * Перехід між вкладками нижньої навігації: одна копія кожної вкладки в стеку, «Назад» веде
 * на стартовий екран, стан вкладки (і її ViewModel) зберігається між перемиканнями.
 */
fun NavController.navigateToTab(route: String) {
    val start = graph.findStartDestination()
    if (start.route == route) {
        // The start tab owns screens opened from it (e.g. a spool from Home): restoring its saved
        // state brought that screen back instead of Home. Going to the start tab means its root.
        if (!popBackStack(start.id, inclusive = false)) navigate(route)
        return
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun NavGraph(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.Home.route,
) {
    Box(modifier = Modifier.fillMaxSize()) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
    ) {
        composable(Screen.Home.route) {
            HomeScreen(navController = navController)
        }
        composable(Screen.Scan.route) {
            ScanScreen(navController = navController)
        }
        composable(Screen.SpoolList.route) {
            SpoolListScreen(navController = navController)
        }
        composable(
            route = Screen.SpoolDetail.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) { backStackEntry ->
            val id = backStackEntry.arguments?.getInt("id") ?: 0
            SpoolDetailScreen(id = id, navController = navController)
        }
        composable(Screen.SpoolCreate.route) {
            SpoolCreateScreen(navController = navController)
        }
        composable(
            route = Screen.SpoolEdit.route,
            arguments = listOf(navArgument("id") { type = NavType.IntType }),
        ) {
            SpoolEditScreen(navController = navController)
        }
        composable(Screen.Printer.route) {
            PrinterScreen(navController = navController)
        }
        composable(Screen.Settings.route) {
            SettingsScreen(navController = navController)
        }
        composable(Screen.DeviceSettings.route) {
            DeviceSettingsScreen(navController = navController)
        }
        composable(Screen.DeviceSettings.PAGE_ROUTE) { entry ->
            val name = entry.arguments?.getString("page")
            DeviceSettingsScreen(
                navController = navController,
                page = DeviceSettingsPage.entries.firstOrNull { it.name == name },
            )
        }
        composable(Screen.Calibration.route) {
            CalibrationScreen(navController = navController)
        }
        composable(Screen.Environment.route) {
            EnvironmentScreen(navController = navController)
        }
        composable(Screen.Power.route) {
            PowerScreen(navController = navController)
        }
    }
    DeviceEventHost(navController = navController)
    }
}
