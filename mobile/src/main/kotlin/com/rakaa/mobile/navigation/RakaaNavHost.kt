package com.rakaa.mobile.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rakaa.mobile.counter.CounterScreen
import com.rakaa.mobile.history.CounterHistoryScreen
import com.rakaa.mobile.settings.AdvancedScreen

@Composable
fun RakaaNavHost() {
    val navController = rememberNavController()
    val back: () -> Unit = { navController.popBackStack() }
    NavHost(navController = navController, startDestination = RakaaDestination.Setup.route) {
        composable(RakaaDestination.Setup.route) {
            CounterScreen(
                onAdvanced = { navController.navigate(RakaaDestination.Advanced.route) },
                onHistory = { navController.navigate(RakaaDestination.History.route) },
            )
        }
        composable(RakaaDestination.Advanced.route) { AdvancedScreen(onBack = back) }
        composable(RakaaDestination.History.route) { CounterHistoryScreen(onBack = back) }
    }
}
