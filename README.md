# PodBridge

An Android companion app that brings AirPods features to Android, without root on supported phones
(Android 16 QPR3+ / Android 17 Pixels). Tested with AirPods Pro 3 on a Pixel 9.

## Features
- **Battery**: exact left / right / case levels with charging state, a pop-up when the AirPods connect, and a home-screen widget
- **Noise control**: Off, Transparency, Adaptive, Noise Cancellation, plus an Adaptive Audio strength slider. Available in the app, the notification and a Quick Settings tile
- **Conversation Awareness** (the app lowers media volume while you talk) and **Personalised Volume**
- **Automatic ear detection**: pause when an AirPod comes out, resume when it goes back in
- **Press and hold**: choose Noise Control or Voice Assistant per AirPod and which modes the long press cycles through
- **Accessibility**: press speed, press-and-hold duration, noise cancellation with one AirPod, tone volume, volume swipe
- **Find My**:
  - opens Apple's iCloud Find My website (you sign in with Apple directly)
  - remembers where the AirPods last disconnected
  - nearby "warmer / colder" radar from Bluetooth signal strength
- **Head gestures** (experimental): nod to answer and shake to decline calls
- **Automatic Start** through Android's Companion Device Manager
- **Connection health check**: warns when the AirPods are linked but Android never connected audio, or when the saved pairing has no audio services, with a one-tap shortcut to Bluetooth settings and re-pair steps

## How it works
- Bluetooth LE "proximity pairing" adverts give coarse battery and status on any phone.
- Apple's AAP control protocol runs over classic L2CAP (PSM `0x1001`). The app opens it through `BluetoothSocket`'s hidden constructor. Android 16 QPR3+ fixed the stack bug that used to block this channel.
- Protocol knowledge comes from public community reverse-engineering (tyalie/AAP-Protocol-Definition, the LibrePods docs). The code here is an independent implementation.

## Build
```
./gradlew assembleDebug
```
Requires JDK 17 and Android SDK 36. Gradle 9.1, AGP 9.0, Kotlin 2.3, Jetpack Compose.

## Disclaimer
Not affiliated with or endorsed by Apple. AirPods is a trademark of Apple Inc.
