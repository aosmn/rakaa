# M5-02 — DND permission deep-link flow

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user, I want to be walked directly to the system settings screen that grants notification-policy access, so that automatic Do Not Disturb works from my very first session without me having to hunt for the setting myself.

## Acceptance criteria
- [x] Onboarding step checks `isNotificationPolicyAccessGranted`; if not granted, explains why in one line and deep-links to the notification-policy access settings screen
- [x] Onboarding re-checks permission state on return from settings and proceeds only once granted (or lets the user explicitly skip, with a clear note that DND won't work until granted)
- [x] One-line message present, matching the descoped-phone-DND decision: "Your watch silences itself during prayer. Your phone is unaffected — use its own Do Not Disturb." (per `DESIGN-WEAROS.md` §3)

## Technical notes
Reference: `DESIGN-WEAROS.md` §3, `PLAN.md` §3 `DndController` and §4 M5 scope ("DND permission deep-link flow").

## Dependencies
Blocked by: m3-02-dnd-controller.md, m0-03-navigation-shell.md

## Implementation notes (2026-08-18, done — verified on-device 2026-08-19)

**Where it lives:** `StartScreen.kt`, sequenced as the *first* gate in the
existing pre-session chain (ahead of `m4-06`'s AOD notice and `m5-06`'s
permission rationale) — `DESIGN-WEAROS.md` §3 frames the notification-policy
deep-link specifically as one-time onboarding. Extracted into its own
composable, `rememberDndOnboardingGate` (state, launcher, dialog, and the
gate function itself), purely to keep `StartScreen` under detekt's
`LongMethod` threshold; behaves exactly as if inlined. New `DndAccessCheck`
object (`com.rakaa.wear.dnd`) mirrors `AmbientDisplayCheck`'s established
plain-`Context`-check-with-its-own-Robolectric-test pattern rather than
reusing `DndController`'s `InterruptionFilterAccess` (that interface is
scoped to `DndController`'s Hilt graph and exposes mutable filter state this
read has no business touching). Shown at most once (persisted
`dnd_notice_shown`, same `rakaa_prefs` SharedPreferences as the AOD flag),
regardless of whether the user ends up granting access or explicitly
skipping.

**Real, confirmed on-device finding (2026-08-18, Samsung Galaxy Watch
SM-R900, One UI Watch / API 36): this device has no activity registered for
`ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS` at all.** Reproduced
independently of the app — `adb shell am start -a
android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS` fails with "unable to
resolve Intent" system-wide, and `dumpsys package
com.google.android.apps.wearable.settings` has no intent filter for it
either. `DESIGN-WEAROS.md` §3's "works exactly as on the phone" doesn't hold
on this real device/OEM — this isn't an app bug fixable by finding a
different intent, it's a genuine Wear-OS/OEM gap (same class of finding as
`m4-06`'s undocumented `ambient_enabled` key or `m4-04`'s hardware button
never reaching `onKeyDown`). First implementation didn't guard against this
and crashed the app on tapping "Enable" (confirmed via logcat: process death
immediately after the unresolvable `startActivityForResult` launch). Fixed:
`rememberDndOnboardingGate` now checks `Intent.resolveActivity` up front
(`canDeepLink`) and the dialog swaps to a no-"Enable"-button variant with
honest copy ("This watch doesn't offer a way to grant notification-policy
access...") plus a single "Got it" dismiss when it's false, instead of
offering a button confirmed to do nothing useful. The actual `.launch()`
call is additionally wrapped in `try/catch(ActivityNotFoundException)` as
defense-in-depth (logged via `Log.w`, not silently swallowed) in case
`resolveActivity` and the real launch ever disagree.

**A second, separate real finding along the way**: the dialog's content (two
messages + two chips) didn't fit the round screen without scrolling. Two
follow-up attempts with a plain `Modifier.verticalScroll` `Column` both had
real on-device problems of their own (content centered on the viewport's
middle cutting off both ends equally; then bezel-edge clipping with no
inset handling once top-aligned instead). Settled on `ScalingLazyColumn` —
this file's own already-proven round-screen-scrollable pattern
(`StartScreen`'s prayer/nav list, `SettingsScreen`) — rather than
re-solving a problem Wear Compose already solves elsewhere in this app.

**Status:** code compiles, `ktlintCheck`/`detekt` pass, and
`DndAccessCheckTest` (2 cases, Robolectric) passes. Confirmed working
on-device end to end (2026-08-19) — see the resumed-and-closed-out note
above. Worth keeping in mind for future on-device work on this screen:
earlier in this story's development the app was launched via `adb shell
monkey -p com.rakaa.wear -c android.intent.category.LAUNCHER 1`, which
injects one *random* UI event alongside the launch, not a clean open — a
real methodology hazard that caused some confusing intermediate "prompt
doesn't show up" symptoms along the way. Use `adb shell am start -n
com.rakaa.wear/.MainActivity` instead. Also worth noting: `pm clear
com.rakaa.wear` is the reliable way to get a genuinely fresh
`dnd_notice_shown`/`aod_notice_shown` state for retesting this gate — a
plain reinstall over the same package doesn't necessarily clear
`SharedPreferences` if uninstall wasn't done first.

**Resumed and closed out (2026-08-19).** Reconnected to the paired SM-R900
over wireless debugging. First attempt found the device *wasn't* actually in
a fresh state — `run-as com.rakaa.wear cat .../shared_prefs/rakaa_prefs.xml`
showed `dnd_notice_shown=true` already persisted from prior testing, so the
gate silently fell through straight to the session (correct behavior for a
returning user, but not the fresh-run scenario this needed to verify). Reset
with `pm clear com.rakaa.wear` for a genuinely clean state, relaunched
(`am start`, not `monkey`), and confirmed via screenshot: tapping "Fajr"
triggered the dialog with the `canDeepLink=false` fallback copy, ending in
the exact AC3 line, with only a single "Got it" chip (no dead "Enable")
visible mid-scroll in the `ScalingLazyColumn` — confirming the round-screen
scroll fix holds. The wireless-debugging connection then dropped
(watch-side, unrelated to the app) before the remaining checks could be
screenshotted; user completed and confirmed all three manually on the device
itself: (1) the dialog's top isn't clipped — full message reachable by
scrolling, (2) "Got it" proceeds into the session, (3) a second prayer-chip
tap doesn't re-show the dialog. All three AC boxes ticked above on that
basis.
