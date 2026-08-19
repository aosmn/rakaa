package com.rakaa.wear.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.rakaa.wear.debug.debugRoutes
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.ui.screens.HistoryScreen
import com.rakaa.wear.ui.screens.OnboardingScreen
import com.rakaa.wear.ui.screens.SessionScreen
import com.rakaa.wear.ui.screens.SettingsScreen
import com.rakaa.wear.ui.screens.StartScreen
import com.rakaa.wear.ui.screens.SummaryScreen

@Composable
fun RakaaNavHost(tilePrayerTypeExtra: String? = null) {
    val navController = rememberSwipeDismissableNavController()
    // m4-03: lands directly back on the live Session screen if one's already
    // running (e.g. Ongoing Activity tap after the OS backgrounded the
    // Activity), instead of always starting cold on Start.
    val startupViewModel: AppStartupViewModel = hiltViewModel()
    val startDestination = startDestination(startupViewModel.startDestination, tilePrayerTypeExtra)

    // m4-02: swipe-to-dismiss is blocked specifically on the Session screen --
    // Ongoing Activity (m4-03) is the intended recovery path instead, per
    // PLAN.md's UI table. Tracked reactively (not a one-time check) since the
    // same NavHost instance lives across the whole back stack's lifetime.
    val currentBackStackEntry by
        navController.currentBackStackEntryFlow.collectAsState(initial = navController.currentBackStackEntry)
    val userSwipeEnabled = currentBackStackEntry?.destination?.route != RakaaDestination.Session.route

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = startDestination,
        userSwipeEnabled = userSwipeEnabled,
    ) {
        composable(RakaaDestination.Start.route) {
            StartScreen(
                onSelectPrayer = { prayerType -> navController.navigate(sessionRoute(prayerType)) },
                onNavigate = { destination -> navController.navigate(destination.route) },
            )
        }
        composable(
            route = RakaaDestination.Session.route,
            // The Bundle populated here is what hiltViewModel()'s SavedStateHandle reads inside
            // SessionViewModel -- the composable itself doesn't need to re-parse this argument.
            arguments = listOf(navArgument(ARG_PRAYER_TYPE) { type = NavType.StringType }),
        ) {
            SessionScreen(
                onSessionEnded = { rakaaCount, sajdaCount, durationSeconds ->
                    navController.navigate(summaryRoute(rakaaCount, sajdaCount, durationSeconds)) {
                        popUpTo(RakaaDestination.Start.route)
                    }
                },
            )
        }
        composable(
            route = RakaaDestination.Summary.route,
            arguments =
                listOf(
                    navArgument(ARG_RAKAA_COUNT) { type = NavType.IntType },
                    navArgument(ARG_SAJDA_COUNT) { type = NavType.IntType },
                    navArgument(ARG_DURATION_SECONDS) { type = NavType.LongType },
                ),
        ) { backStackEntry ->
            SummaryScreen(
                rakaaCount = backStackEntry.arguments?.getInt(ARG_RAKAA_COUNT) ?: 0,
                sajdaCount = backStackEntry.arguments?.getInt(ARG_SAJDA_COUNT) ?: 0,
                durationSeconds = backStackEntry.arguments?.getLong(ARG_DURATION_SECONDS) ?: 0L,
            )
        }
        composable(RakaaDestination.History.route) { HistoryScreen() }
        composable(RakaaDestination.Settings.route) {
            SettingsScreen(onNavigateToCalibration = { navController.navigate(RakaaDestination.Onboarding.route) })
        }
        composable(RakaaDestination.Onboarding.route) {
            OnboardingScreen(onFinished = { navController.popBackStack() })
        }
        debugRoutes(navController)
    }
}

/**
 * m5-05: [tilePrayerTypeExtra] is the quick-start tile's own launch, read
 * from `MainActivity`'s launching Intent (not a nav-graph arg -- there's no
 * `NavHost` yet at this point). Takes [AppStartupViewModel.startDestination]'s
 * plain `String` result rather than the ViewModel itself, deliberately -- a
 * pure function of two strings is directly unit-testable (see
 * `RakaaNavHostTest`) without needing a real ViewModel/Hilt/SessionRepository
 * in the test, and that ViewModel's own already-tested "already running"
 * logic (m4-03) stays completely untouched by this story.
 *
 * A real running session ([runningSessionDestination] not already
 * [RakaaDestination.Start]'s route) always wins over a fresh tile tap -- both
 * land on a session route either way, but preferring the live one reflects
 * the app's true current state rather than silently discarding it.
 *
 * `internal`, not `private`, purely so the test above can call it directly.
 */
internal fun startDestination(
    runningSessionDestination: String,
    tilePrayerTypeExtra: String?,
): String =
    if (runningSessionDestination != RakaaDestination.Start.route) {
        runningSessionDestination
    } else {
        tilePrayerTypeExtra
            ?.let { runCatching { PrayerType.valueOf(it) }.getOrNull() }
            ?.let(::sessionRoute)
            ?: RakaaDestination.Start.route
    }
