# M8-04 — Phone Do Not Disturb during a count

**Epic:** M8 — Phone app

## Story
As someone praying with the phone on the mat, I want the phone silenced from the countdown until I touch it after salam, so that a call or notification never lights up or buzzes under my forehead.

## Acceptance criteria
- [x] Port `~/projects/qadaa-native/modules/qadaa-dnd/android/src/main/java/expo/modules/qadaadnd/DndController.kt` and `DndGuard.kt` into `mobile/src/main/kotlin/com/rakaa/mobile/dnd/`, without the Expo module glue. Behaviour to keep:
  - an app-owned `AutomaticZenRule` (blocks calls and notifications regardless of the user's own DND exceptions), with `setInterruptionFilter` as the fallback;
  - a crash-safety timeout that ends DND on its own after rakaa × 3 min + 10 min (alarm + receiver);
  - if the user already had DND on, it stays on after the count;
  - the guard service ends DND if the task is swiped away (`onTaskRemoved`).
- [x] Exposed through a small interface (`PhoneDnd`: `isAccessGranted()`, `start(rakaat)`, `stop()`) bound via Hilt, like `app/src/main/kotlin/com/rakaa/wear/di/DndModule.kt`. A fake goes in tests.
- [x] Access gate: Setup shows a "Silence your phone / Allow Do Not Disturb" card until `isNotificationPolicyAccessGranted`. The card deep-links to `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`, and the state is re-checked on resume. Tiles stay disabled until access is granted.
- [x] Manifest: `ACCESS_NOTIFICATION_POLICY`, plus the receiver and guard service declarations as in qadaa-native's module manifest.
- [x] **Tests:** Robolectric covers rule add/remove, the previous-state restore and the timeout duration.
- [ ] **On device:** a real call from a starred contact is blocked during a count. Do this in m8-05's on-device prayer test, once a count can actually run.

## Technical notes
Read qadaa-native's module manifest and any `index.ts`/JS wrapper for the exact call order (when `start`/`stop` happen relative to the countdown and the first touch) before wiring it into m8-05.

## Dependencies
Blocked by: m8-03-mobile-module-scaffold.md

## Implementation notes (2026-11-15)
- **Files:** `mobile/src/main/kotlin/com/rakaa/mobile/dnd/`:
  - `PhoneDnd`: the interface, with `safetyMinutes(rakaat) = rakaat × 3 + 10`, and `NoDndAccessException`;
  - `PhoneDndController`: the implementation;
  - `DndBackstops.kt`: `DndTimeoutReceiver`, `DndBootReceiver`, `DndGuardService`, all Hilt-injected.
  - Also: `di/DndModule`, the manifest entries, and a `stop()` in `RakaaApplication.onCreate`. A fresh process has no count running, so leftover silence from a crashed one ends at the next launch, matching qadaa-native's "stopDnd on first render".
- **Deviations from the story and the source (deliberate):**
  - **No `setInterruptionFilter` fallback.** In qadaa-native it served only Android 7–9, and the phone app's minSdk is 29. Every supported phone uses the app-owned `AutomaticZenRule`, which never changes the user's own DND. So "previous-state restore" holds by construction rather than by saving and restoring a filter: removing our rule leaves the user's DND exactly as it was (proven on the emulator, below).
  - **Nothing is persisted.** qadaa-native saved the rule's id to SharedPreferences after creating the rule, which left a gap: a crash between creating and saving would leave a rule nothing could find. Here `stop()` asks Android for this app's rules and removes those whose condition id is the counter's. Android itself holds that state, so a crash at any point can't strand the phone in silence. This is how the "persist before change" rule from `PLAN.md` is met for an app-owned rule: there's no prior state to lose.
  - **Rules are matched by condition id, not "every rule this app owns".** The emulator showed why: on Android 15+, even a plain `setInterruptionFilter` call by an app becomes an implicit rule owned by that app, and the first version's "remove all own rules" swept it up.
  - **DND calls are `@Synchronized`, not queued.** qadaa-native serialized them in a JS promise queue; synchronized calls give the same "quick start, stop, start can't interleave" guarantee.
- **Access gate:** a `SetupViewModel` re-checks access on every resume (`LifecycleResumeEffect`), and Setup shows a "Silence your phone" card, worded as in qadaa-native, that opens `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`. "Tiles stay disabled until granted" lands with the tiles themselves in m8-05; there are no tiles yet.
- **Fake for tests:** `PhoneDnd` is a one-method-per-behaviour interface. The fake is added in m8-05, where the counter ViewModel first needs it; no consumer needs one yet.
- **Tests:**
  - Robolectric (`PhoneDndControllerTest`, 13 cases): no access gives `NoDndAccessException`; start adds one enabled total-silence rule, an inexact `ELAPSED_REALTIME_WAKEUP` alarm at +22 min for 4 rakaat, and starts the guard; a second start replaces the first; stop removes the rule, cancels the alarm and stops the guard; a fresh controller cleans up after a dead process; another app-owned rule is left alone; stop is harmless with nothing silenced or without access; the user's filter is untouched; and the timeout, boot and swipe-away backstops each end the silence.
  - `SetupDndCardTest`: the card shows without access, and goes once access is granted and the screen resumes.
  - **On a real Android (emulator, `Pixel_10`, Android 17), `PhoneDndDeviceTest`, 3/3:**
    - the rule really silences the device and stop lifts it;
    - with the user's own Priority DND on (set through `cmd notification set_dnd`, as from quick settings), the merged policy blocks calls, repeat callers, messages, conversations, reminders and events while counting, and the user's Priority DND and its categories come back unchanged afterwards. On Android 15+ the *reported* filter stays at the user's Priority while both are active, so the test checks the merged policy;
    - a fresh controller removes a rule left by an earlier one.
  - Run with `ANDROID_SERIAL=emulator-5554 ./gradlew :mobile:connectedDebugAndroidTest`.
  - `mobile` unit tests 33/33; detekt, ktlint and lint clean (also fixed two m8-06 lint findings: the locale is now read observably in composables, and the history strings are plurals ahead of Arabic).
- **On the user's phone (Galaxy S22 Ultra, Android 16):** the card showed, **Allow Do Not Disturb** opened the system's Zen access page, and after access was granted (via `cmd notification allow_dnd`) and the user returned, the card was gone. Access is still granted for `com.rakaa` on that phone.
- **Known flaky watch tests (not from this story):** under heavy CPU load (the emulator running), `app`'s `SettingsViewModelTest` can hit its 60 s `runTest` timeout and `TraceRecorderTest`'s distinct-files case can collide on millisecond trace IDs. Both passed 3/3 with the emulator paused. Worth hardening separately.
