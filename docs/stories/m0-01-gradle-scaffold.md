# M0-01 — Multi-module Gradle project setup

**Epic:** M0 — Scaffold

## Story
As a developer, I want the four-module project structure in place with correct dependency boundaries, so that detection logic is physically prevented from depending on Android.

## Acceptance criteria
- [x] Modules created: `app`, `core-detection`, `core-data`, matching `PLAN.md` §2
- [x] `core-detection` has **no** Android Gradle plugin applied and no `android.*` imports possible (pure Kotlin/JVM module)
- [x] `core-data` depends on `core-detection`; `app` depends on both
- [x] Hilt wired in `app` for DI; `core-detection`/`core-data` remain framework-agnostic (constructor injection only)
- [x] Version catalog (`libs.versions.toml`) for all dependencies
- [x] `./gradlew build` succeeds from a clean checkout

## Implementation notes (2026-08-15)

- **AGP 9.x has built-in Kotlin support** — the separate `org.jetbrains.kotlin.android` plugin is no longer applied to `app`/`core-data`; AGP now provides Kotlin compilation itself. `core-detection` still applies `org.jetbrains.kotlin.jvm` directly since it's a plain JVM module, unaffected by this change. Discovered empirically (AGP refused to apply the old plugin); the version catalog and root `build.gradle.kts` no longer declare a `kotlin-android` plugin alias.
- **`compileSdk`/`targetSdk` pinned to 35, not the newer 36** platform installed locally — chosen for Robolectric compatibility (unverified whether 4.16.1 supports 36 yet), not because 36 is unavailable. Revisit once Robolectric confirms support.
- **Toolchain pinned to JDK 17** for this module tree (`compileOptions` in both Android modules; `core-detection` doesn't need a JDK pin beyond the Gradle daemon's own JVM since it has no Android compile step). Project-local `.tool-versions` (asdf) pins the shell to `openjdk-17`, separate from the machine's global JDK 18.
- **`app` is minimal by design**: only `RakaaApplication` (`@HiltAndroidApp`) + manifest + `strings.xml`. No `MainActivity`, no launcher icon, no nav graph — those belong to `m0-03-navigation-shell.md`, not this story.
- Lint required `com.google.android.wearable.standalone` meta-data in the manifest (build fails without it, not just a style warning) — added with `value="true"` since the design has no phone companion app.
- Tests: `core-detection` gets one coroutines-flow smoke test proving the pure-JVM test task and `kotlinx-coroutines-test` work; `app` gets one Robolectric test proving `RakaaApplication`'s Hilt component actually initializes (not just compiles). `core-data` has no tests yet — it has no production code yet either; its `SettingsProto`/`CalibrationProto`/`HistoryProto` schemas arrive in M5 stories.
- Verified directly, not assumed: `./gradlew clean build` succeeds; `:core-detection:dependencies` has zero `android.*`/`com.google.android.*` artifacts on its classpath; `:core-data:dependencies` shows `project :core-detection`; `:app:dependencies` shows both `project :core-detection` and `project :core-data`; both unit tests pass (verified via `build/test-results/**/*.xml`, not just "build succeeded").
- Added `.gitignore` (build outputs, `.gradle/`, `local.properties`, `.idea/`) since none existed — standard hygiene for a project about to be put under version control, not a scope departure.
- Not verified (no CI yet — that's `m0-02-ci-pipeline.md`): detekt/ktlint, since neither is wired up by this story.

## Technical notes
Reference: `PLAN.md` §2 module structure, A1 (pure-Kotlin detection core).

## Dependencies
None — first story.
