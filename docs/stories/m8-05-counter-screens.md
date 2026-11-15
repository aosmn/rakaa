# M8-05 — Counter flow: setup, countdown, counting, count complete, correction

**Epic:** M8 — Phone app

## Story
As someone praying (often several qadaa prayers in a row), I want to tap a prayer, place the phone face-up on the mat and pray, with the phone counting my sujood and never needing a touch until after salam.

## Acceptance criteria
- [ ] **`CounterViewModel`** (Hilt):
  - owns the `SensorManager` `TYPE_LIGHT` listener (registered only while counting or measuring, unregistered in `onCleared` and on exit);
  - feeds m8-02's `RoomCalibrator` and `LightSujoodDetector`, and ticks the detector every 2 s;
  - exposes one `StateFlow<CounterUiState>`: `Setup | Countdown | TooDark | NoSensor | Counting | CountComplete | Correction`.
  - Exit rules follow `~/projects/qadaa-native/docs/prayer-counter-2026-10.md` §4–5, minus logging and Full day.
- [ ] **Setup** (header "Rakaa counter"):
  - prayer tiles (Fajr, Dhuhr, Asr, Maghrib, Isha, Witr 1/3, Other with −/+ 2–12 and its own Start), where one tap starts the countdown;
  - a remembered Travelling switch;
  - a "How to place your phone" tip, open until the first count;
  - the DND card (m8-04);
  - an Advanced entry and a History icon (m8-06);
  - the fixed footer: "This counter is only a reminder. If you're sure of your count, follow your own count."
- [ ] **Countdown:** 5 s on black, "Step back from the phone. Measuring the room's light…", with Cancel as the only control. Then:
  - DND starts at the countdown;
  - too dark leads to TooDark ("Turn on a light, then try again", which ends DND);
  - no light sensor leads to NoSensor.
- [ ] **Counting:**
  - no controls, and touches are ignored;
  - shows the prayer name, "RAKAA x of N" at 160sp/54sp (`maxFontSizeMultiplier`-equivalent: fixed sp, no font scaling), sujood dots and "Sujood k of 2", with nothing in the top 25 % of the screen;
  - each counted sujood changes the numbers in place (≤150 ms fade, no flash);
  - Back opens "End counting?" (Keep counting / End, where End also ends DND).
- [ ] **Session behaviour while counting:**
  - portrait locked, `FLAG_KEEP_SCREEN_ON`, status bar hidden;
  - window brightness 0.1 when "Keep screen at lowest brightness" is on, restored on exit;
  - vibration Off / At the end / Each sujood (40 ms per sujood, 300 ms at the end).
- [ ] **Count complete:**
  - the last sujood switches to "Count complete" in place, with all dots filled and the hint "After salam, tap to continue";
  - DND, keep-awake and dimming stay on until the first touch or leaving the app;
  - the history entry is saved immediately (m8-06);
  - a timeout opens Correction on its own (qadaa-native's `COMPLETE_TIMEOUT_MS`).
- [ ] **Correction:**
  - "Counted: x of y sujood" with ± buttons (48dp+, labelled "Remove one sujood" / "Add one sujood"), saved to history as they're made;
  - "Done" returns to Setup and "Count another" restarts the same prayer.
  - No Log button (out of scope, since it needs qadaa's server).
- [ ] **Copy:** never uses "valid", "done" or "accepted" for the prayer.
- [ ] **A room that went dark** during the count (`RoomWentDark`) shows qadaa-native's `ROOM_WENT_DARK_TEXT` note after the count.
- [ ] **Tests:** ViewModel tests with a fake light source (pure flow of readings) cover every state transition, including Back/End, TooDark, NoSensor, and ± correction bounds. A Compose UI test covers the Setup tiles and the disabled-until-DND state.
- [ ] **On device:** a real 2-rakaat and a real 4-rakaat prayer, each counted correctly in a bright room and a dim room.

## Technical notes
- **Port, don't redesign:** the UX is already designed and hand-tested in qadaa-native. Its `docs/prayer-counter-2026-10.md` §5 is the spec; read `LightSensor.js` for exact copy strings and timings.
- **Interruptions:** qadaa-native resumes counting after an interruption (LS-11, no Pause screen). Keeping the detector in the ViewModel covers configuration changes. If surviving process death needs more than that, write it up as a follow-up rather than adding a foreground service here.

## Dependencies
Blocked by: m8-02-light-sujood-detector.md, m8-03-mobile-module-scaffold.md, m8-04-phone-dnd.md
