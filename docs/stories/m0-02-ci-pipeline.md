# M0-02 — CI: assemble, JVM tests, lint

**Epic:** M0 — Scaffold

## Story
As a developer, I want every push to build, run JVM tests, and lint automatically, so that regressions in the detection core (our most safety-critical code) are caught before merge.

## Acceptance criteria
- [x] GitHub Actions workflow: `assembleDebug`, `test` (all modules), `detekt` + `ktlint`
- [ ] Workflow runs on PR and on push to main — **triggers correctly declared, execution unverified** (see notes)
- [x] Failing golden-trace tests (added in M2-05) block merge once they exist
- [x] Build cache configured so CI runtime stays reasonable as the project grows

## Implementation notes (2026-08-15)

- **Tooling:** [detekt](https://github.com/detekt/detekt) 1.23.8 + [ktlint-gradle](https://github.com/JLLeitschuh/ktlint-gradle) 14.2.0, applied per-module (`core-detection`, `core-data`, `app`) via the version catalog, same pattern as every other plugin in this project — no `subprojects {}` meta-configuration, to keep the root build script simple and each module's plugin list self-contained and readable.
- **`.github/workflows/ci.yml`**: one job on `ubuntu-latest`, JDK 17 (matches the toolchain pinned in `m0-01`), four separate steps for `assembleDebug` / `test` / `detekt` / `ktlintCheck` (kept separate rather than one combined command so a failure is individually visible in the GitHub UI), `gradle/actions/setup-gradle` for build/dependency caching (the official action — reused rather than hand-rolling `actions/cache` keys), and a test-report upload artifact for debugging failed runs. `concurrency` cancels superseded runs on the same ref.
- **AC3 (golden-trace tests block merge) needs no special wiring**: golden-trace tests (`m2-05`) will just be ordinary JUnit tests under `core-detection`'s test source set, already covered by the `./gradlew test` step. Confirmed true by construction, not by a real golden-trace test (none exist yet — `m2-05` isn't implemented).
- **Real findings, not just scaffolding**: `ktlintCheck` failed on first run against the two test files written in `m0-01` (`no-empty-first-line-in-class-body`, `function-signature`/`multiline-expression-wrapping` in `ModuleTestInfraTest.kt` and `RakaaApplicationTest.kt`). Fixed via `./gradlew ktlintFormat`, then re-verified `assembleDebug` + `test` still pass on the reformatted files. `detekt` found nothing to flag on the current (still tiny) codebase.
- **Known upstream deprecation, not ours to fix**: `detekt`/`ktlintCheck` runs emit a Gradle-10-incompatibility warning originating from `ReportingExtension.file(String)` inside the detekt-gradle-plugin itself (confirmed via `--warning-mode all`; nothing in our own build scripts calls that API). Not blocking; revisit when detekt ships a fix or when upgrading past Gradle 9.

### What's verified vs. not

**Verified by direct execution:** `./gradlew assembleDebug`, `./gradlew test`, `./gradlew detekt`, `./gradlew ktlintCheck` all pass locally on this machine, on the exact Gradle tasks the CI workflow invokes. Workflow YAML syntax validated (parsed successfully, all four check steps plus setup steps present as named entries).

**Not verified — no GitHub remote exists yet:** this project has no `.git` repository (confirmed via `git status`), so the workflow has never actually run in GitHub Actions. AC2 is therefore left unchecked: the trigger configuration (`on: pull_request`, `on: push: branches: [main]`) is written correctly, and every task it invokes is proven to work locally, but I can't claim "runs on PR and push to main" as *observed* behavior — that needs `git init`, a GitHub remote, and a real PR/push, which are the user's call, not something to do silently as part of a lint/CI story. Similarly, `gradle/actions/setup-gradle`'s actual cache-hit speedup across runs is unverified for the same reason — the configuration is correct and follows the standard pattern, but there's no CI history yet to measure against.

## Technical notes
This is infrastructure only — no golden traces exist yet at M0, but the pipeline must be ready to gate on them as soon as M2-05 lands.

## Dependencies
Blocked by: m0-01-gradle-scaffold.md
