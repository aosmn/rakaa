# M8-06 — Counter settings (Advanced) and counter history

**Epic:** M8 — Phone app

## Story
As a regular user, I want my counter preferences remembered and a plain history of past counts, so that I don't set things up every prayer and can look back at what was counted.

## Acceptance criteria
- [ ] **`counter_settings.proto`** in `core-data`, with a serializer following `core-data/src/main/kotlin/com/rakaa/wear/data/SettingsSerializer.kt`. Fields:
  - vibration mode (Off default / At the end / Each sujood);
  - keep screen dim (on by default);
  - darkness sensitivity (20–60 %, default 40);
  - shortest sujood (0.5–2.0 s, default 0.8);
  - learn from first rakaa (LS-26, off by default);
  - travelling;
  - Other's rakaa;
  - placement-tip seen.
  - Out-of-range stored values clamp to defaults, as qadaa-native's `clamp` does.
- [ ] **`counter_history.proto`**: entries with id, prayer, rakaa, expected sujood, detected sujood, the corrected count, completed-at epoch millis, and outcome (`counted`).
  - Reads are newest first, and entries older than 90 days are dropped on read/write (qadaa-native `prayerCounter.js`).
  - Stays a separate proto from the watch's `HistoryProto`: different fields, different device.
- [ ] **Repositories** in `:mobile` (`CounterSettingsRepository`, `CounterHistoryRepository`). Every write is `suspend` and awaited by its caller, never fire-and-forget (handoff's m5-04 rule). A write and a quick ± update can't race.
- [ ] **Advanced screen:** vibration, dim screen, sensitivity slider, shortest-sujood slider, learn-from-first-rakaa switch, and "Reset to defaults".
- [ ] **Counter history screen:**
  - grouped by day (Today / Yesterday / "Sat 24 Oct");
  - each row shows prayer, rakaa, and "corrected from N" when corrected;
  - empty state;
  - "Clear history" with a confirm dialog.
  - Wording matches qadaa-native's `CounterHistory.js`, minus logging states.
- [ ] **Tests:** serializer round-trip and defaults; repository 90-day pruning, ordering and update-by-id (with the established explicit-scope DataStore test pattern, see `SettingsRepositoryTest`); ViewModel tests for both screens.

## Dependencies
Blocked by: m8-03-mobile-module-scaffold.md. m8-05 consumes the settings and writes history; build this story before or alongside it.
