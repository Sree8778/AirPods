# Building

## Requirements

- **JDK 17**
- **Android SDK 36** (install it with Android Studio or the command-line tools)
- The Gradle wrapper (9.1) is included in the repo, so you don't need Gradle installed separately

Versions used: AGP 9.0 with built-in Kotlin 2.3, the Compose compiler plugin 2.3, and Compose BOM 2025.06.

## Build

```
./gradlew assembleDebug
```

On Windows, use `gradlew.bat`. The build produces:

| APK | For |
|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | The phone |
| `wear/build/outputs/apk/debug/wear-debug.apk` | The watch |

Run the unit tests:

```
./gradlew :app:testDebugUnitTest
```

## Installing on a phone

1. On the phone, turn on **Developer options**: **Settings → About phone**, then tap **Build number** 7 times.
2. In **Developer options**, turn on **USB debugging** and connect the phone with a cable. Accept the prompt on the phone.
3. Install the app:
   ```
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

Over Wi-Fi instead of a cable, use **Developer options → Wireless debugging → Pair device with pairing code**:

```
adb pair <ip>:<pairing-port>
adb connect <ip>:<port>
```

## Installing on a watch

See [Wear OS app → Installing](WEAR_OS.md#installing). Install the phone and watch APKs from the **same build**.
The Wear OS Data Layer only connects apps signed with the same key.

## Useful commands

```
# Follow PodBridge's log
adb logcat -s PodBridge

# Send a test intent (needs "Allow Other Apps" turned on)
adb shell am broadcast -a dev.podbridge.action.SET_MODE --es mode anc -p dev.podbridge
```
