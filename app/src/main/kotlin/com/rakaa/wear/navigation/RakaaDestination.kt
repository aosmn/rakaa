package com.rakaa.wear.navigation

/**
 * Route names for [RakaaNavHost]. Screen names match the UI table in
 * PLAN.md §3; Onboarding is the calibration wizard entry point.
 */
enum class RakaaDestination(
    val route: String,
) {
    Start("start"),
    Session("session"),
    Summary("summary"),
    History("history"),
    Settings("settings"),
    Onboarding("onboarding"),
}
