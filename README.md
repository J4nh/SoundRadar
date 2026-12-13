# SoundRadar

Android app that measures the speed of a ball from sound. Hit a ball (e.g. a volleyball) at a
wall: the app hears the hit and the wall impact, measures the time between them and shows the
speed.

Checked side by side with a radar gun made for measuring ball speed: the readings matched
almost exactly.

<img src="docs/demo.gif" width="800" alt="Animation for volleyball, football and hockey: the hit sound reaches the phone halfway to the wall and starts the timer, the wall impact sound stops it, and the phone shows the speed">

## Screenshots

| Ready to measure | Session stats | Settings | Fullscreen |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/main.png" width="200" alt="Main screen with speed gauge, ready to measure"> | <img src="docs/screenshots/stats.png" width="200" alt="Best and average speed, waveform of the last measurement and history"> | <img src="docs/screenshots/settings.png" width="200" alt="Settings sheet with distance and sliders"> | <img src="docs/screenshots/fullscreen.png" width="200" alt="Fullscreen speed readout"> |


## Download

Get `SoundRadar-<version>.apk` from the [latest release](https://github.com/J4nh/SoundRadar/releases/latest)
and open it on your phone. Android asks you to allow installing apps from your browser or file
manager the first time. Requires Android 7.0 or newer.

## How to use

1. Measure the distance from the hitting spot to the wall and enter it in the app (tap the
   distance card or the ⚙ settings button).
2. Place the phone **halfway between the hitter and the wall**.
3. Press **Start**. The gauge and status turn green when the app is ready for a hit.
4. Hit the ball. The speed appears after the wall impact, in km/h and m/s, together with the
   session's best and average speed.

Use the **fullscreen** button to show only the speed in huge text (works in portrait and
landscape), readable from across the court.

### Settings

| Setting | What it does |
|---|---|
| Distance | Hitter-to-wall distance in meters (comma or dot as decimal separator). |
| Trigger threshold | How far above background noise (dB) a sound must be to count. Lower is more sensitive, higher gives fewer false triggers. |
| Max expected speed | Sounds arriving sooner after the hit than this speed allows are ignored (echoes, double contacts). |
| Pause after measurement | Ignores all sounds for this long after each measurement, e.g. the ball's return bounce. |

Settings are remembered between app restarts.

## Privacy

- The only permission is the **microphone**. The app has no internet access.
- Audio is processed live in memory and is **never recorded, saved or sent anywhere**.
- The only thing stored on the phone is the four settings values above. Measurements are
  kept in memory only and disappear when the app is closed. App backup is disabled.

## How it works

With the phone at the midpoint, both sounds travel the same distance to the microphone, so the
sound travel delays cancel out and

```
speed = distance / time between the two sounds
```

The result is the **average** speed over the distance (the ball slows down slightly due to air
drag).

The audio pipeline:

1. **Capture**: 48 kHz mono via `AudioRecord`, using the `UNPROCESSED` source when the phone
   supports it, so automatic gain control and noise suppression don't blur the impacts.
2. **High-pass filter** (~1.5 kHz) removes footsteps, rumble and handling noise.
3. **Onset detector** splits the audio into 1 ms frames and triggers on a frame that is well
   above the adaptive noise floor *and* a sudden jump over the recent envelope. Echoes are
   rejected with a 50 ms hold-off. The exact onset sample is then located inside the frame,
   giving sub-millisecond timing.
4. **Hit/wall matcher** treats the first sound as the hit and accepts as the wall impact the
   first sound that arrives within the plausible time window (distance / max speed up to
   distance / 3 m/s) and is at least 25 % as loud as the hit. If nothing arrives in time the
   hit is discarded.

## Project structure

```
app/src/main/java/io/github/j4nh/soundradar/
  dsp/HighPassFilter.kt    biquad high-pass filter
  dsp/OnsetDetector.kt     streaming impact detector
  dsp/HitPairMatcher.kt    pairs hit + wall sounds into measurements
  audio/AudioCapture.kt    microphone input
  audio/SampleRingBuffer.kt  short in-memory audio history (for the waveform view)
  MainViewModel.kt         wires audio → detection → UI state; persists settings
  ui/MeasureScreen.kt      main screen and permission handling
  ui/SpeedGauge.kt         speedometer readout
  ui/SettingsSheet.kt      settings bottom sheet
  ui/FullscreenSpeed.kt    fullscreen speed view
  ui/Components.kt         status pill, level meter, stats, waveform, history
  ui/theme/                dark color palette and typography
app/src/test/.../dsp/      unit tests with synthetic impacts, echoes and footsteps
```

The `dsp` package is plain Kotlin with no Android dependencies, so it runs in JVM unit tests.

## Building

Requirements: Android Studio (with its bundled JDK) and the Android SDK.

```sh
./gradlew assembleDebug        # build app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # run unit tests
./gradlew installDebug         # install on a connected phone
```

`./gradlew assembleRelease` signs the APK only if a `keystore.properties` file (gitignored) with
`storeFile`, `storePassword`, `keyAlias` and `keyPassword` exists in the project root; otherwise
the release APK is unsigned.

Or open the project in Android Studio and press Run. The app needs microphone permission;
minimum Android version is 7.0 (API 24).

## Known limitations

- A floor bounce right after a measurement can be taken as a new hit; the
  *Pause after measurement* setting mitigates this.
- The phone must be near the midpoint; an off-center phone adds a timing error of
  (offset × 2) / 343 m/s.
- The flight path is assumed to be a straight line of the entered distance.

## License

[MIT](LICENSE)
