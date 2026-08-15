package com.rakaa.wear.debug

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.wear.compose.navigation.composable
import com.rakaa.wear.navigation.RakaaDestination

/** Registers the trace-recorder route. Exists only in debug builds — see the release counterpart. */
fun NavGraphBuilder.debugRoutes(navController: NavHostController) {
    composable(RakaaDestination.TraceRecorder.route) {
        TraceRecorderScreen(onDone = { navController.popBackStack() })
    }
}
