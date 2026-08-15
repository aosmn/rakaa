package com.rakaa.wear.navigation

import androidx.compose.runtime.Composable
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.rakaa.wear.debug.debugRoutes
import com.rakaa.wear.ui.screens.HistoryScreen
import com.rakaa.wear.ui.screens.OnboardingScreen
import com.rakaa.wear.ui.screens.SessionScreen
import com.rakaa.wear.ui.screens.SettingsScreen
import com.rakaa.wear.ui.screens.StartScreen
import com.rakaa.wear.ui.screens.SummaryScreen

@Composable
fun RakaaNavHost() {
    val navController = rememberSwipeDismissableNavController()

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = RakaaDestination.Start.route,
    ) {
        composable(RakaaDestination.Start.route) {
            StartScreen(onNavigate = { destination -> navController.navigate(destination.route) })
        }
        composable(RakaaDestination.Session.route) { SessionScreen() }
        composable(RakaaDestination.Summary.route) { SummaryScreen() }
        composable(RakaaDestination.History.route) { HistoryScreen() }
        composable(RakaaDestination.Settings.route) { SettingsScreen() }
        composable(RakaaDestination.Onboarding.route) { OnboardingScreen() }
        debugRoutes(navController)
    }
}
