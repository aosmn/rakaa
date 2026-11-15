package com.rakaa.mobile.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.rakaa.mobile.setup.SetupScreen

@Composable
fun RakaaNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = RakaaDestination.Setup.route) {
        composable(RakaaDestination.Setup.route) { SetupScreen() }
    }
}
