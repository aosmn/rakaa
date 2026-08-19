package com.rakaa.wear.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.dialog.Dialog
import com.rakaa.wear.BuildConfig
import com.rakaa.wear.ambient.AmbientDisplayCheck
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.dnd.DndAccessCheck
import com.rakaa.wear.navigation.RakaaDestination
import com.rakaa.wear.ui.components.RakaaChip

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
        // Debug-only entry points; the screens they navigate to don't exist in
        // release builds at all (see app/src/debug), this just keeps them from
        // being reachable.
        if (BuildConfig.DEBUG) add(RakaaDestination.TraceRecorder)
        if (BuildConfig.DEBUG) add(RakaaDestination.VibrationTest)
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
private const val KEY_DND_NOTICE_SHOWN = "dnd_notice_shown"
private const val LOG_TAG = "StartScreen"

/** Vertical gap between chips, both in the main list and stacked inside a dialog. */
private val ChipSpacing = 8.dp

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

    // m4-06: sequenced after the DND onboarding gate below -- an independent,
    // purely informational gate (nothing to grant, no launcher involved),
    // shown at most once (persisted), then falls through to the same flow
    // as before.
    fun proceedPastDndCheck(prayerType: PrayerType) {
        val alreadySeen = preferences.getBoolean(KEY_AOD_NOTICE_SHOWN, false)
        if (!alreadySeen && !AmbientDisplayCheck.isEnabled(context)) {
            pendingPrayerType = prayerType
            showAodNotice = true
        } else {
            proceedPastAodCheck(prayerType)
        }
    }

    // m5-02: `DESIGN-WEAROS.md` §3 frames the notification-policy-access
    // deep-link specifically as one-time onboarding, so it gates first --
    // ahead of m4-06's AOD notice and m5-06's permission flow. Extracted to
    // its own composable (state, launcher, dialog and all) purely to keep
    // this function under detekt's `LongMethod` threshold; behaves exactly
    // as if it were inlined here.
    val requestSessionStart = rememberDndOnboardingGate(preferences, onGranted = ::proceedPastDndCheck)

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
            RakaaChip(text = prayerType.displayName(), onClick = { requestSessionStart(prayerType) })
        }
        items(navigableFromStart) { destination ->
            RakaaChip(text = destination.name, onClick = { onNavigate(destination) })
        }
    }
}

/**
 * m5-02: extracted from [StartScreen] (state, launcher, dialog and the gate
 * function itself) purely to keep that composable under detekt's
 * `LongMethod` threshold — behaves exactly as if inlined there. Returns the
 * gated entry point [StartScreen] calls in place of [onGranted] directly;
 * [onGranted] only ever runs once notification-policy access is granted,
 * already seen, or explicitly skipped.
 *
 * `DESIGN-WEAROS.md` §3 frames the notification-policy-access deep-link
 * specifically as one-time onboarding, so shown at most once (persisted),
 * regardless of whether the user ends up granting access or explicitly
 * skipping — same "nag at most once" precedent as `m4-06`'s AOD notice.
 */
@Composable
private fun rememberDndOnboardingGate(
    preferences: SharedPreferences,
    onGranted: (PrayerType) -> Unit,
): (PrayerType) -> Unit {
    val context = LocalContext.current
    var showDndNotice by remember { mutableStateOf(false) }
    var pendingPrayerType by remember { mutableStateOf<PrayerType?>(null) }

    // Confirmed on-device (2026-08-18, Samsung Galaxy Watch SM-R900, One UI
    // Watch / API 36): this OEM's Wear Settings build has no activity
    // registered for ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS at all --
    // `adb shell am start -a android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS`
    // reproduces "unable to resolve Intent" outside the app entirely, so
    // this is a real device/OEM gap (`DESIGN-WEAROS.md` §3's "works exactly
    // as on the phone" doesn't hold here), not something fixable by finding
    // a different intent. `resolveActivity` lets the dialog fail
    // *gracefully* instead of crashing on an unresolvable launch, the way
    // it did before this check existed.
    val settingsIntent = remember { Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
    val canDeepLink = remember { settingsIntent.resolveActivity(context.packageManager) != null }

    fun dismissAndProceed() {
        showDndNotice = false
        preferences.edit().putBoolean(KEY_DND_NOTICE_SHOWN, true).apply()
        pendingPrayerType?.let(onGranted)
        pendingPrayerType = null
    }

    val dndSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // Re-check the real permission state on return rather than trusting
            // resultCode -- Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            // isn't documented to report grant status via the activity result at
            // all. Proceeds automatically only if access was actually granted
            // (AC2); otherwise the dialog stays open so the user can retry
            // Enable or explicitly tap Skip.
            if (DndAccessCheck.isGranted(context)) dismissAndProceed()
        }

    DndOnboardingDialog(
        showDialog = showDndNotice,
        canDeepLink = canDeepLink,
        onEnable = {
            // Belt-and-suspenders beyond the canDeepLink gate above (which
            // already hides this action's chip entirely when false) -- a
            // resolveActivity check and the actual launch are still two
            // separate calls, and this is the one that would otherwise
            // crash the whole app on an unresolvable intent.
            try {
                dndSettingsLauncher.launch(settingsIntent)
            } catch (e: ActivityNotFoundException) {
                Log.w(LOG_TAG, "Notification-policy access settings unavailable on this device", e)
                dismissAndProceed()
            }
        },
        onSkip = ::dismissAndProceed,
    )

    return { prayerType ->
        val alreadySeen = preferences.getBoolean(KEY_DND_NOTICE_SHOWN, false)
        if (!alreadySeen && !DndAccessCheck.isGranted(context)) {
            pendingPrayerType = prayerType
            showDndNotice = true
        } else {
            onGranted(prayerType)
        }
    }
}

/**
 * `Enable` deep-links to the system's notification-policy access settings
 * screen (`DESIGN-WEAROS.md` §3's "one-time setup"); `Skip`'s own copy makes
 * the consequence explicit (AC2's "clear note that DND won't work until
 * granted") rather than silently doing nothing. The second line is the
 * exact copy `DESIGN-WEAROS.md` §3 specifies for the descoped-phone-DND
 * decision (AC3) — phone DND is never touched by this app.
 *
 * [canDeepLink] (`false` confirmed on the real test device, see
 * [rememberDndOnboardingGate]) drops the `Enable` chip and swaps in copy
 * that doesn't promise a working deep-link -- offering a button that's
 * confirmed to do nothing useful on this device would be worse than not
 * offering it, not just visual noise.
 */
@Composable
private fun DndOnboardingDialog(
    showDialog: Boolean,
    canDeepLink: Boolean,
    onEnable: () -> Unit,
    onSkip: () -> Unit,
) {
    Dialog(showDialog = showDialog, onDismissRequest = onSkip) {
        // Two messages plus two chips don't reliably fit a small round screen
        // without scrolling (found on-device, 2026-08-18). Two follow-up
        // on-device findings the same day ruled out a plain
        // Modifier.verticalScroll Column: first pass (fillMaxSize + Center
        // arrangement) rendered the overflowing content centered on the
        // viewport's middle, cutting off the top and the Skip chip equally;
        // dropping to fillMaxWidth + top-aligned arrangement still clipped
        // against the round bezel with no inset handling. Switched to
        // ScalingLazyColumn instead -- this file's own established
        // round-screen-scrollable pattern (`StartScreen`'s own prayer/nav
        // list, `SettingsScreen`), which already handles bezel insets and
        // top-anchored scroll-when-overflowing correctly elsewhere in this
        // app, rather than re-solving a problem Wear Compose already solves.
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(ChipSpacing),
        ) {
            item {
                Text(
                    text =
                        if (canDeepLink) {
                            "Grant notification-policy access so Rakaa can silence your watch " +
                                "automatically during prayer — skip and DND stays off until you grant it later."
                        } else {
                            "This watch doesn't offer a way to grant notification-policy access, so Rakaa " +
                                "can't silence it automatically during prayer."
                        },
                    textAlign = TextAlign.Center,
                )
            }
            item {
                Text(
                    text =
                        "Your watch silences itself during prayer. Your phone is unaffected — " +
                            "use its own Do Not Disturb.",
                    textAlign = TextAlign.Center,
                )
            }
            if (canDeepLink) item { RakaaChip(text = "Enable", onClick = onEnable) }
            item { RakaaChip(text = if (canDeepLink) "Skip" else "Got it", onClick = onSkip) }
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
            RakaaChip(text = "Grant", onClick = onGrant)
            RakaaChip(text = "Not now", onClick = onSkip)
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
            RakaaChip(text = "Got it", onClick = onDismiss)
        }
    }
}

/**
 * `internal`, not `private` -- shared with `HistoryScreen` (m5-04, same
 * file-package, no import needed) and `RakaaTileService` (m5-05, a different
 * package, imported by name; `internal` is module-scoped in Kotlin, not
 * package-scoped, so that's enough).
 */
internal fun PrayerType.displayName(): String = name.lowercase().replaceFirstChar { it.uppercase() }
