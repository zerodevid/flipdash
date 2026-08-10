package id.zero.flipdash.render.widget

import android.graphics.Typeface
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Fmt
import id.zero.flipdash.core.Store
import id.zero.flipdash.render.Dc
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything a widget needs before it can draw anything: where its number comes from, how it is
 * scaled, coloured and formatted, and how a price series is dug out of whatever an exchange sent.
 */

internal fun sourceIdOf(w: JSONObject): String? =
    Cfg.widgetSpec(w)?.let { Store.splitPath(it).firstOrNull() }

internal fun numOf(w: JSONObject): Double? = Store.num(Cfg.widgetSpec(w))

internal fun scaled(w: JSONObject, v: Double): Double =
    v * w.optDouble("scale", 1.0) + w.optDouble("offset", 0.0)

/** `colorRules: [{"gt": 85, "color": "bad"}, {"lt": 20, "color": "good"}]`, first match wins. */
internal fun colorFor(w: JSONObject, v: Double?): Int {
    val rules = w.optJSONArray("colorRules")
    if (rules != null && v != null) {
        for (i in 0 until rules.length()) {
            val r = rules.optJSONObject(i) ?: continue
            val ok = (!r.has("gt") || v > r.optDouble("gt")) &&
                    (!r.has("lt") || v < r.optDouble("lt")) &&
                    (!r.has("eq") || v == r.optDouble("eq"))
            if (ok) return Cfg.color(r.optString("color"), "fg")
        }
    }
    return Cfg.color(w.optString("color").ifEmpty { null }, "fg")
}

// Android's ICU regex engine rejects a bare '}', so both braces stay escaped.
private val tpl = Regex("\\{([^}]+)\\}")

/** "{net.rxKbps:0} kb/s" or "{stor.data.usedGb|bytes}". */
internal fun template(s: String): String = tpl.replace(s) { m ->
    var body = m.groupValues[1]
    var format: String? = null
    var decimals = 1
    val bar = body.indexOf('|')
    if (bar >= 0) { format = body.substring(bar + 1); body = body.substring(0, bar) }
    val colon = body.lastIndexOf(':')
    if (colon >= 0 && body.substring(colon + 1).toIntOrNull() != null) {
        decimals = body.substring(colon + 1).toInt(); body = body.substring(0, colon)
    }
    val n = Store.num(body)
    if (n != null) Fmt.apply(n, format, decimals) else (Store.str(body) ?: "—")
}

internal fun ellipsize(dc: Dc, s: String, maxW: Float, size: Float, tf: Typeface): String {
    if (dc.measure(s, size, tf) <= maxW) return s
    var out = s
    while (out.length > 1 && dc.measure("$out…", size, tf) > maxW) out = out.dropLast(1)
    return "$out…"
}

/** The number as it will be printed, plus the number itself for the colour rules. */
internal fun valueText(w: JSONObject): Pair<String, Double?> {
    val raw = numOf(w)
    return if (raw == null) {
        val s = Store.str(Cfg.widgetSpec(w))
        (w.optString("fallback").ifEmpty { s ?: "—" }) to null
    } else {
        val v = scaled(w, raw)
        Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0)) to v
    }
}

/** Angka tunggal yang sudah diskala dan diformat, dengan satuannya menempel. */
internal fun numberWithUnit(w: JSONObject, v: Double?): String =
    if (v == null) "—" else
        Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0)) + w.optString("unit")

/** Nilai yang sudah diskala terhadap `min`/`max`, siap dipakai gauge dan bar. */
internal fun fraction(w: JSONObject, v: Double?): Float {
    val min = w.optDouble("min", 0.0)
    val max = w.optDouble("max", 100.0)
    return if (v == null || max <= min) 0f else ((v - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
}

/**
 * Deret harga dari API: array angka, array-of-array (klines Binance, ambil `index`), atau
 * array-of-object (ambil `field`). Nilai null dilewati — Yahoo menyisipkannya saat pasar tutup.
 */
internal fun series(w: JSONObject): List<Float> {
    val arr = Store.resolve(Cfg.widgetSpec(w)) as? JSONArray ?: return emptyList()
    val index = w.optInt("index", 4)
    val field = w.optString("field").ifEmpty { "close" }
    val out = ArrayList<Float>(arr.length())
    for (i in 0 until arr.length()) {
        val n = when (val e = arr.opt(i)) {
            is JSONArray -> Store.toNum(e.opt(index))
            is JSONObject -> Store.toNum(e.opt(field)) ?: field(e, field)
            else -> Store.toNum(e)
        }
        if (n != null && !n.isNaN()) out.add(n.toFloat())
    }
    if (w.optBoolean("reverse", false)) out.reverse()
    val max = w.optInt("maxPoints", 60).coerceIn(2, 400)
    return if (out.size > max) out.subList(out.size - max, out.size) else out
}

/** Timestamp deret: kolom `timeIndex` pada klines, atau array terpisah lewat `timePath`. */
internal fun timestamps(w: JSONObject): List<Double> {
    val tp = w.optString("timePath")
    if (tp.isNotEmpty()) {
        val arr = Store.resolve(tp) as? JSONArray ?: return emptyList()
        return (0 until arr.length()).mapNotNull { Store.toNum(arr.opt(it)) }
    }
    val v = Store.resolve(Cfg.widgetSpec(w)) as? JSONArray ?: return emptyList()
    val ti = w.optInt("timeIndex", 0)
    val out = ArrayList<Double>()
    for (i in 0 until v.length()) {
        when (val e = v.opt(i)) {
            is JSONArray -> Store.toNum(e.opt(ti))?.let { out.add(it) }
            is JSONObject -> (field(e, "time") ?: Store.toNum(e.opt("Time")))?.let { out.add(it) }
            else -> Unit
        }
    }
    if (w.optBoolean("reverse", false)) out.reverse()
    return out
}

/**
 * "1j × 40" — jarak antar titik dikali jumlah titik yang benar-benar digambar. Diturunkan dari
 * data supaya tidak bisa berbohong; `"timeframe"` di config menimpanya kalau perlu.
 */
internal fun timeframeLabel(w: JSONObject): String? {
    val type = w.optString("type")
    if (type != "chart" && type != "candle") return null
    val count = if (type == "candle") candles(w).size else series(w).size
    if (count < 2) return null
    w.optString("timeframe").takeIf { it.isNotEmpty() }?.let { return "$it × $count" }
    val ts = timestamps(w)
    if (ts.size < 2) return null
    var ms = ts[1] - ts[0]
    if (ms <= 0) return null
    if (ts[0] < 1e11) ms *= 1000.0          // Yahoo memakai detik, Binance milidetik
    val unit = when {
        ms < 3_600_000 -> "${Math.round(ms / 60_000)}m"
        ms < 86_400_000 -> "${Math.round(ms / 3_600_000)}j"
        else -> "${Math.round(ms / 86_400_000)}h"
    }
    return "$unit × $count"
}

internal class Candle(val o: Float, val h: Float, val l: Float, val c: Float)

/** Nama field OHLC berbeda-beda antar bursa: `open`, `Open`, `o`. */
internal fun field(o: JSONObject, name: String): Double? =
    Store.toNum(o.opt(name))
        ?: Store.toNum(o.opt(name.replaceFirstChar { it.uppercase() }))
        ?: Store.toNum(o.opt(name.take(1)))
        ?: Store.toNum(o.opt(name.take(1).uppercase()))

/**
 * OHLC dari dua bentuk yang umum: array-of-array (klines Binance, kolom 1..4) dan objek berisi
 * empat array sejajar (Yahoo Finance: `quote.0` punya open/high/low/close masing-masing array).
 */
internal fun candles(w: JSONObject): List<Candle> {
    val v = Store.resolve(Cfg.widgetSpec(w))
    val out = ArrayList<Candle>()
    val cols = w.optJSONArray("ohlc")
    val io = cols?.optInt(0) ?: 1; val ih = cols?.optInt(1) ?: 2
    val il = cols?.optInt(2) ?: 3; val ic = cols?.optInt(3) ?: 4

    fun add(o: Double?, h: Double?, l: Double?, c: Double?) {
        if (o == null || h == null || l == null || c == null) return
        if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) return
        out.add(Candle(o.toFloat(), h.toFloat(), l.toFloat(), c.toFloat()))
    }
    when (v) {
        is JSONArray -> for (i in 0 until v.length()) when (val e = v.opt(i)) {
            is JSONArray -> add(Store.toNum(e.opt(io)), Store.toNum(e.opt(ih)),
                Store.toNum(e.opt(il)), Store.toNum(e.opt(ic)))
            is JSONObject -> add(field(e, "open"), field(e, "high"),
                field(e, "low"), field(e, "close"))
            else -> Unit
        }
        is JSONObject -> {
            val o = v.optJSONArray("open"); val h = v.optJSONArray("high")
            val l = v.optJSONArray("low"); val c = v.optJSONArray("close")
            if (o != null && h != null && l != null && c != null) {
                val n = minOf(o.length(), h.length(), l.length(), c.length())
                for (i in 0 until n) add(Store.toNum(o.opt(i)), Store.toNum(h.opt(i)),
                    Store.toNum(l.opt(i)), Store.toNum(c.opt(i)))
            }
        }
        else -> Unit
    }
    // Bybit & OKX mengirim data terbaru lebih dulu
    if (w.optBoolean("reverse", false)) out.reverse()
    val max = w.optInt("maxPoints", 40).coerceIn(2, 200)
    return if (out.size > max) out.subList(out.size - max, out.size) else out
}
