# The settings page

[← Documentation index](README.md)

Served by the phone at `http://<phone-ip>:8099/` — open it from a computer, a tablet, or another phone on
the same network. `./fd ui [tab]` opens it for you.

It runs in **Indonesian or English** — the tab names below are given in both. The setting lives on the
**Umum** (General) tab and covers the phone too; see [Language](language.md).

| Tab | What's in it |
|---|---|
| **Layar** (Screen) | A 512×260 preview that draws exactly what the phone draws. Click a cell to configure that widget; click a dashed cell to add one; drag to swap positions. The page list in the sidebar reorders by dragging, and each page has an on/off switch |
| **Katalog** (Catalog) | Every sensor and metric **actually detected on the phone**, each with its current reading, plus ready-made service presets |
| **Chart token** (Token charts) | Search 6 exchanges for a token or stock, test it, then install it — see [charts](charts.md) |
| **Alarm & notifikasi** | [Alarms](alarms.md) and [ntfy.sh](notifications.md) subscriptions: topic list, sound, vibration, popup duration |
| **Sumber data** (Data sources) | Every source: status light, last value, interval, and Edit/Delete/Retry buttons |
| **Umum** (General) | [Language](language.md), phone screen mode, rotation, brightness, text size, night schedule, theme, system |
| **JSON** | Expert mode — every other tab is really just writing this file |

## Tab by tab

<p align="center">
  <img src="img/ui-layar.png" width="900" alt="The Layar tab: a live 512x260 preview of the cover screen, a draggable page list with on/off switches in the sidebar, and a text-size slider">
</p>

**Layar** (Screen) — the preview is drawn by the same engine the phone uses, at 1:1. Click a cell to
configure that widget, drag to swap positions, drag a page in the sidebar to reorder it, flip its switch
to skip it (`server` is off here). The footer counts data sources: *20 running · 0 errors · 3 dead*.

<p align="center">
  <img src="img/ui-katalog.png" width="900" alt="The Katalog tab listing physical sensors and phone metrics, each card showing its live reading and buttons to use it">
</p>

**Katalog** (Catalog) — everything this phone can actually measure, read live off the device with its
current value, so you never guess whether a sensor exists. "Pakai + taruh di layar" (use + put on screen)
creates the source *and* the widget in one click.

<p align="center">
  <img src="img/ui-data.png" width="900" alt="The Sumber data tab: a table of data sources with status dots, type, current JSON value, and interval">
</p>

**Sumber data** (Data sources) — every source with a status light, its raw current value, and its
interval. A failing source turns its dot red and grows a **Coba lagi** (Retry) button.

<p align="center">
  <img src="img/ui-chart.png" width="900" alt="The Chart token tab: exchange picker, symbol search over 3683 Binance symbols, interval and candle-count fields">
</p>

**Chart token** — search 6 exchanges (3,683 symbols on Binance alone), **Cek dulu** (test first) fetches
once through the phone so a wrong symbol surfaces before you install it.

<p align="center">
  <img src="img/ui-umum.png" width="900" alt="The Umum tab: phone screen mode buttons, rotation, release-to-SamSprung buttons, brightness, page interval, text size, night schedule, corner radius">
</p>

**Umum** (General) — the [language](language.md) of the page and the phone, [screen modes and
rotation](screen-modes.md) (both root-backed), handing the screen over to SamSprung, brightness, rotation
interval, text scale, the night schedule, and the corner-radius slider.

## Design

The interface uses a **dark console, data-dense** design system: a slate-950 background with layered
surfaces, blue reserved for actions and yellow/green/red reserved for status, and **Fira Sans + Fira Code**
typography bundled into the APK (~64 KB) and served from the phone under `/fonts/` — so the page looks
right with no internet at all. Icons are SVG, never emoji.

## Shortcuts

`⌘K` / `Ctrl+K` opens **search & commands**: one box to jump to any tab, page, widget or data source, or
to run a command (change screen mode, rotate, refresh, exit, switch language, view the log). `⌘S` saves ·
`⌘Z` undoes · `Esc` closes a dialog.

## Saving, undo, and errors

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
