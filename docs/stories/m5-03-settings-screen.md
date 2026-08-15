# M5-03 — Settings screen

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want a single place to control haptic modes, session timeout, and re-run calibration, so that I can tune the app to my preferences without digging through menus.

## Acceptance criteria
- [ ] Settings screen exposes: the three haptic toggles from M4-05 (rakaa count / final-rakaa cue — mutually exclusive; sajda tick — independent), inactivity timeout duration, and a "re-run calibration" entry point into M5-01
- [ ] All settings persisted via `core-data` `SettingsProto` (per `PLAN.md` §3 core-data)
- [ ] Defaults match the design: all haptics off by default (per `DESIGN-WEAROS.md` §2)

## Technical notes
Reference: `PLAN.md` §3 core-data `SettingsProto`, §3 app UI table.

## Dependencies
Blocked by: m4-05-haptics-controller.md, m5-01-calibration-wizard.md
