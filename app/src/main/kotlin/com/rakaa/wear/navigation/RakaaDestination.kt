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

    /**
     * Debug-only (see app/src/debug); the route exists here so Start can reference
     * it, but the screen it points to does not compile into release builds.
     */
    TraceRecorder("trace_recorder"),
}
