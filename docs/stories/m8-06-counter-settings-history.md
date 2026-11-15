# M8-06 — Counter settings (Advanced) and counter history

**Epic:** M8 — Phone app

## Story
As a regular user, I want my counter preferences remembered and a plain history of past counts, so that I don't set things up every prayer and can look back at what was counted.

## Acceptance criteria
- [x] **`counter_settings.proto`** in `core-data`, with a serializer following `core-data/src/main/kotlin/com/rakaa/wear/data/SettingsSerializer.kt`. Fields:
  - vibration mode (Off default / At the end / Each sujood);
  - keep screen dim (on by default);
  - darkness sensitivity (20–60 %, default 40);
  - shortest sujood (0.5–2.0 s, default 0.8);
  - learn from first rakaa (LS-26, off by default);
  - travelling;
  - Other's rakaa;
  - placement-tip seen.
  - Out-of-range stored values clamp to defaults, as qadaa-native's `clamp` does.
- [x] **`counter_history.proto`**: entries with id, prayer, rakaa, expected sujood, detected sujood, the corrected count, completed-at epoch millis, and outcome (`counted`).
  - Reads are newest first, and entries older than 90 days are dropped on read/write (qadaa-native `prayerCounter.js`).
  - Stays a separate proto from the watch's `HistoryProto`: different fields, different device.
- [x] **Repositories** in `:mobile` (`CounterSettingsRepository`, `CounterHistoryRepository`). Every write is `suspend` and awaited by its caller, never fire-and-forget (handoff's m5-04 rule). A write and a quick ± update can't race.
- [x] **Advanced screen:** vibration, dim screen, sensitivity slider, shortest-sujood slider, learn-from-first-rakaa switch, and "Reset to defaults".
- [x] **Counter history screen:**
  - grouped by day (Today / Yesterday / "Sat 24 Oct");
  - each row shows prayer, rakaa, and "corrected from N" when corrected;
  - empty state;
  - "Clear history" with a confirm dialog.
  - Wording matches qadaa-native's `CounterHistory.js`, minus logging states.
- [x] **Tests:** serializer round-trip and defaults; repository 90-day pruning, ordering and update-by-id (with the established explicit-scope DataStore test pattern, see `SettingsRepositoryTest`); ViewModel tests for both screens.

## Dependencies
Blocked by: m8-03-mobile-module-scaffold.md. m8-05 consumes the settings and writes history; build this story before or alongside it.

## Implementation notes (2026-11-15)
- **`core-data`:**
  - `counter_settings.proto` and `counter_history.proto`, with `CounterSettingsSerializer` and `CounterHistorySerializer` (same shape as `SettingsSerializer`).
  - `dim_screen` is proto3 `optional`, because it defaults **on** and a plain bool can't tell "never set" from false.
  - `core-data` now has its first tests: `CounterSerializersTest` (round-trips, unset defaults, corrupt bytes give `CorruptionException`).
- **`mobile/settings`:**
  - `CounterSettings` (domain, with `detectionConfig()` for m8-05) and `CounterVibration`.
  - `CounterSettingsRepository` exposes a single atomic `update { it.copy(...) }` instead of one setter per field: simpler, and two quick changes can't overwrite each other (tested).
  - Unset or out-of-range stored values resolve to the defaults on read, as qadaa-native's `clamp` does.
  - `resetAdvanced()` resets only the five Advanced settings and keeps travelling, Other's rakaat and the tip flag, as qadaa-native's `resetSettings` does.
- **`mobile/history`:**
  - `CounterHistoryRepository` takes an injected `java.time.Clock`. The watch's `Clock` is monotonic, but history needs wall time and the local day. Entries older than 90 days are dropped on every read and write. `add` returns the entry's id for m8-05's corrections; `correct(id, sujood)` and `clear()` cover the rest.
  - `historySections` and `dayTitle` are pure functions: they group by the local day (in the clock's zone) and title each day Today, Yesterday, or "EEE d MMM".
- **Screens:**
  - `AdvancedScreen`: sliders save on release; switches, a segmented vibration choice, Reset to defaults, and "Light readings stay on your phone."
  - `CounterHistoryScreen`: grouped list, "corrected from N", the empty state, and Clear history with a confirm dialog where Cancel is the prominent button.
  - Wording comes from qadaa-native.
  - For now, Setup's placeholder links to both screens; m8-05 replaces it.
- **Deviations from the story as written:**
  - **No `outcome` field.** In v1 every entry would be `counted`, because logging to qadaa's server is out of scope, so the field would carry nothing. Add it if logging ever comes.
  - **History wording drops logging.** The Clear dialog says "This only clears this phone's list." (qadaa-native adds "Prayers you logged stay in your totals."), and there's no status column.
- **Tests:**
  - `core-data` 4/4. `mobile` 18/18, covering the repositories, day grouping, both ViewModels and the app launch. The suite passed three times in a row, so the DataStore tests aren't flaky.
  - They use a shared `DataStoreRule` (explicit store scope cancelled after each test, plus Main dispatcher setup) and a `MutableClock`.
  - Full project: app 140, core-detection 94. detekt, ktlint and lint clean.
- **On device (Galaxy S22 Ultra):**
  - Advanced loads with the defaults, and changing vibration to "Each sujood" and dimming to off persisted across a force-stop and relaunch.
  - Counter history shows the empty state.
  - The phone was put back to the defaults afterwards.
  - Not seen on device: the final change that hides the slider tick dots (the phone locked before the screenshot), and a populated history list, which needs m8-05 to produce real counts. Both screens' logic is covered by the tests.
