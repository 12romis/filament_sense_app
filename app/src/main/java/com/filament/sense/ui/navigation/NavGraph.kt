package com.filament.sense.ui.navigation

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
}

/**
 * Перехід між вкладками нижньої навігації: одна копія кожної вкладки в стеку, «Назад» веде
 * на стартовий екран, стан вкладки (і її ViewModel) зберігається між перемиканнями.
 */
fun NavController.navigateToTab(route: String) {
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
    }
}
