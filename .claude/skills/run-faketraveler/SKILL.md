---
name: run-faketraveler
description: Build, launch, drive, and screenshot the FakeTraveler Android GPS-mocking app on an emulator. Use when asked to run, start, install, screenshot, smoke-test, or verify FakeTraveler / cl.coders.faketraveler, or to confirm a mock-location change works on a real device (not just unit tests).
---

# Run FakeTraveler

The driver is `.claude/skills/run-faketraveler/drive.sh` (bash + adb; Linux and Git Bash on Windows).
It addresses elements by Compose `testTag`, which the app exposes as resource ids.

Needs JDK 21, `ANDROID_HOME`, and an emulator or device. `AVD=<name>` picks what `boot` starts
(default `Pixel_10_Pro_XL`); `ANDROID_SERIAL` picks among running devices; `SHOTS` is where
screenshots go.

```bash
./gradlew :app:assembleDebug
D=.claude/skills/run-faketraveler/drive.sh
$D all 51.5074 -0.1278        # boot, install, grant, launch, mock, assert, screenshot

$D setup                      # install + make it the mock location app
$D launch
$D verify 35.6762 139.6503    # type coordinates, start (or apply), assert what Android reports
$D tap mode-ROUTE             # any testTag: open-settings, open-routes, start-stop, pause, apply…
$D type speed 60
$D taptext "Show on map"
$D mockstatus                 # what gps/network/fused report, or "not mocking"
$D ss name                    # screenshot
$D quit                       # kill the emulator
```

## Checks worth doing by hand after engine changes

- Process death: `adb shell run-as cl.coders.faketraveler kill -9 <pid>`; mocking resumes in seconds.
- Force stop, then reopen the app: it must pick the mock up again, never say "Start" while the
  phone is stuck on the fake position.
- Reboot with "Resume mocking after reboot" on, and off.

## Gotchas

- `setup` runs `appops set … android:mock_location allow`. Without it Android refuses every
  provider and the app sends you to its Setup screen.
- Do not drive the emulator while Gradle is building: it starves, and System UI stops responding.
- `dumpsys location` prints six decimals and keeps the last mock location after a stop.
- `geo:` links open a chooser when Google Maps is installed; add `-n cl.coders.faketraveler/.MainActivity`.
