package com.rakaa.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.AmbientTickEffect
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.rakaa.wear.session.SessionState
import com.rakaa.wear.session.SessionViewModel

/**
 * Touch is not yet consumed/ignored in interactive mode -- that's m4-02.
 *
 * Ambient handling (m4-01) uses `androidx.wear.compose.foundation`'s
 * [rememberAmbientModeManager]/[AmbientMode], not the `AmbientLifecycleObserver`
 * / Horologist `AmbientAware` `PLAN.md` §3 names — neither is actually available
 * (Horologist 0.8.4-alpha ships no `compose.ambient` package at all, and
 * `androidx.wear.ambient.AmbientLifecycleObserver` isn't a project dependency).
 * `compose-foundation` (already a dependency) provides the same intent — a
 * [Composable] ambient/interactive signal plus a system-tick hook — via
 * Google's current documented approach for Compose apps. See this story's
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
            Chip(
                onClick = {
                    val summary = viewModel.endSession()
                    onSessionEnded(summary.rakaaCount, summary.sajdaCount, summary.durationSeconds)
                },
                label = { Text(text = "End session") },
                colors = ChipDefaults.primaryChipColors(),
            )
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
