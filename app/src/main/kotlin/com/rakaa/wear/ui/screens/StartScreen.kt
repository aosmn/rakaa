package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.rakaa.wear.navigation.RakaaDestination

private val navigableFromStart =
    listOf(
        RakaaDestination.Session,
        RakaaDestination.Summary,
        RakaaDestination.History,
        RakaaDestination.Settings,
        RakaaDestination.Onboarding,
    )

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
