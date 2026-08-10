# Monitoring other servers

[← Documentation index](README.md)

A real example: **zeroserver** (Linux, 12 cores, 25 GB RAM) already runs **node_exporter** on port 9100,
so its metrics can be scraped without installing anything there.

<p align="center">
  <img src="img/cover-zeroserver.png" width="512" alt="A page monitoring a remote Linux server: CPU and RAM gauges, temperature, disk bar, uptime, RAM used">
</p>

The catch is that node_exporter reports CPU as a **cumulative counter**, not a percentage — one scrape
isn't enough. `tools-zeroserver.sh` (installed on the phone as `/data/adb/flipdash/zeroserver.sh`) scrapes
twice and divides the delta by **the server's own clock delta**, rather than assuming the gap was exactly
1 second — that assumption makes CPU read 0% forever (the real gap is 1.2–1.8 s across a relay).

Push the script to the phone, then point a [`shell` source](data-sources.md) at it — the node_exporter
address is passed as an argument, so the script itself stores no address at all:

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

## Other approaches

- **Uptime Kuma** — an `http` source in `prom` format against its `/metrics`, drawn with the `status`
  widget.
- **AdGuard Home** and anything else exposing Prometheus metrics — same pattern.
- **Anything with a JSON API** — an `http` source plus a JSON path; use `shell` when the data needs
  massaging first.
