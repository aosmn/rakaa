# M5-06 — Request `ACTIVITY_RECOGNITION` before starting a session

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a worshipper, I want the app to ask for the permission it needs *before* my session starts, so that my session isn't silently killed partway through by an OS policy the app could have avoided just by asking.

## Background — why this jumped the queue
Found on-device while testing `m4-01` (2026-08-16), not a theoretical gap: `SessionService` (`m3-01`) falls back to the `dataSync` foreground-service type whenever `ACTIVITY_RECOGNITION` isn't granted — correct, crash-avoiding behavior in itself (see `m3-01`'s addendum). But `dataSync`-type foreground services share a **6-hour running budget per rolling 24 hours across the whole app** ([Android's own docs](https://developer.android.com/develop/background-work/services/fgs/timeout)); once exhausted, the OS calls `Service.onTimeout()` and force-stops the service within seconds — confirmed directly: `adb logcat` showed `Stop FGS timeout: ServiceRecord{...SessionService...}`, and `adb shell dumpsys activity services com.rakaa.wear` showed nothing running afterward, while the process itself stayed alive. `ACTIVITY_RECOGNITION` was confirmed `granted=false` on the test device (`dumpsys package com.rakaa.wear`) — never requested, exactly the gap `m3-01`'s "known gaps" section already flagged as future onboarding work, now shown to have a real safety consequence: **a real prayer session can be silently killed mid-prayer** once that budget runs out from cumulative use, not just a missing notification (the `POST_NOTIFICATIONS` gap `m3-01` flagged alongside it, which is cosmetic by comparison).

`health`-type foreground services have no such budget. Getting `ACTIVITY_RECOGNITION` granted before a session starts is what lets `SessionService`'s *already-correct* type-selection logic (`m3-01`) actually pick `health` instead of always falling back.

## Acceptance criteria
- [x] When a prayer is selected on the Start screen, if `ACTIVITY_RECOGNITION` isn't already granted, the standard Android runtime-permission dialog is shown *before* `SessionService` starts — so its existing `startForegroundCompat()` check (`m3-01`) sees the permission as granted on this session's very first `startForeground()` call, not after
- [x] Granted: session starts as normal, using the `health` FGS type (no `SessionService` code changes needed — it already does the right thing once the permission is actually granted)
- [x] Denied (once or permanently): session still starts, using the existing `dataSync` fallback — denial must not block prayer counting; the app stays functional, just with the known `dataSync` budget risk from the finding above, same as today
- [x] A one-line rationale is shown if `shouldShowRequestPermissionRationale` returns true (mirrors `m5-02`'s DND messaging pattern: explain briefly why, don't over-explain)
- [x] No new dependency: `ActivityResultContracts.RequestPermission()` (`androidx.activity:activity-compose`, already transitively present via `MainActivity`'s `setContent`)

## Implementation notes (2026-08-16)

- **`StartScreen`** now gates `onSelectPrayer` behind `requestSessionStart(prayerType)`: checks `ContextCompat.checkSelfPermission`, and if not granted, either shows a one-line rationale dialog first (when `ActivityCompat.shouldShowRequestPermissionRationale` is true — i.e. the user denied once already) or launches the system permission dialog directly. Every path — granted, denied, or "Not now" on the rationale dialog — ends by calling `onSelectPrayer(prayerType)` exactly once; the request is opportunistic, never a hard gate, per this story's own AC.
- **Ordering matters and is correct**: `permissionLauncher`'s result callback runs synchronously in composition before `onSelectPrayer` is invoked, so by the time navigation to the Session screen (and `SessionViewModel.init`'s `startForegroundService` call) happens, the permission grant is already reflected system-wide — `SessionService.startForegroundCompat()`'s existing `checkSelfPermission` check (unchanged, `m3-01`) sees it correctly on this session's very first call.
- **Rationale dialog**: `androidx.wear.compose.material.dialog.Dialog`, a small `Column` with the one-line explanation + "Grant"/"Not now" chips — no new dependency, this package is already part of `compose-material` (already a project dependency).
- **No `SessionService` changes needed** — its FGS-type selection logic was already correct (that's the whole point of this story: give it a permission to actually find granted).
- **Testing**: no new automated test. This project has never unit-tested this class of thin Compose UI/system-launcher wiring for any screen (`StartScreen`'s own existing chip list, `SessionScreen`'s ambient branch, `SummaryScreen` — all reviewed directly, none test-harnessed), and there's no Compose UI test infrastructure to extend. The branching logic itself (`granted` / `showRationaleFirst` / neither) is a 3-way `when` on two booleans — genuinely too trivial to warrant extracting into a separately-tested pure function, matching the bar already set by `PrayerType.displayName()` in this same file. Verified by direct code review plus the compile/lint/test suite passing unchanged.
- **Verified on-device (2026-08-16)**: installed on the real watch used for the original finding; permission dialog appeared on prayer selection, granted, session started and — this is the actual point of the story — survived the screen dimming/going to background instead of being killed by the `dataSync` FGS timeout. User-confirmed: "works as expected."

## Addendum (2026-08-16): extended to also request `POST_NOTIFICATIONS` (`m4-03`)

While implementing `m4-03` (Ongoing Activity), found that `POST_NOTIFICATIONS` was silently missing from release builds entirely (declared only in the debug manifest) and never requested at runtime in any variant — this permission's absence turned out not to be the "cosmetic" gap `m3-01` originally assessed it as (see that story's own correction). `permissionLauncher` here switched from `ActivityResultContracts.RequestPermission()` (single) to `RequestMultiplePermissions()`, requesting `ACTIVITY_RECOGNITION` and `POST_NOTIFICATIONS` together as `sessionPermissions`. Same opportunistic, never-a-hard-gate behavior as before, just covering both. Full details and on-device verification are in `m4-03`'s own addendum, not duplicated here.

## Technical notes
Reference: `m3-01`'s story notes ("known gaps" section) and addendum, `PLAN.md` §3 permissions list, `m5-02`'s DND-onboarding story (closest existing pattern: check → explain → request → proceed either way).

Deliberately scoped narrow: this is *not* the full onboarding wizard (`m5-01`) or a mandatory first-run gate — just the specific permission request needed to avoid the `dataSync` timeout risk, requested in context at the point a session is about to start, per Android's own permission-request best practices.

## Dependencies
Blocked by: m3-01-session-service.md, m0-03-navigation-shell.md
