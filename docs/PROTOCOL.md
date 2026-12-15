# Protocol notes

These notes describe the parts of the AirPods protocol PodBridge uses. They're based on public community
reverse-engineering, mainly [tyalie/AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Definition)
and the [LibrePods](https://github.com/kavishdevar/librepods) docs, and were checked against an AirPods Pro 3.
The values aren't official and may differ between models and firmware versions.

The code lives in [`protocol/Aap.kt`](../app/src/main/java/dev/podbridge/protocol/Aap.kt),
[`SmartRouting.kt`](../app/src/main/java/dev/podbridge/protocol/SmartRouting.kt) and
[`ProximityParser.kt`](../app/src/main/java/dev/podbridge/protocol/ProximityParser.kt). All three are plain Kotlin with unit tests.

## 1. Bluetooth LE adverts

AirPods broadcast **"proximity pairing"** adverts: manufacturer data for Apple's company ID **`0x004C`**,
message type **`0x07`**. They carry the model, approximate battery levels (in steps of 10%), charging state,
which AirPods are in ears or in the case, and whether the lid is open. Any phone can read them without
connecting, so PodBridge uses them when the control channel isn't open.

## 2. The control channel (AAP)

The settings use Apple's **AAP** protocol over a classic Bluetooth **L2CAP** channel on **PSM `0x1001`**.
Android has no public API for a classic L2CAP socket to a fixed PSM, so PodBridge uses `BluetoothSocket`'s
hidden constructor through [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass). The
constructor's signature changed in Android 17, so the code tries both forms. Android 16 QPR3 fixed the
Bluetooth stack bug that used to block this PSM.

### Opening the connection

After the socket connects, PodBridge sends three packets:

| Packet | Bytes |
|---|---|
| Handshake | `00 00 04 00 01 00 02 00 00 00 00 00 00 00 00 00` |
| Enable features (Conversation Awareness, Adaptive and others) | `04 00 04 00 4D 00 D7 00 00 00 00 00 00 00` |
| Subscribe to notifications | `04 00 04 00 0F 00 FF FF FF FF` |

### Packet shape

```
04 00 04 00 | opcode (16-bit, little-endian) | payload
```

### Opcodes

| Opcode | Direction | Meaning |
|---|---|---|
| `0x04` | AirPods → phone | Battery: count, then 5 bytes per component (component, `01`, level, status, `01`) |
| `0x06` | AirPods → phone | Ear detection: primary and secondary state (in ear, out of ear, in case) |
| `0x09` | both | Control settings (see below) |
| `0x0E` | AirPods → phone | Audio source: which device is playing through the AirPods |
| `0x10` / `0x11` | both | Device switching request and response |
| `0x17` | both | Head tracking: start and stop commands, and orientation samples |
| `0x19` | AirPods → phone | Stem press |
| `0x1A` | phone → AirPods | Rename |
| `0x1D` | AirPods → phone | Device info: name, model number, firmware, serial numbers |
| `0x2E` | AirPods → phone | Devices currently connected to the AirPods |
| `0x4B` | AirPods → phone | Conversation Awareness speaking level |

### Control settings (opcode `0x09`)

```
04 00 04 00 09 00 | identifier | value1 value2 value3 value4
```

| Identifier | Setting | Values |
|---|---|---|
| `0x06` | This device owns the connection | `01` own, `00` release |
| `0x0D` | Noise mode | `01` Off, `02` Noise Cancellation, `03` Transparency, `04` Adaptive |
| `0x16` | Press and hold action | value1 right, value2 left: `01` noise control, `05` voice assistant |
| `0x17` | Press speed | `00` default, `01` slower, `02` slowest |
| `0x18` | Press-and-hold duration | `00` default, `01` shorter, `02` shortest |
| `0x1A` | Modes the press-and-hold cycles through | Bitmask: Off `01`, Noise Cancellation `02`, Transparency `04`, Adaptive `08` |
| `0x1B` | Noise cancellation with one AirPod | `01` on, `02` off |
| `0x1F` | Tone volume | 0–100 |
| `0x23` | Volume swipe interval | `00` default, `01` longer, `02` longest |
| `0x25` | Volume swipe | `01` on, `02` off |
| `0x26` | Personalised Volume | `01` on, `02` off |
| `0x28` | Conversation Awareness | `01` on, `02` off |
| `0x2E` | Adaptive Audio strength | 0–100 |

The AirPods also send these packets themselves whenever a setting changes, including changes made on
another device.

## Device switching

AirPods report which host is playing (`0x0E`) and which hosts are connected (`0x2E`). To take the AirPods
from another device, PodBridge sends a switching request (`0x10`) that names the target device, and it claims
the connection with control `0x06 = 01`. When the phone has been idle for a while, it sends `0x06 = 00` so Apple
devices can take the AirPods over. See [Device switching](DEVICE_SWITCHING.md).

## Head tracking

PodBridge sends a start command on opcode `0x17`. Some firmware only responds to a second form of it, so
PodBridge sends that one too if no samples arrive. While tracking runs, the AirPods send orientation samples.
PodBridge combines two orientation values into pitch and yaw. The gesture detector then looks for a repeated
swing on one axis (a nod or a shake) that's large enough and mostly on that axis. See
[`HeadGestureDetector.kt`](../app/src/main/java/dev/podbridge/protocol/HeadGestureDetector.kt).
