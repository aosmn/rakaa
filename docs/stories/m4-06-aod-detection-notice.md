# M4-06 — Detect Always-On Display being off, explain once

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper whose watch has Always-On Display turned off, I want the app to tell me why the ambient glance-numeral never appears, so I'm not left silently confused wondering whether the app is broken.

## Background
Found on-device (2026-08-16) while testing `m4-01`: with the watch's system-level Always-On Display setting off, the ambient screen never engages at all — the OS just sleeps the display normally, since it never offers *any* app an ambient state to render into. Confirmed this is a real platform wall, not a code gap: `ambient_enabled` is a `Settings.Global` key requiring `WRITE_SECURE_SETTINGS` to change, which a normal app cannot be granted at runtime — the app genuinely cannot turn this on for the user, only `adb` (developer tools) or a privileged/system app can. `m4-01`'s own notes flagged this as an open UX gap: no in-app detection or explanation existed.

Important distinction confirmed directly: this only affects the glance-numeral *convenience* feature. `SessionService` and the underlying sensing/counting run correctly regardless of Always-On Display — verified by observing the session keep counting correctly with AOD off throughout the `m4-03`/`m5-06` investigation. This story is about not leaving the user confused, not about any correctness risk.

## Acceptance criteria
- [x] App detects whether Always-On Display is enabled at session start
- [x] If off, a one-time explanatory message is shown before the session starts, telling the user the glance numeral won't be available and why — implemented, **on-device confirmation of the dialog itself still pending** (see notes)
- [x] The message is shown at most once — a persisted "seen" flag, not re-shown every session
- [x] Detection failing open: if the check itself can't determine the state (key missing, read fails), the app assumes AOD is available and stays silent rather than nagging incorrectly — unit tested directly
- [x] Never blocks starting the session — purely informational, same opportunistic-not-a-hard-gate posture as `m5-06`'s permission dialogs

## Implementation notes (2026-08-16)

- **Detection**: `AmbientDisplayCheck.isEnabled(context)` reads `Settings.Global.getInt(contentResolver, "ambient_enabled", 1) != 0`. **Known, deliberate limitation, not glossed over**: `"ambient_enabled"` is not a documented, stable AndroidX/framework constant — it's an undocumented Wear-OS-internal settings key, verified only against this project's one real test device (Samsung Galaxy Watch, `SM-R900`). It may not exist, or may mean something different, on other OEMs' Wear OS builds (Pixel Watch, TicWatch, etc.) — exactly the device-fragmentation risk `PLAN.md` §6 already carries as an open risk for this whole project. The default-to-`1` (assume enabled) on a missing/unreadable key is the deliberate mitigation: worst case on an unverified OEM, the app silently assumes AOD is on and says nothing, never wrongly nags a user whose watch doesn't use this key at all.
- **Persistence**: a single boolean via plain `SharedPreferences` (`"rakaa_prefs"`, key `aod_notice_shown`), not `core-data`'s `Proto DataStore`. Deliberate, scoped exception to the project's usual persistence pattern — this is a single ephemeral UI-nag flag, not structured app settings/state; standing up a new `.proto` schema for one boolean would be the exact kind of speculative generality this skill's own guidance warns against. Revisit if `m5-03`'s `SettingsProto` ends up being a more natural home once that exists.
- **`StartScreen`**: `requestSessionStart` now checks the AOD notice *before* the existing `m5-06` permission-request logic (independent gate, sequenced first, not combined into one dialog) — shows `AodNoticeDialog` (a plain acknowledgment, no "grant" action possible per the background above) only if AOD is off and not previously dismissed, marks it seen on dismiss, then proceeds to the unchanged permission flow.
- **No deep-link to Settings.** Considered it (mirroring `m5-02`'s planned DND deep-link, which uses the standard, documented `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS` intent), but there's no equivalently standard, verified intent for Wear OS's Always-On Display settings screen specifically — `Settings.ACTION_DISPLAY_SETTINGS` exists on phones but wasn't confirmed to land anywhere useful on this project's actual Wear OS test device. Not wiring an unverified deep-link rather than guessing; the message just explains what to look for ("Settings → Display → Always-on display").
- **Testing**: `AmbientDisplayCheckTest` (Robolectric — needs a real `ContentResolver`) covers the enabled/disabled/missing-key cases directly, including the fail-open default. The `StartScreen` dialog-sequencing logic itself is thin Compose UI glue, reviewed directly rather than test-harnessed, matching this project's established bar for that class of code (`m5-06`'s own permission dialogs, `SessionScreen`'s ambient branch — none have dedicated UI tests either).
- **Not yet verified on-device**: `AmbientDisplayCheck` itself is unit tested directly against both states, but the actual `StartScreen` dialog appearing (and only once, and not blocking the session) hasn't been confirmed on the real watch yet — needs AOD toggled off there to see it fire.

## Addendum (2026-08-16): `ambient_enabled` reverts on its own, and counting is confirmed unaffected either way

While investigating an unrelated live-counting report, forced `ambient_enabled` on via `adb shell settings put global ambient_enabled 1` to test whether it explained the app backgrounding mid-session. Checked again a short time later, with nothing else touching it deliberately: back to `0`. Something on this real device (most likely Samsung's own power-management policy, not identified further) actively reverts this setting rather than leaving an override in place — meaning even a user who finds and enables Always-On Display manually may not be able to trust it staying on. A real, still-open gap this story's own message can't fully solve (it only explains the current state once, doesn't watch for it reverting).

Also confirmed directly, with the app's own diagnostic logging watching raw sensor delivery across a real, timestamped screen-off/screen-on cycle: accelerometer samples kept arriving continuously and without gaps the entire time the screen was off, regardless of `ambient_enabled`'s state. This reconfirms line 11 above with harder evidence than before — screen/ambient state genuinely doesn't affect detection continuity on this device; it's purely a "does the glance numeral show" cosmetic gap, not a counting-correctness one.

## Technical notes
Reference: `m4-01`'s story notes (the original finding and flagged gap), `PLAN.md` §6 (Wear OS device fragmentation risk).

## Dependencies
Blocked by: m4-01-ambient-mode.md (complete)
