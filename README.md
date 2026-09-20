# Rakaa

A Wear OS app that counts sajdas and rakaas from wrist motion during prayer — silent, on-device, no phone required. See [docs/DESIGN.md](docs/DESIGN.md) and [docs/DESIGN-WEAROS.md](docs/DESIGN-WEAROS.md) for the product design, and [docs/PLAN.md](docs/PLAN.md) for the technical architecture.

## Prerequisites

- **JDK 21.** The repo pins this via [asdf](https://asdf-vm.com/) (`.tool-versions`) — if you have asdf with the `java` plugin installed, `openjdk-21.0.2` will be picked up automatically in this directory. Otherwise, point `JAVA_HOME` at a JDK 21 install yourself. (Robolectric tests against SDK 36 and Android lint need Java 21 at runtime; the code itself still compiles to Java 17 bytecode.)
- **Android SDK** with `platforms;android-36` and `build-tools;36.1.0` (or newer within the 36.x line) installed, and `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) set. Android Studio's SDK Manager is the easiest way to get these.
- No Gradle install needed — use the wrapper (`./gradlew`), which downloads its own Gradle distribution on first run.

## Setup

```bash
git clone git@github.com:aosmn/rakaa.git
cd rakaa
./gradlew build
```

A clean `./gradlew build` runs `assembleDebug`, `assembleRelease`, all unit tests, detekt, ktlint, and Android lint across all three modules. If it passes, your environment is set up correctly.

## Common commands

```bash
./gradlew assembleDebug          # build the debug APK
./gradlew test                   # unit tests across all modules (JVM + Robolectric)
./gradlew detekt                 # static analysis
./gradlew ktlintCheck            # formatting check
./gradlew ktlintFormat           # auto-fix formatting
./gradlew build                  # everything above, plus lint and both build variants
./gradlew connectedDebugAndroidTest   # instrumented tests — needs a connected/paired device (see below)
```

Module layout:

```
core-detection/   pure Kotlin, no Android dependency — filters, classifiers, the prayer state machine
core-data/        Android library — Proto DataStore persistence
app/              the Wear OS app: UI, services, sensors, DI
  src/main/       shared code and screens
  src/debug/      debug-only features (e.g. the trace recorder) — structurally absent from release builds
  src/release/    release-only counterparts (no-op implementations matching debug's signatures)
```

## Running on a real watch

Wear OS devices don't have USB debugging — you pair over Wi-Fi:

1. On the watch: **Settings → System → About**, tap **Build number** 7 times to enable Developer options.
2. **Settings → Developer options** → enable **ADB debugging** and **Debug over Wi-Fi**. Make sure the watch is on the same network as your machine.
3. On the watch's Wireless debugging screen, tap **Pair new device** to get a pairing code and `ip:port`.
4. On your machine:
   ```bash
   adb pair <ip>:<pairing-port>     # enter the code shown on the watch
   adb connect <ip>:<port>          # the connect port shown on the main wireless-debugging screen
   adb devices                      # should show the watch as "device"
   ```
5. Install and launch:
   ```bash
   ./gradlew installDebug
   adb shell am start -n com.rakaa.wear/com.rakaa.wear.MainActivity
   ```

Once paired, the connection generally persists across sessions on the same network — `adb devices` is the quickest way to check before re-pairing.

## Debug-only trace recorder

Debug builds include a trace recorder (Start screen → scroll to **TraceRecorder**) used to collect labeled accelerometer sessions for the detection algorithm. It records raw accelerometer data plus tap-to-label sajda timestamps, and never compiles into release builds (see `app/src/debug` vs `app/src/release`). Recorded traces live on-device at `/sdcard/Android/data/com.rakaa.wear/files/traces/` and pull off with:

```bash
adb pull /sdcard/Android/data/com.rakaa.wear/files/traces/ <destination>
```

## Working on the backlog

Implementation work is tracked as individual stories in [docs/stories/](docs/stories/README.md), each with acceptance criteria, technical notes, and dependencies. To pick one up, use the `implement-story` skill:

```
/implement-story <story-id>
```

e.g. `/implement-story m1-03-collect-labeled-traces`. It reads the story and its dependencies, writes tested code respecting the module boundaries in `PLAN.md`, and updates the story file and `docs/stories/README.md` when done.

See [handoff.md](handoff.md) for the current project status and next steps.
