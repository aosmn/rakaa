package com.rakaa.wear.navigation

import com.rakaa.wear.detection.PrayerType

const val ARG_PRAYER_TYPE = "prayerType"
const val ARG_RAKAA_COUNT = "rakaaCount"
const val ARG_SAJDA_COUNT = "sajdaCount"
const val ARG_DURATION_SECONDS = "durationSeconds"

/**
 * m5-05: set on the launch [android.content.Intent] by the quick-start
 * tile's `LaunchAction` (`RakaaTileService`), read by [RakaaNavHost] via
 * `MainActivity`'s own launching `intent` (not a nav-graph arg — this is
 * read once, before any `NavHost` exists, to pick its `startDestination`).
 * Lives here rather than on `RakaaTileService` itself since this is the
 * consuming side of the contract, matching [ARG_PRAYER_TYPE]'s own
 * "constant lives with the reader" precedent.
 */
const val EXTRA_TILE_PRAYER_TYPE = "com.rakaa.wear.EXTRA_TILE_PRAYER_TYPE"

/**
 * Route names for [RakaaNavHost]. Screen names match the UI table in
 * PLAN.md §3; Onboarding is the calibration wizard entry point.
 *
 * Session and Summary are parameterized (m3-03): Session needs to know which
 * prayer was selected, Summary needs the session's final counts and duration
 * — captured by the caller, not re-read from [com.rakaa.wear.session.SessionRepository]
 * after the fact, since [com.rakaa.wear.session.SessionService.onDestroy] resets
 * that back to `NotRunning`. [route] stays the raw template `NavHost` registers
 * against; use the matching `xRoute(...)` function to build a concrete,
 * navigable route with real values filled in.
 */
enum class RakaaDestination(
    val route: String,
) {
    Start("start"),
    Session("session/{$ARG_PRAYER_TYPE}"),
    Summary("summary/{$ARG_RAKAA_COUNT}/{$ARG_SAJDA_COUNT}/{$ARG_DURATION_SECONDS}"),
    History("history"),
    Settings("settings"),
    Onboarding("onboarding"),

    /**
     * Debug-only (see app/src/debug); the route exists here so Start can reference
     * it, but the screen it points to does not compile into release builds.
     */
    TraceRecorder("trace_recorder"),

    /** Debug-only, same reasoning as [TraceRecorder]. */
    VibrationTest("vibration_test"),
}

fun sessionRoute(prayerType: PrayerType) = "session/${prayerType.name}"

fun summaryRoute(
    rakaaCount: Int,
    sajdaCount: Int,
    durationSeconds: Long,
) = "summary/$rakaaCount/$sajdaCount/$durationSeconds"
