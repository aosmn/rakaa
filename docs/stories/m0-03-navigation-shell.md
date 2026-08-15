# M0-03 — Empty Compose screens + nav shell

**Epic:** M0 — Scaffold

## Story
As a developer, I want the screen skeleton and navigation graph in place before any real feature work, so that later stories slot UI into a known structure instead of each inventing navigation.

## Acceptance criteria
- [x] Compose for Wear OS + Horologist added
- [x] `SwipeDismissableNavHost` wired with routes for: Start, Session, Summary, History, Settings, Onboarding (all placeholder content)
- [x] Confirmed installable on a real watch (not just emulator) — installs and navigates between placeholders

## Implementation notes (2026-08-15)

- **Structure**: `MainActivity` (`@AndroidEntryPoint`, matching the Hilt wiring from `m0-01`) hosts `RakaaNavHost` inside Horologist's `AppScaffold`. Routes live in `RakaaDestination` (enum, one source of truth for route strings). Five of six screens (`Session`/`Summary`/`History`/`Settings`/`Onboarding`) are identical placeholder bodies, so they share one `PlaceholderScreen(title)` composable rather than five copies of the same `Box`/`Text` — `Start` is genuinely different (a `ScalingLazyColumn` of chips linking to the other five) and stays separate.
- **Dependency versions required real iteration, not just "latest"**: the first attempt (latest stable Compose BOM `2026.08.00`) demanded `compileSdk 37`, which isn't an installable platform on this machine (or possibly anywhere yet — not visible via any SDK listing). Stepped the BOM down to `2026.06.01`, which only requires `compileSdk 36` — already installed. This *did* require bumping `compileSdk`/`targetSdk` from 35 to 36 in both `app` and `core-data` (Horologist and `androidx.activity` also independently required 36), which resolves the open question flagged in `m0-01`: **Robolectric 4.16.1 does support API 36** — confirmed empirically, `RakaaApplicationTest` still passes at the new SDK level.
- **Two real, separate lint/format findings, both fixed at the tool-config level, not by contorting the code**: detekt's and ktlint's default rulesets both assume lowerCamelCase function names, which conflicts with the mandatory PascalCase convention for `@Composable` functions. Fixed properly rather than suppressed line-by-line: `config/detekt/detekt.yml` (shared across all three modules) exempts `@Composable` from detekt's `FunctionNaming`, and a new root `.editorconfig` sets `ktlint_function_naming_ignore_when_annotated_with = Composable` for ktlint's equivalent rule. This is the standard fix for any detekt/ktlint + Compose project, not a one-off workaround.
- **Deliberately not built here** (per the story's own technical note): no touch-lock, no swipe-dismiss blocking on the Session screen — that's `m4-02`. Navigation between all six screens today uses default Wear swipe-to-dismiss to go back, which is exactly the stock behavior later stories will need to override only for the in-prayer Session screen.

### What's verified vs. not

**Verified by direct execution:** `./gradlew build` (assemble debug+release, all module tests, detekt, ktlint, Android lint) passes. `aapt2 dump badging` against the built debug APK confirms a real, structurally correct launchable activity (`com.rakaa.wear.MainActivity`, package `com.rakaa.wear`, `MAIN`/`LAUNCHER` intent-filter present in the merged manifest) — the strongest evidence obtainable without a device that the APK would install and open correctly.

**Verified on real hardware (2026-08-15):** paired and installed over Wi-Fi debugging (`adb pair` / `adb connect` / `./gradlew installDebug`) to a **Samsung Galaxy Watch (SM-R900)** — confirmed by `adb devices` and the `installDebug` output, not an emulator. Launched via `adb shell am start`. User confirmed on-device: the Start screen renders with the five chips, tapping navigates to each placeholder screen showing the correct title, and swipe-to-dismiss returns to Start. All three parts of AC3 confirmed.

## Technical notes
Reference: `PLAN.md` §3 app UI table. Session screen's swipe-dismiss block is NOT implemented here — that's m4-02; this story only establishes the nav graph shape.

## Dependencies
Blocked by: m0-01-gradle-scaffold.md
