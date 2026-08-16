package com.rakaa.wear.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.dialog.Dialog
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
 *
 * Requests `ACTIVITY_RECOGNITION` before starting a session (m5-06), so
 * `SessionService`'s already-correct FGS-type selection (m3-01) can actually
 * pick `health` instead of always falling back to `dataSync` — which has a
 * shared 6h/24h running budget that can silently kill a real session once
 * exhausted (found on-device during m4-01's testing, see m5-06's story
 * notes). A denial still starts the session via that existing fallback —
 * this request is purely opportunistic, never a hard gate.
 */
@Composable
fun StartScreen(
    onSelectPrayer: (PrayerType) -> Unit,
    onNavigate: (RakaaDestination) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var pendingPrayerType by remember { mutableStateOf<PrayerType?>(null) }
    var showRationale by remember { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Proceed either way -- SessionService's dataSync fallback already handles
            // denial gracefully; this request only exists to give it the chance to use
            // the health type instead when granted.
            pendingPrayerType?.let(onSelectPrayer)
            pendingPrayerType = null
        }

    fun requestSessionStart(prayerType: PrayerType) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        val showRationaleFirst =
            activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACTIVITY_RECOGNITION)
        when {
            granted -> onSelectPrayer(prayerType)
            showRationaleFirst -> {
                pendingPrayerType = prayerType
                showRationale = true
            }
            else -> {
                pendingPrayerType = prayerType
                permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
    }

    ActivityRecognitionRationaleDialog(
        showDialog = showRationale,
        onGrant = {
            showRationale = false
            permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        },
        onSkip = {
            showRationale = false
            pendingPrayerType?.let(onSelectPrayer)
            pendingPrayerType = null
        },
    )

    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "Rakaa") }
        items(selectablePrayers) { prayerType ->
            Chip(
                onClick = { requestSessionStart(prayerType) },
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

/** One-line rationale (m5-06 AC4), shown only on a second request attempt, mirroring m5-02's DND messaging pattern. */
@Composable
private fun ActivityRecognitionRationaleDialog(
    showDialog: Boolean,
    onGrant: () -> Unit,
    onSkip: () -> Unit,
) {
    Dialog(showDialog = showDialog, onDismissRequest = onSkip) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "Activity permission helps your session keep running reliably during long prayers.")
            Chip(onClick = onGrant, label = { Text(text = "Grant") }, colors = ChipDefaults.primaryChipColors())
            Chip(onClick = onSkip, label = { Text(text = "Not now") }, colors = ChipDefaults.secondaryChipColors())
        }
    }
}

private fun PrayerType.displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }
