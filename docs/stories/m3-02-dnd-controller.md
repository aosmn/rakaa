# M3-02 — DND save/set/restore

**Epic:** M3 — Live session vertical slice

## Story
As a worshipper, I want the watch to silence itself automatically for the duration of my prayer and return to exactly my previous notification settings afterward, so that I'm never interrupted and never left stuck in Do Not Disturb by mistake.

## Acceptance criteria
- [ ] `DndController`: checks `isNotificationPolicyAccessGranted` before acting
- [ ] On session start: reads and persists the current interruption filter to DataStore **before** setting `INTERRUPTION_FILTER_NONE` (per `PLAN.md` §6 risk 4 — persist before act, so process death can't lose it)
- [ ] On session end: restores the exact saved filter
- [ ] Restore wrapped in `finally` + triggered from `SessionService.onDestroy`, so a crash cannot leave the watch stuck in DND
- [ ] On next app start after any session, reconcile: if a persisted "pre-session filter" exists with no matching clean session-end, restore it immediately
- [ ] Instrumented test: kill the service mid-session (simulated crash) → verify filter is restored on next launch

## Technical notes
Reference: `DESIGN-WEAROS.md` §3, `PLAN.md` §3 `DndController`, §6 risk 4 (DND stuck-on). Manifest permission: `ACCESS_NOTIFICATION_POLICY` (special access, deep-link handled separately in m5-02).

## Dependencies
Blocked by: m3-01-session-service.md
