---
name: implement-story
description: Implement a story from docs/stories/ end-to-end against docs/PLAN.md's architecture, producing tested, DRY, clean code — not just code that compiles. Use when asked to implement, build, or pick up a specific story (e.g. "implement m2-04", "pick up the next story", "build the session service story").
---

# Implement Story

Implements one story file from `docs/stories/` against the architecture in `docs/PLAN.md` and the product spec in `docs/DESIGN-WEAROS.md` / `docs/DESIGN.md`. The deliverable is working, tested, reviewed code — treat "implemented" and "implemented + tested + clean" as the same bar, not two separate passes someone else does later.

## Input

Invoked as `/implement-story <story-id>`, e.g. `/implement-story m2-04-prayer-state-machine`. If no story is named, read `docs/stories/README.md`, list the next unchecked story whose dependencies are already satisfied, and confirm with the user before starting.

## Process

1. **Read before writing.**
   - Read the full story file: user story, acceptance criteria, technical notes, dependencies.
   - Read every doc section the story cites, plus `docs/PLAN.md` §1 (architectural decisions A1–A7) — these are constraints, not suggestions (e.g. `core-detection` has zero Android dependencies; DND's filter is persisted *before* it's changed; detection-pipeline changes are gated by golden-trace tests).
   - Verify every story listed under "Dependencies" is actually done — check its file for unticked boxes and confirm the code it should have produced exists. If a dependency is missing or incomplete, stop and say so; don't build on a foundation that isn't there.

2. **Check for reuse before writing anything new.**
   - Search the existing codebase for a component, utility, or pattern that already covers this need, or comes close. Extend or reuse in preference to duplicating.
   - If this story's code would naturally end up near-identical to another story's (e.g. two controllers with the same save/set/restore shape), factor out the shared part — but don't build abstractions the current story doesn't need yet. No speculative generality, no unused hooks "for later."

3. **Respect module boundaries.**
   - Put code in the module `docs/PLAN.md` §2/§3 specifies: `core-detection` is pure Kotlin (no Android import, ever), `core-data` handles persistence, `app` owns Android/UI/services/DI. An Android type leaking into `core-detection` is a defect in this codebase, not a style nit.
   - Constructor-inject dependencies (clock, sensors, repositories). No static/singleton state — it's what makes the detection and session logic unit-testable without a device.

4. **Write tests as part of the story, not after.**
   - Map acceptance criteria to tests 1:1 wherever a criterion is mechanically checkable — the test suite should double as the spec.
   - `core-detection` changes: JVM unit tests; if the change touches the detection pipeline, extend the golden-trace regression suite (`docs/PLAN.md` A3) rather than relying only on synthetic inputs.
   - Timing-sensitive logic (state machine, DND save/restore, haptic timing) uses injected fakes (`Clock`, fake sensors) — no `Thread.sleep`, no wall-clock dependence in a test.
   - For service/lifecycle code, prefer Robolectric over requiring a real device where the story allows it. Where a criterion explicitly needs on-device verification (several stories say "verified on-device" for OEM-specific behavior), don't fake a test for it — flag it as manual verification instead.

5. **Clean-up pass before calling it done.**
   - Re-read your own diff, not just the file you were focused on. Remove dead code, unused imports, and any comment that just restates what the code already says.
   - Look for logic duplicated across the files you touched in this change and collapse it.
   - Naming matches the vocabulary already established in the design docs and sibling code (`sajda`, `rakaa`, `jalsa` — not generic placeholders).

6. **Verify, don't assume.**
   - Run the relevant test task (module-scoped unless the story is genuinely cross-module) plus lint/format (`detekt`/`ktlint`, per `m0-02-ci-pipeline.md`).
   - Walk the story's acceptance criteria line by line against what was actually built and verified. Only check a box you've confirmed, not one that seems plausible.
   - If something can't be verified without a physical watch, say so plainly rather than marking it done.

7. **Close the loop.**
   - Tick completed acceptance criteria in the story file (`- [ ]` → `- [x]`) and reflect the story's completion in `docs/stories/README.md`.
   - Report: what was implemented and where, what's covered by automated tests vs. what still needs on-device verification, and any deviation from the story as written (a dependency that was thinner than expected, a criterion that surfaced a follow-up story).

## Non-negotiables (from docs/PLAN.md — apply regardless of what a story's checklist happens to spell out)

- No `INTERNET` permission, ever (A5) — the privacy promise is a verifiable property, not a policy.
- `core-detection` and `core-data` stay framework-agnostic; no Android types.
- DND: persist the pre-session interruption filter *before* changing it, restore it in `finally` and on service `onDestroy`. A DND-touching change that skips this is not done.
- This is greenfield code with no shipped users yet — delete and replace rather than deprecate, flag, or shim for backwards compatibility.
