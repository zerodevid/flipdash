# Screen modes & rotation

[← Documentation index](README.md)

## Phone screen modes

The **Mode layar HP** (phone screen mode) card on the Umum tab, root required:

| Button | Effect | `device_state` |
|---|---|---|
| Belakang saja (cover only) | main display off, cover on | `0` CLOSED |
| Depan saja (main only) | main display on, cover off | `3` OPENED |
| Keduanya hidup (both on) | both displays lit | `4` CONCURRENT |
| Mode tenda · Setengah terbuka | hinge postures | `1` · `2` |
| Ikuti engsel (follow hinge) | back to normal | `reset` |
| Nyalakan · Matikan layar | WAKEUP · SLEEP | keyevent 224 · 223 |

**Why a mode sometimes reverts.** The system declares `CONCURRENT` with
`cancel_when_requester_not_on_top=true` — and Android cancels it because the requester is the shell, which
is never the foreground app. So the watchdog re-applies your chosen mode every 15 seconds whenever the
actual state doesn't match (logged as "mode layar tergeser", *screen mode drifted*).

When you pick "main only" or "half-opened", or turn the screen off, the watchdog **deliberately stops**
throwing the dashboard onto the cover screen — otherwise the two would fight every 15 seconds.

## Rotation

`"rotate"` (buttons for 0°/90°/180°/270°) rotates the dashboard's contents, not Android's orientation — so
it still works with the display locked to landscape. At 90°/270° the layout is recomputed in a 260×512
space and touch coordinates are rotated to match.

## Exit & sharing the screen with SamSprung

The dashboard normally reclaims the cover screen every 15 seconds, which leaves no room for SamSprung or
any other app. **Long-press the screen for ~1 second** to open the on-device menu:

- **Keluar** (exit) — the dashboard closes itself, stops reclaiming, and hands the cover screen to
  `com.eightbit.samsprung/.SamSprungOverlay`. It stays out until you call it back.
- **Jeda 10 menit** (pause 10 minutes) — the same, but it returns on its own when the time is up.
- **Refresh data sekarang** (refresh now) and **Batal** (cancel).

The same buttons appear on the screen-mode card (exit · pause 10 min · pause 1 hour) and via `⌘K`.
Endpoint: `POST /exit {"minutes": 10}` — `0` means "until called back manually".

**Getting it back** — any of these clears the released state:

1. **From the phone:** open FlipDash from SamSprung's app list. Before it exits, the dashboard shows this
   reminder for ~2 seconds.
2. **From the settings page:** the "Tampilkan di cover screen" (show on cover screen) button.
3. **Automatically**, if you chose a timed pause.

What does **not** stop: the background service, data collection, the ntfy subscription and the settings
page all keep running — so the data is already current when it comes back. An [alarm](alarms.md) takes the
screen back regardless.

> The handover only works if FlipDash genuinely calls `finish()` first. Launching SamSprung while FlipDash
> is still in the foreground just yields "task brought to front" and nothing happens.
