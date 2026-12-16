# PodBridge

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

**AirPods features on Android.** PodBridge is an independent, open-source Android app that talks to
AirPods directly. It brings back the controls Android normally hides: noise modes, Conversation
Awareness, ear detection, exact battery levels, device switching and more. It needs no root on supported
phones, and it has a design inspired by Apple's.

> Tested with **AirPods Pro 3** on a **Pixel 9 (Android 17)** and a **Samsung Galaxy S24 Ultra**, plus a **Galaxy Watch 7**.
> Not affiliated with or endorsed by Apple. See the [disclaimer](#disclaimer).

---

## Requirements

| | |
|---|---|
| Phone | Android **16 QPR3 or newer** (Android 17 recommended). Tested on Pixel 9 and Samsung Galaxy S24 Ultra. |
| AirPods | AirPods Pro 3 is tested. Other AirPods Pro, AirPods 4 and AirPods Max models use the same protocol, but they haven't been tested. |
| Watch (optional) | Wear OS 3 or newer (API 30+), paired with the same phone |

Older Android versions have a Bluetooth stack bug that blocks the channel AirPods use for settings.
On those phones only the battery level from Bluetooth adverts works.

## Features

**Everyday controls**
- **Battery**: exact left, right and case levels with charging state, a pop-up when the AirPods connect, and a home-screen widget
- **Noise control**: Off, Transparency, Adaptive and Noise Cancellation, plus an Adaptive Audio strength slider. Change it in the app, the notification or a Quick Settings tile
- **Conversation Awareness** and **Personalised Volume**
- **Automatic ear detection**: pauses when you take an AirPod out, then resumes and fades the volume back up when you put it back in
- **Press and hold**: choose Noise Control or Voice Assistant for each AirPod, and which modes the long press cycles through
- **Accessibility**: press speed, press-and-hold duration, noise cancellation with one AirPod, tone volume and volume swipe

**Sound**
- **Equalizer** with 10 bands, 14 presets, a custom curve and a **hearing test** that builds a personal EQ. The EQ is saved separately for each pair of AirPods

**Find My**
- Opens Apple's iCloud Find My website (you sign in with Apple directly; PodBridge never sees your Apple ID)
- Shows on a map where the AirPods were when they last disconnected
- **Play Sound**, and a **Find Nearby** "warmer / colder" radar based on Bluetooth signal strength
- **Left-behind alerts**, which skip places you trust such as home

**Multiple devices**
- Moves the AirPods between the phone and your iPad, Mac or Windows PC
- **Connect to This Phone** button in the notification, plus an **AirPods here** Quick Settings tile
- Can take the AirPods back automatically when you start playing something or get a call on the phone

**More**
- **Head gestures**: nod to answer a call, shake your head to decline
- **Automations**: change the noise mode, EQ, volume or Conversation Awareness when the AirPods connect, when you put them in or take them out, or at a set time
- **Tasker and other apps**: optional broadcast intents to control the AirPods and receive their status
- **Heart rate** (AirPods Pro 3, experimental): live BPM with a graph and low/average/high, on the phone and the watch
- **Battery health**: estimates each AirPod's battery capacity and counts charge cycles over time
- **Multiple pairs**: each pair of AirPods keeps its own settings, EQ and history
- **Every model**: screens adapt to the connected AirPods, so AirPods 2, 3 and 4 without noise cancellation, AirPods 4 with ANC, AirPods Pro and AirPods Max only show controls they support
- **Wear OS app** with a tile and a watch-face complication: battery, noise mode and heart rate on your wrist
- **Automatic Start** through Android's Companion Device Manager, so PodBridge connects in the background as soon as the AirPods do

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
| [Protocol notes](docs/PROTOCOL.md) | The AirPods protocol messages PodBridge uses |
| [Building](docs/BUILDING.md) | Building from source and installing with adb |
| [Publishing on Google Play](docs/PLAY_STORE.md) | Release builds, Play Console forms and the reviewer note |

## How it works, in short

- **Bluetooth LE adverts:** AirPods broadcast "proximity pairing" adverts with approximate battery and status. Any phone can read these.
- **Control channel:** settings use Apple's AAP protocol over a classic Bluetooth L2CAP channel (PSM `0x1001`). PodBridge opens it through `BluetoothSocket`'s hidden constructor. Android 16 QPR3 fixed the stack bug that used to block this channel.
- **Equalizer:** the EQ uses Android's `DynamicsProcessing` audio effect on the sessions that music apps open.
- **Background start:** Companion Device Manager presence events start PodBridge in the background.

What PodBridge knows about the protocol comes from public community reverse-engineering, mainly
[tyalie/AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Definition) and the
[LibrePods](https://github.com/kavishdevar/librepods) docs. The code here is an independent implementation.

## Building

```
./gradlew assembleDebug
```

You need JDK 17 and Android SDK 36. The project uses Gradle 9.1, AGP 9.0, Kotlin 2.3 and Jetpack Compose.
See [Building](docs/BUILDING.md) for how to install on a phone and watch.

## License

PodBridge is free software, licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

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

PodBridge is an independent project. It is not affiliated with, endorsed by or sponsored by Apple Inc.
AirPods, AirPods Pro, iPhone, iPad, Mac, iCloud and Find My are trademarks of Apple Inc., registered in the
U.S. and other countries. PodBridge uses no Apple code, artwork or firmware: its AirPods visuals are drawn by
the app itself. Use it at your own risk.
