# Publishing on Google Play

What has to be in place to publish EZ Pair on Google Play, and what to enter in Play Console. Building the
signed bundles is covered in [Building → Release builds](BUILDING.md#release-builds-google-play).

## Status

| Item | Status |
|---|---|
| Unique version codes for phone and watch | Done (phone 1, watch 1,000,001) |
| No background location | Done: the permission is removed; location is only used while the app is open |
| Watch targets API 35 (Wear OS requirement since 31 Aug 2026) | Done. The phone targets API 36 |
| Release signing | Done in the build; you create the upload key (see Building) |
| Code and resource shrinking | Done; phone APK about 3 MB, watch about 3 MB. Phone release build tested with AirPods Pro 3: controls unlock, noise modes change, links open |
| Privacy policy link inside the app | Done: Home → Privacy Policy |
| Source code and licences link inside the app | Done: Home → Source Code and Licences |
| "Allow Other Apps" warns that other apps can read battery and noise mode | Done |
| Privacy policy on a public page | Done: `docs/PRIVACY.md` on GitHub (URL below) |
| Play Console forms | To do: see below |
| Closed test, 12+ testers for 14 days | To do (needed for personal developer accounts created after 13 Nov 2023) |

## Store listing

- **App name:** "EZ Pair". Don't put "AirPods" or "Apple" in the title or the icon.
- **Short description:** can say "for AirPods", for example "Battery, noise control and more for AirPods on Android."
- **First line of the full description:** "EZ Pair is an independent app. It is not affiliated with, endorsed
  by or sponsored by Apple Inc. AirPods is a trademark of Apple Inc."
- **App icon:** upload [play/icon-512.png](play/icon-512.png) (512 × 512, the white "ez" mark on black). It's
  original artwork, and Play rounds the corners itself.
- **Screenshots:** use EZ Pair's own screens. No Apple product photos, Apple marketing images or Apple icons.
- **Wear OS:** add the Wear OS form factor to the same app, upload `wear-release.aab` there, and add round
  watch screenshots.
- **Source:** link the GitHub repo in the description. The app is GPL-3.0, so the source of every version you
  ship must stay public.

## App content forms

### Privacy policy
`https://github.com/Sree8778/EZ-Pair/blob/main/docs/PRIVACY.md`

### Data safety
EZ Pair has no account, no analytics, no ads and no servers of its own. Three things still leave the phone:

| Data type | Collected? | Why it counts | Answers |
|---|---|---|---|
| Location → Approximate location | Yes | The Find My map loads OpenStreetMap tiles for the area around the last seen spot | Not shared · App functionality · Optional · Encrypted in transit |
| Location → Precise location | Yes | Street addresses come from Android's geocoder, which sends the coordinates to Google | Not shared · App functionality · Optional · Encrypted in transit |
| Health and fitness → Health info (heart rate) | Yes, to be safe | Readings go from the phone to your own watch over the Wear OS Data Layer, which can route through Google's servers when the devices aren't near each other | Not shared · App functionality · Optional · Encrypted in transit |

Everything else (battery levels, settings, last seen history, EQ, hearing test results) stays on the phone.
For "Can users request data deletion": there's nothing on a server to delete; users delete local data by
forgetting a pair in My AirPods or uninstalling.

### Health apps declaration
Required for every app. Tick **Activity and fitness → tracking body vitals (heart rate)**. EZ Pair is not
a medical app and doesn't diagnose anything; the heart-rate screen says so.

### Foreground service
Type `connectedDevice`. Suggested text:

> EZ Pair keeps a Bluetooth connection to the user's AirPods open while they're connected, to show battery
> levels, apply noise-control changes, pause media when an earbud is removed and answer calls with head
> gestures. The service starts when the AirPods connect and stops when they disconnect. A notification is
> shown the whole time.

Record a short video showing: AirPods connect → notification appears → noise mode changes from the
notification → AirPods disconnect → notification goes away.

### Permissions (reasons, if asked)

| Permission | Reason |
|---|---|
| Nearby devices | Connect to the AirPods and read their Bluetooth broadcasts |
| Location (while in use) | Bluetooth scanning for the AirPods, and the Find My last seen map |
| Display over other apps | The battery pop-up when the case opens. Optional |
| Phone (read state, answer calls) | Answer or decline calls with a nod or shake of the head. Optional |
| Notifications | Connection status, low battery and left-behind alerts |

## Note for the reviewer

Paste this into the review notes when submitting:

> EZ Pair is a companion app for Apple AirPods. Android has no public API for the classic Bluetooth L2CAP
> channel AirPods use for settings (PSM 0x1001): the public BluetoothSocketSettings API added in Android 16
> rejects classic L2CAP ("invalid socketType - 3", tested on Android 17). So EZ Pair opens the channel with
> Android's own BluetoothSocket class through the open-source HiddenApiBypass library. It only talks to AirPods the user has paired; it
> doesn't change system behaviour or other apps. If the channel can't be opened, the app still shows battery
> levels from Bluetooth broadcasts. Source code: https://github.com/Sree8778/EZ-Pair

The hidden-API use is the main rejection risk. If Play rejects the app for it, keep publishing through GitHub
releases (and F-Droid, if added) while appealing.

## Release checklist

1. Bump `versionCode` and `versionName` in both modules (watch = 1,000,000 + phone).
2. `./gradlew testDebugUnitTest bundleRelease` with `keystore.properties` in place.
3. Install a release build on a phone and a watch and test with real AirPods: battery, noise modes, ear
   detection, Bluetooth off and on, and the watch tile.
4. Upload both bundles to the closed testing track; after 14 days with 12+ testers, apply for production.
