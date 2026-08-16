# M5-03 — Settings screen

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want a single place to control haptic modes, session timeout, and re-run calibration, so that I can tune the app to my preferences without digging through menus.

## Acceptance criteria
- [x] Settings screen exposes: the three haptic toggles from M4-05 (rakaa count / final-rakaa cue — mutually exclusive; sajda tick — independent), inactivity timeout duration, and a "re-run calibration" entry point into M5-01
- [x] All settings persisted via `core-data` `SettingsProto` (per `PLAN.md` §3 core-data)
- [x] Defaults match the design: all haptics off by default (per `DESIGN-WEAROS.md` §2)

## Technical notes
Reference: `PLAN.md` §3 core-data `SettingsProto`, §3 app UI table.

Added scope (2026-08-16, `m5-07`): this screen also needs an ambient-numeral-dimness control once built — `m5-07` is blocked on this story existing at all, rather than building its own bespoke settings surface. Worth including in the same `SettingsProto`/screen pass rather than bolting on separately later.

## Dependencies
Blocked by: m4-05-haptics-controller.md, m5-01-calibration-wizard.md

## Implementation notes (2026-08-16)

**Persistence.** New `core-data/src/main/proto/settings.proto` → `SettingsProto`
(`rakaa_feedback_mode` enum, `sajda_tick_enabled` bool, `inactivity_timeout_minutes`
and `ambient_numeral_dim_gray` int32s), a `SettingsSerializer` mirroring the
existing `CalibrationProfileSerializer`/`DndStateSerializer` pattern, and
`provideSettingsStore` in `app`'s `DataStoreModule`. proto3's zero value *is*
the real default for every field (`RAKAA_FEEDBACK_MODE_OFF = 0`; `0` for the
two int32s means "never set, use the real default") rather than a separate
"unspecified" sentinel — `DESIGN-WEAROS.md`'s real default for haptics is off
already, so a fresh/never-touched proto resolves correctly with no extra
has-this-been-set bookkeeping. `SettingsRepository` (new, `app` module) is the
one place that resolves proto zero-values into concrete `AppSettings` — every
reader (ViewModel, `SessionService`) always sees resolved values.

**Mutual exclusivity.** The three haptic toggles from M4-05 are exposed as one
`rakaaFeedbackMode` "tap to cycle" chip (Off → Count → FinalCue → Off) rather
than two independent booleans, which is what makes the count/final-cue
exclusivity structural instead of policed — plus a separate, independent
`sajdaTickEnabled` toggle. Matches this app's existing chip-list idiom
(`StartScreen`'s prayer picker, `OnboardingScreen`'s wizard) rather than
introducing a new control type this codebase doesn't use anywhere else.

**Added scope beyond the story's 3 ACs, both flagged as deliberate:**
- *A7 (`PLAN.md` §1) dynamic latency selection*: `m4-05`'s own notes explicitly
  named this as "m5-03's job" — `SessionService` now reads settings once per
  session and picks unbatched sensor delivery when any haptic mode is on
  (taps must land during the sajda rise), batched (2s) otherwise. Previously
  hardcoded unbatched-always.
- *Inactivity timeout is now actually configurable*: `PrayerStateMachine`/
  `DetectionPipeline` gained an `inactivityTimeoutNanos` constructor parameter
  (defaulting to the existing hardcoded value, so every other caller is
  unaffected), and `SessionService` now threads the persisted setting through.
- The temporary `defaultHapticsSettings` override (added earlier this session
  to unblock on-device haptics testing before this story existed) was deleted
  outright — `SettingsRepository`/`AppSettings.haptics` is now the one real
  source of truth. Confirmed zero other call sites before deleting.

**Deliberately not persisted:** no `stillnessVarianceThreshold`-equivalent
control — matches `m5-01`'s own precedent of keeping calibration-tuning
constants out of user-facing settings. Not in scope here.

**Real async-testing hazards found and fixed** (all confirmed empirically via
repeated runs, not assumed — see doc comments on the two new test classes for
full detail):
1. `SettingsViewModel.settings` uses `SharingStarted.Eagerly`, not
   `WhileSubscribed` — the `cycle*`/`toggle*` methods read `settings.value`
   directly to compute "next," and `WhileSubscribed` never starts collecting
   without a real subscriber, which a plain unit test never provides.
2. Assertions await the real outcome via `settings.first { predicate }`
   rather than `Job.join()` + an immediate `.value` read — `join()` on a
   write's own coroutine doesn't guarantee the ViewModel's *separate*
   `stateIn` collector has processed the corresponding re-emission yet.
3. Both `SettingsRepositoryTest` and `SettingsViewModelTest` now explicitly
   cancel `vm.viewModelScope` and a test-owned `dataStoreScope` (passed
   explicitly to `DataStoreFactory.create`) in `@After` — without this, a
   still-running collector coroutine or DataStore's own uncancelled internal
   scope leaked past each test and intermittently threw into a later,
   unrelated test in the same JVM fork (`UncaughtExceptionsBeforeTest`/
   stale-Main-dispatcher failures). Verified stable across 12x isolated,
   4x full `:app:testDebugUnitTest`, and 3x whole-project repeated runs.

**Verification:** `:app:testDebugUnitTest` (including `SessionServiceTest`,
Robolectric, confirming the new `SettingsRepository` injection), `detekt`,
`ktlintCheck`, and `:app:assembleDebug`/`:app:assembleRelease` all pass.
On-device: user-confirmed working (2026-08-16) — chips cycle correctly,
re-run-calibration navigates into the wizard, and real usage over several
live prayer sessions surfaced two real follow-ups, both addressed separately:
a false-sajda field report (led to adding debug-only detection diagnostic
logging, since none existed) and haptic-tap-duration tuning (rakaa-count tap
lengthened after real feedback that rakaa 1 read too close to the sajda
tick) — see their own commits, not re-litigated here since neither is
specific to this story's own 3 ACs.
