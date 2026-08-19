package com.rakaa.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.rakaa.wear.session.SessionState
import com.rakaa.wear.session.SessionViewModel

/**
 * `DESIGN-WEAROS.md` §2: "Touch is disabled for the whole session... Only the
 * hardware button interacts." [consumeAllTouches] (m4-02) swallows every
 * pointer event landing anywhere on this screen, in both ambient and
 * interactive mode — sleeve/mat/sujood contact must never trigger anything.
 *
 * A session now only ever ends server-side (m4-04's `SessionEndDetector`:
 * walk-away, hardware button, or inactivity timeout, all of which stop
 * `SessionService` itself) — there is no on-screen way to end one anymore,
 * per `DESIGN-WEAROS.md`'s "only the hardware button interacts." The
 * `LaunchedEffect` below watches [SessionViewModel.state] for the
 * `Running` → `NotRunning` transition and, once seen, calls [onSessionEnded]
 * with [SessionViewModel.buildEndedSummary]'s captured numbers — the actual
 * navigation-to-Summary trigger, now driven by that transition instead of a
 * touch handler.
 *
 * Swipe-to-dismiss is blocked at the `NavHost` level instead of here (see
 * `RakaaNavHost`'s `userSwipeEnabled`), since that gesture is owned by
 * `SwipeDismissableNavHost`'s own box, outside this composable's tree.
 *
 * A thin bottom-edge strip is deliberately exempt from [consumeAllTouches] —
 * a long-press there calls [SessionViewModel.triggerManualEnd] (m4-04
 * addendum, `PLAN.md` §6 risk 3's documented fallback: on this real OEM, the
 * hardware stem button never reaches `MainActivity.onKeyDown` at all, it's
 * intercepted as a system back-gesture first). Long-press only, not a tap —
 * filters brief incidental sujood/mat contact; a plain tap in that zone is
 * recognized and silently does nothing. Marked with [ManualEndZoneIndicator],
 * a short static bar — a real user found the zone genuinely undiscoverable
 * with no mark at all, so a minimal affordance won out over the
 * fully-invisible posture other elements on this screen use. Colored in the
 * app icon's own gold (`RakaaTheme`'s `colors.primary`, on request, in place
 * of an initial dimmer gray) rather than [AmbientDimColor] — small enough
 * (20dp × 2dp) that its brighter, saturated color is a reasonable trade for
 * a clearer affordance, but it's a genuinely brighter static element than
 * the dim numeral, not an identical burn-in profile to it. Present in both
 * ambient and interactive mode, same as the zone itself.
 *
 * Ambient handling (m4-01) uses `androidx.wear.compose.foundation`'s
 * [rememberAmbientModeManager]/[AmbientMode], not the `AmbientLifecycleObserver`
 * / Horologist `AmbientAware` `PLAN.md` §3 names — neither is actually available
 * (Horologist 0.8.4-alpha ships no `compose.ambient` package at all, and
 * `androidx.wear.ambient.AmbientLifecycleObserver` isn't a project dependency).
 * `compose-foundation` (already a dependency) provides the same intent — a
 * [Composable] ambient/interactive signal plus a system-tick hook — via
 * Google's current documented approach for Compose apps. See that story's
 * notes for why AC3's "explicit invalidation on `RakaaCompleted`" isn't
 * achievable with it: there is no app-triggerable early-redraw API here, only
 * [AmbientTickEffect]'s system-scheduled (~once/minute) callback.
 */
@Composable
fun SessionScreen(
    onSessionEnded: (rakaaCount: Int, sajdaCount: Int, durationSeconds: Long) -> Unit,
    viewModel: SessionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val running = state as? SessionState.Running
    val ambientDimGray by viewModel.ambientDimGray.collectAsStateWithLifecycle()

    val ambientModeManager = rememberAmbientModeManager()
    ambientModeManager.AmbientTickEffect {
        // No action needed: the ambient numeral below reads `state` directly (a
        // live StateFlow collection, not a value captured at ambient-entry), so
        // whatever count is current gets drawn whenever the system grants this
        // tick a chance to redraw.
    }

    LaunchedEffect(Unit) {
        // A second, independent collector on the same StateFlow (fine -- it's
        // hot/shared) purely for this one-shot side effect, separate from the
        // `collectAsStateWithLifecycle` collection above that drives rendering.
        var wasRunning = false
        viewModel.state.collect { current ->
            when (current) {
                is SessionState.Running -> wasRunning = true
                // Ignore the very first NotRunning at composition (before any
                // Running was ever observed) -- that's "not started yet", not
                // "just ended".
                SessionState.NotRunning ->
                    if (wasRunning) {
                        val summary = viewModel.buildEndedSummary()
                        onSessionEnded(summary.rakaaCount, summary.sajdaCount, summary.durationSeconds)
                    }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().consumeAllTouches()) {
            SessionDisplay(
                rakaaCount = running?.rakaaCount ?: 0,
                sajdasInCurrentRakaa = running?.sajdasInCurrentRakaa ?: 0,
                ambient = ambientModeManager.currentAmbientMode is AmbientMode.Ambient,
                ambientDimGray = ambientDimGray,
            )
        }

        // Declared after (renders on top of) the touch-locked content above,
        // so it wins hit-testing within its own bounds instead of the lock
        // beneath it ever seeing these touches.
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(ManualEndZoneHeight)
                    .pointerInput(Unit) {
                        detectTapGestures(onLongPress = { viewModel.triggerManualEnd() })
                    },
            contentAlignment = Alignment.BottomCenter,
        ) {
            ManualEndZoneIndicator()
        }
    }
}

private val ManualEndZoneHeight = 32.dp

/**
 * The bottom-edge fallback zone's only visual trace: a short, static bar in
 * [MaterialTheme.colors.primary] — `RakaaTheme`'s gold, itself read from the
 * app icon's own color, not a separate literal picked here. Originally a
 * dim, low-contrast gray (deliberately dimmer than the numeral, to stay
 * secondary); switched to the icon's gold on request, for a clearer,
 * on-brand affordance instead. Decoration only, no `pointerInput` of its
 * own — the zone `Box` it sits inside already owns hit-testing for the
 * whole strip.
 */
@Composable
private fun ManualEndZoneIndicator() {
    Box(
        modifier =
            Modifier
                .padding(bottom = ManualEndZoneIndicatorBottomPadding)
                .width(ManualEndZoneIndicatorWidth)
                .height(ManualEndZoneIndicatorThickness)
                .background(MaterialTheme.colors.primary),
    )
}

private val ManualEndZoneIndicatorBottomPadding = 6.dp
private val ManualEndZoneIndicatorWidth = 20.dp
private val ManualEndZoneIndicatorThickness = 2.dp

/**
 * Swallows every pointer event at [PointerEventPass.Initial] -- on the way
 * *down* the tree, before any child composable (or a future one added later)
 * ever sees it, rather than relying on there being no clickable element left
 * to rely on. Never completes, matching the screen's own lifetime.
 */
private fun Modifier.consumeAllTouches(): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
    }

/**
 * The one persistent session display (m5-09) -- rendered identically in
 * ambient and interactive mode, differing only in color/brightness, so the
 * numeral+dots no longer visibly change layout on every ambient⇄interactive
 * transition the way this screen's old separate `"N" / "rakaa"` interactive
 * text did (found on real use, 2026-08-18; see this story's notes). One dim
 * numeral, two small sajda-progress dots below it, nothing else -- no label,
 * no chip, no animation, per `DESIGN-WEAROS.md` §2.
 *
 * [ambient] selects both the palette and which color [ambientDimGray]
 * actually drives: true black background + the persisted dim-gray setting
 * (m5-07, `SessionViewModel.ambientDimGray`; unchanged default 0xFF666666)
 * in ambient, or the app's own themed near-black background + full-brightness
 * `onBackground` in interactive -- never a mix of the two. The dots floor
 * ambient brightness at [MIN_DOT_GRAY] (m5-07 on-device follow-up,
 * 2026-08-17) -- deliberately decoupled from the numeral's own dimness so a
 * worshipper who picks the dimmest numeral preset doesn't also make the dots
 * unreadable; interactive mode has no such floor to apply since it's already
 * full brightness.
 */
@Composable
private fun SessionDisplay(
    rakaaCount: Int,
    sajdasInCurrentRakaa: Int,
    ambient: Boolean,
    ambientDimGray: Int,
) {
    val numeralColor = if (ambient) ambientDimGray.toDimColor() else MaterialTheme.colors.onBackground
    val dotColor = if (ambient) maxOf(ambientDimGray, MIN_DOT_GRAY).toDimColor() else MaterialTheme.colors.onBackground
    val background = if (ambient) Color.Black else MaterialTheme.colors.background

    Box(
        modifier = Modifier.fillMaxSize().background(background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$rakaaCount",
                color = numeralColor,
                style = MaterialTheme.typography.display1.copy(fontSize = NumeralFontSize),
            )
            SajdaDots(filledCount = sajdasInCurrentRakaa, color = dotColor)
        }
    }
}

/**
 * Two dots reading `sajdaCount`'s position within the current rakaa (m5-07)
 * -- both empty at the start of a rakaa, one filled after the first sajda,
 * both filled after the second, resetting on `RakaaCompleted`
 * (`SessionState.Running.sajdasInCurrentRakaa` does the actual resetting;
 * this composable just renders whatever count it's given). Static, no
 * animation, per the ambient screen's own rule -- an "empty" dot is the same
 * [color] at reduced alpha, not a different shape/outline, matching the
 * haptics side's own "same signal, different intensity" texture-differentiation
 * approach rather than introducing a second visual language.
 *
 * [DotSize] (24.dp, up through 6.dp -> 10.dp -> 16.dp across three real
 * on-device passes) and [EMPTY_DOT_ALPHA] (0.45f, up from an original 0.25f)
 * were raised after a real on-device report that the original values read
 * as "almost invisible" at arm's-length glance distance -- see this story's
 * on-device finding. [NumeralFontSize] was added in the second pass, for a
 * bigger-font request alongside the dots; the third pass, still too small,
 * bumped [DotSize] again on its own -- the numeral read fine by then.
 */
@Composable
private fun SajdaDots(
    filledCount: Int,
    color: Color,
) {
    Row(
        modifier = Modifier.padding(top = DotsTopPadding),
        horizontalArrangement = Arrangement.spacedBy(DotSpacing),
    ) {
        repeat(SAJDAS_PER_RAKAA) { index ->
            Box(
                modifier =
                    Modifier
                        .size(DotSize)
                        .background(
                            color = if (index < filledCount) color else color.copy(alpha = EMPTY_DOT_ALPHA),
                            shape = CircleShape,
                        ),
            )
        }
    }
}

private const val SAJDAS_PER_RAKAA = 2
private const val EMPTY_DOT_ALPHA = 0.45f
private val DotSize = 24.dp
private val DotSpacing = 14.dp
private val DotsTopPadding = 12.dp

// Explicit override of MaterialTheme.typography.display1's own default
// (40.sp) -- a second real on-device request, after the dots pass above,
// specifically for a bigger numeral. `display1` is already Wear Compose
// Material's largest built-in style, so bumping it needs an explicit
// fontSize rather than swapping to a different named style.
private val NumeralFontSize = 60.sp

// Floor for dot brightness, decoupled from the numeral's own configurable
// dimness (m5-07 on-device follow-up) -- matches AppSettings.DEFAULT_AMBIENT_DIM_GRAY
// (the "Medium" preset) so the dimmest numeral preset ("Dim", 0x33) can't also
// drag the dots down to a barely-perceivable gray. Not re-derived from that
// constant (settings-domain, private to its own file) -- same "matches but
// doesn't depend on" posture AppSettings.DEFAULT_AMBIENT_DIM_GRAY's own doc
// comment already takes in the other direction, toward this file.
private const val MIN_DOT_GRAY = 0x66

/**
 * The receiver is the persisted 0-255 gray channel value
 * (`AppSettings.ambientDimGray`) -- same value on all three channels, full alpha.
 */
private fun Int.toDimColor(): Color = Color(red = this, green = this, blue = this)
