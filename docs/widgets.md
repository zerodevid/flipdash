# Widgets

[← Documentation index](README.md)

`value` · `gauge` · `bar` · `spark` · `chart` · `candle` · `alarm` · `ntfy` · `status` · `list` · `text` ·
`clock` · `blank`

## Templates

"+ Tambah widget" opens a searchable gallery of ready-made widgets — CPU gauge, battery, RAM bar, storage,
SoC temperature, download/upload, uptime, Wi-Fi, sensors, alarms, market charts — each shown as a **live
thumbnail drawn by the same engine the phone uses**, so what you see is what lands on the screen. Picking
one wires up the widget *and* creates the data source it needs; an equivalent source that already exists is
reused rather than duplicated, so installing "CPU gauge" twice never leaves you with `cpu2`. Some entries
are bundles that drop several widgets at once ("Papan sistem" = CPU + RAM + battery). Templates whose
sensor this phone doesn't have are hidden rather than left to fail silently. "Mulai dari nol" at the
bottom still gives you a bare widget of any type.

## Common fields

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

## Per-type fields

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
data's own timestamps rather than a hand-written label. Pointing one at an exchange is covered in
[token & market charts](charts.md).

---

A widget that doesn't fit its page grid [isn't drawn at all](behaviour.md).
