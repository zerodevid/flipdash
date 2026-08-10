# Configuration

[← Documentation index](README.md)

A single JSON file is the source of truth. The [settings page](settings-page.md) only ever writes that
file; the phone watches it for changes and redraws without restarting.

The config lives at `/sdcard/Android/data/id.zero.flipdash/files/config.json` and hot-reloads the moment
it changes. Lines starting with `//` are allowed as comments.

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

- A **source** fetches data on an interval — see [data sources](data-sources.md).
- A **widget** draws one value from a source — see [widgets](widgets.md).
- A **page** is a `cols × rows` grid of widgets. Pages rotate on a timer.

## Top-level settings

```jsonc
{
  "lang": "id",                  // id | en — page + phone, see language.md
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

`style` and `palette` are covered in [themes](themes.md); `staleFactor`, `cornerRadius` and
`burnInShiftSec` in [behaviour worth knowing](behaviour.md); `configToken` in [security](security.md).

Two more top-level blocks have their own documents: `ntfy` ([notifications](notifications.md)) and
`alarms` ([alarms](alarms.md)).

## Editing by hand

`./fd config get|put|reset` pulls, pushes and resets the file, and the **JSON** tab in the settings page
edits it in place. Note that [a widget that doesn't fit its grid isn't drawn at all](behaviour.md) — the
settings page prevents that for you, hand-written config doesn't.
