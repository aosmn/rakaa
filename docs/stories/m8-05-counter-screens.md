# M8-05 — Counter flow: setup, countdown, counting, count complete, correction

**Epic:** M8 — Phone app

## Story
As someone praying (often several qadaa prayers in a row), I want to tap a prayer, place the phone face-up on the mat and pray, with the phone counting my sujood and never needing a touch until after salam.

## Acceptance criteria
- [x] **`CounterViewModel`** (Hilt):
  - owns the `SensorManager` `TYPE_LIGHT` listener (registered only while counting or measuring, unregistered in `onCleared` and on exit);
  - feeds m8-02's `RoomCalibrator` and `LightSujoodDetector`, and ticks the detector every 2 s;
  - exposes one `StateFlow<CounterUiState>`: `Setup | Countdown | TooDark | NoSensor | Counting | CountComplete | Correction`.
  - Exit rules follow `~/projects/qadaa-native/docs/prayer-counter-2026-10.md` §4–5, minus logging and Full day.
- [x] **Setup** (header "Rakaa counter"):
  - prayer tiles (Fajr, Dhuhr, Asr, Maghrib, Isha, Witr 1/3, Other with −/+ 2–12 and its own Start), where one tap starts the countdown;
  - a remembered Travelling switch;
  - a "How to place your phone" tip, open until the first count;
  - the DND card (m8-04);
  - an Advanced entry and a History icon (m8-06);
  - the fixed footer: "This counter is only a reminder. If you're sure of your count, follow your own count."
- [x] **Countdown:** 5 s on black, "Step back from the phone. Measuring the room's light…", with Cancel as the only control. Then:
  - DND starts at the countdown;
  - too dark leads to TooDark ("Turn on a light, then try again", which ends DND);
  - no light sensor leads to NoSensor.
- [x] **Counting:**
  - no controls, and touches are ignored;
  - shows the prayer name, "RAKAA x of N" at 160sp/54sp (`maxFontSizeMultiplier`-equivalent: fixed sp, no font scaling), sujood dots and "Sujood k of 2", with nothing in the top 25 % of the screen;
  - each counted sujood changes the numbers in place (≤150 ms fade, no flash);
  - Back opens "End counting?" (Keep counting / End, where End also ends DND).
- [x] **Session behaviour while counting:**
  - portrait locked, `FLAG_KEEP_SCREEN_ON`, status bar hidden;
  - window brightness 0.1 when "Keep screen at lowest brightness" is on, restored on exit;
  - vibration Off / At the end / Each sujood (40 ms per sujood, 300 ms at the end).
- [x] **Count complete:**
  - the last sujood switches to "Count complete" in place, with all dots filled and the hint "After salam, tap to continue";
  - DND, keep-awake and dimming stay on until the first touch or leaving the app;
  - the history entry is saved immediately (m8-06);
  - a timeout opens Correction on its own (qadaa-native's `COMPLETE_TIMEOUT_MS`).
- [x] **Correction:**
  - "Counted: x of y sujood" with ± buttons (48dp+, labelled "Remove one sujood" / "Add one sujood"), saved to history as they're made;
  - "Done" returns to Setup and "Count another" restarts the same prayer.
  - No Log button (out of scope, since it needs qadaa's server).
- [x] **Copy:** never uses "valid", "done" or "accepted" for the prayer.
- [x] **A room that went dark** during the count (`RoomWentDark`) shows qadaa-native's `ROOM_WENT_DARK_TEXT` note after the count.
- [x] **Tests:** ViewModel tests with a fake light source (pure flow of readings) cover every state transition, including Back/End, TooDark, NoSensor, and ± correction bounds. A Compose UI test covers the Setup tiles and the disabled-until-DND state.
- [ ] **On device:** a real 2-rakaat and a real 4-rakaat prayer, each counted correctly in a bright room and a dim room.

## Technical notes
- **Port, don't redesign:** the UX is already designed and hand-tested in qadaa-native. Its `docs/prayer-counter-2026-10.md` §5 is the spec; read `LightSensor.js` for exact copy strings and timings.
- **Interruptions:** qadaa-native resumes counting after an interruption (LS-11, no Pause screen). Keeping the detector in the ViewModel covers configuration changes. If surviving process death needs more than that, write it up as a follow-up rather than adding a foreground service here.

## Dependencies
Blocked by: m8-02-light-sujood-detector.md, m8-03-mobile-module-scaffold.md, m8-04-phone-dnd.md

## Implementation notes (2026-11-15)
- **Files:** `mobile/src/main/kotlin/com/rakaa/mobile/counter/`:
  - `CounterPorts.kt`: `LightSensor`, `CounterClock` and `CounterHaptics` interfaces, with Android implementations bound in `di/CounterModule`;
  - `CounterState.kt`: `CounterStage`, `inPrayer`, `fullScreen`;
  - `CounterViewModel.kt`;
  - `CounterScreen.kt`: the route, Back handling, lifecycle hooks, and the window effects (keep-awake, 10% brightness, portrait lock, hidden status bar);
  - `SetupContent.kt`, `PrayingContent.kt` (countdown, counting, Count complete), `CorrectionContent.kt`.
  - The m8-04/m8-06 placeholder `setup/SetupScreen` and `SetupViewModel` are deleted: Setup is now the first stage of the one counter route.
- **Design:**
  - Every stage change goes through `CounterViewModel.moveTo`, which ends DND whenever the stage stops being `inPrayer`. So no way out (Back, End, Cancel, Done, Too dark, `onCleared`) can leave the phone silenced.
  - `inPrayer` keeps qadaa-native's rule: Count complete, and the correction screen when it opens on the 2-minute timeout, may show during the final sitting, so DND, keep-awake and dimming last until the first touch or the app leaving the screen.
  - The history entry is written *before* Count complete shows, so a crash still leaves a record and a quick correction always has an id to update.
- **Deviations (all from dropping logging, which is out of scope):**
  - qadaa-native's log prompt and "counted" screen became one **Correction** screen: Count complete, the prayer, +/- with "= N rakaa (and 1 sujood)", the room-went-dark note, the reminder, and **Count another** / **Done**.
  - **Back on Count complete or Correction goes straight to Setup.** qadaa-native asked "Leave without logging?", but here nothing is lost: the count is already in the history.
  - The **End counting?** text is "This count will be lost." (qadaa-native added "and nothing will be logged").
  - "Counted, not logged." under Other is dropped.
  - "Done" is a button that leaves the screen, as in qadaa-native; the prayer is never called valid, done or accepted.
- **Not ported (follow-ups if wanted):**
  - Setup's live "too dark" early warning (qadaa-native watches the sensor on Setup); the countdown's real check covers it.
  - Count position, brightness and Symbols (LS-24/LS-31; out of v1 scope per the epic).
  - Resuming a count after process death; the ViewModel survives configuration changes only.
- **Tests:**
  - `CounterViewModelTest` (20 cases) drives whole prayers through the real ViewModel, detector and repositories on virtual time, with a scripted `FakeLightSensor` and an `InMemoryDataStore`. That means no file I/O threads, so nothing races the virtual clock. Covered:
    - every stage transition and the DND on/off points;
    - Back/End/Keep counting (counting carries on while the dialog is open);
    - Too dark (also with no reading at all) and Try again;
    - no DND access, and DND failure;
    - corrections saved and kept within 0 to max;
    - haptics for each vibration mode;
    - Count another, tip seen, settings shaping the detector, setup gating, the room-went-dark note.
  - `SetupDndCardTest`: tiles are disabled until DND access, then enabled. `NoLightSensorTest`: the no-sensor screen. `MainActivityTest`: lands on Setup.
  - A `LightSensorRule` gives Robolectric a light sensor; it has none by default.
  - `mobile` 54/54. core-detection 94, core-data 4. detekt, ktlint and lint clean.
- **Test-harness lesson:** a test that ends while a count is still running must cancel the ViewModel's scope inside `runTest`. Otherwise the detector's never-ending 2-second tick loop makes `runTest`'s final drain run forever (each test then burns its 60 s timeout). `CounterViewModelTest.test {}` does this.
- **Emulator (Pixel_10, Android 17), the light driven with `adb emu sensor set light <lux>`:**
  - Fajr: Setup → countdown → "1 of 2" → each 5-lux, 1.5 s shade counts one sujood → "2 of 2" → Count complete → tap → Correction "4 of 4 sujood = 2 rakaa".
  - `zen_mode` was 2 (total silence) from the countdown through Count complete, and 0 at the first tap after it.
  - Back while counting opens End counting? with DND still on; End gives Setup with DND off, and nothing is saved.
  - At 3 lux the Too dark screen shows, with DND off.
  - Witr corrected to 1 shows in history as "1 of 2 sujood · corrected from 2".
  - Bugs found and fixed on the emulator: wrapped 54sp "Count complete" lines overlapped (big text now has a line height in proportion to its size), and the Too dark / no-sensor screens had no themed surface (dark text on grey).
- **Open:** the real-prayer check (unticked above), plus m8-04's real starred-contact call during a count. Both need a real phone and a real prayer. Ask the user before using their phone.
- **Tooling:** `.editorconfig` now sets `max_line_length = 120` to match detekt, so `ktlintFormat` no longer joins lines that detekt then rejects. The reformat only wrapped two watch test files.

## Addendum (2026-11-15): first real prayers
Two real 2-rakaat Fajr prayers on the user's Galaxy S22 Ultra (during m7-12's combined sessions) were each counted correctly: 4 sujood, 2 rakaat, light back for about 2.5 s between each pair. One room was 83 lux, the other 43 lux (dim). Sujood were held 2.6–3.7 s at 1–2 % of the room's light, far below the 40 % threshold. Still to check: a 4-rakaat prayer, and a real call from a starred contact during a count (m8-04).
