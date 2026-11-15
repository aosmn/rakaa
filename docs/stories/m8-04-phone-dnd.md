# M8-04 — Phone Do Not Disturb during a count

**Epic:** M8 — Phone app

## Story
As someone praying with the phone on the mat, I want the phone silenced from the countdown until I touch it after salam, so that a call or notification never lights up or buzzes under my forehead.

## Acceptance criteria
- [ ] Port `~/projects/qadaa-native/modules/qadaa-dnd/android/src/main/java/expo/modules/qadaadnd/DndController.kt` and `DndGuard.kt` into `mobile/src/main/kotlin/com/rakaa/mobile/dnd/`, without the Expo module glue. Behaviour to keep:
  - an app-owned `AutomaticZenRule` (blocks calls and notifications regardless of the user's own DND exceptions), with `setInterruptionFilter` as the fallback;
  - a crash-safety timeout that ends DND on its own after rakaa × 3 min + 10 min (alarm + receiver);
  - if the user already had DND on, it stays on after the count;
  - the guard service ends DND if the task is swiped away (`onTaskRemoved`).
- [ ] Exposed through a small interface (`PhoneDnd`: `isAccessGranted()`, `start(rakaat)`, `stop()`) bound via Hilt, like `app/src/main/kotlin/com/rakaa/wear/di/DndModule.kt`. A fake goes in tests.
- [ ] Access gate: Setup shows a "Silence your phone / Allow Do Not Disturb" card until `isNotificationPolicyAccessGranted`. The card deep-links to `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`, and the state is re-checked on resume. Tiles stay disabled until access is granted.
- [ ] Manifest: `ACCESS_NOTIFICATION_POLICY`, plus the receiver and guard service declarations as in qadaa-native's module manifest.
- [ ] **Tests:** Robolectric covers rule add/remove, the previous-state restore and the timeout duration. An on-device check confirms a call from a starred contact is blocked during a count.

## Technical notes
Read qadaa-native's module manifest and any `index.ts`/JS wrapper for the exact call order (when `start`/`stop` happen relative to the countdown and the first touch) before wiring it into m8-05.

## Dependencies
Blocked by: m8-03-mobile-module-scaffold.md
