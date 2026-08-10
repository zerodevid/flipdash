# Token & market charts

[← Documentation index](README.md)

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

The resulting widgets are ordinary [`chart` / `candle` widgets](widgets.md) fed by an ordinary
[`http` source](data-sources.md) — the tab just writes them for you.
