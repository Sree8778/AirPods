<div align="center">

<img src="docs/play/icon-512.png" width="112" alt="EZ Pair logo" />

# EZ Pair

**Your AirPods, fully at home on Android.**

Noise control, exact battery, ear detection, device switching, an equalizer, heart rate and a Wear OS app,
in an open-source app that talks to your AirPods directly.

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)](#requirements)
[![Wear OS](https://img.shields.io/badge/Wear%20OS-3%2B-4285F4?logo=wearos&logoColor=white)](docs/WEAR_OS.md)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Latest test build](https://img.shields.io/github/v/release/Sree8778/AirPods?include_prereleases&label=test%20build)](https://github.com/Sree8778/AirPods/releases)

[Download](#install) · [Features](#features) · [Design](#design-principles) · [How it works](#how-it-works) · [Docs](#documentation) · [Build](#building-from-source)

</div>

---

<table>
<tr>
<td width="50%" align="center" valign="top">
<img src="docs/media/home-tour.gif" width="300" alt="Scrolling through the EZ Pair home screen" /><br/>
<sub><b>One screen for everything.</b> Battery, devices, noise control, sound, gestures and settings.</sub>
</td>
<td width="50%" align="center" valign="top">
<img src="docs/media/home.png" width="300" alt="EZ Pair home screen with a 3D model of the connected AirPods" /><br/>
<sub><b>Your AirPods, drawn live.</b> The 3D picture matches the model you're wearing.</sub>
</td>
</tr>
<tr>
<td colspan="2" align="center">
<img src="docs/media/noise-control.gif" width="480" alt="Switching between Adaptive, Noise Cancellation and Transparency" /><br/>
<sub><b>Noise control in one tap.</b> The AirPods change mode instantly, and the screen shows only the controls each mode uses.</sub>
</td>
</tr>
</table>

> [!NOTE]
> Tested with **AirPods Pro 3**, **AirPods Pro 2**, **AirPods Pro** and **AirPods 4** on a **Pixel 9 (Android 17)**
> and a **Samsung Galaxy S24 Ultra**, plus a **Galaxy Watch 7**. EZ Pair isn't affiliated with or endorsed by Apple.
> See the [disclaimer](#disclaimer).

---

### On your wrist

<table>
<tr>
<td align="center" valign="top" width="25%">
<img src="docs/media/watch-app.png" width="170" alt="EZ Pair watch app showing battery rings for each AirPod and the case" /><br/>
<sub><b>Battery at a glance.</b> Rings for each AirPod and the case, with charging shown in green.</sub>
</td>
<td align="center" valign="top" width="25%">
<img src="docs/media/watch-noise.gif" width="170" alt="Switching noise modes on the watch" /><br/>
<sub><b>Noise control from your wrist.</b> The AirPods switch as soon as you tap.</sub>
</td>
<td align="center" valign="top" width="25%">
<img src="docs/media/watch-controls.png" width="170" alt="Watch app buttons for noise control, heart rate and moving audio to the phone" /><br/>
<sub><b>Heart rate and more.</b> Live BPM from AirPods Pro 3, and one tap to move audio to your phone.</sub>
</td>
<td align="center" valign="top" width="25%">
<img src="docs/media/watch-tile.png" width="170" alt="EZ Pair watch tile with battery levels and noise mode buttons" /><br/>
<sub><b>A tile, one swipe away.</b> Battery and noise modes without opening the app.</sub>
</td>
</tr>
</table>

<sub>Screenshots from a Galaxy Watch 7. The watch app works on any watch running Wear OS 3 or newer.</sub>

---

## Why EZ Pair?

On Android, AirPods work as plain Bluetooth headphones. Everything that makes them AirPods is hidden: you can't
switch noise modes, see the case battery, use ear detection or change what a long press does.

EZ Pair brings those features back:

- **It talks to the AirPods themselves.** It doesn't guess from Bluetooth adverts: it uses the same control
  channel an iPhone does, so the battery is exact and settings change instantly.
- **It feels like it belongs.** It uses the layout people already know from AirPods settings, rebuilt for
  Android phones, foldables, tablets and watches.
- **It keeps your data on your phone.** No account, no ads, no analytics and no servers.
  See [Privacy](docs/PRIVACY.md).
- **It's open source.** Anyone can read the code, check what it does and build it themselves.

## Install

| | How |
|---|---|
| **Phone** | Download `EZPair-phone.apk` from the [latest test build](https://github.com/Sree8778/AirPods/releases), open it and allow installing from your browser or file manager. |
| **Watch** | Install `EZPair-watch.apk` with `adb install` over wireless debugging. See [Wear OS app](docs/WEAR_OS.md). |
| **Google Play** | Coming soon. |

On first launch, EZ Pair asks for **Nearby devices**, **Location** (used only while the app is open, for Find My)
and **Notifications**. Then put your AirPods in your ears and they appear within a few seconds.

## Requirements

| | |
|---|---|
| **Phone** | Android 13 or newer. Full controls need **Android 16 QPR3 or newer** (Android 17 recommended). |
| **AirPods** | AirPods Pro 3, Pro 2, Pro and AirPods 4 are tested. AirPods 2, 3, 4 with ANC and AirPods Max use the same protocol, but haven't been tested yet. |
| **Watch** (optional) | Wear OS 3 or newer, paired with the same phone. |

Older Android versions have a Bluetooth bug that blocks the channel AirPods use for settings. On those
phones, EZ Pair shows the battery from Bluetooth adverts only.

## Features

<table>
<tr>
<td width="50%" valign="top">

### 🎧 Everyday controls
- **Exact battery** for each AirPod and the case, with charging state, a pop-up when they connect, and a home-screen widget
- **Noise control:** Off, Transparency, Adaptive and Noise Cancellation, from the app, the notification or a Quick Settings tile
- **Conversation Awareness** and **Personalised Volume**
- **Ear detection:** pauses when you take an AirPod out, and resumes when you put it back
- **Press and hold:** choose what each AirPod's long press does

</td>
<td width="50%" valign="top">

### 🎚️ Sound
- **10-band equalizer** with 14 presets and your own curve
- **Hearing test** that builds a personal EQ
- A separate EQ for each pair of AirPods

### ❤️ Health
- **Heart rate** from AirPods Pro 3 (experimental): live BPM with a graph, on the phone and the watch
- **Battery health:** estimated capacity and charge cycles for each AirPod

</td>
</tr>
<tr>
<td valign="top">

### 📍 Find My
- Opens Apple's Find My website (you sign in with Apple directly)
- A map of where your AirPods were when they last disconnected
- **Play Sound**, and a **Find Nearby** radar that gets warmer as you get closer
- **Left-behind alerts** that skip places you trust, such as home

</td>
<td valign="top">

### 🔀 Multiple devices
- Moves your AirPods between your phone, iPad, Mac and Windows PC
- Takes them back automatically when you play something or get a call on your phone
- Remembers **every pair** you use, each with its own settings and history

</td>
</tr>
<tr>
<td valign="top">

### ⌚ Wear OS
- A watch app with battery rings, noise control and heart rate
- A **tile** with one-tap noise modes
- **Watch-face complications** for battery

</td>
<td valign="top">

### ⚙️ Automation
- **Head gestures:** nod to answer a call, shake to decline
- **Rules:** change the noise mode, EQ or volume when your AirPods connect, go in, come out, or at a set time
- **Tasker support** through broadcast intents
- **Automatic Start:** EZ Pair wakes up by itself when your AirPods connect

</td>
</tr>
</table>

Every screen adapts to the AirPods you're wearing. AirPods without noise cancellation never show noise
controls, and AirPods Max get their own picture and colour.

## Design principles

What makes an app feel professional isn't one feature: it's that every screen follows the same rules. These are
EZ Pair's.

### 1. Familiar before clever
People who've used AirPods with an iPhone already know where things are. EZ Pair keeps that structure:
grouped settings with short footers that explain each one, the AirPods name and battery at the top, and
details one tap away. Nobody has to learn a new layout.

### 2. One look, everywhere
- **Colour:** a dark, quiet palette with a single blue accent for things you can tap. Green means charging or
  on, orange means low battery, red means a destructive action like Forget.
- **Type:** one type scale from large titles to small footers, so the hierarchy on every screen reads the same.
- **Shape:** rounded cards, consistent spacing and the same row height for every list item.
- **Icons:** one coloured icon per setting, like the system settings people already know.

### 3. Show real things
The app draws a **3D picture of your actual AirPods model**, with each AirPod's battery right beneath it. When
you put a pair away or change the noise mode, the screen updates the moment the AirPods report it. Nothing is
a fake placeholder.

### 4. Only show what works
If your AirPods don't support a feature, its control isn't shown at all, rather than being greyed out. When
something needs a permission or a newer Android version, the screen says why in plain words and offers the fix.

### 5. Fits every screen
Layouts adapt to phones, foldables, tablets, landscape and large fonts. The watch app has its own layout,
designed for small round screens.

### 6. Fast and calm
No splash screens, no ads and no pop-ups asking for ratings. Changes apply instantly, and the app uses
haptics and gentle animations only where they help you see what changed.

### 7. Honest about privacy
Every permission has a one-line reason. Location is used only while the app is open. The privacy policy and
source code are linked from the home screen.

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

- **Bluetooth LE adverts:** AirPods broadcast short "proximity pairing" messages with approximate battery and
  status. EZ Pair uses them to show the AirPods before the control channel is open.
- **Control channel:** settings use Apple's AAP protocol over a classic Bluetooth L2CAP channel (PSM `0x1001`).
  Android's public socket API doesn't allow classic L2CAP (tested on Android 17), so EZ Pair opens it through
  `BluetoothSocket`'s own constructor. Android 16 QPR3 fixed the Bluetooth bug that used to block this channel.
- **Equalizer:** Android's `DynamicsProcessing` audio effect, applied to the audio sessions music apps open.
- **Background start:** Companion Device Manager tells EZ Pair when the AirPods connect, so it can start
  without running all the time.

What EZ Pair knows about the protocol comes from public community research, mainly
[tyalie/AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Definition) and the
[LibrePods](https://github.com/kavishdevar/librepods) docs. The code here is an independent implementation.
See [Protocol notes](docs/PROTOCOL.md) and [Architecture](docs/ARCHITECTURE.md) for details.

## Privacy at a glance

| | |
|---|---|
| Account or sign-in | None |
| Ads, analytics, crash reporting | None |
| Servers | None. Data stays on your phone and your watch. |
| Internet | Only for map tiles and turning map points into addresses in Find My, and for opening Apple's Find My website when you ask |
| Location | Only while the app is open |

Read the full [privacy policy](docs/PRIVACY.md).

## Documentation

| Guide | What's inside |
|---|---|
| [User guide](docs/USER_GUIDE.md) | Setting up and using every feature |
| [Device switching](docs/DEVICE_SWITCHING.md) | Using one pair of AirPods with your phone, iPad, Mac and PC |
| [Automations and Tasker](docs/AUTOMATIONS.md) | Rules, and the intents other apps can send |
| [Wear OS app](docs/WEAR_OS.md) | Installing and using the watch app, tile and complication |
| [Troubleshooting](docs/TROUBLESHOOTING.md) | Common problems and how to fix them |
| [Privacy](docs/PRIVACY.md) | What each permission is for, and what data stays on your phone |
| [Architecture](docs/ARCHITECTURE.md) | How the code is organised |
| [Protocol notes](docs/PROTOCOL.md) | The AirPods protocol messages EZ Pair uses |
| [Building](docs/BUILDING.md) | Building from source and installing with adb |
| [Publishing on Google Play](docs/PLAY_STORE.md) | Release builds, Play Console forms and the reviewer note |

## FAQ

<details>
<summary><b>Do I need root?</b></summary>

No. On Android 16 QPR3 and newer, everything works without root.
</details>

<details>
<summary><b>Will it work with my AirPods?</b></summary>

AirPods Pro 3, Pro 2, Pro and AirPods 4 have been tested. Other AirPods use the same protocol and should work,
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
git clone https://github.com/Sree8778/AirPods.git
cd AirPods
./gradlew assembleDebug        # phone and watch debug APKs
./gradlew testDebugUnitTest    # unit tests
```

You need **JDK 17** and **Android SDK 36**. The project uses Gradle 9.1, AGP 9.0, Kotlin 2.3 and Jetpack Compose.
See [Building](docs/BUILDING.md) for installing on a phone and watch, and for signed release builds.

**Taking screenshots for docs or bug reports?** Debug builds have a demo mode that shows your AirPods and
devices by their product name instead of your name, and hides serial numbers:

```bash
adb shell setprop debug.ezpair.demo 1   # then restart the app; set it to 0 to turn it off
```

### Project layout

```
app/    Phone app: Bluetooth, protocol, services, Compose UI, widget, tiles
wear/   Wear OS app: watch UI, tile, complications
docs/   Guides, protocol notes, privacy policy, Play Store kit
```

## Contributing

Bug reports and pull requests are welcome. When you report a bug, please include your phone model, Android
version and AirPods model, and a log from **Diagnostics** (at the bottom of the home screen) if you can. Use demo mode for screenshots
so your name and serial numbers stay private.

## License

EZ Pair is free software, licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

You may use, study, change and share it. If you distribute a modified version, or an app built on this code,
you must make its source code available under the same license.

```
Copyright (C) 2026 Sree8778

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
GNU General Public License for more details.
```

**Additional permission (GPL v3 section 7):** as the copyright holder, I give you permission to combine this
program with Google Play services libraries (such as `play-services-wearable`, used for the watch connection) and
to distribute the result, even though those libraries are not licensed under the GPL. The rest of this
program is still covered by the GPL.

Third-party components and their licenses are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Disclaimer

EZ Pair is an independent project. It is not affiliated with, endorsed by or sponsored by Apple Inc.
AirPods, AirPods Pro, AirPods Max, iPhone, iPad, Mac, iCloud and Find My are trademarks of Apple Inc., registered
in the U.S. and other countries. EZ Pair uses no Apple code, artwork or firmware: its AirPods pictures are drawn
by the app itself. Use it at your own risk.
