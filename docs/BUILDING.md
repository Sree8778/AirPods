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

## Release builds (Google Play)

Release builds are shrunk with R8 (code and resources) and signed with your upload key.

1. Create the upload key once and keep it, and its passwords, somewhere safe outside the repo:
   ```
   keytool -genkeypair -v -keystore podbridge-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` in the project root and fill it in. Git ignores
   `keystore.properties`, `*.jks` and `*.aab`, so they can't be committed by accident.
3. Build the bundles for Play:
   ```
   ./gradlew bundleRelease
   ```
   | Bundle | For |
   |---|---|
   | `app/build/outputs/bundle/release/app-release.aab` | The phone |
   | `wear/build/outputs/bundle/release/wear-release.aab` | The watch (Wear OS form factor of the same app) |

Without `keystore.properties`, release builds are signed with the debug key. Those install fine for testing
(`./gradlew assembleRelease`) but Play rejects them.

**Version codes.** The phone and the watch share one Play listing, so every upload needs a unique version
code. The phone uses 1, 2, 3…; the watch uses 1,000,000 plus the phone's number (1,000,001, 1,000,002…).
Bump both in `app/build.gradle.kts` and `wear/build.gradle.kts` for every release.

**Shrinking.** `app/proguard-rules.pro` keeps the HiddenApiBypass library, which the AirPods control
channel needs. After changing dependencies or reflection code, test a release build on a real phone with
AirPods: a missing keep rule shows up as controls that never unlock.

See [Publishing on Google Play](PLAY_STORE.md) for the Play Console side.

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
