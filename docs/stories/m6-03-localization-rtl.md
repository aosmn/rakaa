# M6-03 — Arabic localization + RTL audit

**Epic:** M6 — Beta & polish

## Story
As an Arabic-speaking user, I want the full app in Arabic with correct right-to-left layout, so that the interface reads naturally for the audience this product primarily serves.

## Acceptance criteria
- [ ] All user-facing strings extracted and translated to Arabic (onboarding, settings, history, summary, tile label)
- [ ] Full RTL layout audit across every screen — including the round-screen-specific rotary picker, ambient numeral positioning, and Ongoing Activity text
- [ ] Prayer names use correct Arabic terminology (consistent with the terms already used in `DESIGN.md`/`DESIGN-WEAROS.md`: rakaa, sajda, etc.)
- [ ] Verified on-device with system language set to Arabic, not just in a translated strings file

## Technical notes
Reference: `PLAN.md` §4 M6 exit list, and the naming/terminology discussion establishing "Rakaa" as the app name across locales.

## Dependencies
Blocked by: m5-03-settings-screen.md, m5-04-history-screen.md
