package com.musk.dex2c.navigation

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.musk.dex2c.ui.screens.*

/**
 * Navigation routes for the app
 */
sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Dex2C : Screen("dex2c")
    data object History : Screen("history")
    data object FilterBuilder : Screen("filter_builder")
    data object About : Screen("about")
    data object Status : Screen("status/{jobId}") {
        fun createRoute(jobId: String) = "status/$jobId"
    }
}

/**
 * Main navigation graph
 */
@SuppressLint("UnrememberedGetBackStackEntry")
@Composable
fun Dex2CNavGraph() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Home.route
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                onFunctionClick = { functionId ->
                    when (functionId) {
                        "dex2c" -> navController.navigate(Screen.Dex2C.route)
                        "history" -> navController.navigate(Screen.History.route)
                        "about" -> navController.navigate(Screen.About.route)
                        // Add other functions here as implemented
                    }
                },
                onNavigateToHistory = {
                    navController.navigate(Screen.History.route)
                }
            )
        }

        composable(Screen.Dex2C.route) {
            MainScreen(
                onNavigateToStatus = { jobId ->
                    navController.navigate(Screen.Status.createRoute(jobId))
                },
                onNavigateToFilterBuilder = { currentFilter ->
                    // Navigate to filter builder with current filter
                    // In a more complex app, you'd pass this as navigation arguments
                    navController.navigate(Screen.FilterBuilder.route)
                }
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToStatus = { jobId ->
                    navController.navigate(Screen.Status.createRoute(jobId))
                }
            )
        }

        composable(Screen.FilterBuilder.route) {
            // Access Dex2CViewModel from the back stack to get current filter and selected APK
            val dex2CViewModel: com.musk.dex2c.ui.viewmodels.Dex2CViewModel = hiltViewModel(
                navController.getBackStackEntry(Screen.Dex2C.route)
            )

            val currentFilter by dex2CViewModel.processingOptions.collectAsState()
            val selectedApkFile by dex2CViewModel.selectedFile.collectAsState()

            FilterBuilderScreen(
                currentFilter = currentFilter.filter ?: "",
                selectedApkFile = selectedApkFile,
                onSaveFilter = { filterString ->
                    dex2CViewModel.updateFilter(filterString)
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.About.route) {
            AboutScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(Screen.Status.route) { backStackEntry ->
            val jobId = backStackEntry.arguments?.getString("jobId") ?: ""
            StatusScreen(
                jobId = jobId,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}
