# Third-party notices

EZ Pair itself is licensed under the [GNU GPL v3.0](LICENSE). It uses the following third-party components,
each under its own license.

## Libraries

| Component | License |
|---|---|
| AndroidX: Activity, Browser, Compose (UI, Material 3, Material Icons), Core, Glance, Lifecycle, SavedState, Wear Compose, Wear Tiles, ProtoLayout, Watch Face Complications | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| Kotlin standard library and kotlinx.coroutines (including `kotlinx-coroutines-play-services`) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [Material Design icons](https://github.com/google/material-design-icons) (Google), copied as vector drawables into the watch app | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| Guava | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [osmdroid](https://github.com/osmdroid/osmdroid) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) (LSPosed) | [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| Google Play services Wearable (`play-services-wearable`) | Proprietary. [Android Software Development Kit License](https://developer.android.com/studio/terms) |

The Apache License 2.0 is compatible with the GPL v3.0. Google Play services is not open source. It's used
only for the link between the phone and the watch, under the additional permission in the
[License section of the README](README.md#license).

## Map data

Map tiles come from [OpenStreetMap](https://www.openstreetmap.org/copyright). Map data © OpenStreetMap
contributors, available under the [Open Database License](https://opendatacommons.org/licenses/odbl/).
EZ Pair shows this credit on the map.

## Protocol information

What EZ Pair knows about the AirPods protocol comes from public community reverse-engineering, mainly
[tyalie/AAP-Protocol-Definition](https://github.com/tyalie/AAP-Protocol-Definition) and the
[LibrePods](https://github.com/kavishdevar/librepods) documentation. The AirPods model IDs are cross-checked
against the community projects OpenPods, CAPod and LibrePods. EZ Pair copies no code from these projects.
It uses only facts about the protocol, such as message layouts and ID numbers, and implements them independently.

**Heart rate (AirPods Pro 3).** How to start the heart-rate sensor and read its frames comes from LibrePods'
experimental heart-rate work by thibaup ([librepods pull request 702](https://github.com/librepods-org/librepods/pull/702),
GPL-3.0), which builds on the protocol findings of
[tomppi/airpods_rtbuddy_v37_probe](https://github.com/tomppi/airpods_rtbuddy_v37_probe). EZ Pair's
implementation (`protocol/HeartRate.kt`, `data/HeartRateMonitor.kt`) is its own code, written from those
findings: the start sequence, the heart-rate control id, the frame layout and the validity checks. LibrePods is
licensed under GPL-3.0, the same license as EZ Pair. The probe repository has no license, so only facts
about the protocol were used from it.

## Trademarks

AirPods, AirPods Pro, AirPods Max, iPhone, iPad, Mac, iCloud and Find My are trademarks of Apple Inc. Wear OS,
Pixel and Google Play are trademarks of Google LLC. Galaxy is a trademark of Samsung Electronics Co., Ltd.
They're used only to say which products EZ Pair works with. EZ Pair isn't affiliated with or endorsed by
any of these companies.

## App icon

The EZ Pair "ez" logo is original artwork made for this project and is covered by the project's GPL-3.0
licence. It uses no Apple artwork or product shapes.
