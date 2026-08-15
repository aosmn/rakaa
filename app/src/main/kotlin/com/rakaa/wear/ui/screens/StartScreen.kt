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
import com.rakaa.wear.navigation.RakaaDestination

private val navigableFromStart =
    buildList {
        add(RakaaDestination.Session)
        add(RakaaDestination.Summary)
        add(RakaaDestination.History)
        add(RakaaDestination.Settings)
        add(RakaaDestination.Onboarding)
        // Debug-only entry point; the screen it navigates to doesn't exist in release
        // builds at all (see app/src/debug), this just keeps it from being reachable.
        if (BuildConfig.DEBUG) add(RakaaDestination.TraceRecorder)
    }

@Composable
fun StartScreen(onNavigate: (RakaaDestination) -> Unit) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "Rakaa") }
        items(navigableFromStart) { destination ->
            Chip(
                onClick = { onNavigate(destination) },
                label = { Text(text = destination.name) },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
    }
}
