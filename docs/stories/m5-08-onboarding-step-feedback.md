# M5-08 — Calibration wizard: between-step feedback and prompts

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user going through the calibration wizard, I want clear confirmation that each practice motion was actually captured, plus a clear prompt for what to do next, so that I'm not left wondering whether the app registered anything and unsure what I'm supposed to do next.

## Background
Found from real on-device use of `m5-01`'s wizard (2026-08-16): a successful capture currently jumps straight to the next stage's prompt with no acknowledgment the previous one worked — the headline text just silently changes (e.g. "Practice sujood (1 of 2)" → "Practice sujood (2 of 2)") and the screen returns to a bare "Start" chip. There's no "got it" moment, and no explicit instruction for what to physically do before tapping Start again (stand up? get ready for a different posture?). Flagged as a real, scoped gap in `m5-01`'s own story notes rather than fixed inline, since it's UI polish, not a functional defect.

## Acceptance criteria
- [ ] After each successful capture (`SUJOOD_1`→`SUJOOD_2`, `SUJOOD_2`→`RUKU`, `RUKU`→`SAVING`), the wizard shows a brief, clear acknowledgment that the capture worked, before or as part of transitioning to the next stage
- [ ] The next stage's prompt explicitly says what to do physically before tapping Start again (e.g. "Nice — now stand up, then tap Start when you're ready for the second one"), not just a bare posture name and stage count
- [ ] Doesn't add a required extra tap or meaningfully lengthen the wizard — the confirmation should read naturally as part of the existing flow (e.g. a short auto-advancing message, or folded into the next stage's own prompt text), not a new blocking screen
- [ ] The existing `TooNoisy` retry prompt's tone and clarity stay consistent with whatever pattern this introduces, not two different voices in the same wizard
- [ ] `CalibrationWizardViewModelTest`'s existing stage-transition assertions still pass unchanged (state machine's actual transitions aren't the thing changing here, only what's displayed) — new copy/state exposed for the confirmation gets its own coverage

## Technical notes
Reference: `m5-01-calibration-wizard.md`'s "Known follow-up gap" note (where this was originally found and flagged), `CalibrationWizardViewModel`/`CalibrationWizardUiState`/`OnboardingScreen.kt` (what this extends). Likely needs `CalibrationWizardUiState` (or a new transient field) to carry "just captured X" information for one frame/moment before the screen fully settles on the next stage's steady-state prompt — an implementation detail for whoever picks this up, not decided here.

## Dependencies
Blocked by: m5-01-calibration-wizard.md (complete)
