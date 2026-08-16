package com.rakaa.wear.debug

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Text
import com.rakaa.wear.ui.components.RakaaChip

/**
 * Debug-only: starts/stops [VibrationTestService], which then vibrates every
 * 5s on its own regardless of what this screen (or the Activity) does next --
 * the actual point of the tool is to walk away, let the screen go dark, and
 * confirm you can still feel it. `running` is tracked locally rather than
 * read back from the service (this tool doesn't need that precision -- it's
 * a fire-and-forget start/stop, and the service is idempotent either way).
 */
@Composable
fun VibrationTestScreen() {
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "Vibration test")
        Text(text = if (running) "Running -- pulses every 5s" else "Stopped")

        if (running) {
            RakaaChip(
                text = "Stop",
                onClick = {
                    context.stopService(Intent(context, VibrationTestService::class.java))
                    running = false
                },
            )
        } else {
            RakaaChip(
                text = "Start",
                onClick = {
                    context.startForegroundService(Intent(context, VibrationTestService::class.java))
                    running = true
                },
            )
        }
    }
}
