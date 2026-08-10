# FlipDash

An always-on dashboard for the **Samsung Galaxy Z Flip 3 cover screen** — it turns a phone with a dead
main display into a 1.9" monitor that never sleeps: phone sensors, server health, token prices, weather,
and incoming notifications.

Everything is configured from a browser on another machine; you never have to arrange anything on the
tiny screen itself.

<p align="center">
  <img src="docs/img/cover-sistem.png" width="512" alt="The FlipDash system page on the cover screen: clock, CPU gauge, battery gauge, RAM bar, download sparkline, SoC temperature, and the latest ntfy message">
  <br>
  <sub><b>512 × 260 — shown at actual size</b>, captured off the real panel with <code>./fd shot</code>. <a href="#screenshots">More screenshots below.</a></sub>
</p>

> **Note on language.** This README is in English, but the on-device settings page ships in Indonesian —
> its tab names appear below as `Layar` (Screen), `Katalog` (Catalog), `Sumber data` (Data sources),
> `Umum` (General), and so on. Everything is documented here in English regardless.

---

## Contents

[Screenshots](#screenshots) · [Why it exists](#why-it-exists) · [Use cases](#use-cases) · [How it works](#how-it-works) ·
[Requirements](#requirements) · [Install from scratch](#install-from-scratch) ·
[The settings page](#the-settings-page) · [Concepts](#concepts-source--widget--page) ·
[Data sources](#data-source-reference) · [Widgets](#widget-reference) · [Themes](#themes-style--palette) ·
[Token charts](#token--market-charts) · [ntfy.sh](#ntfysh-notifications) ·
[Alarms](#alarms) · [Screen modes](#screen-modes--rotation) ·
[Exit & screen sharing](#exit--sharing-the-screen-with-samsprung) ·
[Monitoring other servers](#monitoring-other-servers) · [Behaviour worth knowing](#behaviour-worth-knowing) ·
[The `fd` script](#the-fd-script) · [HTTP endpoints](#http-endpoints) · [Code layout](#code-layout) ·
[Development](#development) · [Device-specific notes](#device-specific-notes) · [Security](#security) ·
[License](#license)

---

## Screenshots

### On the phone

Pages rotate on a timer; these are four of them, straight off the cover screen. All are 512 × 260 — the
whole panel — and all use the `pixel` style with the `everforest` palette, which is one of 4 × 12
combinations (see [Themes](#themes-style--palette)).

| | |
|---|---|
| <img src="docs/img/cover-zeroserver.png" width="420" alt="A page monitoring a remote Linux server: CPU and RAM gauges, temperature, disk bar, uptime, RAM used"> | <img src="docs/img/cover-dunia.png" width="420" alt="A page with Jakarta weather, wind speed, BTC and ETH prices, a large clock with the date, and system load"> |
| **`zeroserver`** — a Linux box scraped over the network through node_exporter: CPU, RAM, SoC temperature, disk, uptime. See [Monitoring other servers](#monitoring-other-servers). | **`dunia`** — weather from Open-Meteo, crypto prices, and a `clock` widget spanning two cells. |
| <img src="docs/img/cover-pasar.png" width="420" alt="A full-width candlestick chart of the IHSG index showing 32 hourly candles and a 2.0 percent gain"> | <img src="docs/img/cover-token.png" width="420" alt="A full-width candlestick chart of the CCUSDT pair showing 40 four-hour candles and a 12.3 percent loss"> |
| **`pasar`** — the Jakarta Composite index from Yahoo as a `candle` widget. The timeframe in the corner (`1j × 32` — 32 hourly candles) is derived from the data's own timestamps, not hand-written. | **`token`** — the same widget pointed at a Binance pair on a 4-hour timeframe. Both were installed from the [Chart token](#token--market-charts) tab without writing any config. |

### The settings page, tab by tab

Served by the phone itself on port 8099, opened from any browser on the network.

<p align="center">
  <img src="docs/img/ui-layar.png" width="900" alt="The Layar tab: a live 512x260 preview of the cover screen, a draggable page list with on/off switches in the sidebar, and a text-size slider">
</p>

**Layar** (Screen) — the preview is drawn by the same engine the phone uses, at 1:1. Click a cell to
configure that widget, drag to swap positions, drag a page in the sidebar to reorder it, flip its switch
to skip it (`server` is off here). The footer counts data sources: *20 running · 0 errors · 3 dead*.

<p align="center">
  <img src="docs/img/ui-katalog.png" width="900" alt="The Katalog tab listing physical sensors and phone metrics, each card showing its live reading and buttons to use it">
</p>

**Katalog** (Catalog) — everything this phone can actually measure, read live off the device with its
current value, so you never guess whether a sensor exists. "Pakai + taruh di layar" (use + put on screen)
creates the source *and* the widget in one click.

<p align="center">
  <img src="docs/img/ui-data.png" width="900" alt="The Sumber data tab: a table of data sources with status dots, type, current JSON value, and interval">
</p>

**Sumber data** (Data sources) — every source with a status light, its raw current value, and its
interval. A failing source turns its dot red and grows a **Coba lagi** (Retry) button.

<p align="center">
  <img src="docs/img/ui-chart.png" width="900" alt="The Chart token tab: exchange picker, symbol search over 3683 Binance symbols, interval and candle-count fields">
</p>

**Chart token** — search 6 exchanges (3,683 symbols on Binance alone), **Cek dulu** (test first) fetches
once through the phone so a wrong symbol surfaces before you install it.

<p align="center">
  <img src="docs/img/ui-umum.png" width="900" alt="The Umum tab: phone screen mode buttons, rotation, release-to-SamSprung buttons, brightness, page interval, text size, night schedule, corner radius">
</p>

**Umum** (General) — screen modes and rotation (both root-backed), handing the screen over to SamSprung,
brightness, rotation interval, text scale, the night schedule, and the corner-radius slider.

---

## Why it exists

This Z Flip 3's main screen is broken; all that's left is the 1.9" cover screen. The phone itself is
perfectly healthy — Snapdragon 888, rooted, and already earning its keep as a small server (AdGuard Home,
Uptime Kuma, Tailscale exit node). Rather than let it die, that little screen became an **always-on
monitor**.

Three consequences shaped the entire design:

- **No dependencies.** Just `Canvas`, `org.json` and `HttpURLConnection` — no AndroidX, no Compose. The
  APK is ~2.9 MB and the process stays light, because it has to run 24 hours a day.
- **All configuration happens over the network.** You cannot lay out a dashboard on a 1.9" screen, so the
  phone serves its own full settings page on port 8099.
- **That screen is the only one.** Anything essential — leaving the dashboard, changing pages, forcing a
  refresh — still has to be reachable by touching the small screen.

## Use cases

| What you want | How |
|---|---|
| Monitor a home server | A `shell`/`http` source against node_exporter — see [Monitoring other servers](#monitoring-other-servers) |
| Clock + weather + room temperature | A `clock` widget, an Open-Meteo source, and the `light`/`pressure` sensors |
| Crypto & stock ticker board | [Token charts](#token--market-charts): Binance, Indodax (IDR), Bitget, Bybit, OKX, Yahoo |
| Service up/down board | An `http` source in `prom` format against Uptime Kuma + the `status` widget |
| A notification board | [ntfy.sh](#ntfysh-notifications) — messages chime and take over the screen |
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

## Requirements

**On the phone**

- A Galaxy Z Flip 3 (or another foldable whose cover screen is display 1)
- Android 12+ (`minSdk 31`); tested on Android 15 / One UI 7
- **Root (Magisk)** — needed to place the app on display 1, switch screen modes, and read a few sysfs
  files. Without root the dashboard cannot claim the cover screen at all.
- adb enabled (USB or wireless)

**On your computer**

- JDK 17
- The Android SDK (`compileSdk 35`, build-tools 35)
- Gradle 8.14.5 · AGP 8.13.2 · Kotlin 2.2.0 — invoked through the wrapper, downloaded automatically

## Install from scratch

```bash
git clone <repo> flipdash && cd flipdash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties     # adjust to taste
cp .fdrc.example .fdrc                     # adb serial & phone IP, or leave both blank
./fd deploy                                # build + install + launch on the cover screen
./fd ui                                    # open the settings page in a browser
```

`.fdrc` holds machine-specific settings and is never committed. Both values may be left blank: with an
empty `FLIPDASH_SERIAL` the script uses the only connected adb device, and with an empty `FLIPDASH_HOST`
it asks the phone for its own IP. Fill them in when several devices are attached, or when you reach the
phone over a VPN/tailnet. The same values also work as plain environment variables.

`./fd deploy` does four things, three of which are easy to miss if you install by hand:

1. `./gradlew :app:assembleDebug`
2. `adb install -r -g --user 0` — **`--user 0` is mandatory.** Without it the APK also lands in Samsung's
   *Dual App* user (95), and that second copy quietly polls for data and holds a wakelock of its own. The
   script also runs `pm uninstall --user 95` as a safety net.
3. Pre-granting root in `magisk.db` (`policy=2, logging=0`) — **without this the Magisk permission dialog
   appears on the broken main screen** and `su` hangs forever. `logging=0` because Magisk's log helper
   crashes on this ROM every time `su` is called.
4. `dumpsys deviceidle whitelist +id.zero.flipdash` so doze doesn't kill it.

**Autostart.** `"startOnBoot": true` relies on `BOOT_COMPLETED`, which Android only sends **after the
phone is unlocked** — this app is not `directBootAware` and its storage is still encrypted before that.
If your phone auto-unlocks, that's enough; otherwise `./fd autostart install` drops in a Magisk
`service.d` script that waits for `RUNNING_UNLOCKED` as a backstop.

**Shortcut.** On macOS, a `.webloc` file pointing at the settings page can sit on your Desktop for
one double-click access.

## The settings page

Served by the phone at `http://<phone-ip>:8099/` — open it from a computer, a tablet, or another phone on
the same network. ([Screenshots of every tab](#the-settings-page-tab-by-tab).)

| Tab | What's in it |
|---|---|
| **Layar** (Screen) | A 512×260 preview that draws exactly what the phone draws. Click a cell to configure that widget; click a dashed cell to add one; drag to swap positions. The page list in the sidebar reorders by dragging, and each page has an on/off switch |
| **Katalog** (Catalog) | Every sensor and metric **actually detected on the phone**, each with its current reading, plus ready-made service presets |
| **Chart token** (Token charts) | Search 6 exchanges for a token or stock, test it, then install it |
| **Alarm & notifikasi** | Alarms (see [Alarms](#alarms)) and ntfy.sh subscriptions: topic list, sound, vibration, popup duration |
| **Sumber data** (Data sources) | Every source: status light, last value, interval, and Edit/Delete/Retry buttons |
| **Umum** (General) | Phone screen mode, rotation, brightness, text size, night schedule, theme, system |
| **JSON** | Expert mode — every other tab is really just writing this file |

The interface uses a **dark console, data-dense** design system: a slate-950 background with layered
surfaces, blue reserved for actions and yellow/green/red reserved for status, and **Fira Sans + Fira Code**
typography bundled into the APK (~64 KB) and served from the phone under `/fonts/` — so the page looks
right with no internet at all. Icons are SVG, never emoji.

**Shortcuts.** `⌘K` / `Ctrl+K` opens **search & commands**: one box to jump to any tab, page, widget or
data source, or to run a command (change screen mode, rotate, refresh, exit, view the log). `⌘S` saves ·
`⌘Z` undoes · `Esc` closes a dialog.

Changes are **sent automatically** (~1 second); the "kirim otomatis" (auto-send) checkbox turns that off.

**Deletions are undoable.** Deleting a widget, page or source doesn't raise a confirmation dialog — it
just happens, and a toast with an **Urungkan** (Undo) button stays up for 7 seconds.

**When a source fails**, a red badge appears top-right; clicking it jumps to the Data sources tab, where
every failing row has a **Coba lagi** (Retry) button. Application logs live under **Umum → Lihat log**.

**Conflict protection.** Each tab holds a config version (the file's mtime) and sends it along when
saving. If the file on the phone has changed from somewhere else, the server answers **409** and the page
asks whether to pull from the phone or overwrite — so a stale tab left open in another window can't
silently restore an old config. If the APK on the phone is updated while the page is open, a "this page is
out of date" banner appears.

## Concepts: source → widget → page

```jsonc
{
  "sources": {                       // where the numbers come from
    "batt": { "type": "device", "metric": "battery", "intervalSec": 10 }
  },
  "pages": [                         // pages rotate automatically, in this order
    { "name": "system", "cols": 3, "rows": 2,
      "disabled": false,             // true = keep the page but skip it on the phone
      "widgets": [                   // how the numbers are drawn
        { "type": "gauge", "title": "battery", "source": "batt", "path": "level", "unit": "%" }
      ] }
  ]
}
```

The config lives at `/sdcard/Android/data/id.zero.flipdash/files/config.json` and hot-reloads the moment
it changes. Lines starting with `//` are allowed as comments.

Top-level settings:

```jsonc
{
  "brightness": 0.35,            // 0..1
  "pageIntervalSec": 15,         // 0 = don't rotate pages
  "textScale": 1.15,             // 0.7–2.0 — size of the small text
  "rotate": 0,                   // 0/90/180/270
  "burnInShiftSec": 90,
  "cornerRadius": 16,            // omit to auto-detect
  "cornerClip": true,
  "schedule": { "from": "05:30", "to": "23:59", "mode": "dim" },   // dim | off
  "reclaim": true, "reclaimSec": 4,
  "staleFactor": 1,
  "style": "modern", "palette": "midnight",
  "configPort": 8099, "configToken": "",
  "startOnBoot": true
}
```

## Data source reference

| type | Fields | Yields |
|---|---|---|
| `device` | `metric` | an object of numbers from the phone itself |
| `sensor` | `sensor` | `{value, x, y, z, magnitude}` |
| `http` | `url`, `method`, `headers`, `basicAuth`, `body`, `format`, `regex`, `timeoutSec` | JSON / text |
| `shell` | `cmd`, `root`, `format`, `timeoutSec` | parsed stdout |
| `static` | `value` | as-is |

Every source also takes `intervalSec` and `disabled`.

**`device.metric`** — `battery` · `cpu` · `mem` · `net` · `storage` · `uptime` · `wifi` · `thermal`

**`sensor.sensor`** — `light` · `proximity` · `pressure` · `humidity` · `ambient_temp` · `accelerometer` ·
`gyroscope` · `magnetic` · `rotation` · `step_counter`. The Catalog tab lists only the ones the device
really has, each with its live reading.

**`format`** — `json` (http default) · `prom` (Prometheus: Uptime Kuma's `/metrics`, node_exporter,
AdGuard) · `text` (shell default) · `number` · `lines` · `kv`.

`prom` yields `{ "metric_name": [ { "<label>": "…", "value": 1.0 }, … ] }` — a natural fit for the
`status` widget.

**Time-aware URLs.** A URL may contain `{now}`, `{now_ms}` or `{now-48h}` (units `s`/`m`/`h`/`d`), filled
in at fetch time — required by APIs like Indodax that demand an explicit time range.

**Finding paths.** The "Data yang ditampilkan" (displayed data) field opens a searchable picker grouped by
source, each entry showing its current value. Every path is also visible via `./fd state`.

> How `thermal` is shaped: per-zone raw readings sit under `zones` (`therm.zones.cpu-0-0-usr`), and only
> `tempC` (the mean), `maxC` and `zoneCount` live at the root — otherwise this one source alone would
> contribute ~76 rows to the path list.

## Widget reference

`value` · `gauge` · `bar` · `spark` · `chart` · `candle` · `alarm` · `ntfy` · `status` · `list` · `text` ·
`clock` · `blank`

**Templates.** "+ Tambah widget" opens a searchable gallery of ready-made widgets — CPU gauge, battery,
RAM bar, storage, SoC temperature, download/upload, uptime, Wi-Fi, sensors, alarms, market charts — each
shown as a **live thumbnail drawn by the same engine the phone uses**, so what you see is what lands on
the screen. Picking one wires up the widget *and* creates the data source it needs; an equivalent source
that already exists is reused rather than duplicated, so installing "CPU gauge" twice never leaves you
with `cpu2`. Some entries are bundles that drop several widgets at once ("Papan sistem" = CPU + RAM +
battery). Templates whose sensor this phone doesn't have are hidden rather than left to fail silently.
"Mulai dari nol" at the bottom still gives you a bare widget of any type.

```jsonc
{ "type": "value", "title": "cpu",
  "source": "cpu", "path": "usage",       // or "value": "cpu.usage"
  "unit": "%", "decimals": 0,
  "format": "compact|bytes|duration|int",
  "scale": 1, "offset": 0,
  "sub": "ram {mem.usedPct:0}%",           // template: {path:decimals} or {path|format}
  "showSpark": true,
  "w": 2, "h": 1, "col": 0, "row": 1,      // col/row optional; widgets flow automatically
  "colorRules": [ { "gt": 85, "color": "bad" }, { "color": "accent" } ] }
```

- **`gauge` / `bar`** add `min` and `max`.
- **`spark`** draws history collected since the app started (`points`).
- **`chart`** draws a price series from an API: `index` (column, for array-of-array data), `field` (field
  name, for array-of-object data), `maxPoints`, `reverse`, `showChange`, `timeframe`, `timePath`.
- **`candle`** draws OHLC candles: `ohlc` (defaults to `[1,2,3,4]`), `maxPoints`, `reverse`. Two data
  shapes are handled automatically — array-of-array (klines) and an object of four parallel arrays
  (Yahoo). Use `w: 2`.
- **`status`** adds `nameKey`, `valueKey`, `upWhen`, `cols`, `filterKey`.
- **`list`** takes `items: [{label, value, unit, decimals, format, colorRules}]`.
- **`alarm`** shows the next alarm as a big clock, or `mode: "list"` for a list of all alarms
  (`count` rows, disabled ones dimmed and sorted last).
- **`ntfy`** shows the most recent ntfy message (`lines`).
- **`text`** takes `text` (which may interpolate `{path}`), `size`, `align`.
- **`clock`** takes `format` and `sub` (a date pattern or a `{…}` template).

Charts and candles show their **timeframe** in the top-right corner (e.g. `1j × 40`), derived from the
data's own timestamps rather than a hand-written label.

## Themes: style + palette

Two independent things you can freely mix, both under the **Umum** tab:

```jsonc
"style": "modern",                 // modern | pixel | terminal | minimal
"palette": "catppuccin-mocha",
"theme": { "accent": "#FF00AA" }   // optional per-colour override
```

**Style** controls how things are drawn: `modern` (gradient cards, curved lines, end dots), `pixel`
(hard corners, 18-block gauges, retro bar charts, Press Start 2P, anti-aliasing off), `terminal` (corner
brackets, CRT scanlines, VT323), `minimal` (flat and cheapest to draw).

**Palettes (12)** use the official values from well-established themes: `midnight` · `catppuccin-mocha` ·
`tokyo-night` · `nord` · `dracula` · `gruvbox` · `rose-pine` · `everforest` · `solarized` ·
`phosphor` (green CRT) · `amber` (amber CRT) · `neon`. The list is served by the phone at
`/palettes.json`, so the settings page and the phone can never disagree.

`"textScale"` (0.7–2.0, default 1.15) scales all the small text — titles, units, `list` rows, `sub` text.
Large numbers are excluded because they're already fitted to their cell. Small text auto-shrinks when it
doesn't fit, so raising the scale never causes collisions.

## Token & market charts

The **Chart token** tab: pick an exchange → search for the token → click a result → **Cek dulu** (test
first) → **Pasang chart** (install chart).

| Exchange | Coverage | Technical notes |
|---|---|---|
| **Binance** | 3,600+ crypto pairs | klines, columns 1–4, oldest→newest |
| **Indodax** | crypto priced **in rupiah** | time-aware URL, capitalised `Open/High/Low/Close` fields |
| **Bitget** | crypto | `data`, oldest→newest |
| **Bybit** | crypto | `result.list`, **reverse order** |
| **OKX** | crypto | `data`, **reverse order** |
| **Yahoo** | stocks, indices, forex (`BBCA.JK`, `^JKSE`, `USDIDR=X`) | four parallel arrays under `quote.0` |

All free, none requiring an API key. Search adapts per exchange: those that publish a symbol list are
filtered locally (prefix matches ranked first), while Yahoo uses its own search API — typing `BBCA` yields
`BBCA.JK — Bank Central Asia Tbk · Jakarta`.

**Cek dulu** fetches once through the phone and reports the candle count, the last price, and the exact
URL used — so a wrong symbol surfaces before you install it. **Cari di semua bursa** (search all
exchanges) sweeps all six lists at once when a token isn't in the currently selected exchange.

An **already-installed** chart/candle widget can be repointed at a different token via the **Ganti
token…** (change token) button in its settings panel; the technical fields (path, OHLC columns, data
order) follow the new exchange automatically.

## ntfy.sh notifications

Subscribes over a **streaming connection** rather than polling, so messages arrive instantly.

```jsonc
"ntfy": {
  "enabled": true,
  "server": "https://ntfy.sh",
  "topics": ["flipdash-secret-123", "home-monitoring"],
  "token": "",                     // optional, for protected topics
  "sound": true, "vibrate": true,
  "minPriority": 1,                // only chime at or above this priority
  "popupSec": 20,                  // 0 = never show the popup
  "keep": 20
}
```

When a message arrives the phone **chimes and vibrates**, then **the message takes over the whole screen**
for `popupSec` seconds. Title and body are **centred** and set as large as possible — starting around
22 px and shrinking until the whole message fits. The border colour follows priority: blue (≤3), yellow
(4), red (5). One tap dismisses it early. Once the popup clears, the `ntfy` widget keeps the last message.

The same data is available as an ordinary source: `ntfy.last.title`, `ntfy.last.message`, `ntfy.count`,
`ntfy.status`, `ntfy.topics`.

Each topic gets its own row with a status light, a **Tes** (test) button, and a delete button.

```bash
curl -d "Disk almost full" -H "Title: zeroserver" -H "Priority: 4" -H "Tags: warning" \
  https://ntfy.sh/<topic>
```

> **Gotcha:** ntfy.sh rate-limits *publishing* per IP per day; subscribing is unlimited. To test without
> burning quota there's `tools-mockntfy.py` — a protocol stand-in (`GET /<topic>/json` streaming +
> `POST /<topic>`); just point `ntfy.server` at your computer's IP.

## Alarms

A real alarm, not a countdown display: it plays through the **alarm** audio stream (so it is still
audible when the ringer is silenced), vibrates in a repeating pattern, turns the screen on, and **takes
the cover screen back even if the dashboard has been released to SamSprung**. It stops only when snoozed
or dismissed.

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

When it goes off, the cover screen is taken over by the current time in the alert colour, the alarm's
label, and two large buttons — **TUNDA** (snooze) on the left, **MATIKAN** (dismiss) on the right. Taps
anywhere else are deliberately ignored, so a knock in your pocket can't silence it. The same two actions
are available from the settings page and over HTTP:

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

## Screen modes & rotation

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

**Rotation** (`"rotate"`, buttons for 0°/90°/180°/270°) rotates the dashboard's contents, not Android's
orientation — so it still works with the display locked to landscape. At 90°/270° the layout is recomputed
in a 260×512 space and touch coordinates are rotated to match.

When you pick "main only" or "half-opened", or turn the screen off, the watchdog **deliberately stops**
throwing the dashboard onto the cover screen — otherwise the two would fight every 15 seconds.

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
page all keep running — so the data is already current when it comes back.

> The handover only works if FlipDash genuinely calls `finish()` first. Launching SamSprung while FlipDash
> is still in the foreground just yields "task brought to front" and nothing happens.

## Monitoring other servers

A real example: **zeroserver** (Linux, 12 cores, 25 GB RAM) already runs **node_exporter** on port 9100,
so its metrics can be scraped without installing anything there.

The catch is that node_exporter reports CPU as a **cumulative counter**, not a percentage — one scrape
isn't enough. `tools-zeroserver.sh` (installed on the phone as `/data/adb/flipdash/zeroserver.sh`) scrapes
twice and divides the delta by **the server's own clock delta**, rather than assuming the gap was exactly
1 second — that assumption makes CPU read 0% forever (the real gap is 1.2–1.8 s across a relay).

Push the script to the phone, then point a `shell` source at it — the node_exporter address is passed as
an argument, so the script itself stores no address at all:

```bash
adb push tools-zeroserver.sh /sdcard/zeroserver.sh
adb shell su -c 'mkdir -p /data/adb/flipdash && cp /sdcard/zeroserver.sh /data/adb/flipdash/ && chmod 755 /data/adb/flipdash/zeroserver.sh'
```

```jsonc
"zero": { "type": "shell", "root": true, "format": "json", "intervalSec": 30,
          "cmd": "sh /data/adb/flipdash/zeroserver.sh http://10.0.0.5:9100/metrics" }
```

It outputs `cpuPct`, `cores`, `load1`, `loadPct`, `ramPct`, `ramUsedGb`, `ramTotalGb`, `diskPct`,
`diskFreeGb`, `uptimeSec`, `suhuC` (temperature °C). For additional servers, just copy the source entry
with a different address.

If the server goes down, `curl` fails → the source errors → every widget on that page gets a red dot and
dims, so you notice without needing a separate "status" widget.

## Behaviour worth knowing

**Stale data.** A number that has stopped updating is more dangerous than a number that's missing: it
looks fine while lying to you. If a source fails to refresh for **3× its interval** (minimum 60 seconds),
widgets fed by it are dimmed, their titles turn yellow, and a yellow dot appears in the corner — the last
value is still shown. Shift the threshold with `"staleFactor"` (0.5–10). Sources that genuinely error out
get a red dot instead.

**Pages: order, and on/off.** Rotation follows the order of the `pages` array; drag a page by its handle
in the sidebar to move it (or focus the handle and press ↑/↓). Each page also has a switch. Turning one
off sets `"disabled": true`, which keeps the page — you can still open and edit it in the settings page —
while the phone skips it entirely: it's dropped from auto-rotation, from left/right taps, and from the
page dots in the status bar. **Empty pages are skipped the same way**, since both would otherwise leave
the cover screen blank for a full cycle; the page list marks them "kosong" (empty).

An explicit `POST /page` still jumps to a disabled page, since that's a direct request — it just won't
survive the next rotation tick. If every page ends up off, the screen says so rather than going blank.

**A widget that doesn't fit isn't drawn at all** — the grid layout skips it silently. The settings page
handles this for you (growing the row count or creating a new page), but if you write config by hand,
check `cols × rows` against your widget count yourself.

**Rounded corners.** The Z Flip 3's cover panel isn't a perfect rectangle, so the canvas is clipped to
that shape **and** contents are inset by `0.293 × radius` — the safe distance that keeps a rectangle fully
inside a rounded one. The system doesn't report a radius for display 1, so 6% of the short edge is assumed;
the **Lengkungan sudut layar** (corner radius) slider on the Umum tab lets you match it by eye.

**Burn-in protection.** A pure black background, low brightness, the whole frame shifted 2 px every 90
seconds, and outside the `schedule` hours the screen becomes a dim clock that wanders around.

**On-screen controls:**

| Gesture | Effect |
|---|---|
| Tap left / right | previous / next page |
| Tap centre | pause / resume auto-rotation |
| Long-press ~1 s | open the menu: exit · pause 10 min · refresh · cancel |
| Tap during a notification | dismiss the popup |

## The `fd` script

```bash
./fd deploy              # build + install + launch on the cover screen
./fd build|install|start|stop
./fd ui [tab]            # open the settings page (e.g. ./fd ui katalog)
./fd shot [file]         # screenshot the cover screen
./fd cover on|off|fold   # force both displays on, for testing
./fd config get|put|reset
./fd state               # every source value plus the paths you can use
./fd log                 # last 40 log lines
./fd doctor              # process, display 1, config server, last crash
./fd autostart install|remove
```

Environment variables: `FLIPDASH_SERIAL` (adb serial), `FLIPDASH_HOST`, `FLIPDASH_PORT` — or put them in
`.fdrc`.

## HTTP endpoints

| Endpoint | Purpose |
|---|---|
| `GET /` | the settings page |
| `GET/POST /config.json` | read / write config (POST rejects malformed JSON and stale versions) |
| `GET /state.json` | every source value + data age + errors + display info + current page index + alarm state + build id |
| `GET /catalog.json` | detected sensors (with live readings) + phone metrics + root status |
| `GET /palettes.json` | the palette & style list |
| `POST /probe` | run one source definition once (used by the "test first" button) |
| `POST /refresh` · `POST /relaunch` | fetch now · throw the dashboard onto the cover screen |
| `POST /page` | jump to a page (`{"index":3}`); answers with the page actually showing |
| `POST /alarm` | `{"action":"snooze"\|"dismiss"\|"test","index":0}` |
| `POST /display` | change screen mode (`{"mode":"cover"}`); empty body = read current state |
| `POST /exit` | exit/pause the dashboard (`{"minutes":10}`) |
| `POST /ntfy-test` | send a test message to a topic |
| `GET /log.txt` | last 200 log lines |
| `GET /fonts/…` | the bundled fonts (used by the preview so it matches the phone exactly) |
| `GET /health` | `ok` |

Setting `"configToken": "secret"` enables a password; append `?t=secret` to the URL.

## Code layout

```
app/src/main/java/id/zero/flipdash/
  DashActivity.kt   the activity on display 1: window flags, 1 s ticker, day/night schedule
  DashView.kt       all drawing: top bar, grid, ntfy popup, menu, rotation, touch
  Widgets.kt        one function per widget type + stale-data detection
  Skin.kt           drawing styles (modern/pixel/terminal/minimal) + theme fonts
  Dc.kt             draw context: fonts, box-fitted text sizes, shape helpers
  Palettes.kt       12 palettes + 4 styles, served to the settings page
  Screen.kt         screen corner-radius detection
  DashService.kt    foreground service, wakelock, watchdog, "released" state
  Engine.kt         the data-fetch scheduler
  Sources.kt        http / shell / device / sensor / static + time-aware URLs + prom parser
  DeviceMetrics.kt  battery, cpu, ram, network, storage, uptime, wifi, thermal
  SensorHub.kt      physical sensors (+ probing every sensor for the catalog)
  Store.kt          last value per source + history for sparklines
  Ntfy.kt           streaming subscription, sound/vibration, popup
  Alarms.kt         alarm schedule, ringing/snooze state, alarm-stream audio
  Displays.kt       phone screen modes + rotation
  ConfigServer.kt   the tiny HTTP server: settings page + API
  Cfg.kt            config load/save, hot reload, colour resolution
  Fmt.kt  Log.kt  Shell.kt  BootReceiver.kt
app/src/main/assets/
  editor.html       the settings page (~2,600 lines, no framework)
  default_config.json
  fonts/            Fira Sans/Code (settings page), Press Start 2P & VT323 (themes)
tools-zeroserver.sh   node_exporter metrics collector
tools-mockntfy.py     a mock ntfy server for testing
fd                    the control script you run from your computer
docs/img/             the screenshots in this README (cover-*.png come from `./fd shot`)
```

> **Important when changing how widgets look:** the preview in `editor.html` is a **second
> implementation** of the drawing engine (JavaScript, entirely separate from the Kotlin). Change
> `Widgets.kt`/`Skin.kt` and you must change its counterpart in `editor.html` too — otherwise the preview
> lies to you.

## Development

```bash
./gradlew :app:assembleDebug        # build
```

The settings page is tested by **driving a real Chrome** over the DevTools Protocol, not by calling its
functions directly. That matters: the "text fields only accept one character" bug (a re-render stealing
focus on every keystroke) is invisible to a test that just calls functions through `Runtime.evaluate`.

Two checks worth running whenever you touch `editor.html`:

1. **Smoke test** — open every tab over CDP and catch `Runtime.exceptionThrown`.
2. **Horizontal overflow** — at a 390 px viewport, no tab's `scrollWidth` may exceed its `clientWidth`.
   This one has already caught a regression in the Data sources table.

## Device-specific notes

- **Cover-screen screenshots need the physical id** `4630947232161729155`; `-d 1` fails with `Status: -2`.
  When the phone isn't folded the cover is off and you get a black image — run `./fd cover on` first, and
  **don't forget `./fd cover off`** afterwards or you'll leave the phone stuck in folded mode.
- **Android's regex engine (ICU) rejects unescaped `}` and `]`** even though a normal JVM accepts them.
  `Regex("\\{([^}]+)}")` crashes the app in `<clinit>`. Always write `\\{…\\}` and `\\]`.
- **Text must be fitted to ink height**, not to the nominal font size — pixel fonts don't have the internal
  leading that sans fonts do. Use `Dc.fitBox()` / `Dc.baselineFor()`.
- **A 270° arc is `2r` wide but only `1.707r` tall** — deriving the radius from cell width alone gives you
  squashed gauges.
- Android 12+'s phantom process killer is permanently disabled on this phone; without that, background
  services die within hours.

## Security

- **The settings page binds to `0.0.0.0:8099` with no authentication**, and `shell` sources can run with
  `root: true` — meaning anyone on the same network can execute root commands via the config. Set
  `"configToken"`, or disable `"configServer"`, on any network you don't trust.
- **ntfy.sh topics are public** — anyone who knows the name can read your notifications and push messages
  to your screen. Use a random name (the "+ topic acak" button), an access token, or your own ntfy server.
- Root is pre-granted to the app's uid in `magisk.db`; revoking it stops the dashboard from being able to
  claim the cover screen.

## License

FlipDash's code is **MIT** — see [LICENSE](LICENSE).

### Third party

Fonts are bundled under `app/src/main/assets/fonts/`, all under the **SIL Open Font License 1.1** (the
license texts ship alongside them):

- **Fira Sans** & **Fira Code** — the settings page
- **Press Start 2P** — the `pixel` style
- **VT323** — the `terminal` style

Palette colour values come from their respective theme projects (Catppuccin, Nord, Dracula, Gruvbox,
Tokyo Night, Rosé Pine, Everforest, Solarized). Navigation icons follow the [Lucide](https://lucide.dev)
style (ISC), written inline as SVG.
