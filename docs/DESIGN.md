# Rakaa — Product Design Document

A silent prayer companion that counts sajdas and rakaas using the phone's front proximity sensor, so a person who loses count (waswasa, ADHD, memory difficulty, long taraweeh nights) can resolve doubt with a single glance — without touching the phone or breaking khushūʿ.

---

## 1. Product principles

1. **Invisible during prayer.** Zero interaction from takbir to salam. No sounds, no vibrations, no animations. The phone is a mat accessory, not a screen you attend to.
2. **An aid, not an authority.** The app reports what the sensor observed. It never issues fiqh rulings (e.g., whether sujood as-sahw is due). Doubt resolution stays with the worshipper.
3. **Movement-free by design.** Excessive movement in salah is discouraged; the entire interaction model is "place phone, pray, pick up phone."
4. **Private by default.** Everything on-device. No account, no analytics, no network permission needed in v1.

---

## 2. How the counting works

### Physical setup
The phone lies **face-up, portrait, top edge (sensor end) toward the worshipper**, placed just beyond where the forehead lands in sujood — roughly at the top edge of the prayer mat. In sujood, the face comes within ~3–5 cm of the front proximity sensor → "near" event. In qiyam, ruku, and jalsa the face is far away → "far".

The proximity sensor is binary (near/far) on both platforms, which is all we need.

### Detection state machine

```
IDLE → SESSION_ACTIVE
  near (≥ 0.8s sustained)          → SAJDA_1     (debounce: ignore blips < 0.8s)
  far  (≥ 0.5s)                    → JALSA
  near again (≥ 0.8s)              → SAJDA_2 → rakaa++
  far                              → QIYAM or TASHAHHUD (we don't need to know which)
  ...repeat...
SESSION_END triggers:
  - accelerometer detects phone pickup, OR
  - user taps screen after prayer, OR
  - no proximity events for N minutes (configurable, default 5)
```

Rules and edge cases:

- **Rakaa = a completed pair of sajdas.** Ruku never triggers the sensor (face stays ~1 m away), so we never confuse ruku with sujood.
- **Extra sajdas** (sujood as-sahw, sajdah tilawah): the counter simply keeps counting sajdas past the expected pair pattern. The post-prayer summary shows raw sajda count alongside inferred rakaas; the app does not "correct" anything.
- **Debounce** protects against a hand passing over the phone, clothing settling, or a child running by. Minimum sustained-near duration (~0.8 s) and minimum far-gap (~0.5 s) between the two sajdas of a pair; tune with real data.
- **Clothing drape** (e.g., a khimar hanging over the phone) can pin the sensor to "near". Calibration during onboarding (below) catches this: if "near" persists > 20 s the app knows placement is wrong and says so *in the summary*, never mid-prayer.
- **Expected-count model:** the user picks the prayer (Fajr 2, Dhuhr 4, …) or "open" mode (nafl/taraweeh). Expected count is used only for the glance display and summary — the counter itself is purely observational.

### The glance display (the one deliberate feature during prayer)

The core user need is *"which rakaa am I on?"* mid-prayer. Solution that stays non-distracting:

- Screen shows **near-black background with one very dim, very large numeral** — the current rakaa count. No labels, no motion, minimum brightness, true-black OLED background.
- On iOS, enabling proximity monitoring automatically blacks out the screen while "near" (in sujood) and restores it when "far" — which is exactly the behavior we want for free.
- When doubt strikes, the worshipper's natural downward gaze in julūs passes over the phone: one dim numeral, readable in under a second, no interaction.
- Optionally (off by default) the numeral can be hidden entirely — pure black screen, summary only after salam.

**No haptics or audio during prayer, ever.** A vibrating phone on the floor is audible across a quiet room.

### Session flow

1. **Start:** open app → it pre-selects the likely prayer from time of day → one tap on "Start". (Optional prayer-times integration can refine the guess; not required for v1.)
2. **Place:** 5-second grace period with a dimming countdown so the user can place the phone and stand.
3. **Pray:** screen at minimum brightness showing the dim numeral (or pure black). Screen-sleep disabled, orientation locked to portrait (iOS proximity events only fire in portrait).
4. **End:** picking the phone up (accelerometer lift detection) ends the session and shows the summary.
5. **Summary:** rakaas counted, sajda count, duration, per-rakaa timing. If counts look anomalous (odd sajda count, sensor pinned near), a gentle note explains what the sensor saw — framed as sensor data, not a verdict on the prayer.

### Onboarding & calibration

- Illustrated placement guide (top of mat, sensor toward you, portrait).
- **Practice mode:** "Do one practice sujood" — the app confirms the sensor fired and the near-duration looked right, and warns if clothing is covering the sensor.
- Explicit note for iPad users: no proximity sensor exists; app is phone-only.

---

## 3. Do Not Disturb

The other half of "non-distracting": nothing should ring, buzz, or light up mid-prayer.

### Android — fully automatic ✅
- `NotificationManager.setInterruptionFilter(INTERRUPTION_FILTER_NONE or _PRIORITY)` with the `ACCESS_NOTIFICATION_POLICY` special permission.
- One-time setup: this permission can't be granted via a dialog — the app deep-links the user to the DND-access settings page (`ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`) during onboarding.
- On session start: save the user's current interruption filter → set DND. On session end: **restore the saved filter exactly** (never assume it was off).
- Session runs in a foreground service so counting and DND survive the screen being near-off for 30+ minutes.

### iOS — no public API exists to toggle DND/Focus programmatically. Design around it:
1. **Guided Focus setup (primary path):** onboarding walks the user through creating a "Prayer" Focus and a Shortcuts **App-Open automation**: *"When Rakaa opens → turn Prayer Focus on; when Rakaa closes → turn it off."* After this one-time setup the experience is effectively automatic.
2. **App Intents:** expose a `Start Prayer Session` intent so users can build a one-tap Shortcut / Action-Button binding that sets Focus *and* starts the session together.
3. **Focus status check:** with the user's permission, `INFocusStatusCenter` tells us whether a Focus is active at session start. If not, show one quiet pre-session hint ("Focus is off — notifications may appear"), never a mid-prayer interruption.
4. The app itself never posts notifications during a session, and keeps `isIdleTimerDisabled = true` so the screen never wakes/sleeps unexpectedly.

Be honest in marketing: on iPhone, automatic DND requires the one-time Shortcuts setup. Don't promise what iOS forbids.

---

## 4. Native vs React Native — **go native**

**Recommendation: two thin native apps — SwiftUI (iOS) + Kotlin/Jetpack Compose (Android).**

Reasoning:

| Concern | Reality |
|---|---|
| Proximity sensor | Fundamentally different per platform. iOS: `UIDevice` boolean, auto screen-blank on near, portrait-only, foreground-only. Android: `SensorManager TYPE_PROXIMITY` + wake lock + foreground service. There is no meaningful cross-platform abstraction to share. |
| RN ecosystem | `react-native-proximity` last published ~8 years ago; alternatives are inactive or niche. You would write your own native modules anyway. |
| DND | Zero code overlap: Android `NotificationManager` vs iOS Shortcuts/App Intents/`INFocusStatusCenter`. All native. |
| Session lifecycle | 30-minute screen-dimmed foreground session with idle-timer control, brightness control, orientation lock, lift detection — all platform-specific system APIs. |
| UI surface | ~4 simple screens (start, in-prayer, summary, settings/onboarding). RN's cross-platform payoff is proportional to UI complexity, and there is almost none here. |

In RN, roughly 80% of this app's real code would live in hand-written TurboModules, with the RN runtime added on top to render four screens. That's the worst trade RN offers. Native also gives the best battery behavior for long dim-screen sessions and first-class access to App Intents, Action Button, and (later) watchOS.

If code-sharing matters later, the counting state machine is pure logic — it could live in Kotlin Multiplatform — but for v1, duplicate it; it's ~200 lines.

---

## 5. Scope

### v1 (MVP)
- Prayer selection with time-of-day default; open mode for nafl/taraweeh
- Proximity state machine, glance display, lift-to-end, summary
- Android: automatic DND with save/restore
- iOS: guided Prayer Focus + Shortcuts automation setup, Focus status hint, Start-Session App Intent
- Onboarding with placement guide + practice-sujood calibration
- Local history (list of sessions), everything on-device, no network

### v1.x
- **Taraweeh mode:** tracks sets of 2 across 8/20 rakaas with cumulative count
- **Ambient-light-sensor fusion:** sujood casts a shadow over the phone; use the light sensor as a confirmation signal on Android devices with weak/virtual proximity sensors
- Home-screen widget / Action Button quick start
- Prayer-times integration for smarter defaults (adhan calculation, offline)

### Future
- **Apple Watch / Wear OS app:** wrist-motion-based counting removes the phone from the mat entirely — likely the superior long-term modality, and a reason the native investment pays off again. The Wear OS version is designed in [DESIGN-WEAROS.md](DESIGN-WEAROS.md).

### Explicit non-goals
- No streaks, badges, leaderboards, or social features — gamifying salah undermines the product's purpose and will alienate the audience
- No fiqh rulings or "your prayer was invalid/incomplete" judgments
- No ads, ever, and no data collection

---

## 6. Key risks

| Risk | Mitigation |
|---|---|
| False/missed sajda detection (clothing, placement, virtual sensors on some Android phones) | Practice-mode calibration; debounce tuning; light-sensor fusion in v1.x; summary flags anomalies honestly |
| iOS users expect automatic DND | One-time Shortcuts setup in onboarding; honest messaging |
| Religious sensitivity — "an app watching my prayer" | On-device only, no camera ever (light/IR sensor only), position as an aid for those who struggle with counting; consider an endorsement/review from a scholar before launch |
| Phone in the sujood zone bothers some users | Placement is *beyond* the forehead spot; watch app as the eventual answer |
