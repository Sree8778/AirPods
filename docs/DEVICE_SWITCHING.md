# Device switching

AirPods can stay paired with several devices, such as your Android phone, an iPad, a Mac and a Windows PC, but
only one of them plays audio through them at a time. PodBridge lets your phone join in Apple's automatic
switching.

> **Status:** tested in both directions between a Pixel 9 and an iPad, automatically and with the button.

## Before you start

- Pair the AirPods with **every** device you want to use them with.
- On the iPad or Mac, go to **Settings → Bluetooth → ⓘ next to your AirPods** and set
  **Connect to This iPad/Mac** to **Automatically**.
- On the phone, PodBridge must be running. Turn on **Automatic Start** so it is.

## Moving the AirPods to the phone

You can do it yourself:
- Tap **Connect to This Phone** in the PodBridge notification or the **Devices** section on the home screen,
  or use the **AirPods here** Quick Settings tile.

Or let PodBridge do it automatically. Turn these on in **Devices → Switch Automatically**:
- **When Playing on This Phone**: start playing something on the phone and PodBridge takes the AirPods back.
- **For Calls on This Phone**: an incoming or outgoing call on the phone takes them back.

## Moving the AirPods to an iPad or Mac

Just start playing on the iPad or Mac. Apple's switching takes the AirPods over.

To make this work, PodBridge **releases the AirPods after the phone has been idle for 15 seconds**. Until then
the phone counts as the active device, and Apple devices won't take them over without you asking.

## Windows PCs

Windows doesn't take part in Apple's automatic switching. To use the AirPods on the PC, connect them from
the PC's **Bluetooth settings**. To bring them back, use **Connect to This Phone** on the phone.

## How it works

AirPods tell every connected device which device is currently playing through them. PodBridge reads
these messages to know whether the AirPods are with your phone or elsewhere, and it sends the
"take over" or "release" message when it switches. See [Protocol notes](PROTOCOL.md#device-switching).

If the AirPods' controls are connected to the phone but their audio isn't, PodBridge also asks Android to
reconnect the audio. Otherwise sound could come from the phone's speaker.
