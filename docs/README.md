# FlipDash documentation

Full documentation for FlipDash. The [project README](../README.md) is only an overview — everything
detailed lives here.

> **Note on language.** FlipDash runs in Indonesian or English — one setting covers both the settings
> page and the phone, see [Language](language.md). These documents use the Indonesian tab names with the
> English in brackets — `Layar` (Screen), `Katalog` (Catalog), `Sumber data` (Data sources), `Umum`
> (General) — so they read correctly whichever you picked.

## Getting started

| Document | What's in it |
|---|---|
| [Install](install.md) | Requirements, `./fd deploy`, `.fdrc`, autostart, why `--user 0` matters |
| [Settings page](settings-page.md) | The browser UI on port 8099, tab by tab, with screenshots |
| [Configuration](configuration.md) | `config.json`: source → widget → page, and every top-level setting |
| [Language](language.md) | Indonesian or English, on the page and on the phone — and adding a third |

## Reference

| Document | What's in it |
|---|---|
| [Data sources](data-sources.md) | `device` · `sensor` · `http` · `shell` · `static`, formats, JSON paths |
| [Widgets](widgets.md) | All 13 widget types and their fields, plus the template gallery |
| [Themes](themes.md) | 4 styles × 12 palettes, colour overrides, text scale |
| [Token & market charts](charts.md) | Binance, Indodax, Bitget, Bybit, OKX, Yahoo |
| [ntfy.sh notifications](notifications.md) | Streaming subscription, popup, sound, testing |
| [Alarms](alarms.md) | Real alarms on the cover screen: schedule, snooze, dismiss |
| [Screen modes & rotation](screen-modes.md) | Cover/main/both, hinge postures, releasing the screen to SamSprung |
| [Behaviour worth knowing](behaviour.md) | Stale data, disabled pages, rounded corners, burn-in, gestures |
| [Monitoring other servers](monitoring-servers.md) | node_exporter over the network, worked example |
| [`fd` script & HTTP API](cli-and-api.md) | Every `./fd` command and every HTTP endpoint |

## Working on FlipDash

| Document | What's in it |
|---|---|
| [Development](development.md) | Code layout, building, testing the settings page, device-specific gotchas |
| [Security](security.md) | What is exposed on the network, and how to lock it down |
