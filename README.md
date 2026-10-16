# SoundRadar

Android app that measures the speed of a ball from sound. Hit a ball (e.g. a volleyball) at a
wall: the app hears the hit and the wall impact, measures the time between them and shows the
speed.

> **Status:** working prototype. Detection is tested with synthetic sounds and table taps;
> real-world tuning with actual ball hits is still to come.

## How to use

1. Measure the distance from the hitting spot to the wall and enter it in the app.
2. Place the phone **halfway between the hitter and the wall**.
3. Press **Start**. The speed box turns green when the app is ready for a hit.
4. Hit the ball. The speed appears after the wall impact, in km/h and m/s.

Use **Fullscreen** to show only the speed in large text (works in portrait and landscape).
**Save clip** stores the last 10 seconds of audio as a WAV file in the app's external files
directory (`Android/data/com.example.soundradar/files/`) for later analysis.

### Settings

| Setting | What it does |
|---|---|
| Distance | Hitter-to-wall distance in meters (comma or dot as decimal separator). |
| Trigger threshold | How far above background noise (dB) a sound must be to count. Lower is more sensitive, higher gives fewer false triggers. |
| Max expected speed | Sounds arriving sooner after the hit than this speed allows are ignored (echoes, double contacts). |
| Pause after measurement | Ignores all sounds for this long after each measurement, e.g. the ball's return bounce. |

Settings are remembered between app restarts.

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
app/src/main/java/com/example/soundradar/
  dsp/HighPassFilter.kt    biquad high-pass filter
  dsp/OnsetDetector.kt     streaming impact detector
  dsp/HitPairMatcher.kt    pairs hit + wall sounds into measurements
  audio/AudioCapture.kt    microphone input
  audio/SampleRingBuffer.kt, audio/WavWriter.kt
  MainViewModel.kt         wires audio → detection → UI state; persists settings
  ui/MeasureScreen.kt      Compose UI (main screen + fullscreen)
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

Or open the project in Android Studio and press Run. The app needs microphone permission;
minimum Android version is 7.0 (API 24).

## Known limitations

- A floor bounce right after a measurement can be taken as a new hit; the
  *Pause after measurement* setting mitigates this.
- The phone must be near the midpoint; an off-center phone adds a timing error of
  (offset × 2) / 343 m/s.
- The flight path is assumed to be a straight line of the entered distance.
