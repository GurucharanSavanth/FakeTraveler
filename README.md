# FakeTraveler
<img alt="Logo" src="fastlane/metadata/android/en-US/images/icon.png" width="80" />

Fake where your phone is located (Mock location for Android).

Sometimes you need to fake the location of your device (for privacy or to test an app). Fake Traveler provides you a map to select the location where you want your phone to be.

<a href="https://f-droid.org/app/cl.coders.faketraveler"><img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="100"></a>


## How does it work?

Pick how to move, then tap **Start mocking**:

- **FIXED**: long-press the map, type a latitude and longitude, or paste coordinates, a `geo:` link or a Google Maps link.
- **ROUTE**: tap two or more points on the map and choose a speed.
- **GPX**: import a track and play it, with speed, loop and return-trip options.

While mocking you can move to another place without your real position showing in between, pause a route, and leave the app: a notification shows the current position and a Stop button. Mocking survives swiping the app away and, if you turn it on in Settings, a reboot. Places can be saved as bookmarks.

<div style="display:flex;">
<img alt="Main screen while mocking a fixed point" src="screenshots/map.png" width="30%">
<img alt="A route being played" src="screenshots/route.png" width="30%">
<img alt="Settings screen" src="screenshots/settings.png" width="30%">
</div>

## Requirements

Android 8.0 or newer. You need to [enable Developer options](https://developer.android.com/studio/debug/dev-options) and choose FakeTraveler under **Select mock location app**. The app's Setup screen walks you through it.

<div style="display:flex;">
<img alt="How to set up mock locations step 1" src="screenshots/mock_location_1.png" width="30%">
<img alt="How to set up mock locations step 2" src="screenshots/mock_location_2.png" width="30%">
</div>

## Privacy

FakeTraveler never reads your real location and **does not hold the location permission**. It has no accounts, ads or analytics. The network is used only to download map tiles, from [OpenFreeMap](https://openfreemap.org).

| Permission | Purpose |
|---|---|
| `ACCESS_MOCK_LOCATION` | Lets Android list the app under "Select mock location app". |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Download map tiles, and retry when the connection returns. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Keep mocking while you use other apps. |
| `POST_NOTIFICATIONS` | Show the position and the Stop button. Optional. |
| `RECEIVE_BOOT_COMPLETED` | Resume after a reboot, if you turn that on. |

## FAQ

**Why does my mocked location jump?**
Android can mix in positions from Wi-Fi and Bluetooth. Turn off **Wi-Fi scanning** and **Bluetooth scanning** in the system's Location settings.

**Why does mocking stop after a few minutes?**
Some manufacturers kill background apps even when they show a notification. Exempt FakeTraveler from battery optimization in the system settings; [dontkillmyapp.com](https://dontkillmyapp.com) has steps per brand.

**My phone is stuck on the fake location.**
Open FakeTraveler: it picks the mock up again, and you can stop it. If you have already chosen another mock location app, choose FakeTraveler again first, or reboot.

**Can it fake the location for one app only?**
No. Android's mock locations apply to the whole device.

**What happens when a route ends?**
Mocking stops and your real location returns. Turn on Loop to keep going.

## Building

JDK 21 and the Android SDK are required.

```bash
./gradlew :app:assembleDebug                                   # debug APK
./gradlew detekt :app:lintDebug :app:testDebugUnitTest         # checks
```

## Changelogs

See `fastlane/metadata/android/en-US/changelogs/`.


## License
Copyright © 2018 Matías Castillo Felmer

> This program is free software: you can redistribute it and/or modify
> it under the terms of the GNU General Public License as published by
> the Free Software Foundation, either version 3 of the License, or
> (at your option) any later version.
>
> This program is distributed in the hope that it will be useful,
> but WITHOUT ANY WARRANTY; without even the implied warranty of
> MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
> GNU General Public License for more details.
>
> You should have received a copy of the GNU General Public License
> along with this program.  If not, see <https://www.gnu.org/licenses/>.

The launcher icon was created by [@ArtistDev44](https://portfolio-guillaume-renoult.vercel.app/) (see #77) - thank you very much for your work!
