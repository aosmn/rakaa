# M4-03 — Ongoing Activity session pin

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want my active prayer session pinned to the watch face and recents, so that if I accidentally leave the session screen, I can return to it in one tap instead of losing my count.

## Background — why this jumped the queue
Found on-device (2026-08-16) while testing `m4-01`/`m5-06`: even with the session-killing FGS-timeout bug fixed, the OS's own ambient-task management (`AmbientTaskStateMachine`) still fully backgrounds and tears down `MainActivity` (not `SessionService`) a short while after the screen dims — the service and sensing keep running correctly underneath, but the visible UI (including the ambient numeral) becomes unreachable until the app is manually reopened. This is precisely the gap Ongoing Activity exists to close, per `PLAN.md`'s own description ("pin session to watch face while service runs") — not a surprise, the natural next story once the more urgent session-survival bug (`m5-06`) was fixed.

## Acceptance criteria
- [ ] Ongoing Activity API used to pin the active session while `SessionService` (M3-01) is running — implemented, **on-device verification of the actual system-level pin behavior still needed** (see notes)
- [ ] Tapping the Ongoing Activity indicator returns directly to the live Session screen (ambient or interactive, matching current state) — implemented, **on-device verification still needed**
- [ ] Ongoing Activity clears automatically when the session ends (summary shown, or service stopped) — relies on standard platform behavior (no extra code needed), **on-device verification still needed**

## Implementation notes (2026-08-16)

- **New dependency**: `androidx.wear:wear-ongoing:1.1.0` — the real Ongoing Activity API. Checked before writing any code (mirroring the discipline from `m4-01`'s ambient investigation): decompiled the actual resolved jar to get `OngoingActivity`/`OngoingActivity.Builder`'s exact signatures rather than guessing from the public codelab sample alone.
- **`SessionService.buildNotification()`** switched from the platform `Notification.Builder` to `androidx.core.app.NotificationCompat.Builder` — `OngoingActivity.Builder` requires the compat type, since it writes its data as notification extras that only `OngoingActivity` itself knows how to read back (`recoverOngoingActivity`). Built once per `startForegroundCompat()` call as before; `OngoingActivity.Builder(...).setTouchIntent(...).build().apply(applicationContext)` runs *before* `notificationBuilder.build()`, since `apply()` mutates the builder in place.
- **Touch intent**: a `PendingIntent` targeting `MainActivity` with `FLAG_ACTIVITY_SINGLE_TOP`, set as both the notification's own `contentIntent` and the Ongoing Activity's `touchIntent` — tapping either the notification or the system's Ongoing Activity indicator does the same thing.
- **AC2's real work — `AppStartupViewModel`** (`app/.../navigation/`): `RakaaNavHost`'s `startDestination` was previously hardcoded to `Start.route`. It now reads `SessionRepository.state` once, synchronously, at first composition: if a session is already `Running`, the start destination is that prayer's Session route directly, not Start — otherwise unchanged. This is what actually makes "tap the indicator → land on the live Session screen" true; the touch intent alone only reopens `MainActivity`, it doesn't know what screen to show. `SessionViewModel.init`'s existing (unconditional) `startForegroundService` call is safe to re-fire in this case without a code change — `SessionService.onStartCommand`'s existing `collectJob == null` idempotency guard (`m3-01`) already treats a redundant start as a no-op rather than resetting the session.
- **AC3**: no new code. A foreground service's notification (and any Ongoing Activity data embedded in it) is cleared by the platform automatically when the service stops being foreground, unless `stopForeground(STOP_FOREGROUND_DETACH)` is used — `SessionService` never does that, so this falls out of existing `onDestroy()` behavior for free.
- **Testing**: `SessionServiceTest` gained one new Robolectric case confirming the built notification's touch intent targets `MainActivity` — the one piece of this genuinely checkable without a real device. `AppStartupViewModelTest` (new, zero Android dependency, matching `SessionRepositoryTest`'s own testability bar) covers both branches of the start-destination decision directly. What's *not* testable here, and isn't faked: whether the OS actually surfaces this as a recoverable pinned indicator at all, and whether tapping it in practice re-creates `MainActivity` (running `AppStartupViewModel` fresh) versus merely resuming an existing instance with a stale back stack — that distinction only matters on a real device, and only a real device can answer it.
- **All existing tests, detekt, and ktlint pass unchanged**; both debug and release builds compile cleanly with the new dependency (no manifest footprint from `wear-ongoing` itself — it's purely code/notification-metadata based).

## Technical notes
Reference: `PLAN.md` §3 "Ongoing Activity", §3 UI table note "Ongoing Activity is the recovery path" (referenced from m4-02).

## Dependencies
Blocked by: m3-01-session-service.md
