# The `fd` script & HTTP API

[← Documentation index](README.md)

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
`.fdrc`. See [install](install.md).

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

Setting `"configToken": "secret"` enables a password; append `?t=secret` to the URL. See
[security](security.md).
