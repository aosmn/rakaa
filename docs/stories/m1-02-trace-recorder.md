# M1-02 — Debug recorder + labeling + export

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a developer, I want a debug-only screen that records raw accelerometer data alongside human-entered sajda timestamps, so that I can build a labeled dataset to prove (or disprove) that sujood is detectable before investing in the full detector.

## Acceptance criteria
- [x] Debug-build-only screen (must not exist in release builds — gate via build variant, not just a hidden menu)
- [x] Start/stop recording; tap-to-label button the tester presses at each sajda during a real prayer, timestamped against the same clock as the accel stream
- [x] Export to CSV via `adb pull` (accel samples + label events, per `PLAN.md` §2 `core-detection/src/test/resources/traces/` format)
- [x] Recorder captures wrist (left/right) and strap fit (loose/snug) as trace metadata
- [x] *(follow-up, 2026-08-15)* Recorder also captures prayer type (Fajr/Dhuhr/Asr/Maghrib/Isha/Open) as trace metadata, with its expected rakaat count — see notes below

## Implementation notes (2026-08-15)

- **Debug/release split, structural not a flag**: `TraceRecorder`, `TraceRecorderViewModel`, `TraceRecorderScreen`, and the `Wrist`/`StrapFit`/`TraceMetadata`/`TraceFiles` model types all live under `app/src/debug/kotlin/com/rakaa/wear/debug/`. `RakaaNavHost` (in `main`) calls a `debugRoutes(navController)` extension function unconditionally; `app/src/debug` provides the real implementation (registers the route + screen), `app/src/release` provides a no-op with the identical signature. Only the `RakaaDestination.TraceRecorder` route *name* (a string) lives in `main`'s shared enum — documented inline as the one intentional exception — and `StartScreen` only adds that chip to its list `if (BuildConfig.DEBUG)`.
- **`TraceRecorder` is deliberately dumb**: just an in-memory accumulator (`addSample`/`addLabel`) plus `writeTrace()` for CSV export. It has no `SensorPipeline`/coroutine dependency at all — `TraceRecorderViewModel` owns the `viewModelScope` subscription to `SensorPipeline.accelSamples()` and calls `traceRecorder.addSample()` per emission. This split is what makes `TraceRecorder` testable under Robolectric without needing a fake accelerometer: Robolectric's shadow `SensorManager` has no sensor to simulate real events from (per `m1-01`), so any class that owned the sensor subscription itself couldn't be unit-tested this way.
- **Clock alignment (the core of AC2)**: label timestamps use `SystemClock.elapsedRealtimeNanos()`, the same clock base `SensorEvent.timestamp` uses on API 30+ devices per the Android CDD. This is what makes label and accel timestamps directly comparable without an offset — confirmed empirically below, not just asserted.
- **Real bug caught before it shipped**: the trace-ID format (`yyyyMMdd_HHmmss`) only had second-level resolution — two recordings saved within the same second would have silently overwritten each other's files. Caught by a unit test asserting two consecutive `writeTrace()` calls produce distinct files; fixed by adding millisecond resolution (`yyyyMMdd_HHmmss_SSS`).
- **Tests**: `TraceRecorderTest` (Robolectric, `app/src/testDebug`) covers CSV export format (exact line-by-line content for accel/labels/metadata), `reset()` clearing state, and the trace-ID collision fix. `TraceRecorderViewModel`'s orchestration (start/stop, state transitions) is thin glue code reviewed but not separately unit-tested — Robolectric can't simulate real sensor emissions (same constraint as `m1-01`), so its real behavior is proven by the on-device run below instead of a fake.

### What's verified vs. not — verified in full, on real hardware

Unlike some earlier stories, every acceptance criterion here was verified with hard evidence, not left as an open item:

- **AC1 (debug-only, structural)**: inspected the compiled dex of both variants directly (`unzip` + `strings` on the assembled APKs — not just "the build succeeded", which would pass even if the code were mistakenly in `main`). The **release APK** contains exactly one class under `com/rakaa/wear/debug/` — `DebugNavGraphKt`, the intentional no-op. The **debug APK** contains the full feature: `TraceRecorder`, `TraceRecorderViewModel` (+ its generated Hilt factories), `TraceRecorderScreenKt`, `Wrist`, `StrapFit`, `TraceFiles`, `TraceMetadata`, `RecordingPhase`, `TraceRecorderUiState`. No leakage either direction.
- **AC2, AC3, AC4 (recording flow, clock alignment, export, metadata)**: installed the debug APK on the paired Galaxy Watch (SM-R900) and drove the actual UI via `adb shell input tap`/`swipe` + `adb exec-out screencap`, reading each screenshot back to navigate: Start → scrolled to the "TraceRecorder" chip → toggled Wrist LEFT→RIGHT (confirmed on-screen) → Start recording → watched the live sample counter climb in real time → tapped "Label sajda" twice → Stop & save → screen showed "Saved, 1983 samples, 2 labels".
  - Pulled the resulting files via `adb pull /sdcard/Android/data/com.rakaa.wear/files/traces/` and inspected them directly: `metadata.csv` has `wrist,RIGHT` / `strapFit,SNUG` (matching the toggle); `accel.csv` has 1984 lines (1 header + 1983 rows, exactly matching the on-screen count) of real accelerometer readings (~9.5 m/s² dominant axis, consistent with gravity on a stationary watch); `labels.csv` has 2 `SAJDA` rows.
  - Confirmed the clock-alignment claim concretely, not just by reasoning about the API: both label timestamps (`726282590307598`, `726284050964020`) fall inside the accel stream's timestamp range (`726263247861975`–`726303069554846`) — proving they share a clock base rather than needing a manual offset.
  - Cleaned up afterward: deleted the test trace from the device (`adb shell rm -rf .../traces/`) so it doesn't pollute the real `m1-03` data collection, and restored the device's screen-off timeout (temporarily extended from 15s to stay awake during the adb-driven session).

## Follow-up (2026-08-15): prayer-type metadata, driven by the m1-03 labeling workflow

Live tap-to-label during actual prayer turned out to directly contradict the product's own core principle — zero interaction from takbir to salam (`DESIGN-WEAROS.md` §1). Rather than ask testers to break that, the labeling workflow changed to **fully hands-off recording** (Start before, Stop after, no taps at all during prayer) with **sajda timestamps identified afterward**, from the accelerometer signal plus knowledge of the prayer's structure (which prayer, how many rakaat, anything unusual).

To make that post-hoc labeling reliable without depending on the tester remembering to report it verbally every time, a **`PrayerType` selector** (Fajr/Dhuhr/Asr/Maghrib/Isha/Open) was added to the recorder screen, cycling on tap exactly like the existing Wrist/Strap chips. `TraceMetadata` now also carries `prayerType` and its `expectedRakaat` (null for Open/nafl), written to `metadata.csv` alongside wrist/strap. This means the expected sajda count is baked into the trace itself, not dependent on a separate conversation.

- Added `TraceRecorderTest` coverage for the new metadata fields (including the `OPEN` → `expectedRakaat,unspecified` case).
- Verified on-device: the new "Prayer: FAJR" chip renders and cycles correctly (confirmed FAJR → DHUHR on tap) via the same `adb`-driven screenshot verification used for the rest of this story. Did not re-run the full record→label→stop→pull cycle, since that mechanism is unchanged and was already verified end-to-end above — only the new chip's rendering and cycling behavior needed fresh verification.
- `m1-03`'s recording instructions are updated to: set Prayer + Wrist + Strap → Start → pray with zero interaction → Stop & save.

## Follow-up (2026-08-15): foreground service, cancel, keep-screen-on

The first real prayer recording surfaced a serious bug: Samsung's Freecess power management (`MARsmini_FreecessController`) froze the app process within seconds of the screen going idle, and — worse — a backgrounded/recreated Activity had no way to know a recording was already in progress, showing the idle "Start recording" screen again. Tapping Start there would have wiped the in-progress recording via `reset()`.

Fixed properly, not patched around:

- **`TraceRecordingService`** (new, foreground service) now owns the `SensorPipeline` subscription instead of a ViewModel-scoped coroutine, so recording survives Activity backgrounding/recreation and OEM freeze attempts.
- **`TraceRecorder`** (now `@Singleton`) owns `isRecording`, `sampleCount`, and the in-progress `TraceMetadata` directly — the durable source of truth a freshly created ViewModel can re-sync from, rather than assuming idle. `startRecording(metadata)`/`stopRecording(): TraceFiles` replaced the old `reset()`/`writeTrace(metadata)` pair so metadata is captured once at start (survives recreation) instead of read fresh from UI state at stop (which could be wrong/default after recreation).
- Verified on real hardware twice: (1) triggered a genuine backgrounding via a monitored wait, confirmed the service stayed `isForeground=true` and reopening showed the correct live sample count instead of resetting; (2) after installing the fix, repeated the same test and confirmed identical correct behavior.
- **Live tap-to-label removed entirely** (button, `TraceRecorder.addLabel`/`labelCount`, `labels.csv` writing) — dead code once hands-off recording was adopted above; nothing called it anymore.
- **Screen now stays on while actively recording** (`View.keepScreenOn`, toggled via a `DisposableEffect` keyed on recording phase) — Wear OS hands the display to the watch face after ~15s of no touch, which isn't a data-safety issue (the foreground service keeps recording regardless) but was confusing testers watching the sample count disappear.
- **Added a Cancel action** during recording (secondary-styled, below Stop & save so it isn't the easy tap target) for discarding false starts/mistakes without writing files — added after cleaning up 5 short test recordings and 2 discarded prayers by hand from the first real session; this makes that cleanup unnecessary going forward. `TraceRecorder.cancelRecording()` clears in-memory state without touching disk. Verified on-device: started a recording (52 samples), tapped Cancel, confirmed the UI returned to the idle screen and the device's `traces/` directory didn't even exist (nothing was ever written).
- 6 `TraceRecorderTest` cases now, including one that directly reproduces the recreation bug (a fresh observer must see `isRecording=true` and the real accumulated count, not a reset state) and two covering cancel (discards without writing; a subsequent recording doesn't include the cancelled data).

## Technical notes
Reference: `PLAN.md` §3 `TraceRecorder`, §4 M1 exit criterion. This is the highest-leverage story in the whole backlog — it produces the data that determines whether the project's core technical bet is sound.

## Dependencies
Blocked by: m1-01-sensor-pipeline.md
