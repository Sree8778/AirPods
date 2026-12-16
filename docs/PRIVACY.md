# Privacy

PodBridge has **no account, no analytics, no ads and no servers**. Everything it learns about your AirPods stays
on your phone, and on your watch if you install the watch app.

## What stays on your phone

| Data | Why | Where |
|---|---|---|
| AirPods settings, EQ, automations | So your choices are kept | App storage, saved separately for each pair |
| Battery history | Battery health estimates | App storage, saved separately for each pair |
| Last seen location | The Find My map and left-behind alerts | App storage, saved separately for each pair |
| Trusted places | Places where left-behind alerts are skipped | App storage |

**My AirPods → Forget a Pair** deletes a pair's settings and history. **Battery Health → Reset History** clears
the battery history. Uninstalling PodBridge deletes everything.

## Network use

PodBridge only goes online for three things:
- **Map tiles** for the Find My map, downloaded from **OpenStreetMap**. Only the map area is requested. Your
  saved locations aren't sent.
- **Street addresses** for last seen locations. PodBridge uses Android's built-in geocoder, which may send
  the coordinates to your phone's geocoding provider (usually Google) to look up the address.
- **Apple's iCloud website**, opened in your browser when you tap **Find My on iCloud** or **Activate Lost Mode**.
  You sign in with Apple directly, and PodBridge never sees your Apple ID or password.

## Permissions

| Permission | Used for |
|---|---|
| Nearby devices (Bluetooth connect and scan) | Talking to the AirPods and reading their Bluetooth adverts |
| Notifications | The status notification, alerts and the left-behind alert |
| Location (precise, only while the app is in use) | The last seen location and left-behind alerts. Optional. PodBridge never asks for background location. |
| Display over other apps | The battery pop-up. Optional. |
| Phone (read state, answer calls) | Noticing incoming calls, and answering or declining them with head gestures |
| Run in the background (foreground service, companion device) | Keeping the connection alive and starting when the AirPods connect |
| Start at boot | Reconnecting after a restart |
| Change audio settings | Ear detection volume fade, the EQ and volume automations |
| Vibration | Feedback for alerts and gestures |
| Internet, network state | The map tiles, address lookup and the iCloud website |

## Other apps

The Tasker and automation-app intents are **off by default**. When you turn on **Allow Other Apps**, any app
on your phone can change your AirPods' settings and see their battery and mode. See
[Automations and Tasker](AUTOMATIONS.md).
