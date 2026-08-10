<h1 align="center">
  <img src="docs/img/logo-wordmark.png" width="360" alt="FlipDash">
</h1>

An always-on dashboard for the **Samsung Galaxy Z Flip 3 cover screen** — it turns a phone with a dead
main display into a 1.9" monitor that never sleeps: phone sensors, server health, token prices, weather,
and incoming notifications.

Everything is configured from a browser on another machine; you never have to arrange anything on the
tiny screen itself — in [Indonesian or English](docs/language.md), page and phone together.

<p align="center">
  <img src="docs/img/cover-sistem.png" width="512" alt="The FlipDash system page on the cover screen: clock, CPU gauge, battery gauge, RAM bar, download sparkline, SoC temperature, and the latest ntfy message">
  <br>
  <sub><b>512 × 260 — shown at actual size</b>, captured off the real panel with <code>./fd shot</code>.</sub>
</p>

**📚 [Full documentation →](docs/README.md)** — install, configuration, widgets, themes, HTTP API, and
everything else.

---

## Screenshots

Pages rotate on a timer; these are four of them, straight off the cover screen. All are 512 × 260 — the
whole panel — and all use the `pixel` style with the `everforest` palette, which is one of 4 × 12
combinations (see [Themes](docs/themes.md)).

| | |
|---|---|
| <img src="docs/img/cover-zeroserver.png" width="420" alt="A page monitoring a remote Linux server: CPU and RAM gauges, temperature, disk bar, uptime, RAM used"> | <img src="docs/img/cover-dunia.png" width="420" alt="A page with Jakarta weather, wind speed, BTC and ETH prices, a large clock with the date, and system load"> |
| **`zeroserver`** — a Linux box scraped over the network through node_exporter: CPU, RAM, SoC temperature, disk, uptime. See [Monitoring other servers](docs/monitoring-servers.md). | **`dunia`** — weather from Open-Meteo, crypto prices, and a `clock` widget spanning two cells. |
| <img src="docs/img/cover-pasar.png" width="420" alt="A full-width candlestick chart of the IHSG index showing 32 hourly candles and a 2.0 percent gain"> | <img src="docs/img/cover-token.png" width="420" alt="A full-width candlestick chart of the CCUSDT pair showing 40 four-hour candles and a 12.3 percent loss"> |
| **`pasar`** — the Jakarta Composite index from Yahoo as a `candle` widget. The timeframe in the corner (`1j × 32` — 32 hourly candles) is derived from the data's own timestamps, not hand-written. | **`token`** — the same widget pointed at a Binance pair on a 4-hour timeframe. Both were installed from the [Chart token](docs/charts.md) tab without writing any config. |

The dashboard is configured from a settings page the phone serves itself on port 8099 —
[screenshots of every tab](docs/settings-page.md).

<p align="center">
  <img src="docs/img/ui-layar.png" width="800" alt="The Layar tab: a live 512x260 preview of the cover screen, a draggable page list with on/off switches in the sidebar, and a text-size slider">
</p>

## Why it exists

This Z Flip 3's main screen is broken; all that's left is the 1.9" cover screen. The phone itself is
perfectly healthy — Snapdragon 888, rooted, and already earning its keep as a small server (AdGuard Home,
Uptime Kuma, Tailscale exit node). Rather than let it die, that little screen became an **always-on
monitor** — no dependencies (just `Canvas`, `org.json` and `HttpURLConnection`, ~2.9 MB APK), configured
entirely over the network.

## Use cases

| What you want | How |
|---|---|
| Monitor a home server | A `shell`/`http` source against node_exporter — see [Monitoring other servers](docs/monitoring-servers.md) |
| Clock + weather + room temperature | A `clock` widget, an Open-Meteo source, and the `light`/`pressure` sensors |
| Crypto & stock ticker board | [Token charts](docs/charts.md): Binance, Indodax (IDR), Bitget, Bybit, OKX, Yahoo |
| Service up/down board | An `http` source in `prom` format against Uptime Kuma + the `status` widget |
| A notification board | [ntfy.sh](docs/notifications.md) — messages chime and take over the screen |
| The phone's own health | Built-in metrics: battery, CPU, RAM, network, storage, Wi-Fi, SoC temperature |
| Anything with an API | An `http` source plus a JSON path, or `shell` when the data needs massaging |

## How it works

```
┌── Phone (Galaxy Z Flip 3) ───────────────────────────────┐
│                                                           │
│  DashService ── Engine ── data sources ──► Store          │
│  (foreground)     │       (http/shell/                    │
│   wakelock        │        device/sensor)                 │
│   watchdog        ▼                                       │
│      │       DashActivity ── DashView ──► cover screen    │
│      │        (display 1)     (Canvas)                    │
│      │                                                    │
│  ConfigServer :8099 ◄────────── browser on another machine│
│   (settings page + API)                                   │
└───────────────────────────────────────────────────────────┘
```

A single JSON file is the source of truth. The settings page only ever writes that file; the phone watches
it for changes and redraws without restarting.

## Quick start

Needs a rooted Z Flip 3 (Android 12+), JDK 17 and the Android SDK — full list in
[Install](docs/install.md).

```bash
git clone <repo> flipdash && cd flipdash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties     # adjust to taste
cp .fdrc.example .fdrc                     # adb serial & phone IP, or leave both blank
./fd deploy                                # build + install + launch on the cover screen
./fd ui                                    # open the settings page in a browser
```

## Documentation

| | |
|---|---|
| [Install](docs/install.md) | Requirements, deploy, autostart |
| [Settings page](docs/settings-page.md) | The browser UI, tab by tab |
| [Configuration](docs/configuration.md) · [Language](docs/language.md) | `config.json`, every top-level setting, Indonesian/English |
| [Data sources](docs/data-sources.md) · [Widgets](docs/widgets.md) · [Themes](docs/themes.md) | Reference |
| [Charts](docs/charts.md) · [ntfy](docs/notifications.md) · [Alarms](docs/alarms.md) | Features |
| [Screen modes](docs/screen-modes.md) · [Behaviour](docs/behaviour.md) | How it behaves on the phone |
| [`fd` & HTTP API](docs/cli-and-api.md) · [Development](docs/development.md) · [Security](docs/security.md) | Hacking on it |

## License

FlipDash's code is **MIT** — see [LICENSE](LICENSE).

Fonts are bundled under `app/src/main/assets/fonts/`, all under the **SIL Open Font License 1.1** (the
license texts ship alongside them): **Fira Sans** & **Fira Code** (the settings page), **Press Start 2P**
(the `pixel` style), **VT323** (the `terminal` style).

Palette colour values come from their respective theme projects (Catppuccin, Nord, Dracula, Gruvbox,
Tokyo Night, Rosé Pine, Everforest, Solarized). Navigation icons follow the [Lucide](https://lucide.dev)
style (ISC), written inline as SVG.
