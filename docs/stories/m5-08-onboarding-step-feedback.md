# M5-08 — Calibration wizard: between-step feedback and prompts

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user going through the calibration wizard, I want clear confirmation that each practice motion was actually captured, plus a clear prompt for what to do next, so that I'm not left wondering whether the app registered anything and unsure what I'm supposed to do next.

## Background
Found from real on-device use of `m5-01`'s wizard (2026-08-16): a successful capture currently jumps straight to the next stage's prompt with no acknowledgment the previous one worked — the headline text just silently changes (e.g. "Practice sujood (1 of 2)" → "Practice sujood (2 of 2)") and the screen returns to a bare "Start" chip. There's no "got it" moment, and no explicit instruction for what to physically do before tapping Start again (stand up? get ready for a different posture?). Flagged as a real, scoped gap in `m5-01`'s own story notes rather than fixed inline, since it's UI polish, not a functional defect.

## Acceptance criteria
- [x] After each successful capture (`SUJOOD_1`→`SUJOOD_2`, `SUJOOD_2`→`RUKU`, `RUKU`→`SAVING`), the wizard shows a brief, clear acknowledgment that the capture worked, before or as part of transitioning to the next stage
- [x] The next stage's prompt explicitly says what to do physically before tapping Start again (e.g. "Nice — now stand up, then tap Start when you're ready for the second one"), not just a bare posture name and stage count
- [x] Doesn't add a required extra tap or meaningfully lengthen the wizard — the confirmation should read naturally as part of the existing flow (e.g. a short auto-advancing message, or folded into the next stage's own prompt text), not a new blocking screen
- [x] The existing `TooNoisy` retry prompt's tone and clarity stay consistent with whatever pattern this introduces, not two different voices in the same wizard
- [x] `CalibrationWizardViewModelTest`'s existing stage-transition assertions still pass unchanged (state machine's actual transitions aren't the thing changing here, only what's displayed) — new copy/state exposed for the confirmation gets its own coverage

## Technical notes
Reference: `m5-01-calibration-wizard.md`'s "Known follow-up gap" note (where this was originally found and flagged), `CalibrationWizardViewModel`/`CalibrationWizardUiState`/`OnboardingScreen.kt` (what this extends). Likely needs `CalibrationWizardUiState` (or a new transient field) to carry "just captured X" information for one frame/moment before the screen fully settles on the next stage's steady-state prompt — an implementation detail for whoever picks this up, not decided here.

## Dependencies
Blocked by: m5-01-calibration-wizard.md (complete)

## Implementation notes (2026-08-19, done — verified on-device)

**Where it lives:** `OnboardingScreen.kt`'s `detail()` function only —
`CalibrationWizardViewModel`/`CalibrationWizardUiState` untouched entirely.
The key realization that kept this a small, low-risk diff: `SUJOOD_2`'s,
`RUKU`'s, and `SAVING`'s own `Ready`/entry state is *only ever reached*
immediately after the previous capture succeeds — there's no other path
into any of them — so the existing `(stage, phase)` pair the screen already
reads already fully determines whether an acknowledgment is due and which
one, with no new transient UI state needed at all. `detail()` promoted from
`private` to `internal` so `OnboardingScreenTest` (new, plain JUnit, no
Compose/Robolectric) can exercise the full state→copy mapping directly,
mirroring `m5-05`'s `RakaaNavHostTest`/`startDestination()` precedent for
extracting a pure function out of a Compose file for direct testability.

New copy (all three transitions use a consistent "Nice — ... captured.
Stand up, then ..." voice, per AC4):
- `SUJOOD_2` Ready: "Nice — first sujood captured. Stand up, then tap Start
  when you're ready for the second one." (closely follows the story's own
  suggested phrasing)
- `RUKU` Ready: "Nice — both sujoods captured. Stand up, then tap Start
  when you're ready for ruku."
- `SAVING`: "Nice — ruku captured. Saving your calibration..." (replaces
  the old bare "Just a moment...")

`SUJOOD_1` Ready (nothing captured yet), `Capturing`, `TooNoisy`, and
`DONE` are all unchanged — `OnboardingScreenTest` also pins these down as a
regression check, not just the new copy.

**Testing**: 8 new `OnboardingScreenTest` cases (every `(stage, phase)`
combination `detail()`/`headline()` can produce). `CalibrationWizardViewModelTest`'s
existing 6 cases re-run and pass unchanged, confirming AC5 — this story
never touched the ViewModel.

**Verified on-device (2026-08-19, SM-R900)**: ran the wizard through a real
capture end to end — `SUJOOD_1` → tapped Start → real ~4s capture → landed
on `SUJOOD_2` showing the exact new acknowledgment text, wrapped cleanly
across four lines with the `Start` chip still visible below (no truncation
of actual words; the very first glyph clips slightly at the round bezel's
left edge, but that's a pre-existing characteristic of this screen's
un-padded centered text also visible on the original, unchanged headline
text -- not something this story's longer strings introduced) — then
`SUJOOD_2` → `RUKU` (also confirmed, exact text match) → `RUKU` → real
capture → `SAVING` → `DONE` ("Calibration saved" / "Detection is now tuned
to you.", unchanged as expected) → tapped `Finish`, which correctly
navigated back out. `SAVING`'s own new acknowledgment text is unit-tested
but wasn't caught live on a screenshot -- it's a genuinely momentary state
(one DataStore write) that advanced to `DONE` between screenshot attempts,
same as it did before this story.
