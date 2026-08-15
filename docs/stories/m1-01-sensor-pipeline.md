# M1-01 — Accelerometer capture pipeline

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a developer, I want a reliable accelerometer stream at a known sample rate, so that both the trace recorder and (later) the live detector consume identical, well-understood sensor data.

## Acceptance criteria
- [x] `SensorPipeline` wraps `SensorManager`, exposes `callbackFlow<AccelSample(t, x, y, z)>`
- [x] Registered at 50 Hz; batching latency configurable (default: unbatched for this spike, per A7 in `PLAN.md`)
- [x] Handles sensor unregister/re-register across app lifecycle without dropping the flow
- [x] Verified on-device: logged sample rate matches requested rate within tolerance

## Implementation notes (2026-08-15)

- **Module split, per PLAN.md §2/§3**: `AccelSample` (plain data class, `timestampNanos`/`x`/`y`/`z`) lives in `core-detection` — it's the first type in the pure-Kotlin pipeline diagram and has zero Android dependency. `SensorPipeline` itself lives in `app` since it fundamentally wraps `android.hardware.SensorManager`; that boundary is structural, not just documentation — `core-detection` still has no Android import.
- **API**: `SensorPipeline.accelSamples(maxReportLatencyUs: Int = UNBATCHED): Flow<AccelSample>` — a cold `callbackFlow`. Each collection registers a fresh `SensorEventListener` and unregisters in `awaitClose`, so start/stop/restart across the app or service lifecycle is just normal Flow collection/cancellation — no extra state machine needed. `UNBATCHED = 0` is the default, matching A7 ("this story ships the simple unbatched case").
- **DI**: added `SensorModule` (Hilt, `@InstallIn(SingletonComponent::class)`) providing `SensorManager` via `@ApplicationContext`, and `SensorPipeline` takes it via `@Inject constructor` — consistent with the existing Hilt wiring from `m0-01`, no static/singleton access.
- **Testing split, deliberate**: Robolectric's shadow `SensorManager` doesn't model real sensor timing, so it's only useful for structural/logic cases — `SensorPipelineTest` (Robolectric) covers the "no accelerometer available" path (`getDefaultSensor` returns null by default under Robolectric, closing the flow with an exception). The two claims that actually need real hardware — AC4's rate claim, and AC3's re-register claim — are proven by `SensorPipelineInstrumentedTest`, run via `connectedDebugAndroidTest` against a real device, not simulated.
- **Real on-device result**: ran against a paired Samsung Galaxy Watch (SM-R900) over Wi-Fi debugging (`adb pair`/`adb connect`, already set up in a prior session) — **measured 49.8 Hz over 244 samples** against a 50 Hz target (0.4% error), well inside the ±15 Hz tolerance the test asserts. Second test collects, cancels, and collects again in the same run; both batches produced samples, empirically confirming re-register doesn't drop the flow. Both instrumented tests pass (`2/2 completed, 0 failed`).
- **New test infra added to `app`**: `androidTest` source set wasn't wired at all before this story — added `testInstrumentationRunner`, `androidx.test.ext:junit`, `androidx.test:runner`. Also caught a real mistake in the first pass: `kotlinx-coroutines-test` was added to `androidTestImplementation` but forgotten in `testImplementation`, so the new Robolectric test failed to compile (`Unresolved reference 'runTest'`) until fixed — a genuine build error, not a formatting nit, caught by actually running the build rather than assuming the dependency list was right.

## Technical notes
Reference: `PLAN.md` §3 `SensorPipeline`, A7 (batching latency is mode-dependent — this story ships the simple unbatched case; mode-dependent batching is refined in later milestones once live sessions exist).

## Dependencies
Blocked by: m0-01-gradle-scaffold.md
