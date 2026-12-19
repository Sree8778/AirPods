<div align="center">

<img src="docs/media/hero.png" alt="EZ Pair: your AirPods, fully at home on Android. The app on three phones and a watch." />

Noise control, exact battery, ear detection, Find My, heart rate and a Wear OS app.<br/>
Open source. No account, no ads, no tracking.

<a href="https://github.com/Sree8778/EZ-Pair/releases/latest/download/EZPair-phone.apk"><img src="https://img.shields.io/badge/Download-APK-0A84FF?style=for-the-badge&logo=android&logoColor=white" alt="Download the APK" height="40" /></a><br/>
<sub>Android 13 or later · about 4 MB · <a href="https://github.com/Sree8778/EZ-Pair/releases">all releases</a></sub>

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 13+](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Wear OS 3+](https://img.shields.io/badge/Wear%20OS-3%2B-4285F4?logo=wearos&logoColor=white)](docs/WEAR_OS.md)
[![Latest test build](https://img.shields.io/github/v/release/Sree8778/EZ-Pair?label=test%20build)](https://github.com/Sree8778/EZ-Pair/releases)

[Features](#a-closer-look) · [Install](#install) · [Tested on](#tested-on) · [Privacy](#privacy) · [Docs](#documentation) · [Build](#building-from-source)

</div>

## Why EZ Pair?

On Android, AirPods work as plain Bluetooth headphones and everything that makes them AirPods is hidden.
EZ Pair talks to them over the same control channel an iPhone uses, so it brings those features back:

| | Android on its own | With EZ Pair |
|---|:---:|:---:|
| Battery | One number, sometimes | ✅ Each AirPod and the case |
| Noise control: Off, Transparency, Adaptive, Noise Cancellation | ❌ | ✅ |
| Ear detection (pause when you take one out) | ❌ | ✅ |
| Press-and-hold actions | ❌ | ✅ |
| Conversation Awareness and Personalised Volume | ❌ | ✅ |
| Equalizer with a Personal EQ from a hearing test | ❌ | ✅ |
| Head gestures for calls | ❌ | ✅ |
| Heart rate (AirPods Pro 3) | ❌ | ✅ |
| Find My map, left-behind alerts and Find Nearby | ❌ | ✅ |
| Switching between your phone, iPad, Mac and PC | ❌ | ✅ |
| Wear OS app, tile and complications | ❌ | ✅ |

## A closer look

<img src="docs/media/gallery-control.png" alt="Home, controls, equalizer and accessibility screens" />

<img src="docs/media/gallery-find.png" alt="Find My map, location history, Find Nearby radar and saved pairs" />

<img src="docs/media/gallery-health.png" alt="Head gestures, battery health, automations and saved pairs" />

<img src="docs/media/gallery-models.png" alt="AirPods 4, AirPods Pro, AirPods Pro 2 and AirPods Pro 3, each with its own 3D model" />

<img src="docs/media/gallery-watch.png" alt="The Wear OS app: battery, noise control, controls and tile" />

### See it in motion

<table>
<tr>
<td align="center" width="25%"><img src="docs/media/noise-control.gif" height="260" alt="Switching noise modes" /><br/><sub><b>Noise control</b> changes instantly</sub></td>
<td align="center" width="25%"><img src="docs/media/head-gestures.gif" height="260" alt="A 3D head turning and tilting with live head tracking, flashing a green tick for a nod and a red cross for a shake" /><br/><sub><b>Head gestures</b> in 3D, live</sub></td>
<td align="center" width="25%"><img src="docs/media/switch-pairs.gif" height="260" alt="Switching between saved AirPods" /><br/><sub><b>Every pair</b> gets its own look</sub></td>
<td align="center" width="25%"><img src="docs/media/equalizer.gif" height="260" alt="Switching equalizer presets" /><br/><sub><b>Equalizer</b> presets, live</sub></td>
</tr>
</table>

<p align="center"><b><a href="docs/FEATURES.md">See every feature in detail →</a></b></p>

<sub>Screenshots are from a Pixel 9 and a Galaxy Watch 7, taken in demo mode, so names and places are samples.</sub>

## Tested on

Tested by the developer on these devices:

| AirPods | Tested | What works |
|---|:---:|---|
| **AirPods Pro 3** | ✅ | Everything, including heart rate |
| **AirPods Pro 2** | ✅ | Everything except heart rate (Pro 3 only) |
| **AirPods Pro** (1st generation) | ✅ | Battery, noise control, ear detection, press and hold, EQ, Find My |
| **AirPods 4** | ✅ | Battery, ear detection, press and hold, EQ, Find My. Noise control on the model with ANC |
| AirPods 2 and 3, AirPods Max | Not yet | Same protocol, so they should work. Reports welcome |

| Device | Tested |
|---|---|
| **Pixel 9**, Android 17 | ✅ Main test phone |
| **Samsung Galaxy S24 Ultra** | ✅ |
| **Galaxy Watch 7**, Wear OS | ✅ Watch app, tile and complications |

## Install

1. Download **[`EZPair-phone.apk`](https://github.com/Sree8778/EZ-Pair/releases/latest/download/EZPair-phone.apk)** and open it. Older builds are on the [releases page](https://github.com/Sree8778/EZ-Pair/releases).
2. Allow **Nearby devices**, **Location** (only while the app is open, for Find My) and **Notifications**.
3. Put your AirPods in. They appear within a few seconds.

For the watch, download [`EZPair-watch.apk`](https://github.com/Sree8778/EZ-Pair/releases/latest/download/EZPair-watch.apk) and install it with `adb install`. See [Wear OS app](docs/WEAR_OS.md).
Google Play is coming soon.

| Requirement | |
|---|---|
| **Phone** | Android 13 or newer. Full controls need **Android 16 QPR3 or newer** (Android 17 recommended). Older versions show battery only, because of an Android Bluetooth bug. |
| **Watch** (optional) | Wear OS 3 or newer, paired with the same phone. |

## Privacy

No account, no ads, no analytics and no servers. Everything stays on your phone and watch. EZ Pair uses the
internet only for map tiles and addresses in Find My, and to open Apple's Find My website when you ask.
Location is used only while the app is open. Read the [privacy policy](docs/PRIVACY.md).

## How it works

```mermaid
flowchart LR
    A[AirPods] -- "BLE adverts<br/>(battery, lid, in-ear)" --> B[ProximityScanner]
    A <-- "AAP over L2CAP<br/>(settings, exact battery,<br/>ear detection, heart rate)" --> C[AapConnection]
    B --> D[PodRepository<br/>app state]
    C --> D
    D --> E[Phone UI<br/>Jetpack Compose]
    D --> F[Notification, tiles,<br/>widget, pop-up]
    D -- "Wear Data Layer" --> G[Watch app,<br/>tile, complications]
```

Settings use Apple's AAP protocol over a classic Bluetooth L2CAP channel, and Bluetooth LE adverts show the
AirPods before that channel opens. The protocol knowledge comes from public community research, mainly
[tyalie/AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Definition) and the
[LibrePods](https://github.com/kavishdevar/librepods) docs; the code here is an independent implementation.
See [Architecture](docs/ARCHITECTURE.md), [Protocol notes](docs/PROTOCOL.md) and the
[design principles](docs/FEATURES.md#design-principles).

## Documentation

| Guide | What's inside |
|---|---|
| [Features](docs/FEATURES.md) | Every feature, screen by screen |
| [User guide](docs/USER_GUIDE.md) | Setting up and using EZ Pair |
| [Device switching](docs/DEVICE_SWITCHING.md) | One pair of AirPods with your phone, iPad, Mac and PC |
| [Automations and Tasker](docs/AUTOMATIONS.md) | Rules, and the intents other apps can send |
| [Wear OS app](docs/WEAR_OS.md) | The watch app, tile and complication |
| [Troubleshooting](docs/TROUBLESHOOTING.md) | Common problems and fixes |
| [Building](docs/BUILDING.md) | Building from source and release builds |
| [Publishing on Google Play](docs/PLAY_STORE.md) | Play Console forms and the reviewer note |

## FAQ

<details>
<summary><b>Do I need root?</b></summary>

No. On Android 16 QPR3 and newer, everything works without root.
</details>

<details>
<summary><b>Will it work with my AirPods?</b></summary>

AirPods Pro (1st generation), Pro 2, Pro 3 and AirPods 4 have been tested. Other AirPods use the same protocol and should work,
and each screen shows only the features your model supports. If something looks wrong, choose your model in
**My AirPods → Model**.
</details>

<details>
<summary><b>Why does it need Location?</b></summary>

Only for Find My: saving where your AirPods were when they disconnected, and showing it on a map. It's used
only while the app is open, and the location never leaves your phone.
</details>

<details>
<summary><b>Can I still use my AirPods with my iPhone, iPad or Mac?</b></summary>

Yes. EZ Pair doesn't change your AirPods' pairing. It can also move them between your phone and your
other devices. See [Device switching](docs/DEVICE_SWITCHING.md).
</details>

<details>
<summary><b>Is the heart rate accurate?</b></summary>

It comes straight from the AirPods Pro 3 sensors, but Apple doesn't document it and a firmware update could
change it. It's for fitness use only, not for medical purposes.
</details>

## Building from source

```bash
git clone https://github.com/Sree8778/EZ-Pair.git
cd EZ-Pair
./gradlew assembleDebug        # phone and watch debug APKs
./gradlew testDebugUnitTest    # unit tests
```

You need **JDK 17** and **Android SDK 36**. Debug builds have a demo mode for screenshots that hides your name,
serial numbers and locations: `adb shell setprop debug.ezpair.demo 1`, then restart the app.
See [Building](docs/BUILDING.md) for more.

## Contributing

**Found a bug?** In the app, open **Diagnostics** (at the bottom of the home screen) and tap **Report a Bug**.
It opens a GitHub issue with your phone, Android version, AirPods model and a diagnostics report filled in, with your
name, serial numbers and Bluetooth addresses removed. You can also
[open a bug report](https://github.com/Sree8778/EZ-Pair/issues/new?template=bug_report.yml) or
[suggest a feature](https://github.com/Sree8778/EZ-Pair/issues/new?template=feature_request.yml) on GitHub.

Pull requests are welcome too.

## License

EZ Pair is free software under the [GNU General Public License v3.0](LICENSE). Copyright (C) 2026 Sree8778.
If you distribute a modified version, you must share its source under the same license.

**Additional permission (GPL v3 section 7):** you may combine this program with Google Play services libraries
(such as `play-services-wearable`, used for the watch connection) and distribute the result, even though those
libraries are not licensed under the GPL. Third-party components are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Disclaimer

EZ Pair is an independent project. It is not affiliated with, endorsed by or sponsored by Apple Inc.
AirPods, AirPods Pro, AirPods Max, iPhone, iPad, Mac, iCloud and Find My are trademarks of Apple Inc., registered
in the U.S. and other countries. EZ Pair uses no Apple code, artwork or firmware: its AirPods pictures are drawn
by the app itself. Use it at your own risk.
