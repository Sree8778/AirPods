# Troubleshooting

## The app shows battery levels but none of the controls work

The AirPods' settings use a Bluetooth channel that older Android versions block.
- Check that the phone runs **Android 16 QPR3 or newer**.
- Open **Diagnostics** at the bottom of the home screen. **Control channel** should say *Connected*, and
  **Last error** shows why it isn't.
- Turn Bluetooth off and on, then put the AirPods back in your ears.

## Sound plays from the phone's speaker even though the AirPods are connected

The AirPods' controls connected to the phone, but their audio didn't. EZ Pair normally reconnects the
audio by itself within a few seconds. If it doesn't:
- Tap **Connect to This Phone** in the notification.
- Or open Android's **Bluetooth settings**, tap the AirPods and make sure **Media audio** is on.

## Ear detection stopped working after an update or restart

EZ Pair needs to be running in the background:
- Turn on **Automatic Start** on the home screen.
- In Android's **Settings → Apps → EZ Pair → Battery**, choose **Unrestricted**.
- Open EZ Pair once. It starts its background service again.

## The battery pop-up doesn't appear

- EZ Pair needs the **Display over other apps** permission.
- The pop-up only shows once each time the AirPods connect, and not again within 2 minutes.

## The EQ makes no difference

- The EQ only applies to apps that tell Android when they start playing audio. Most music and video apps do,
  but some don't.
- Start playback **after** choosing the EQ, or pause and play again.

## Head gestures don't respond

- Open **Head Gestures → Try Head Gestures**. If it says *Your AirPods aren't sending head-tracking data yet*,
  wait a few seconds. EZ Pair then tries a second way of starting head tracking.
- Make a clear **down-up-down** nod or **left-right-left** shake. A single small nod is ignored on purpose.
- If the 3D head looks turned while you're facing forward, look straight ahead and tap **Recenter**.

## The AirPods won't switch back from the iPad or Mac

- Tap **Connect to This Phone** in the notification, or use the **AirPods here** Quick Settings tile.
- On the iPad or Mac, set **Connect to This iPad/Mac** to **Automatically** in the AirPods' Bluetooth settings.
  See [Device switching](DEVICE_SWITCHING.md).

## The watch app shows "Not connected"

- EZ Pair has to be running on the phone, with the AirPods connected to the phone.
- The watch has to be paired with that phone, and both apps must come from the same build.
  See [Wear OS app](WEAR_OS.md).

## Reporting a bug

1. Open **Diagnostics** at the bottom of the home screen.
2. Tap **Report a Bug**. EZ Pair copies a diagnostics report to your clipboard and opens a bug report on GitHub
   with your phone, Android version, AirPods model and app version filled in. If GitHub asks you to sign in,
   the details can be lost on the way: sign in, go back to EZ Pair and tap **Report a Bug** again.
3. Describe what happened and the steps to make it happen, then submit.

Your name, the AirPods' serial numbers and Bluetooth addresses are removed from the report first. GitHub issues
are public, so check the text before you submit. Use **Copy Diagnostics** to copy the report without opening GitHub.

You can also [open a bug report](https://github.com/Sree8778/EZ-Pair/issues/new?template=bug_report.yml) yourself.

### Getting a full log

For problems the diagnostics don't explain, connect the phone with USB debugging on and run:
```
adb logcat --pid=$(adb shell pidof -s dev.podbridge)
```
Before sharing it, remove anything personal: Bluetooth addresses, the AirPods' serial number and device names.
