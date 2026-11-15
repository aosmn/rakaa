# M8-01 — Move the watch app to the shared `com.rakaa` application ID

**Epic:** M8 — Phone app

## Story
As the developer, I want the watch app and the upcoming phone app to share one application ID, so that a later phone↔watch link (Wear Data Layer) is possible without renaming a released app.

## Acceptance criteria
- [ ] `app/build.gradle.kts`: `applicationId = "com.rakaa"`. `namespace` stays `com.rakaa.wear`, so no Kotlin package or `R`/`BuildConfig` churn.
- [ ] Every place that uses `com.rakaa.wear` as an *installed package name* (not a Kotlin package) is updated:
  - `adb` commands in `handoff.md` and the story docs that future work will copy (`run-as`, `am start`, `dumpsys package`, `pm path`);
  - `/sdcard/Android/data/<pkg>/files/traces/` in TraceRecorder docs and `traces/MANIFEST.md`.
  - Historical story notes describing what was done at the time can stay as written.
- [ ] Anything that builds a URI or ID from `packageName` at runtime is checked to still work, e.g. DND condition IDs and tile/complication component names in the manifest.
- [ ] On-device migration done without losing user data:
  1. back up `files/datastore/*.pb` from `com.rakaa.wear` (`adb shell run-as com.rakaa.wear cat …`);
  2. install the `com.rakaa` build;
  3. launch once, then force-stop;
  4. restore the files via `run-as com.rakaa`;
  5. confirm the calibration profile, history and settings survived (History screen plus hand-decoded `.pb`, per the handoff's technique).
- [ ] The old `com.rakaa.wear` install is uninstalled, but only after the restore is confirmed.
- [ ] Unit tests, detekt and ktlint are still green. Installed build confirmed current (`dumpsys package com.rakaa | grep lastUpdateTime`).

## Technical notes
- **Why now:** the Wear Data Layer (`MessageClient`/`DataClient`) only delivers between apps that share an application ID and signing key. Play also pairs a phone listing with its watch listing by package. Nothing has been published yet (`m6-05` is still open), so this rename is free today and expensive after release.
- **Same ID, two APKs:** a phone APK and a Wear APK can share an application ID. The Wear one is told apart by `<uses-feature android:name="android.hardware.type.watch"/>`, which `app`'s manifest already declares as a standalone Wear app.
- **Data loss risk:** Android treats a new application ID as a different app with empty storage. The backup/restore is the whole point of the on-device AC. Don't uninstall the old app before the restore is confirmed.

## Dependencies
None. This is the first M8 story.
