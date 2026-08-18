# M5-09 — Persistent numeral + dots across ambient and interactive

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a worshipper glancing at my wrist mid-prayer, I want the rakaa numeral and sajda dots to be the one constant thing on screen, so that the display doesn't visibly change layout every time the watch flips between ambient and interactive — right now the interactive-mode screen shows a different "N / rakaa" text layout that appears and disappears as the screen wakes and dims, instead of the same numeral+dots simply changing brightness.

## Background
Found on real use (2026-08-18): `SessionScreen`'s ambient branch (`m4-01`/`m5-07`) renders a dim numeral plus two sajda-progress dots — nothing else. Its interactive (non-ambient) branch, unchanged since `m3-03`, renders a completely different, independently-styled layout: `"$rakaaCount"` on one line and a static `"rakaa"` label on the next, at full unstyled brightness, no dots at all. Every ambient⇄interactive transition during a live session swaps between these two different designs, which reads as the count "appearing and disappearing" rather than one persistent, always-legible display.

## Acceptance criteria
- [ ] Interactive-mode Session screen renders the same numeral + two-dot sajda-progress layout as ambient mode — one shared composable, not two independently-maintained layouts that can drift apart again (which is exactly how this gap happened)
- [ ] The two modes differ *only* in color/brightness: ambient keeps its existing user-configurable dim gray (`m5-07`, `SessionViewModel.ambientDimGray`) unchanged; interactive renders the same numeral+dots at a full-brightness theme color
- [ ] The standalone `"rakaa"` label text is dropped — redundant once the numeral+dots are persistent and already understood as "the session display," not a separate element that would still flicker in on its own
- [ ] No layout jump (position, size, dot placement) when the system toggles between ambient and interactive mid-session — verified on-device by watching a real transition, not just by inspecting each branch in isolation
- [ ] Touch-lock (`m4-02`) and the bottom-edge manual-end zone (`m4-04`) are unaffected — this story only touches what's rendered inside the existing ambient/interactive branches, not the touch-handling `Box`es around them

## Technical notes
Reference: `SessionScreen.kt`'s `AmbientSessionContent`/`SajdaDots` (`m4-01`, extended by `m5-07`) and the plain interactive `Column` in the `else` branch (`m3-03`) — this story replaces the latter's content with the former's, parameterized by color. `DESIGN-WEAROS.md` §2 "During prayer" describes the ambient design only; worth a short update once this ships to note the interactive screen mirrors it rather than showing separate text.

## Dependencies
Blocked by: m4-01-ambient-mode.md (complete), m5-07-ambient-sajda-dots-and-dimness.md (complete)
