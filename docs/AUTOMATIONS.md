# Automations and Tasker

## Automations

Open **Automations** from the home screen. Each automation has a **trigger** and one or more **actions**.

**Triggers**
| Trigger | Runs when |
|---|---|
| When AirPods connect | The AirPods connect to the phone |
| When I put them in | An AirPod goes into your ear (after both were out) |
| When I take them out | Both AirPods come out of your ears |
| At a time | At a set time on the days you choose (every day, weekdays, weekends or specific days) |

**Actions**: one or more of these
- Set the noise mode (Off, Transparency, Adaptive, Noise Cancellation)
- Turn Conversation Awareness on or off
- Choose an EQ preset, or turn the EQ off
- Set the media volume

An automation can apply to **any pair** of AirPods or to just one pair. Use the switch next to an automation
to turn it on or off without deleting it.

**Suggestions** at the bottom of the screen add a ready-made rule in one tap:
- Noise Cancellation when I put them in
- Transparency and the Podcast EQ when they connect
- A quieter Late Night sound at 10 PM

Time-based automations only change the AirPods if they're connected to the phone at that time.

## Tasker, MacroDroid and other apps

PodBridge can be controlled by automation apps through broadcast intents. **This is off by default.** When it's on,
*any* app on your phone can change your AirPods' settings. Turn it on in
**Automations → Allow Other Apps** only if you use such an app.

Send intents as a **broadcast** to the package **`dev.podbridge`**.

### Actions you can send

| Action | Extra | Values |
|---|---|---|
| `dev.podbridge.action.SET_MODE` | `mode` (string) | `off`, `transparency`, `adaptive`, `anc` |
| `dev.podbridge.action.SET_CONVERSATION_AWARENESS` | `enabled` (boolean) | `true`, `false` |
| `dev.podbridge.action.SET_EQ` | `preset` (string) | `off`, `flat`, `bass_boost`, `bass_cut`, `treble_boost`, `treble_cut`, `vocal`, `spoken`, `acoustic`, `electronic`, `hiphop`, `rock`, `jazz`, `classical`, `late_night`, `personal`, `custom` |
| `dev.podbridge.action.USE_HERE` | none | Bring the AirPods to this phone |

### Event PodBridge sends

PodBridge broadcasts **`dev.podbridge.event.STATE`** whenever the battery, noise mode or connection changes:

| Extra | Type | Meaning |
|---|---|---|
| `connected` | boolean | The control connection to the AirPods is open |
| `left`, `right`, `case` | int | Battery percent, or `-1` if unknown |
| `mode` | string | `off`, `transparency`, `adaptive`, `anc` or `unknown` |
| `name` | string | The AirPods' name |

### Example: Tasker

**Switch to Noise Cancellation**
1. Add the action **System → Send Intent**.
2. Set these fields:
   - **Action:** `dev.podbridge.action.SET_MODE`
   - **Extra:** `mode:anc`
   - **Package:** `dev.podbridge`
   - **Target:** Broadcast Receiver

**React to battery changes**
1. Create a profile with **Event → System → Intent Received**.
2. Set **Action** to `dev.podbridge.event.STATE`.
3. Tasker passes the extras to the task as `%left`, `%right`, `%case` and `%mode`.

### Testing with adb

```
adb shell am broadcast -a dev.podbridge.action.SET_MODE --es mode transparency -p dev.podbridge
adb shell am broadcast -a dev.podbridge.action.SET_EQ --es preset bass_boost -p dev.podbridge
adb shell am broadcast -a dev.podbridge.action.SET_CONVERSATION_AWARENESS --ez enabled false -p dev.podbridge
```
