package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.rakaa.wear.BuildConfig
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.navigation.RakaaDestination

/**
 * Fixed order matches `DESIGN-WEAROS.md`'s rotary picker list. Taraweeh is
 * post-1.0 (`DESIGN-WEAROS.md` §5) — not selectable here.
 */
private val selectablePrayers =
    listOf(PrayerType.FAJR, PrayerType.DHUHR, PrayerType.ASR, PrayerType.MAGHRIB, PrayerType.ISHA, PrayerType.OPEN)

private val navigableFromStart =
    buildList {
        add(RakaaDestination.History)
        add(RakaaDestination.Settings)
        add(RakaaDestination.Onboarding)
        // Debug-only entry point; the screen it navigates to doesn't exist in release
        // builds at all (see app/src/debug), this just keeps it from being reachable.
        if (BuildConfig.DEBUG) add(RakaaDestination.TraceRecorder)
    }

/**
 * Manual prayer selection (m3-03 AC1) — a plain chip list, not a rotary crown
 * picker; that polish is explicitly out of scope for this story.
 */
@Composable
fun StartScreen(
    onSelectPrayer: (PrayerType) -> Unit,
    onNavigate: (RakaaDestination) -> Unit,
) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "Rakaa") }
        items(selectablePrayers) { prayerType ->
            Chip(
                onClick = { onSelectPrayer(prayerType) },
                label = { Text(text = prayerType.displayName()) },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        items(navigableFromStart) { destination ->
            Chip(
                onClick = { onNavigate(destination) },
                label = { Text(text = destination.name) },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
    }
}

private fun PrayerType.displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }
