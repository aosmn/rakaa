# M7-08 — Lightweight session-start drift check

**Epic:** M7 — Sajda detection accuracy hardening

_Added 2026-08-20, from the user's own framing while reviewing `m7-01`/`m7-02`'s findings: fitness/exercise apps commonly prompt "hold still to calibrate" at the exact moment a workout starts, not mid-workout. This story asks whether the same seam — the moment of intentional session start, before takbir, when the user is already interacting with the watch — can catch watch-fit drift before it causes a miscounted prayer, rather than only after (as `m7-01`'s field investigation did)._

## Story
As a worshipper, I want the app to notice when my watch fit may have drifted since I last calibrated, before I begin praying, so that a stale calibration doesn't silently miscount an entire prayer the way it did on 2026-08-19/20 — without turning every one of five daily prayers into a mini calibration wizard.

## Hard constraints (not negotiable, ruling out the obvious wrong answers)
- **Never runs during the prayer itself.** `DESIGN-WEAROS.md`/`DESIGN.md`'s "invisible... movement-free" principle is absolute past takbir — this is a *pre-session* check only, in the same window `StartScreen` already uses for `DndAccessCheck`/`AmbientDisplayCheck`.
- **Not a repeat of the full wizard.** `m7-02`'s jalsa→sujood→sujood→ruku sequence is ~15-20s of deliberate practice motion — appropriate once at onboarding (or when the user explicitly re-runs it), wrong to impose before every single prayer. Doing that would reintroduce the exact friction this app exists to remove.
- **Bounded frequency, not every session.** Even a *brief* check, if it fires before every prayer, is still an interruption this app's whole design posture argues against. Whatever mechanism is chosen needs an explicit, deliberately low-frequency trigger.

## Acceptance criteria
- [ ] Explicit design decision, with written rationale, on *what signal* detects drift — evaluate at least these candidates before picking one:
  - (a) **Geometry-invariance check**: the relative angles between the stored profile's own sujood/ruku/jalsa centroids should be unchanged by a pure watch-fit rotation (only their *absolute* direction shifts together) — so a live "neutral wrist" reading that doesn't fit the profile's own expected internal geometry is a drift signal without needing any new reference posture captured
  - (b) **A 5th lightweight reference posture** (e.g. arm-at-side / natural standing) added to the wizard, re-sampled briefly at session start and compared directly against the stored value
  - (c) **Fully passive/retrospective**: no session-start check at all — mine `m7-05`'s per-session diagnostics across recent sessions for a drift pattern and surface a suggestion afterward, never gating session start
- [ ] Whichever is chosen, the trigger frequency is explicit and justified (e.g. time-based like the DND/AOD one-time notices, or evidence-triggered by `m7-05` flagging an anomaly) — not "every session," with the reasoning recorded, not assumed
- [ ] If a live pre-session check is chosen ((a) or (b)), it integrates into `StartScreen`'s existing pre-session dialog chain (same one-time-per-need, dismissible shape as `DndAccessCheck`/`AmbientDisplayCheck`), not a new ad hoc mechanism
- [ ] A detected drift routes the user toward `m7-02`'s wizard (re-run calibration) — never a silent auto-correction of the stored profile. Matches `DESIGN.md`'s "an aid not an authority" principle and `m7-01`/`m7-02`'s own established preference for prompting re-onboarding over silently patching a stale reference
- [ ] Unit tests for whatever detection logic is built (pure `core-detection` math, if geometry-based) plus the pre-session UI wiring, following this project's established patterns
- [ ] Golden-trace suite and existing wizard/session tests unaffected — this is additive and pre-session-only, never touches live in-prayer classification

## Technical notes
Reference: `m7-01`'s addendum and `m7-02`'s implementation notes for the root evidence motivating this — a 5-day-old calibration and the user's real, held posture disagreeing by a rotation large enough to flip live classification outcomes in both directions (a phantom rakaa one way, a dropped sajda the other). Reference `StartScreen`'s existing `DndAccessCheck`/`AmbientDisplayCheck` for the established pre-session dialog chain pattern to extend rather than duplicate.

Candidate (a) is worth serious evaluation first: it needs no new capture at all (works against `m7-02`'s existing sujood/ruku/jalsa profile), and "does this live reading's relationship to the stored centroids still make geometric sense" is a strictly weaker, faster ask of the user than "hold a specific new pose."

## Dependencies
Blocked by: m7-02-wizard-jalsa-capture.md (needs the same-session profile shape this checks against). Loosely coordinate with m7-05-persistent-detection-diagnostics.md if candidate (c) is chosen.
