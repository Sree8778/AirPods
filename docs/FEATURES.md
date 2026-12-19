# EZ Pair features

Everything EZ Pair does, screen by screen. For a quick look, see the [README](../README.md). For setup and
step-by-step help, see the [User guide](USER_GUIDE.md).

<sub>Screenshots were taken in demo mode, so names, serial numbers and locations are samples.</sub>

## Overview

<table>
<tr>
<td width="50%" valign="top">

### 🎧 Everyday controls
- **Exact battery** for each AirPod and the case, with charging state, a pop-up when they connect, and a home-screen widget
- **Noise control:** Off, Transparency, Adaptive and Noise Cancellation, from the app, the notification or a Quick Settings tile
- **Conversation Awareness** and **Personalised Volume**
- **Ear detection:** pauses when you take an AirPod out, and resumes when you put it back
- **Press and hold:** choose what each AirPod's long press does

</td>
<td width="50%" valign="top">

### 🎚️ Sound
- **10-band equalizer** with 13 presets and your own curve
- **Hearing test** that builds a personal EQ
- A separate EQ for each pair of AirPods

### ❤️ Health
- **Heart rate** from AirPods Pro 3 (experimental): live BPM with a graph, on the phone and the watch
- **Battery health:** estimated capacity and charge cycles for each AirPod

</td>
</tr>
<tr>
<td valign="top">

### 📍 Find My
- Opens Apple's Find My website (you sign in with Apple directly)
- A map of where your AirPods were when they last disconnected
- **Play Sound**, and a **Find Nearby** radar that gets warmer as you get closer
- **Left-behind alerts** that skip places you trust, such as home

</td>
<td valign="top">

### 🔀 Multiple devices
- Moves your AirPods between your phone, iPad, Mac and Windows PC
- Takes them back automatically when you play something or get a call on your phone
- Remembers **every pair** you use, each with its own settings and history

</td>
</tr>
<tr>
<td valign="top">

### ⌚ Wear OS
- A watch app with battery rings, noise control and heart rate
- A **tile** with one-tap noise modes
- **Watch-face complications** for battery

</td>
<td valign="top">

### ⚙️ Automation
- **Head gestures:** nod to answer a call, shake to decline
- **Rules:** change the noise mode, EQ or volume when your AirPods connect, go in, come out, or at a set time
- **Tasker support** through broadcast intents
- **Automatic Start:** EZ Pair wakes up by itself when your AirPods connect

</td>
</tr>
</table>

Every screen adapts to the AirPods you're wearing. AirPods without noise cancellation never show noise
controls, and AirPods Max get their own picture and colour.

## Features in detail

### Every AirPods model gets its own look

EZ Pair remembers every pair you've used. Tap **4 pairs · Switch** at the top of the home screen, or open
**My AirPods**, to view any of them. Each pair shows its own 3D model, last known battery and settings, and the
screen shows only the controls that model supports.

<p align="center">
<img src="media/switch-pairs.gif" width="340" alt="Switching between AirPods 4, AirPods Pro, AirPods Pro 2 and AirPods Pro 3" />
</p>

<p align="center">
<img src="media/models-compared.png" alt="AirPods 4, AirPods Pro, AirPods Pro 2 and AirPods Pro 3 side by side in EZ Pair" /><br/>
<sub>From left: AirPods 4, AirPods Pro (1st generation), AirPods Pro 2 and AirPods Pro 3. Each has its own case
and earbud shape, and the connected pair shows live battery.</sub>
</p>

<table>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-pairs.png" width="280" alt="My AirPods screen listing four pairs and the model picker" /></td>
<td valign="top">

### My AirPods

- Lists every pair with its model, when it was last connected and its last battery levels
- The connected pair has a tick; the others show what they reported last time
- **Model:** EZ Pair detects the model by itself, but you can pick it if a pair is shown wrong
- **Forget a pair** removes its history and settings from EZ Pair without unpairing it from your phone
- Each pair keeps its **own** equalizer, battery health, Find My history and automations

</td>
</tr>
</table>

<table>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-find.png" width="280" alt="Find My screen with a map, Play Sound, Directions and Find buttons" /></td>
<td valign="top">

### 📍 Find My

- **Map:** where your AirPods were when they were last with your phone. The location is saved when they
  disconnect, when you put them in the case and every few minutes while you wear them
- **Play Sound** plays a chime on the AirPods so you can hear where they are
- **Directions** opens walking directions to the last known spot
- **Notify When Left Behind** alerts you if you walk away without them, except at places you trust, such as home
- **Mark As Lost** and **Find My on iCloud** open Apple's own website, where you sign in with Apple directly

<sub>The map in these screenshots shows a demo location, not a real one.</sub>

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-find_2.png" width="280" alt="Find My history list showing where the AirPods were seen" /></td>
<td valign="top">

### Location history

- A timeline of the last places your AirPods were seen, and why: put in the case, disconnected, moved to
  another device, or left behind
- Tap an entry to get walking directions to it
- **Clear History** deletes it all. History never leaves your phone

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/find-nearby.gif" width="280" alt="Find Nearby radar getting warmer as the AirPods get closer" /></td>
<td valign="top">

### Find Nearby

- A full-screen **warmer / colder** radar that uses the AirPods' Bluetooth signal to tell you how close you are
- Shows **Here** when you're right next to them
- **Play Sound** right from the radar

</td>
</tr>
</table>

<table>
<tr>
<td width="40%" align="center" valign="top"><img src="media/equalizer.gif" width="280" alt="Switching equalizer presets: Bass Boost, Bass Reducer and Flat" /></td>
<td valign="top">

### 🎚️ Equalizer

- **10 bands** from 31 Hz to 16 kHz, with a live curve
- **14 presets**, such as Bass Boost, Treble Boost, Vocal Booster, Podcast, Late Night, Rock and Jazz, plus your own Custom curve
- Works with music apps that support Android audio effects, such as Spotify and YouTube Music

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-eq.png" width="280" alt="Equalizer showing a Personal EQ curve for each ear" /></td>
<td valign="top">

### Personal EQ and hearing test

- A short **listening test** measures how well each ear hears each frequency
- EZ Pair then builds a **Personal** curve, tuned separately for the left and right ear
- Retake the test any time

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-heart.png" width="280" alt="Heart Rate screen starting the AirPods Pro 3 sensor" /></td>
<td valign="top">

### ❤️ Heart rate

- **Live BPM** from the sensors in AirPods Pro 3, while you wear them
- A graph with the **low, average and high** over the session
- Also on the watch app
- Experimental and for fitness only, not for medical use

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-battery.png" width="280" alt="Battery Health screen with estimated capacity, charge cycles and daily drain" /></td>
<td valign="top">

### 🔋 Battery health

- **Estimated capacity** of each AirPod, worked out from how fast they drain while you listen
- How long a full charge lasts for each AirPod, next to Apple's rated time
- **Charge cycles** and total listening time
- A chart of battery drain over the last 7 days

</td>
</tr>
</table>

<table>
<tr>
<td width="40%" align="center" valign="top"><img src="media/head-gestures.gif" width="260" alt="The Head Gestures screen: a 3D head turns and tilts with live tracking, flashing a green tick for a nod and a red cross for a shake" /></td>
<td valign="top">

### 🙂 Head gestures

- **Nod** to answer a call and **shake your head** to decline it
- A **3D head** turns and tilts in real time to match how you move, so you can see exactly what EZ Pair sees
- It flashes **green with a ✓** when it recognises a nod and **red with a ✗** for a shake, with a live pitch and yaw readout underneath
- **Recenter** sets "straight ahead" to wherever you're looking now; the head also centres itself a moment after tracking starts
- Head tracking runs only while this screen is open or while a call is ringing

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-auto.png" width="280" alt="Automations screen with rules, suggestions and Tasker intents" /></td>
<td valign="top">

### ⚙️ Automations and Tasker

- **Rules** such as "when I put them in, turn on Noise Cancellation" or "at 10 PM, Late Night EQ"
- Triggers: connect, put in, take out, or a time of day
- Actions: noise mode, EQ, volume and Conversation Awareness
- **Allow Other Apps** lets Tasker, MacroDroid and others control the AirPods with broadcast intents. It's off
  until you turn it on. See [Automations and Tasker](AUTOMATIONS.md)

</td>
</tr>
<tr>
<td width="40%" align="center" valign="top"><img src="media/screen-access.png" width="280" alt="Accessibility settings: press speed, press and hold duration and tone volume" /></td>
<td valign="top">

### ♿ Accessibility

- **Press speed** and **press-and-hold duration** for the stem
- **Noise cancellation with one AirPod**
- **Tone volume** for the AirPods' own sounds
- **Volume swipe** on the stem, and how fast it repeats

</td>
</tr>
</table>

### ⌚ Wear OS app

<table>
<tr>
<td align="center" width="25%"><img src="media/watch-app.png" width="160" alt="Battery rings on the watch" /><br/><sub><b>Battery</b> for each AirPod and the case</sub></td>
<td align="center" width="25%"><img src="media/watch-noise.gif" width="160" alt="Switching noise modes on the watch" /><br/><sub><b>Noise control</b> from your wrist</sub></td>
<td align="center" width="25%"><img src="media/watch-controls.png" width="160" alt="Watch controls for noise, heart rate and moving audio" /><br/><sub><b>Controls</b>, heart rate and moving audio</sub></td>
<td align="center" width="25%"><img src="media/watch-tile.png" width="160" alt="EZ Pair watch tile" /><br/><sub><b>Tile</b> with one-tap noise modes</sub></td>
</tr>
</table>

See [Wear OS app](WEAR_OS.md) to install it.

## Design principles

What makes an app feel professional isn't one feature: it's that every screen follows the same rules. These are
EZ Pair's.

### 1. Familiar before clever
People who've used AirPods with an iPhone already know where things are. EZ Pair keeps that structure:
grouped settings with short footers that explain each one, the AirPods name and battery at the top, and
details one tap away. Nobody has to learn a new layout.

### 2. One look, everywhere
- **Colour:** a dark, quiet palette with a single blue accent for things you can tap. Green means charging or
  on, orange means low battery, red means a destructive action like Forget.
- **Type:** one type scale from large titles to small footers, so the hierarchy on every screen reads the same.
- **Shape:** rounded cards, consistent spacing and the same row height for every list item.
- **Icons:** one coloured icon per setting, like the system settings people already know.

### 3. Show real things
The app draws a **3D picture of your actual AirPods model**, with each AirPod's battery right beneath it. When
you put a pair away or change the noise mode, the screen updates the moment the AirPods report it. Nothing is
a fake placeholder.

### 4. Only show what works
If your AirPods don't support a feature, its control isn't shown at all, rather than being greyed out. When
something needs a permission or a newer Android version, the screen says why in plain words and offers the fix.

### 5. Fits every screen
Layouts adapt to phones, foldables, tablets, landscape and large fonts. The watch app has its own layout,
designed for small round screens.

### 6. Fast and calm
No splash screens, no ads and no pop-ups asking for ratings. Changes apply instantly, and the app uses
haptics and gentle animations only where they help you see what changed.

### 7. Honest about privacy
Every permission has a one-line reason. Location is used only while the app is open. The privacy policy and
source code are linked from the home screen.
