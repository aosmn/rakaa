# M4-01 — Ambient screen + dim numeral

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want the screen to show only a single dim, current rakaa numeral on a near-black background during prayer, so that a natural downward glance during tashahhud resolves any doubt without distracting me at any other moment.

## Acceptance criteria
- [ ] `AmbientLifecycleObserver` (Horologist `AmbientAware`) wired into the Session screen
- [ ] Ambient composable: black background, one dim large numeral, no other UI, no animation
- [ ] Explicit display invalidation fires on every `RakaaCompleted` event (not just the default once-per-minute ambient refresh) — per `DESIGN-WEAROS.md` §2 and `PLAN.md` §6 risk 2
- [ ] Verified on-device: numeral is correct within one glance at any point during a real prayer, not just at ambient refresh boundaries
- [ ] Fallback accepted if a device clamps invalidation: stale numeral tolerated up to the next ambient refresh (per `PLAN.md` §6 risk 2 fallback)

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 "During prayer — the ambient screen", `PLAN.md` §3 Ambient, §6 risk 2.

## Dependencies
Blocked by: m3-03-minimal-session-flow.md
