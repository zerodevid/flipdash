# Behaviour worth knowing

[← Documentation index](README.md)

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

## On-screen controls

| Gesture | Effect |
|---|---|
| Tap left / right | previous / next page |
| Tap centre | pause / resume auto-rotation |
| Long-press ~1 s | open the menu: exit · pause 10 min · refresh · cancel |
| Tap during a notification | dismiss the popup |
