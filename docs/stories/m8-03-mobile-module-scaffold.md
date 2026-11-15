# M8-03 — `:mobile` phone app module scaffold

**Epic:** M8 — Phone app

## Story
As the developer, I want a phone app module in this repo that builds, runs and passes CI next to the watch app, so that the counter screens have a home.

## Acceptance criteria
- [ ] `settings.gradle.kts` includes `:mobile`.
- [ ] `mobile/build.gradle.kts`:
  - mirrors `app`'s setup (Hilt + KSP, detekt with the shared config, ktlint, Compose compiler, compileSdk/targetSdk 36, Java 17 bytecode);
  - `applicationId = "com.rakaa"` (shared with the watch, see m8-01), `namespace = "com.rakaa.mobile"`, `minSdk = 29`;
  - depends on `:core-detection` and `:core-data`.
- [ ] `gradle/libs.versions.toml` adds phone Compose Material 3 (`androidx.compose.material3:material3`, versioned by the existing `composeBom`) and `androidx.navigation:navigation-compose`. Both must resolve against compileSdk 36; check the resolved version doesn't demand 37 (handoff env note).
- [ ] App shell:
  - `RakaaApplication` (`@HiltAndroidApp`) and `MainActivity` (`@AndroidEntryPoint`, edge-to-edge);
  - a dark-only `CounterTheme` mirroring qadaa-native's `counterTheme` (`src/utils/theme.js`): black background/surface, `#FFFFFFB3` on-surface, teal primary, a dark teal filled-button colour;
  - a NavHost with a placeholder Setup screen.
- [ ] The manifest declares no `android.hardware.type.watch`, and it requires `android.hardware.sensor.light` with `required="false"`, so the NoSensor screen (m8-05) handles phones without one rather than Play hiding the app.
- [ ] `./gradlew assembleDebug test detekt ktlintCheck` is green for all modules. CI picks up `:mobile` automatically, since `ci.yml` runs the root tasks.
- [ ] The debug APK installs and launches on a real phone.

## Technical notes
- **CI JDK mismatch:** the 2026-09-20 commit `463f9f1` says Robolectric (SDK 36) and lint need JDK 21 at runtime, but `.github/workflows/ci.yml` still sets up JDK 17 and installs `platforms;android-35`. Fix both here, or file a follow-up, since this story adds more Robolectric tests.
- **Theme values:** read them from qadaa-native's `theme.js` and `colors.js`; don't eyeball them.

## Dependencies
Blocked by: m8-01-shared-application-id.md (for the shared ID; the module itself could be scaffolded first).
