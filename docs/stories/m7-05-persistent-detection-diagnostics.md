# M7-05 — Persistent per-session detection diagnostics

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a developer investigating a reported miscount, I want a bounded per-session record of posture classifications and confirmed events retained on-device (not just debug-build logcat), so that a real field anomaly can be root-caused after the fact instead of guessed at.

## Acceptance criteria
- [ ] A bounded (e.g. ring buffer, last N windows) per-session diagnostic record — posture classification + confidence per ~0.5s window, and every confirmed `PrayerEvent` — retained for sessions the app already flags as anomalous (odd sajda count today, plus the rakaa-mismatch check from `m7-06`)
- [ ] Explicitly scoped as diagnostic-only, on-device, pull-via-`adb` tooling — not a network upload, and not the general opt-in labeled-session-recording feature planned post-1.0 (`DESIGN-WEAROS.md` §5) — the same distinction `m6-06` already draws for its own beta-trace mechanism
- [ ] Storage bounded and old anomalous-session diagnostics evicted (ring buffer or count cap) so this can't grow unbounded on a long-lived install
- [ ] Verified on-device: deliberately trigger an anomalous session, pull the diagnostic record, and confirm it reconstructs the real posture sequence around the flagged event

## Technical notes
Today's root-causing (the 2026-08-19 Isha/Maghrib incidents) only needed `calibration_profile.pb` + `history.pb`, both already on-device and sufficient because the root cause happened to be a bad calibration profile. This story exists for the *next* anomaly that isn't explained by calibration data alone — extends `SessionService`'s existing `BuildConfig.DEBUG`-gated posture logging (added after the original unresolved 9-sajda Asr field report) into something that survives past the logcat buffer and past a debug build.

## Dependencies
Blocked by: m5-04-history-screen.md (same persistence pattern: bounded proto-backed storage, read via a repository)
