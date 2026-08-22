# M7-06 — Flag rakaa-count mismatches in history, not just odd sajda counts

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a worshipper reviewing my prayer history, I want a session flagged when its rakaa count doesn't match the prayer's expected rakaat, so that a phantom or missing rakaa is visible instead of looking like a normal completed session.

## Acceptance criteria
- [ ] `HistoryRepository`/`PrayerSession`'s derived anomaly logic extended: flag when `rakaaCount != prayerType.expectedRakaat` (for prayer types with a defined expected count), in addition to the existing odd-sajda-count check
- [ ] `HistoryScreen`'s anomaly note text distinguishes the two cases (unpaired sajda vs. rakaa-count mismatch), staying neutral in tone — matching `m5-04`'s existing "honest, non-gamified note" design decision, not alarming
- [ ] Unit tests: an *even*-sajda-count session with a wrong rakaa count (the exact shape of the field-observed incident below) is now flagged; a correct 4-rakaa/8-sajda session is not
- [ ] `OPEN`/`TARAWEEH` prayer types (no fixed expected rakaat) explicitly excluded from this check, documented as an intentional exception, not an oversight

## Technical notes
Directly motivated by pulling this user's own `history.pb` off the paired watch on 2026-08-20: a 2026-08-19 22:44 Isha session recorded **5 rakaa / 10 sajda** — an *even* sajda count, so today's odd-count-only anomaly check renders it as looking clean — which the user confirmed was actually a 4-rakaa prayer with a witnessed double-count during the final tashahhud (root-caused in `m7-01`). This is the concrete gap that let a real phantom rakaa hide in the existing UI.

## Dependencies
Blocked by: m5-04-history-screen.md
