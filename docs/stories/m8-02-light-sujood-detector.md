# M8-02 — Light-sensor sujood detector (pure Kotlin port)

**Epic:** M8 — Phone app

## Story
As the developer, I want qadaa-native's light-sensor sujood detection ported to pure Kotlin in `core-detection`, so that the phone app counts exactly the way the already hand-tested counter does, and its behaviour is pinned by JVM tests like the watch pipeline is.

## Acceptance criteria
- [x] **`LightSujoodDetector`** in new package `com.rakaa.wear.detection.light` (in `core-detection`, no Android imports). It's a faithful port of the counting loop in `~/projects/qadaa-native/src/features/LightSensor.js` (the `useEffect` at ~585–892, plus `countSujood`).
  - Time is passed in, not read: `onReading(tMillis, lux)` and `onTick(tMillis)`, where `onTick` replaces the 2 s `setInterval`.
  - It returns or emits `LightEvent`s: `SujoodCounted(count)`, `SpellRejected(durationMs, darkestShare, reason)` with reason `TooShort | NotDarkEnough | CountFull`, `RoomChanged(fromLux, toLux, reason)`, and `RoomWentDark`.
- [x] **Ported behaviour, unchanged:**
  - darkness is `lux < room × sensitivity`;
  - a spell counts on the light *returning* if it was ≥ min sujood length;
  - flicker merging (`FLICKER_MS` 200), including a counted spell carrying on after a flicker without double-counting;
  - the count caps at `maxSujood`, so sujood al-sahw isn't counted.
- [x] **LS-26 (learn from rakaa 1)**, behind a flag that is off by default:
  - reference from rakaa 1's counted sujood darker than `REFERENCE_MAX`;
  - cut-off is `max(ref + (sensitivity − ref)/2, DEEP_FLOOR)` from rakaa 2;
  - a counted spell's reference keeps its darkest after a flicker;
  - disabled when `maxSujood ≤ 2`.
- [x] **LS-27 (room tracking):**
  - a brighter room is accepted after holding `RISE_MS`, and a flash is dropped;
  - a dimmer room follows the brightest of the last `ROOM_WINDOW_MS`;
  - a steady dark spell (`STUCK_MS`, `STUCK_STEADY`, `stuckFloor()`) becomes the new room, and the sujood inside it are replayed;
  - `RoomWentDark` fires when the room drops below `MIN_ROOM_LUX`, or after a 2-minute dark spell below the stuck floor.
- [x] **`RoomCalibrator`:** measures the room during the 5 s countdown and reports `TooDark` below `MIN_ROOM_LUX`. Port the countdown measurement exactly as `LightSensor.js` does it; read it there first.
- [x] **Counter rules:**
  - `CounterPrayer` model: Fajr 2; Dhuhr/Asr/Isha 4, or 2 when travelling; Maghrib 3; Witr 1 or 3 with no default; Other 2–12. Ported from qadaa-native's `COUNTER_PRAYERS` and `dayRakaa`.
  - Display math: rakaa = `min(floor(sujood/2)+1, rakaat)`, plus sujood-in-rakaa.
- [x] **Configuration:** all tuning constants live in one `LightDetectionConfig` (defaults equal to qadaa-native's). Sensitivity (20–60 %, default 40) and min sujood (0.5–2.0 s, default 0.8) are inputs.
- [x] **JVM tests** (`core-detection/src/test/kotlin/com/rakaa/wear/detection/light/`), at least one per behaviour:
  - a 2.5 s sujood counts once;
  - a 150 ms flicker mid-sujood stays one sujood;
  - a 0.4 s shadow is rejected as too short;
  - the count stops at max;
  - with LS-26 on, a shallow lean-shadow is rejected from rakaa 2 but would have counted in rakaa 1;
  - a 1 s headlight flash doesn't raise the room, but a held brighter light does;
  - a light switched off mid-prayer (steady dark for 60 s) becomes the room and the sujood inside it are counted once;
  - the too-dark countdown fails;
  - the prayer-rule table.
- [x] Watch golden suite still green (`./gradlew :core-detection:test`).

## Technical notes
- **Where the logic lives:** in qadaa-native it's entangled with React state (`setSagdaCounter`, refs, `useEffect`). Port the *logic* only. Haptics, DND and UI react to `LightEvent`s in `:mobile` (m8-05).
- **Keep it a port, not a redesign:** qadaa-native's counter was hand-tested on real prayers. Port any oddities faithfully, note them in code comments, and file follow-ups rather than "fixing" them here. Worth noting in the story when done: a dark spell is only counted on the light *returning*, so a prayer ending in sujood counts the last one at the rise.
- **Package name:** `com.rakaa.wear.detection` is the module's existing root package. Renaming the module's package is out of scope.

## Dependencies
None in code (can run in parallel with m8-01). The source of truth is `~/projects/qadaa-native` at `main` (commit `f20fa73`, 2026-11-14).

## Implementation notes (2026-11-15)
- **Files:** `core-detection/src/main/kotlin/com/rakaa/wear/detection/light/`:
  - `LightSujoodDetector`: the counting loop;
  - `LightDetectionConfig`: every constant, defaults equal to qadaa-native's;
  - `LightEvent`;
  - `RoomCalibrator`: brightest countdown reading, `TooDark` below 10 lux or with no reading;
  - `CounterPrayer` and `CounterProgress`: prayer table and display math.
- **API:**
  - The detector takes `startMillis` as well as `roomLux`. qadaa-native seeds its room-tracking window with the room reading *at the count's start time*, and keeping that timestamp keeps the 60 s window identical.
  - `onReading` and `onTick` return the events they caused, rather than exposing a flow, so the ViewModel (m8-05) decides threading.
  - `RoomWentDark` is emitted at most once per prayer; qadaa-native sets a boolean state repeatedly.
- **One deliberate deviation from the source: a real double-count bug, fixed in the port.**
  - What goes wrong: qadaa-native's `replaySpell` calls `finish()` before starting the first dip, and `finish()` always clears `skipFirst`. With `continuing = true`, the replayed readings start with a dark reading (the flicker that carried a counted sujood on). So the empty `finish()` cleared the skip, and that already-counted sujood was counted **again** when its spell turned out to be the room.
  - When it happens: a counted sujood, a flicker within 200 ms, then a lamp switched off before the light returns.
  - The fix: `finish` only acts on a real dip.
  - Pinned by `LightSujoodDetectorTest` "a sujood counted before a flicker isn't counted again when its spell becomes the room". That test failed against the faithful port and passes with the fix.
  - **qadaa-native still has this bug.** The same one-line fix applies there (`src/features/LightSensor.js`, `replaySpell`'s `finish`: return early when `dip` is null).
- **Tests:** `LightSujoodDetectorTest` (20 cases) and `CounterRulesTest` (6 cases).
  - Synthetic readings, explicit times, no sleeps.
  - Room 100 lux, so "dark" is below 40 lux at the default sensitivity.
  - `core-detection`: 94/94, including all 13 golden traces. detekt and ktlint clean.
- **Not verified here:** behaviour on a real phone sensor, which comes with m8-05's on-device ACs.
