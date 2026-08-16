package com.rakaa.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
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
 * a faint static bar dimmer than the numeral itself — a real user found the
 * zone genuinely undiscoverable with no mark at all, so a minimal affordance
 * won out over the fully-invisible posture other elements on this screen use.
 * Present in both ambient and interactive mode, same as the zone itself; its
 * static position/low luminance carries the same burn-in profile the
 * (already static, already dim) ambient numeral itself already carries — not
 * a new class of risk.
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
            if (ambientModeManager.currentAmbientMode is AmbientMode.Ambient) {
                AmbientSessionContent(rakaaCount = running?.rakaaCount ?: 0)
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(text = "${running?.rakaaCount ?: 0}")
                    Text(text = "rakaa")
                }
            }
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
 * The bottom-edge fallback zone's only visual trace: a short, faint,
 * static bar — deliberately dimmer than [AmbientDimColor] (which draws the
 * numeral, the screen's one actual piece of content) so it reads as a
 * secondary affordance, not competing for attention. Decoration only, no
 * `pointerInput` of its own — the zone `Box` it sits inside already owns
 * hit-testing for the whole strip.
 */
@Composable
private fun ManualEndZoneIndicator() {
    Box(
        modifier =
            Modifier
                .padding(bottom = ManualEndZoneIndicatorBottomPadding)
                .width(ManualEndZoneIndicatorWidth)
                .height(ManualEndZoneIndicatorThickness)
                .background(ManualEndZoneIndicatorColor),
    )
}

private val ManualEndZoneIndicatorBottomPadding = 6.dp
private val ManualEndZoneIndicatorWidth = 20.dp
private val ManualEndZoneIndicatorThickness = 2.dp

@Suppress("MagicNumber") // A single deliberately-faint gray value, dimmer than AmbientDimColor on purpose.
private val ManualEndZoneIndicatorColor = Color(0xFF3A3A3A)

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
 * `DESIGN-WEAROS.md` §2: near-black background, one dim numeral, nothing
 * else -- no label, no chip, no animation. [AmbientDimColor] is deliberately
 * low-luminance; the design doc gives no exact value to match, just "dim".
 */
@Composable
private fun AmbientSessionContent(rakaaCount: Int) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$rakaaCount",
            color = AmbientDimColor,
            style = MaterialTheme.typography.display1,
        )
    }
}

@Suppress("MagicNumber") // A single deliberately-dim gray value, not a series of arbitrary numbers.
private val AmbientDimColor = Color(0xFF666666)
