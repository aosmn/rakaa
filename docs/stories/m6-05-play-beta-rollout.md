# M6-05 — Play listing + closed beta

**Epic:** M6 — Beta & polish

## Story
As a product owner, I want a closed beta with real testers praying real prayers, so that we validate accuracy and reliability with people outside the project before any public release.

## Acceptance criteria
- [ ] Play Store listing drafted (standalone Wear OS app, `com.google.android.wearable.standalone = true`, per `PLAN.md` §3)
- [ ] Closed beta track configured; beta cohort recruited (ideally distinct from M1-03's tracing testers, to validate against fresh users)
- [ ] Feedback/reporting mechanism for beta testers to flag miscounts or DND issues
- [ ] Exit target: beta cohort reports ≥95% session accuracy without recalibration, and zero DND-stuck incidents (per `PLAN.md` §4 M6 exit criterion)

## Technical notes
Reference: `PLAN.md` §4 M6 exit criterion and scope list.

## Dependencies
Blocked by: m6-01-battery-bench.md, m6-02-device-matrix.md, m6-03-localization-rtl.md, m6-04-accessibility.md, m7-01-calibration-quality-gate.md, m7-02-wizard-jalsa-capture.md, m7-03-confidence-margin-confirmation.md, m7-04-sustained-hold-retune.md, m7-09-jalsa-transition-merge.md

**Note (2026-08-20):** the M7 stories were added after two confirmed on-device false-count incidents the same week (see `PLAN.md` §4 M7 and `m7-01`'s notes). Recruiting a beta cohort to validate ≥95% accuracy while that defect is still live would produce misleading beta feedback, not real signal — hence the added blockers ahead of the pre-existing M6 ones. `m7-05`/`m7-06`/`m7-07` are valuable but not added as hard blockers here: they improve diagnosability and tooling rather than fixing the confirmed correctness defect itself.

**Note (2026-08-22):** `m7-09` added as a blocker too — a real, freshly-calibrated on-device field incident the same day `m7-03` was verified (missed second sajdas, reproduced on two real Fajr prayers) is exactly the kind of confirmed correctness defect this note already argues blocks a beta cohort from producing real signal.
