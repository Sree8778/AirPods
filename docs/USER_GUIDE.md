# User guide

This guide walks through setting up EZ Pair and using each feature.

- [First-time setup](#first-time-setup)
- [Home screen](#home-screen)
- [Noise control and Conversation Awareness](#noise-control-and-conversation-awareness)
- [Ear detection](#ear-detection)
- [Battery](#battery)
- [Equalizer and hearing test](#equalizer-and-hearing-test)
- [Press and hold](#press-and-hold)
- [Accessibility](#accessibility)
- [Head gestures](#head-gestures)
- [Find My](#find-my)
- [Battery health](#battery-health)
- [Multiple pairs of AirPods](#multiple-pairs-of-airpods)
- [Quick Settings tiles, notification and widget](#quick-settings-tiles-notification-and-widget)

Also see [Device switching](DEVICE_SWITCHING.md), [Automations and Tasker](AUTOMATIONS.md) and the
[Wear OS app](WEAR_OS.md).

---

## First-time setup

1. **Pair the AirPods with your phone** in Android's Bluetooth settings. To pair, open the case, then hold
   the button on the back (or tap the front of the case on AirPods Pro 3) until the light flashes white.
2. **Open EZ Pair** and follow the welcome screens. EZ Pair asks for each permission when a feature needs it:
   - **Nearby devices**: to talk to the AirPods. Required.
   - **Notifications**: for the status notification and alerts.
   - **Location**: optional. It's needed for Find My's "last seen" map and left-behind alerts.
     EZ Pair only uses location while you're using the app; it never asks for "Allow all the time".
     If the AirPods disconnect while the app is closed, the map keeps the last place it saw them.
   - **Display over other apps**: optional. It's needed for the battery pop-up.
3. **Turn on Automatic Start** on the home screen. Android then shows a dialog that links your AirPods to
   EZ Pair. With it on, EZ Pair starts in the background whenever the AirPods connect, even after
   a reboot or an app update.

## Home screen

The top of the screen shows your AirPods and the case with battery levels. The status line under the name
shows whether the AirPods are **connected** to this phone, or the **last known** levels if they're
connected to another device.

The **Devices** section lets you move the AirPods to this phone. See [Device switching](DEVICE_SWITCHING.md).

## Which controls you see

EZ Pair shows only the controls your AirPods have. For example, AirPods 2, 3 and 4 without noise
cancellation don't show noise control, Conversation Awareness or press-and-hold options; the first AirPods
Pro don't show Adaptive; AirPods Max show one battery. Until the AirPods report their model (usually within
a second or two of connecting), everything is shown.

## Noise control and Conversation Awareness

- **Off, Transparency, Adaptive, Noise Cancellation**: tap one to switch. When Adaptive is selected, a slider
  sets how much it leans towards letting sound in or blocking it.
- **Conversation Awareness**: when you start speaking, the AirPods lower media volume and turn down background
  noise. EZ Pair restores your volume when you stop, or when you take an AirPod out.
- **Personalised Volume**: the AirPods adjust media volume to your surroundings.
- **Off** only works when the AirPods allow it. Many pairs ship with Off disabled (on an iPhone it's under
  Accessibility); EZ Pair turns it on for you the first time you choose Off.

## Heart rate (AirPods Pro 3)

**Heart Rate** appears under Sound when AirPods Pro 3 are connected. Open it while wearing both AirPods: the
sensor starts, and after a few seconds you see your live BPM, a graph and your low, average and high. The
sensor runs only while the page is open (or the heart-rate view on your watch), so it doesn't drain the
battery in the background. If nothing shows, push the AirPods in snugly, stay still for a moment and tap
**Try Again**.

This is experimental: Apple doesn't document it, so a firmware update could change it. Readings are for
fitness use, not medical purposes.

## Ear detection

With **Automatic Ear Detection** on:
- Taking an AirPod out **pauses** what's playing.
- Putting it back in **resumes** playback. The volume starts a little lower and fades back up to where it was.
- Playback only resumes if EZ Pair paused it, so music you paused yourself stays paused.

## Battery

- Exact levels for the left AirPod, the right AirPod and the case, with a charging indicator.
- **Battery Pop-up**: an iPhone-style card appears once when the AirPods connect.
- **Widget**: add the EZ Pair battery widget to your home screen.

## Equalizer and hearing test

Open **Equalizer** from the home screen.

- **Presets**: Flat, Bass Boost, Bass Reducer, Treble Boost, Treble Reducer, Vocal Booster, Podcast, Acoustic,
  Electronic, Hip-Hop, Rock, Jazz, Classical and Late Night.
- **Custom**: drag the 10 bands to build your own curve.
- **Personal EQ**: take the **hearing test**. You'll hear tones at different pitches in each ear and tap
  **I Hear It** or **I Don't Hear It**. EZ Pair then builds an EQ tuned to each ear.

The EQ applies to apps that tell Android when they start playing audio, which most music and video apps
do (for example YouTube Music and Spotify). Each pair of AirPods keeps its own EQ.

## Press and hold

Choose what pressing and holding the stem does on each AirPod:
- **Noise Control**: cycles through the modes you tick (for example Noise Cancellation ↔ Transparency).
- **Voice Assistant**: opens your phone's assistant.

## Accessibility

- **Press Speed** and **Press and Hold Duration**: give yourself more time for double and triple presses and for press-and-hold.
- **Noise Cancellation with One AirPod**: keeps noise cancellation on when you wear just one.
- **Tone Volume**: how loud the AirPods' own tones and chimes are.
- **Volume Swipe**: swipe up or down on the stem to change the volume. **Volume Swipe Interval** sets how
  quickly repeated swipes register.

## Head gestures

When a call comes in, **nod** to answer it or **shake your head** to decline it. Open
**Head Gestures → Try Head Gestures** to practise. A 3D head on screen turns and tilts with you in
real time, flashes green with a ✓ for a nod and red with a ✗ for a shake, and shows your live pitch
and yaw below it.

If the head looks turned when you're facing forward, look straight ahead and tap **Recenter** — the
AirPods report angles from their own zero, so that tells EZ Pair where "straight ahead" is. The head
also recentres itself a moment after tracking starts.

A gesture needs a clear **down-up-down** (nod) or **left-right-left** (shake). A single glance down
or looking around doesn't count, so normal movement won't answer a call.

EZ Pair needs the **Phone** permission to answer and decline calls.

## Find My

EZ Pair can't use Apple's Find My network directly. Only Apple devices can do that. It gives you
the next best things:

- **Last seen map**: where the AirPods were when they last disconnected from your phone, with the time.
- **Play Sound**: plays a loud sound through the AirPods so you can find them. If they aren't connected,
  choose **Play When Connected** to play the sound as soon as they reconnect.
- **Find Nearby**: a "warmer / colder" radar based on Bluetooth signal strength. Walk around and watch it
  rise as you get closer.
- **Notify When Left Behind**: alerts you when the AirPods disconnect while they're out of the case, for example
  when you walk away and leave them behind. Putting both AirPods in the case doesn't count. To skip alerts at places
  like home or work, add them under **Notify Me, Except At**.
- **Find My on iCloud** and **Activate Lost Mode**: these open Apple's iCloud website, where you sign in with your
  Apple ID. EZ Pair never sees your Apple ID or password.

## Battery health

**Battery Health** learns from how your AirPods charge and drain over time:
- **Estimated maximum capacity** for each AirPod, compared with a new battery
- How long each AirPod lasts on one full charge
- **Charge cycles seen** and drain over the last 7 days

It needs several days of normal use before it shows an estimate. Until then it says
**Learning Your Battery**. **Reset History** starts again from scratch.

## Multiple pairs of AirPods

EZ Pair works with every pair of AirPods paired with your phone. Each pair keeps its own EQ, battery
history, battery health, last seen location and automations.

**My AirPods** lists your pairs. **Forget a Pair** removes a pair's settings and history from EZ Pair. It stays
paired with your phone.

## Quick Settings tiles, notification and widget

- **Notification**: shows battery and noise mode with buttons for each mode, plus **Connect to This Phone**
  when the AirPods are on another device.
- **Quick Settings tiles**: edit your Quick Settings panel to add **Noise mode** (tap to cycle modes) and
  **AirPods here** (brings the AirPods to this phone).
- **Home-screen widget**: battery levels at a glance.
