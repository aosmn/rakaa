# M8-01 — Move the watch app to the shared `com.rakaa` application ID

**Epic:** M8 — Phone app

## Story
As the developer, I want the watch app and the upcoming phone app to share one application ID, so that a later phone↔watch link (Wear Data Layer) is possible without renaming a released app.

## Acceptance criteria
- [x] `app/build.gradle.kts`: `applicationId = "com.rakaa"`. `namespace` stays `com.rakaa.wear`, so no Kotlin package or `R`/`BuildConfig` churn.
- [x] Every place that uses `com.rakaa.wear` as an *installed package name* (not a Kotlin package) is updated:
  - `adb` commands in `handoff.md` and the story docs that future work will copy (`run-as`, `am start`, `dumpsys package`, `pm path`);
  - `/sdcard/Android/data/<pkg>/files/traces/` in TraceRecorder docs and `traces/MANIFEST.md`.
  - Historical story notes describing what was done at the time can stay as written.
- [x] Anything that builds a URI or ID from `packageName` at runtime is checked to still work, e.g. DND condition IDs and tile/complication component names in the manifest.
- [x] On-device migration done without losing user data:
  1. back up `files/datastore/*.pb` from `com.rakaa.wear` (`adb shell run-as com.rakaa.wear cat …`);
  2. install the `com.rakaa` build;
  3. launch once, then force-stop;
  4. restore the files via `run-as com.rakaa`;
  5. confirm the calibration profile, history and settings survived (History screen plus hand-decoded `.pb`, per the handoff's technique).
- [x] The old `com.rakaa.wear` install is uninstalled, but only after the restore is confirmed.
- [x] Unit tests, detekt and ktlint are still green. Installed build confirmed current (`dumpsys package com.rakaa | grep lastUpdateTime`).

## Technical notes
- **Why now:** the Wear Data Layer (`MessageClient`/`DataClient`) only delivers between apps that share an application ID and signing key. Play also pairs a phone listing with its watch listing by package. Nothing has been published yet (`m6-05` is still open), so this rename is free today and expensive after release.
- **Same ID, two APKs:** a phone APK and a Wear APK can share an application ID. The Wear one is told apart by `<uses-feature android:name="android.hardware.type.watch"/>`, which `app`'s manifest already declares as a standalone Wear app.
- **Data loss risk:** Android treats a new application ID as a different app with empty storage. The backup/restore is the whole point of the on-device AC. Don't uninstall the old app before the restore is confirmed.

## Dependencies
None. This is the first M8 story.

## Implementation notes (2026-11-15)
- **Code:** one line. `app/build.gradle.kts` has `applicationId = "com.rakaa"`; `namespace` stays `com.rakaa.wear`. Nothing in the watch code hard-codes the installed package name:
  - manifest component names resolve against the namespace;
  - the tile's launch action reads `packageName` at runtime;
  - the watch's DND uses `setInterruptionFilter`, which has no package-based condition id.
  - The built APK checks out with `aapt2 dump badging`: `package: name='com.rakaa'`, still `uses-feature android.hardware.type.watch`.
  - `app` 140/140; detekt and ktlint clean.
- **Migration on the real watch (SM-R900), reconnected over wireless debugging:**
  1. Backed up `files/datastore/{calibration_profile,settings,history}.pb` (94/4/540 bytes) with `run-as com.rakaa.wear` (the installed build was debuggable), plus `shared_prefs/rakaa_prefs.xml` and the 4 trace recordings in `/sdcard/Android/data/com.rakaa.wear/files/traces/`. The traces are byte-identical to the ones already committed. There was no `dnd_state.pb`, so no DND restore was pending.
  2. Installed the `com.rakaa` build alongside the old app, launched it once, force-stopped it.
  3. Restored the datastore files via `/data/local/tmp` and `run-as com.rakaa cp`; SHA-256 of all three matches the backup. Permissions were reset to the originals (`700` directory, `600` files).
  4. **Found during the migration (not in the story):** a new application ID is a new app to Android, so none of the old app's runtime grants carried over. Restored the user's earlier choices:
     - `pm grant` for `ACTIVITY_RECOGNITION` and `POST_NOTIFICATIONS`;
     - `cmd notification allow_dnd com.rakaa`, because this watch has no system page for DND access (m5-02);
     - `rakaa_prefs.xml`, which holds the one-time DND/Always-On notices already seen.
  5. Verified: the app opens straight to the prayer list (calibration found, no wizard), and the History screen shows the restored 23 August sessions. Installed build confirmed current (`lastUpdateTime 2026-11-15 13:52:04`).
  6. With the user's go-ahead, uninstalled `com.rakaa.wear`.
- **Docs:**
  - `handoff.md`'s reusable environment commands now use `com.rakaa` (`dumpsys package`, `pm path`, `am start`, `run-as`), plus a new environment note.
  - **Gotcha:** because the application ID and the namespace now differ, the watch's activity must be named in full, as `am start -n com.rakaa/com.rakaa.wear.MainActivity`; the shorthand `.MainActivity` would point at `com.rakaa.MainActivity`.
  - Historical story notes (m1-02, m5-x, m7-x) still say `com.rakaa.wear`, as allowed by the AC: they describe what was true then. `traces/MANIFEST.md` had no package paths.
- **Backup location:** this session's scratchpad (`watch-backup/`), which isn't permanent. The datastore content now lives in the new app, and the traces are in the repo.
