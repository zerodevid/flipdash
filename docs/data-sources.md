# Data sources

[← Documentation index](README.md)

A source fetches data on an interval and stores the result; [widgets](widgets.md) read values out of it by
JSON path.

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

## Formats

**`format`** — `json` (http default) · `prom` (Prometheus: Uptime Kuma's `/metrics`, node_exporter,
AdGuard) · `text` (shell default) · `number` · `lines` · `kv`.

`prom` yields `{ "metric_name": [ { "<label>": "…", "value": 1.0 }, … ] }` — a natural fit for the
`status` widget.

## Time-aware URLs

A URL may contain `{now}`, `{now_ms}` or `{now-48h}` (units `s`/`m`/`h`/`d`), filled in at fetch time —
required by APIs like Indodax that demand an explicit time range.

## Finding paths

The "Data yang ditampilkan" (displayed data) field opens a searchable picker grouped by source, each entry
showing its current value. Every path is also visible via `./fd state`.

> How `thermal` is shaped: per-zone raw readings sit under `zones` (`therm.zones.cpu-0-0-usr`), and only
> `tempC` (the mean), `maxC` and `zoneCount` live at the root — otherwise this one source alone would
> contribute ~76 rows to the path list.

## Testing a source

`POST /probe` runs one source definition once without saving it — that's what the **Cek dulu** (test
first) buttons in the settings page use, so a wrong URL or symbol surfaces before you install it.

---

See also: [monitoring other servers](monitoring-servers.md) for a worked `shell` + node_exporter example.
