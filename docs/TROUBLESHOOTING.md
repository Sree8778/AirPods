# Troubleshooting

## The app shows battery levels but none of the controls work

The AirPods' settings use a Bluetooth channel that older Android versions block.
- Check that the phone runs **Android 16 QPR3 or newer**.
- Open **Diagnostics** at the bottom of the home screen. **Control channel** should say *Connected*, and
  **Last error** shows why it isn't.
- Turn Bluetooth off and on, then put the AirPods back in your ears.

## Sound plays from the phone's speaker even though the AirPods are connected

The AirPods' controls connected to the phone, but their audio didn't. PodBridge normally reconnects the
audio by itself within a few seconds. If it doesn't:
- Tap **Connect to This Phone** in the notification.
- Or open Android's **Bluetooth settings**, tap the AirPods and make sure **Media audio** is on.

## Ear detection stopped working after an update or restart

PodBridge needs to be running in the background:
- Turn on **Automatic Start** on the home screen.
- In Android's **Settings → Apps → PodBridge → Battery**, choose **Unrestricted**.
- Open PodBridge once. It starts its background service again.

## The battery pop-up doesn't appear

- PodBridge needs the **Display over other apps** permission.
- The pop-up only shows once each time the AirPods connect, and not again within 2 minutes.

## The EQ makes no difference

- The EQ only applies to apps that tell Android when they start playing audio. Most music and video apps do,
  but some don't.
- Start playback **after** choosing the EQ, or pause and play again.

## Head gestures don't respond

- Open **Head Gestures → Try Head Gestures**. If it says *Your AirPods aren't sending head-tracking data yet*,
  wait a few seconds. PodBridge then tries a second way of starting head tracking.
- Make a clear **down-up-down** nod or **left-right-left** shake. A single small nod is ignored on purpose.

## The AirPods won't switch back from the iPad or Mac

- Tap **Connect to This Phone** in the notification, or use the **AirPods here** Quick Settings tile.
- On the iPad or Mac, set **Connect to This iPad/Mac** to **Automatically** in the AirPods' Bluetooth settings.
  See [Device switching](DEVICE_SWITCHING.md).

## The watch app shows "Not connected"

- PodBridge has to be running on the phone, with the AirPods connected to the phone.
- The watch has to be paired with that phone, and both apps must come from the same build.
  See [Wear OS app](WEAR_OS.md).

## Getting logs to report a bug

Connect the phone with USB debugging on and run:
```
adb logcat -s PodBridge
```
Before sharing logs, remove anything personal: Bluetooth addresses, the AirPods' serial number and the device name.
