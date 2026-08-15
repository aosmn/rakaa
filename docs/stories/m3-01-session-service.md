# M3-01 — Foreground SessionService + wake lock

**Epic:** M3 — Live session vertical slice

## Story
As a worshipper, I want the app to keep sensing reliably for the full duration of my prayer, even with the screen dimmed, so that the count doesn't silently stop partway through.

## Acceptance criteria
- [ ] `SessionService` foreground service: `FOREGROUND_SERVICE_TYPE_HEALTH` on API 34+, plain foreground service on 30–33 (per `PLAN.md` §1 A6, §3)
- [ ] Owns partial wake lock for session duration; released reliably in `onDestroy` and on crash-recovery paths
- [ ] Wires `SensorPipeline` (M1-01) into the M2 detection pipeline live
- [ ] Publishes session state via a `SessionRepository` `StateFlow` (no service binding required by UI, per `PLAN.md` §3)
- [ ] Started via intent from tile/UI (tile itself is m5-05 — this story just needs the service startable by any intent for now)
- [ ] Manifest permissions added: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`, `WAKE_LOCK`, `ACTIVITY_RECOGNITION` (per `PLAN.md` §3 permissions list)

## Technical notes
Reference: `PLAN.md` §3 `SessionService`, §1 A6.

## Dependencies
Blocked by: m2-05-golden-trace-harness.md, m0-03-navigation-shell.md
