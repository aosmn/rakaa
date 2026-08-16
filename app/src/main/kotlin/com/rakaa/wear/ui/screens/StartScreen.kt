package com.rakaa.wear.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipBorder
import androidx.wear.compose.material.ChipColors
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.dialog.Dialog
import com.rakaa.wear.BuildConfig
import com.rakaa.wear.ambient.AmbientDisplayCheck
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
 * Requested before starting a session, opportunistically (never a hard gate —
 * a denial just keeps today's existing degraded-but-functional behavior):
 * - `ACTIVITY_RECOGNITION` (m5-06): lets `SessionService` pick the `health`
 *   FGS type instead of `dataSync`, which has a shared 6h/24h running budget
 *   that can silently kill a real session once exhausted.
 * - `POST_NOTIFICATIONS` (m4-03 addendum): without it, the session's
 *   foreground notification — and therefore the Ongoing Activity data
 *   embedded in it (m4-03) — is silently suppressed by the OS. Found
 *   on-device: `dumpsys notification` showed `numPostedByApp=0` despite the
 *   app enqueuing one on every session start, and the Ongoing Activity
 *   indicator never appeared. `m3-01` originally flagged this permission's
 *   absence as a cosmetic-only gap ("the notification might not display");
 *   it's actually load-bearing for `m4-03`'s entire feature.
 */
private val sessionPermissions =
    arrayOf(Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS)

private const val PREFS_NAME = "rakaa_prefs"
private const val KEY_AOD_NOTICE_SHOWN = "aod_notice_shown"

/** Narrower than the old full-width chips, and the same for every one of them, deliberately. */
private val ChipWidth = 140.dp

/** Vertical gap between chips, both in the main list and stacked inside a dialog. */
private val ChipSpacing = 8.dp

/**
 * `Chip`'s label slot is a `RowScope`, which left-aligns a bare [Text] by
 * default (it doesn't stretch to fill the chip on its own) -- `fillMaxWidth`
 * plus [TextAlign.Center] is what actually centers it within the chip.
 */
@Composable
private fun ChipLabel(text: String) {
    Text(text = text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

/**
 * Black fill, gold outline/text — [MaterialTheme.colors.primary] is
 * `RakaaTheme`'s gold, itself read from the app icon's own color
 * (`ic_launcher_foreground` in `colors.xml`), not a separate literal here.
 * One shared pair of helpers rather than repeating `colors =`/`border =` at
 * every one of this screen's `Chip` call sites.
 */
@Composable
private fun goldOutlineChipColors(): ChipColors =
    ChipDefaults.chipColors(backgroundColor = Color.Black, contentColor = MaterialTheme.colors.primary)

@Composable
private fun goldOutlineChipBorder(): ChipBorder =
    ChipDefaults.outlinedChipBorder(
        borderColor = MaterialTheme.colors.primary,
    )

/**
 * Manual prayer selection (m3-03 AC1) — a plain chip list, not a rotary crown
 * picker; that polish is explicitly out of scope for this story.
 */
@Composable
fun StartScreen(
    onSelectPrayer: (PrayerType) -> Unit,
    onNavigate: (RakaaDestination) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val preferences = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var pendingPrayerType by remember { mutableStateOf<PrayerType?>(null) }
    var showRationale by remember { mutableStateOf(false) }
    var showAodNotice by remember { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            // Proceed either way -- SessionService's dataSync fallback and a
            // suppressed notification are both handled gracefully elsewhere (no
            // crash, just reduced reliability/visibility); these requests are
            // purely opportunistic, never a hard gate.
            pendingPrayerType?.let(onSelectPrayer)
            pendingPrayerType = null
        }

    fun missingSessionPermissions(): List<String> =
        sessionPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }

    fun proceedPastAodCheck(prayerType: PrayerType) {
        val missing = missingSessionPermissions()
        val showRationaleFirst =
            activity != null &&
                missing.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        when {
            missing.isEmpty() -> onSelectPrayer(prayerType)
            showRationaleFirst -> {
                pendingPrayerType = prayerType
                showRationale = true
            }
            else -> {
                pendingPrayerType = prayerType
                permissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    // m4-06: sequenced *before* the permission flow -- an independent, purely
    // informational gate (nothing to grant, no launcher involved), shown at
    // most once (persisted), then falls through to the same flow as before.
    fun requestSessionStart(prayerType: PrayerType) {
        val alreadySeen = preferences.getBoolean(KEY_AOD_NOTICE_SHOWN, false)
        if (!alreadySeen && !AmbientDisplayCheck.isEnabled(context)) {
            pendingPrayerType = prayerType
            showAodNotice = true
        } else {
            proceedPastAodCheck(prayerType)
        }
    }

    AodNoticeDialog(
        showDialog = showAodNotice,
        onDismiss = {
            showAodNotice = false
            preferences.edit().putBoolean(KEY_AOD_NOTICE_SHOWN, true).apply()
            pendingPrayerType?.let(::proceedPastAodCheck)
        },
    )

    SessionPermissionsRationaleDialog(
        showDialog = showRationale,
        onGrant = {
            showRationale = false
            permissionLauncher.launch(missingSessionPermissions().toTypedArray())
        },
        onSkip = {
            showRationale = false
            pendingPrayerType?.let(onSelectPrayer)
            pendingPrayerType = null
        },
    )

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(ChipSpacing),
    ) {
        item { Text(text = "Rakaa") }
        items(selectablePrayers) { prayerType ->
            Chip(
                onClick = { requestSessionStart(prayerType) },
                label = { ChipLabel(prayerType.displayName()) },
                colors = goldOutlineChipColors(),
                border = goldOutlineChipBorder(),
                modifier = Modifier.width(ChipWidth),
            )
        }
        items(navigableFromStart) { destination ->
            Chip(
                onClick = { onNavigate(destination) },
                label = { ChipLabel(destination.name) },
                colors = goldOutlineChipColors(),
                border = goldOutlineChipBorder(),
                modifier = Modifier.width(ChipWidth),
            )
        }
    }
}

/** One-line rationale (m5-06 AC4), shown only on a second request attempt, mirroring m5-02's DND messaging pattern. */
@Composable
private fun SessionPermissionsRationaleDialog(
    showDialog: Boolean,
    onGrant: () -> Unit,
    onSkip: () -> Unit,
) {
    Dialog(showDialog = showDialog, onDismissRequest = onSkip) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(ChipSpacing, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = "Activity and notification permissions help your session run reliably and stay visible.")
            Chip(
                onClick = onGrant,
                label = { ChipLabel("Grant") },
                colors = goldOutlineChipColors(),
                border = goldOutlineChipBorder(),
                modifier = Modifier.width(ChipWidth),
            )
            Chip(
                onClick = onSkip,
                label = { ChipLabel("Not now") },
                colors = goldOutlineChipColors(),
                border = goldOutlineChipBorder(),
                modifier = Modifier.width(ChipWidth),
            )
        }
    }
}

/**
 * m4-06: purely informational, no "grant" action -- the app cannot turn
 * Always-On Display on itself (no runtime-grantable permission for it), so
 * there's nothing to offer beyond explaining what to look for.
 */
@Composable
private fun AodNoticeDialog(
    showDialog: Boolean,
    onDismiss: () -> Unit,
) {
    Dialog(showDialog = showDialog, onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(ChipSpacing, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text =
                    "Always-on display is off, so the glance numeral won't show during prayer. " +
                        "Turn it on from Settings → Display if you'd like it.",
            )
            Chip(
                onClick = onDismiss,
                label = { ChipLabel("Got it") },
                colors = goldOutlineChipColors(),
                border = goldOutlineChipBorder(),
                modifier = Modifier.width(ChipWidth),
            )
        }
    }
}

private fun PrayerType.displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }
