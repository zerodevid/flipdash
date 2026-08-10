# ntfy.sh notifications

[← Documentation index](README.md)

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

Each topic gets its own row under **Alarm & notifikasi** with a status light, a **Tes** (test) button, and
a delete button.

## Publishing

```bash
curl -d "Disk almost full" -H "Title: zeroserver" -H "Priority: 4" -H "Tags: warning" \
  https://ntfy.sh/<topic>
```

> **Gotcha:** ntfy.sh rate-limits *publishing* per IP per day; subscribing is unlimited. To test without
> burning quota there's `tools-mockntfy.py` — a protocol stand-in (`GET /<topic>/json` streaming +
> `POST /<topic>`); just point `ntfy.server` at your computer's IP.

**Topics are public** unless you use a token or your own server — see [security](security.md).
