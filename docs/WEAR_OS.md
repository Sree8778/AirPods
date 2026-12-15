# Wear OS app

The PodBridge watch app shows your AirPods' battery and noise mode and lets you change the mode from your wrist.
It gets everything from PodBridge on your phone, so the watch never connects to the AirPods itself.

Tested on a **Samsung Galaxy Watch 7**. It works on any watch with Wear OS 3 or newer that's paired with
the same phone.

## What's included

- **App**: the AirPods' name and battery, buttons for each noise mode, and **Use on Phone** to bring the AirPods
  back to your phone.
- **Tile**: battery and noise-mode buttons on a tile you can swipe to.
- **Complication**: the AirPods battery on your watch face, as a short text or a ring that fills up.

## Adding the tile and complication

- **Tile:** touch and hold the watch face, or swipe left to the end of your tiles. Tap **+ Add tile** and choose **PodBridge**.
- **Complication:** touch and hold the watch face, then **Customize**. Pick a complication slot and choose **PodBridge**.

## Installing

Until there's a Play Store release, install the watch app with adb over Wi-Fi:

1. On the watch, turn on **Developer options**: **Settings → About watch → Software information**, then tap
   **Software version** 7 times.
2. **Settings → Developer options**: turn on **ADB debugging** and **Wireless debugging**. The watch must be
   on the same Wi-Fi network as your computer. On Galaxy watches, turn off Bluetooth for a moment so
   the watch uses Wi-Fi.
3. In **Wireless debugging**, tap **Pair new device**. On your computer, run this with the address and code the watch shows:
   ```
   adb pair <ip>:<pairing-port>
   ```
4. Then connect using the address and port shown under **IP address and port**:
   ```
   adb connect <ip>:<port>
   adb -s <ip>:<port> install -r wear/build/outputs/apk/debug/wear-debug.apk
   ```

The watch app and the phone app have to be **signed with the same key**, or they can't see each other. Install
both from the same build.

## How it works

The phone app publishes the AirPods' state to the Wear OS **Data Layer** at `/podbridge/state`. The watch
listens for it and updates the app, the tile and the complication. Buttons on the watch send a message to
`/podbridge/cmd`, and the phone carries it out.
