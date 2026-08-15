# M5-02 — DND permission deep-link flow

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user, I want to be walked directly to the system settings screen that grants notification-policy access, so that automatic Do Not Disturb works from my very first session without me having to hunt for the setting myself.

## Acceptance criteria
- [ ] Onboarding step checks `isNotificationPolicyAccessGranted`; if not granted, explains why in one line and deep-links to the notification-policy access settings screen
- [ ] Onboarding re-checks permission state on return from settings and proceeds only once granted (or lets the user explicitly skip, with a clear note that DND won't work until granted)
- [ ] One-line message present, matching the descoped-phone-DND decision: "Your watch silences itself during prayer. Your phone is unaffected — use its own Do Not Disturb." (per `DESIGN-WEAROS.md` §3)

## Technical notes
Reference: `DESIGN-WEAROS.md` §3, `PLAN.md` §3 `DndController` and §4 M5 scope ("DND permission deep-link flow").

## Dependencies
Blocked by: m3-02-dnd-controller.md, m0-03-navigation-shell.md
