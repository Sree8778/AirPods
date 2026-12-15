# Architecture

PodBridge is a single-activity Jetpack Compose app with one long-running foreground service. There's also a
separate Wear OS module. Everything is in Kotlin, and the package is `dev.podbridge`.

```
                 ┌──────────────────────────── phone ────────────────────────────┐
 AirPods ◄─L2CAP─┤ bt/AapConnection ──► service/PodService ──► data/PodRepository │
   (AAP)         │                         │    ▲                  │ StateFlow    │
 AirPods ──BLE──►│ bt/ProximityScanner ────┘    │                  ▼              │
   adverts       │                    automation/, eq/,    ui/ (Compose screens), │
                 │                    battery/, wear/      notification, tiles,   │
                 │                                         widget, wear/WearSync ─┼──► watch
                 └───────────────────────────────────────────────────────────────┘
```

## Modules

| Module | What it is |
|---|---|
| `:app` | The phone app (minSdk 33, targetSdk 36) |
| `:wear` | The Wear OS app (minSdk 30). It uses the same `applicationId` so the Data Layer can link the two |

## Packages in `:app`

| Package | Responsibility |
|---|---|
| `protocol/` | Pure Kotlin: AAP packet building and parsing (`Aap`), device switching messages (`SmartRouting`), BLE advert parsing (`ProximityParser`), model lookup, and the head gesture detector. No Android dependencies, so it's all unit-tested |
| `bt/` | Bluetooth I/O: the L2CAP control connection with reconnects (`AapConnection`), the BLE advert scanner, AirPods detection among bonded devices, and connecting A2DP audio (`AudioLink`, `AudioConnector`) |
| `service/` | `PodService`, the foreground service that owns the connection and reacts to events (ear detection, battery, gestures, switching). Also Quick Settings tiles, Companion Device Manager presence (`PodCompanionService`), boot and update receivers, media pause, resume and fade (`MediaAssist`), Find My sound and last seen recording, and call gestures |
| `data/` | `PodRepository`, the single source of truth exposed as a `StateFlow`. Also settings stores and per-pair `Profiles` |
| `eq/` | EQ presets and curves (`EqModel`), saved settings, `EqEngine` (attaches `DynamicsProcessing` to audio sessions that apps announce), and the hearing-test tone player |
| `automation/` | Rules and their store (`Automation`), the runner (event and time triggers through `AlarmManager`), and the opt-in broadcast intents for Tasker (`ExternalControl`) |
| `battery/` | Battery history samples and the health analysis |
| `wear/` | `WearSync`: publishes state to the Wear OS Data Layer and carries out commands from the watch |
| `overlay/` | The battery pop-up window |
| `widget/` | The home-screen battery widget (Glance) |
| `ui/` | `MainActivity` with a simple route enum, screens, shared components and the theme. `Pods3D` draws the AirPods with an AGSL ray-marching shader, rendered once into a cached bitmap |

## Key flows

**Connecting**
1. A Companion Device Manager presence event, a boot or update receiver, or opening the app starts `PodService`.
2. `AapConnection` opens L2CAP PSM `0x1001` and sends the handshake, the feature flags and the notification subscription.
3. Incoming packets are parsed into `AapEvent`s. `PodService` updates `PodRepository`, and the UI, notification, tiles,
   widget and watch all follow that state.

**Ear detection**
1. An ear detection packet arrives.
2. `MediaAssist` pauses playback and remembers that it did.
3. When an AirPod goes back in, playback resumes and the volume fades up from a lower level.

**Audio routing**
- If the control channel is connected but A2DP isn't, `AudioLink` asks Android to connect the audio. Otherwise
  sound would play from the phone's speaker.

**Per-pair data**
- `Profiles.current` is the address of the active pair.
- The EQ, battery history, last seen location and automation filters each use their own
  SharedPreferences file for each pair.

## Tests

Unit tests live in `app/src/test`. They cover packet parsing, device switching messages, the head gesture
detector, EQ curves, automation scheduling and the battery analysis. Run them with:

```
./gradlew :app:testDebugUnitTest
```
