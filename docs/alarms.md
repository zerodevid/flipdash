# Alarms

[← Documentation index](README.md)

A real alarm, not a countdown display: it plays through the **alarm** audio stream (so it is still
audible when the ringer is silenced), vibrates in a repeating pattern, turns the screen on, and **takes
the cover screen back even if the dashboard has been [released to SamSprung](screen-modes.md)**. It stops
only when snoozed or dismissed.

```jsonc
"alarms": [
  { "id": "a1", "time": "06:30", "label": "wake up",
    "days": [1,2,3,4,5],        // ISO: 1 Mon … 7 Sun; empty or absent = every day
    "enabled": true,
    "snoozeMin": 5,
    "sound": true, "vibrate": true,
    "autoStopMin": 5 }          // give up after this long rather than ring forever
]
```

Manage them under **Alarm & notifikasi**: time, label, per-day toggles, snooze length, sound/vibration,
and a **Bunyikan sekarang** (ring now) button that fires an alarm immediately without touching its
schedule.

## When it goes off

The cover screen is taken over by the current time in the alert colour, the alarm's label, and two large
buttons — **TUNDA** (snooze) on the left, **MATIKAN** (dismiss) on the right. Taps anywhere else are
deliberately ignored, so a knock in your pocket can't silence it. The same two actions are available from
the settings page and over HTTP:

```bash
curl -X POST -d '{"action":"snooze"}'  http://<phone-ip>:8099/alarm
curl -X POST -d '{"action":"dismiss"}' http://<phone-ip>:8099/alarm
curl -X POST -d '{"action":"test","index":0}' http://<phone-ip>:8099/alarm
```

The alarm also **overrides the night schedule**: brightness goes to full and the dim clock is replaced,
then both are restored when it stops.

> The firing check runs from the foreground service every 5 seconds (and every second while the dashboard
> is on screen), comparing against the wall clock rather than arming a one-shot timer. A timer that
> elapses while the phone is asleep never fires; a comparison can't miss.

The next alarm — or a list of all of them — can be shown with the [`alarm` widget](widgets.md).
