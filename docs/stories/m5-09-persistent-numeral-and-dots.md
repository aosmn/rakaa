# M5-09 — Persistent numeral + dots across ambient and interactive

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a worshipper glancing at my wrist mid-prayer, I want the rakaa numeral and sajda dots to be the one constant thing on screen, so that the display doesn't visibly change layout every time the watch flips between ambient and interactive — right now the interactive-mode screen shows a different "N / rakaa" text layout that appears and disappears as the screen wakes and dims, instead of the same numeral+dots simply changing brightness.

## Background
Found on real use (2026-08-18): `SessionScreen`'s ambient branch (`m4-01`/`m5-07`) renders a dim numeral plus two sajda-progress dots — nothing else. Its interactive (non-ambient) branch, unchanged since `m3-03`, renders a completely different, independently-styled layout: `"$rakaaCount"` on one line and a static `"rakaa"` label on the next, at full unstyled brightness, no dots at all. Every ambient⇄interactive transition during a live session swaps between these two different designs, which reads as the count "appearing and disappearing" rather than one persistent, always-legible display.

## Acceptance criteria
- [x] Interactive-mode Session screen renders the same numeral + two-dot sajda-progress layout as ambient mode — one shared composable, not two independently-maintained layouts that can drift apart again (which is exactly how this gap happened)
- [x] The two modes differ *only* in color/brightness: ambient keeps its existing user-configurable dim gray (`m5-07`, `SessionViewModel.ambientDimGray`) unchanged; interactive renders the same numeral+dots at a full-brightness theme color
- [x] The standalone `"rakaa"` label text is dropped — redundant once the numeral+dots are persistent and already understood as "the session display," not a separate element that would still flicker in on its own
- [x] No layout jump (position, size, dot placement) when the system toggles between ambient and interactive mid-session — verified on-device by watching a real transition, not just by inspecting each branch in isolation
- [x] Touch-lock (`m4-02`) and the bottom-edge manual-end zone (`m4-04`) are unaffected — this story only touches what's rendered inside the existing ambient/interactive branches, not the touch-handling `Box`es around them

## Technical notes
Reference: `SessionScreen.kt`'s `AmbientSessionContent`/`SajdaDots` (`m4-01`, extended by `m5-07`) and the plain interactive `Column` in the `else` branch (`m3-03`) — this story replaces the latter's content with the former's, parameterized by color. `DESIGN-WEAROS.md` §2 "During prayer" describes the ambient design only; worth a short update once this ships to note the interactive screen mirrors it rather than showing separate text.

## Dependencies
Blocked by: m4-01-ambient-mode.md (complete), m5-07-ambient-sajda-dots-and-dimness.md (complete)

## Implementation notes (2026-08-19, done — verified on-device)

**Where it lives:** `SessionScreen.kt`. `AmbientSessionContent` (m4-01,
extended by `m5-07`) renamed to `SessionDisplay` and parameterized by a new
`ambient: Boolean` flag instead of being ambient-only; the old interactive
`else` branch's separate `Column`/`"$rakaaCount"`/`"rakaa"`-`Text` layout was
deleted outright and replaced with a call to the same `SessionDisplay`.
`numeralColor`/`dotColor`/`background` are each a two-way `if (ambient) ...
else ...` inside `SessionDisplay` — ambient keeps the exact existing
`ambientDimGray`/`MIN_DOT_GRAY` logic unchanged, interactive resolves to
`MaterialTheme.colors.onBackground` (numeral+dots, no floor needed — already
full brightness) over `MaterialTheme.colors.background` (the app's own
themed near-black, `RakaaTheme`'s `0xFF0A0A0C` — visually indistinguishable
from ambient's pure `Color.Black` at a glance, deliberately not unified into
one constant since ambient's true-black is itself a `DESIGN-WEAROS.md` §2
requirement independent of the app's regular theme). No new dependencies,
no touch-handling `Box`es touched.

**On-device verification (2026-08-19, same SM-R900):** installed via
`installDebug`, ran a live session. Confirmed interactive mode renders the
numeral+dots (no `"rakaa"` label) at full brightness. This device's
Always-On Display is off at the OS level (`m4-06`'s known, pre-existing
gap), so the *system* never grants the app an ambient state to render into
under normal conditions — the screen just sleeps instead of dimming.
Force-enabled ambient with `adb shell settings put global ambient_enabled 1`
(same technique `m4-06`'s addendum already documented as temporarily
effective on this device before Samsung's power management reverts it) to
actually observe a real ambient render: confirmed the numeral+dots sit at
the identical position/size/spacing as interactive mode, just dimmed, with
no layout jump between the two screenshots. Also confirmed touch-lock still
swallows a mid-screen tap and the bottom-edge long-press manual-end zone
still ends the session cleanly into Summary — neither was touched by this
change, both re-verified anyway. Reverted `ambient_enabled` back to `0`
afterward to leave the device as found.

Also updated: `docs/DESIGN-WEAROS.md` §2 already stated this as the decided
design ahead of implementation (added when this story was scoped), so no
further doc change was needed there.
