# M8-03 — `:mobile` phone app module scaffold

**Epic:** M8 — Phone app

## Story
As the developer, I want a phone app module in this repo that builds, runs and passes CI next to the watch app, so that the counter screens have a home.

## Acceptance criteria
- [x] `settings.gradle.kts` includes `:mobile`.
- [x] `mobile/build.gradle.kts`:
  - mirrors `app`'s setup (Hilt + KSP, detekt with the shared config, ktlint, Compose compiler, compileSdk/targetSdk 36, Java 17 bytecode);
  - `applicationId = "com.rakaa"` (shared with the watch, see m8-01), `namespace = "com.rakaa.mobile"`, `minSdk = 29`;
  - depends on `:core-detection` and `:core-data`.
- [x] `gradle/libs.versions.toml` adds phone Compose Material 3 (`androidx.compose.material3:material3`, versioned by the existing `composeBom`) and `androidx.navigation:navigation-compose`. Both must resolve against compileSdk 36; check the resolved version doesn't demand 37 (handoff env note).
- [x] App shell:
  - `RakaaApplication` (`@HiltAndroidApp`) and `MainActivity` (`@AndroidEntryPoint`, edge-to-edge);
  - a dark-only `CounterTheme` mirroring qadaa-native's `counterTheme` (`src/utils/theme.js`): black background/surface, `#FFFFFFB3` on-surface, teal primary, a dark teal filled-button colour;
  - a NavHost with a placeholder Setup screen.
- [x] The manifest declares no `android.hardware.type.watch`, and it requires `android.hardware.sensor.light` with `required="false"`, so the NoSensor screen (m8-05) handles phones without one rather than Play hiding the app.
- [x] `./gradlew assembleDebug test detekt ktlintCheck` is green for all modules. CI picks up `:mobile` automatically, since `ci.yml` runs the root tasks.
- [x] The debug APK installs and launches on a real phone.

## Technical notes
- **CI JDK mismatch:** the 2026-09-20 commit `463f9f1` says Robolectric (SDK 36) and lint need JDK 21 at runtime, but `.github/workflows/ci.yml` still sets up JDK 17 and installs `platforms;android-35`. Fix both here, or file a follow-up, since this story adds more Robolectric tests.
- **Theme values:** read them from qadaa-native's `theme.js` and `colors.js`; don't eyeball them.

## Dependencies
Blocked by: m8-01-shared-application-id.md (for the shared ID; the module itself could be scaffolded first).

## Implementation notes (2026-11-15)
- **Built:**
  - `mobile/` (`RakaaApplication`, `MainActivity` with edge-to-edge and dark system bars, `RakaaNavHost` + `RakaaDestination`, placeholder `SetupScreen` with the header and reminder footer);
  - `CounterTheme` and `CounterColors`;
  - the launcher icon, copied from the watch app's crescent so both apps share one icon.
- **Dependencies:** `navigation-compose` is pinned at **2.9.8**. Every 2.10.x release declares `minCompileSdk=37` in its AAR metadata (checked directly), which is the handoff's compileSdk 37 trap. Material 3 and `ui-test-junit4` come from the existing `composeBom`.
- **Deviations from the story as written:**
  - **Theme colours are navy and orange, not black and teal.** The AC's "black/teal" came from qadaa-native's older spec doc, while its current `src/utils/theme.js` (what the technical notes say to follow) uses deep navy surfaces (`#0E1A33`), orange primary (`#F5A962`), navy on-primary, and `#FFFFFFB3` body text. Countdown and counting stay pure black (`CounterColors.Black`, for m8-05).
  - **`core-data` minSdk lowered from 30 to 29.** As a library it carried the watch's A6 floor, which blocked the phone's 29. Nothing in it needs API 30. The watch app itself stays at 30.
  - **No manifest-wide portrait lock.** The spec locks portrait only while counting (m8-05 sets it at runtime), and lint flags fixed orientations, which Android 16 ignores on large screens.
- **CI:** `.github/workflows/ci.yml` now sets up JDK 21 and installs `platforms;android-36` / `build-tools;36.0.0`, matching `463f9f1` and compileSdk 36. **Unverified:** nothing has been pushed, so CI has never run (handoff).
- **Tests:** `MainActivityTest` (Robolectric + Compose rule, the real Hilt app) launches on Setup. Full project checks are green: app 140, core-detection 94, mobile 1, plus detekt, ktlint and `:mobile:lintDebug`. The remaining lint warnings are the accepted SDK-36 pin and `allowBackup="false"` (same as the watch).
- **Build note:** after renaming `mipmap-anydpi-v26` to `mipmap-anydpi`, the Gradle build cache served a stale resource merge ("ic_launcher not found") until `--rerun-tasks`. If it recurs, that's the cause.
- **On device (2026-11-15):** installed on a Galaxy S22 Ultra (SM-S908B) over wireless debugging. `lastUpdateTime` matches the build. It launched (`am start -W`, about 1.1 s) on the navy Setup screen, edge to edge, with no crash in logcat (screenshot checked).
  - **Environment note for the handoff:** the Debian-packaged `/usr/bin/adb` (34.0.5) is first on PATH. Use the SDK's `~/Android/Sdk/platform-tools/adb` (37.0.1) for the phone; it found the connect port via `adb mdns services` once paired.
