package id.zero.flipdash

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date

object Widgets {

    // ---- config helpers ---------------------------------------------------------

    /** A widget points at data either as `"value": "src.path"` or `"source"` + `"path"`. */
    fun specOf(w: JSONObject): String? {
        w.optString("value").takeIf { it.isNotEmpty() }?.let { return it }
        val src = w.optString("source").takeIf { it.isNotEmpty() } ?: return null
        val path = w.optString("path")
        return if (path.isEmpty()) src else "$src.$path"
    }

    private fun sourceIdOf(w: JSONObject): String? =
        specOf(w)?.let { Store.splitPath(it).firstOrNull() }

    private fun numOf(w: JSONObject): Double? = Store.num(specOf(w))

    private fun scaled(w: JSONObject, v: Double): Double =
        v * w.optDouble("scale", 1.0) + w.optDouble("offset", 0.0)

    /** `colorRules: [{"gt": 85, "color": "bad"}, {"lt": 20, "color": "good"}]`, first match wins. */
    private fun colorFor(w: JSONObject, v: Double?): Int {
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
    fun template(s: String): String = tpl.replace(s) { m ->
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

    private fun ellipsize(dc: Dc, s: String, maxW: Float, size: Float, tf: android.graphics.Typeface): String {
        if (dc.measure(s, size, tf) <= maxW) return s
        var out = s
        while (out.length > 1 && dc.measure("$out…", size, tf) > maxW) out = out.dropLast(1)
        return "$out…"
    }

    // ---- entry point ------------------------------------------------------------

    fun draw(dc: Dc, r: RectF, w: JSONObject, selected: Boolean = false) {
        val flat = w.optBoolean("flat", false)
        if (!flat) Skin.panel(dc, r, selected)

        val pad = dc.sp(6f)
        val inner = RectF(r.left + pad, r.top + pad, r.right - pad, r.bottom - pad)

        val srcId = sourceIdOf(w)
        val err = srcId?.let { Store.metaOf(it).error }
        val basi = srcId != null && err == null && isStale(srcId)
        val titleColor = when {
            err != null -> Cfg.color("bad")
            basi -> Cfg.color("warn")
            else -> Cfg.color("dim")
        }

        var top = inner.top
        val title = w.optString("title")
        val corner = timeframeLabel(w)
        val ts = dc.sp(10.5f)
        val cornerW = if (corner == null) 0f else dc.measure(corner, ts, dc.label) + dc.sp(5f)
        if (title.isNotEmpty()) {
            dc.text(
                ellipsize(dc, title.uppercase(I18n.locale()), inner.width() - cornerW, ts, dc.label),
                inner.left, inner.top + ts, ts, titleColor, spacing = Skin.titleSpacing()
            )
            top = inner.top + ts + dc.sp(3f)
        }
        if (corner != null) {
            dc.textFit(corner, inner.right, inner.top + ts, ts, inner.width() * 0.45f,
                Cfg.color("dim"), Paint.Align.RIGHT)
            if (title.isEmpty()) top = inner.top + ts + dc.sp(3f)
        }
        val body = RectF(inner.left, top, inner.right, inner.bottom)

        when (w.optString("type", "value")) {
            "value" -> drawValue(dc, body, w)
            "gauge" -> drawGauge(dc, body, w)
            "bar" -> drawBar(dc, body, w)
            "spark" -> drawSpark(dc, body, w)
            "chart" -> drawChart(dc, body, w)
            "candle" -> drawCandle(dc, body, w)
            "ntfy" -> drawNtfy(dc, body, w)
            "status" -> drawStatus(dc, body, w)
            "list" -> drawList(dc, body, w)
            "text" -> drawText(dc, body, w)
            "clock" -> drawClock(dc, body, w)
            "alarm" -> drawAlarm(dc, body, w)
            "blank" -> Unit
            else -> dc.text("?type", body.left, body.centerY(), dc.sp(12f), Cfg.color("bad"))
        }

        if (basi) {
            // Angka basi lebih berbahaya daripada angka hilang: kelihatan benar padahal berhenti.
            // Isinya diredupkan supaya ketahuan sekilas, tanpa menghilangkan nilai terakhirnya.
            dc.p.reset()
            dc.p.color = Cfg.color("bg"); dc.p.alpha = 120
            dc.canvas.drawRect(body, dc.p)
        }
        if (err != null || basi) {
            // a corner tick is enough of a hint at this size; details live in /state.json
            dc.dot(r.right - dc.sp(5f), r.top + dc.sp(5f), dc.sp(2f),
                Cfg.color(if (err != null) "bad" else "warn"))
        }
    }

    /**
     * Sumber dianggap basi kalau tidak berhasil diperbarui selama beberapa kali intervalnya.
     * Ambang minimalnya 60 detik supaya sumber cepat (cpu 5 detik) tidak berkedip-kedip.
     */
    private fun isStale(sourceId: String): Boolean {
        val meta = Store.metaOf(sourceId)
        if (meta.updatedAt == 0L) return false
        val interval = Cfg.sources().optJSONObject(sourceId)?.optDouble("intervalSec", 30.0) ?: return false
        val batas = Math.max(interval * 3.0, 60.0) * 1000
        val extra = Cfg.json.optDouble("staleFactor", 1.0).coerceIn(0.5, 10.0)
        return System.currentTimeMillis() - meta.updatedAt > batas * extra
    }

    // ---- individual widgets -----------------------------------------------------

    private fun valueText(w: JSONObject): Pair<String, Double?> {
        val raw = numOf(w)
        return if (raw == null) {
            val s = Store.str(specOf(w))
            (w.optString("fallback").ifEmpty { s ?: "—" }) to null
        } else {
            val v = scaled(w, raw)
            Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0)) to v
        }
    }

    private fun drawValue(dc: Dc, r: RectF, w: JSONObject) {
        val (text, v) = valueText(w)
        val unit = w.optString("unit")
        val color = colorFor(w, v)
        val sub = w.optString("sub")
        val hasSpark = w.optBoolean("showSpark", false)

        val subH = if (sub.isNotEmpty()) dc.sp(12.5f) else 0f
        val sparkH = if (hasSpark) r.height() * 0.30f else 0f
        val zone = RectF(r.left, r.top, r.right, r.bottom - subH - sparkH)

        val unitSize = dc.sp(12f)
        val unitW = if (unit.isEmpty()) 0f else dc.measure(" $unit", unitSize, dc.label)
        // 0,70 = tinggi tinta terhadap sel: angka sans dulu jatuh di sekitar angka ini,
        // dan font pixel (tanpa ruang dalam) jadi ikut sepadan alih-alih memenuhi sel.
        val size = dc.fitBox(text, zone.width() - unitW, zone.height() * 0.70f,
            zone.height() * 1.3f, dc.sp(9f), dc.strong)

        val totalW = dc.measure(text, size, dc.strong) + unitW
        val x = when (w.optString("align", "center")) {
            "left" -> zone.left
            "right" -> zone.right - totalW
            else -> zone.centerX() - totalW / 2
        }
        val baseline = dc.baselineFor(text, size, dc.strong, zone.centerY())
        val tw = dc.text(text, x, baseline, size, color, tf = dc.strong)
        if (unit.isNotEmpty()) {
            // satuan ikut garis dasar angka, tapi tidak boleh keluar dari sel
            dc.text(" $unit", x + tw, Math.min(baseline, zone.bottom - dc.sp(1f)),
                unitSize, Cfg.color("dim"))
        }
        if (hasSpark) {
            sparkPath(dc, RectF(r.left, r.bottom - subH - sparkH, r.right, r.bottom - subH),
                Store.historyOf(specOf(w) ?: ""), color, fill = false)
        }
        if (sub.isNotEmpty()) {
            dc.textFit(template(sub), zone.centerX(), r.bottom - dc.sp(1f), dc.sp(10f),
                zone.width(), Cfg.color("dim"), Paint.Align.CENTER)
        }
    }

    private fun drawGauge(dc: Dc, r: RectF, w: JSONObject) {
        val v = numOf(w)?.let { scaled(w, it) }
        val min = w.optDouble("min", 0.0)
        val max = w.optDouble("max", 100.0)
        val frac = if (v == null || max <= min) 0f else ((v - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
        val color = colorFor(w, v)

        val stroke = dc.sp(6f)
        val unit = w.optString("unit")
        val unitH = if (unit.isEmpty()) 0f else dc.sp(12f)

        // The 270° arc (gap at the bottom) spans 2r across but only 1.707r down — deriving the
        // radius from both keeps it a circle instead of squashing it into the cell.
        val radius = Math.min(r.width() / 2f, (r.height() - unitH) / 1.707f) - stroke / 2f
        if (radius <= 1f) return
        val cx = r.centerX()
        val cy = r.top + stroke / 2f + radius
        val box = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        Skin.gauge(dc, box, frac, color, stroke)

        val text = if (v == null) "—" else Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0))
        val size = dc.fitBox(text, radius * 1.5f, radius * 0.70f, radius * 1.3f, dc.sp(9f), dc.strong)
        dc.text(text, cx, dc.baselineFor(text, size, dc.strong, cy), size, color, Paint.Align.CENTER, dc.strong)
        if (unit.isNotEmpty()) {
            dc.textFit(unit, cx, r.bottom - dc.sp(1f), dc.sp(10f), r.width(),
                Cfg.color("dim"), Paint.Align.CENTER)
        }
    }

    private fun drawBar(dc: Dc, r: RectF, w: JSONObject) {
        val v = numOf(w)?.let { scaled(w, it) }
        val min = w.optDouble("min", 0.0)
        val max = w.optDouble("max", 100.0)
        val frac = if (v == null || max <= min) 0f else ((v - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
        val color = colorFor(w, v)

        val text = if (v == null) "—" else
            Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0)) + w.optString("unit")
        // sisakan ruang untuk teks kecil di kanan, kalau tidak angkanya menabraknya
        val sub = w.optString("sub")
        val subText = if (sub.isEmpty()) "" else template(sub)
        // teks kecil tidak boleh memakan lebih dari separuh sel, angkanya yang utama
        val subW = if (subText.isEmpty()) 0f
        else Math.min(dc.measure(subText, dc.sp(10f), dc.label), r.width() * 0.5f) + dc.sp(6f)
        val size = dc.fitBox(text, r.width() - subW, r.height() * 0.5f, r.height() * 0.6f,
            dc.sp(9f), dc.strong)
        dc.text(text, r.left, r.top + size, size, color, tf = dc.strong)

        val h = dc.sp(7f)
        Skin.bar(dc, RectF(r.left, r.bottom - h, r.right, r.bottom), frac, color)
        if (subText.isNotEmpty()) {
            dc.textFit(subText, r.right, r.top + size, dc.sp(10f), r.width() * 0.5f,
                Cfg.color("dim"), Paint.Align.RIGHT)
        }
    }

    private fun drawSpark(dc: Dc, r: RectF, w: JSONObject) {
        val spec = specOf(w) ?: return
        val hist = Store.historyOf(spec)
        val v = numOf(w)?.let { scaled(w, it) }
        val color = colorFor(w, v)
        val text = if (v == null) "—" else
            Fmt.apply(v, w.optString("format").ifEmpty { null }, w.optInt("decimals", 0)) + w.optString("unit")
        val size = dc.fitBox(text, r.width() * 0.6f, r.height() * 0.42f, r.height() * 0.5f,
            dc.sp(9f), dc.strong)
        dc.text(text, r.left, r.top + size, size, color, tf = dc.strong)
        if (hist.size >= 2) {
            // Only the peak is worth the pixels; a floor label collides with the trace.
            dc.textFit("↑${Fmt.compact(hist.max().toDouble())}", r.right, r.top + dc.sp(9f), dc.sp(9f),
                r.width() * 0.38f, Cfg.color("dim"), Paint.Align.RIGHT)
        }
        sparkPath(dc, RectF(r.left, r.top + size + dc.sp(2f), r.right, r.bottom), hist, color, fill = true)
    }

    /**
     * Deret harga dari API: array angka, array-of-array (klines Binance, ambil `index`), atau
     * array-of-object (ambil `field`). Nilai null dilewati — Yahoo menyisipkannya saat pasar tutup.
     */
    private fun series(w: JSONObject): List<Float> {
        val arr = Store.resolve(specOf(w)) as? JSONArray ?: return emptyList()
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

    private fun drawChart(dc: Dc, r: RectF, w: JSONObject) {
        val data = series(w)
        if (data.size < 2) {
            dc.text(I18n.t("menunggu data…"), r.left, r.top + dc.sp(11f), dc.sp(10f), Cfg.color("dim"))
            return
        }
        val last = data.last().toDouble()
        val first = data.first().toDouble()
        val changePct = if (first == 0.0) 0.0 else (last - first) / first * 100.0
        val up = changePct >= 0
        // warna mengikuti arah pergerakan, kecuali widget memaksa warnanya sendiri
        val color = if (w.has("color") || w.has("colorRules")) colorFor(w, last)
        else Cfg.color(if (up) "good" else "bad")

        val txt = Fmt.apply(last, w.optString("format").ifEmpty { "compact" }, w.optInt("decimals", 0)) +
                w.optString("unit")
        val chg = (if (up) "▲" else "▼") + Fmt.num(Math.abs(changePct), 1) + "%"
        val chgW = dc.measure(chg, dc.sp(10f), dc.label) + dc.sp(4f)
        // dibatasi angka mutlak juga: di sel setinggi 2 baris, 34% tinggi jadi raksasa
        val headH = Math.min(r.height() * 0.34f, dc.sp(24f))
        val size = dc.fitBox(txt, r.width() - chgW, headH, headH * 1.3f, dc.sp(9f), dc.strong)
        dc.text(txt, r.left, r.top + size, size, Cfg.color("fg"), tf = dc.strong)
        if (w.optBoolean("showChange", true)) {
            dc.textFit(chg, r.right, r.top + size, dc.sp(10f), chgW, color, Paint.Align.RIGHT)
        }
        Skin.spark(dc, RectF(r.left, r.top + size + dc.sp(3f), r.right, r.bottom), data, color, true)
    }

    /** Timestamp deret: kolom `timeIndex` pada klines, atau array terpisah lewat `timePath`. */
    private fun timestamps(w: JSONObject): List<Double> {
        val tp = w.optString("timePath")
        if (tp.isNotEmpty()) {
            val arr = Store.resolve(tp) as? JSONArray ?: return emptyList()
            return (0 until arr.length()).mapNotNull { Store.toNum(arr.opt(it)) }
        }
        val v = Store.resolve(specOf(w)) as? JSONArray ?: return emptyList()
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
    private fun timeframeLabel(w: JSONObject): String? {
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

    private class Candle(val o: Float, val h: Float, val l: Float, val c: Float)

    /** Nama field OHLC berbeda-beda antar bursa: `open`, `Open`, `o`. */
    private fun field(o: JSONObject, name: String): Double? =
        Store.toNum(o.opt(name))
            ?: Store.toNum(o.opt(name.replaceFirstChar { it.uppercase() }))
            ?: Store.toNum(o.opt(name.take(1)))
            ?: Store.toNum(o.opt(name.take(1).uppercase()))

    /**
     * OHLC dari dua bentuk yang umum: array-of-array (klines Binance, kolom 1..4) dan objek berisi
     * empat array sejajar (Yahoo Finance: `quote.0` punya open/high/low/close masing-masing array).
     */
    private fun candles(w: JSONObject): List<Candle> {
        val v = Store.resolve(specOf(w))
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

    private fun drawCandle(dc: Dc, r: RectF, w: JSONObject) {
        val cs = candles(w)
        if (cs.size < 2) {
            dc.text(I18n.t("menunggu data…"), r.left, r.top + dc.sp(11f), dc.sp(10f), Cfg.color("dim"))
            return
        }
        val last = cs.last().c.toDouble()
        val first = cs.first().o.toDouble()
        val changePct = if (first == 0.0) 0.0 else (last - first) / first * 100.0
        val up = changePct >= 0
        val good = Cfg.color("good"); val bad = Cfg.color("bad")

        val txt = Fmt.apply(last, w.optString("format").ifEmpty { "compact" }, w.optInt("decimals", 0)) +
                w.optString("unit")
        val chg = (if (up) "▲" else "▼") + Fmt.num(Math.abs(changePct), 1) + "%"
        val chgW = dc.measure(chg, dc.sp(10f), dc.label) + dc.sp(4f)
        // header sengaja ditahan kecil — lilinnya yang butuh ruang, bukan angkanya
        val headH = Math.min(r.height() * 0.26f, dc.sp(22f))
        val size = dc.fitBox(txt, r.width() - chgW, headH, headH * 1.3f, dc.sp(9f), dc.strong)
        dc.text(txt, r.left, r.top + size, size, Cfg.color("fg"), tf = dc.strong)
        if (w.optBoolean("showChange", true)) {
            dc.textFit(chg, r.right, r.top + size, dc.sp(10f), chgW, if (up) good else bad, Paint.Align.RIGHT)
        }

        val area = RectF(r.left, r.top + size + dc.sp(2f), r.right, r.bottom)
        if (area.height() < 6f) return
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        for (c in cs) { if (c.l < lo) lo = c.l; if (c.h > hi) hi = c.h }
        val span = if (hi - lo < 1e-6f) 1f else hi - lo
        val cw = area.width() / cs.size
        val bodyW = Math.max(dc.sp(1f), cw * 0.62f)
        val y = { v: Float -> area.bottom - (v - lo) / span * area.height() }

        val p = dc.p
        for ((i, c) in cs.withIndex()) {
            val cx = area.left + cw * i + cw / 2
            val color = if (c.c >= c.o) good else bad
            p.reset(); p.isAntiAlias = Skin.antiAlias()
            // sumbu tipis dulu, lalu badan menimpanya
            p.color = color; p.strokeWidth = Math.max(1f, dc.sp(1f))
            dc.canvas.drawLine(cx, y(c.h), cx, y(c.l), p)
            p.style = Paint.Style.FILL
            val top = Math.min(y(c.o), y(c.c))
            val bot = Math.max(y(c.o), y(c.c))
            dc.canvas.drawRect(cx - bodyW / 2, top, cx + bodyW / 2,
                Math.max(bot, top + Math.max(1f, dc.sp(1f))), p)
        }
    }

    /** Pesan ntfy terakhir, biar tetap terlihat setelah popup-nya hilang. */
    private fun drawNtfy(dc: Dc, r: RectF, w: JSONObject) {
        val m = Ntfy.latest
        if (m == null) {
            val st = (Store.resolve("ntfy.status") as? String) ?: "mati"
            dc.textFit(I18n.t("belum ada pesan"), r.left, r.top + dc.sp(12f), dc.sp(11f), r.width(),
                Cfg.color("dim"))
            dc.textFit(I18n.status(st), r.left, r.bottom - dc.sp(1f), dc.sp(9f), r.width(), Cfg.color("dim"))
            return
        }
        val accent = when {
            m.priority >= 5 -> Cfg.color("bad")
            m.priority == 4 -> Cfg.color("warn")
            else -> Cfg.color("accent")
        }
        var y = r.top + dc.sp(11f)
        if (m.title.isNotEmpty()) {
            dc.textFit(m.title, r.left, y, dc.sp(12f), r.width(), accent, tf = dc.strong)
            y += dc.sp(12f)
        }
        val size = dc.sp(10f)
        var shown = 0
        for (line in m.message.split("\n")) {
            if (y > r.bottom - size) break
            dc.textFit(line, r.left, y, size, r.width(), Cfg.color("fg"))
            y += size + dc.sp(2f); shown++
            if (shown >= w.optInt("lines", 3)) break
        }
        val age = (System.currentTimeMillis() - m.arrivedAt) / 1000
        dc.textFit(Fmt.duration(age) + " lalu", r.right, r.bottom - dc.sp(1f), dc.sp(9f),
            r.width() * 0.5f, Cfg.color("dim"), Paint.Align.RIGHT)
    }

    private fun sparkPath(dc: Dc, r: RectF, hist: List<Float>, color: Int, fill: Boolean) =
        Skin.spark(dc, r, hist, color, fill)

    /** Dot-per-entry list, built for prometheus-style arrays (Uptime Kuma monitors). */
    private fun drawStatus(dc: Dc, r: RectF, w: JSONObject) {
        val data = Store.resolve(specOf(w))
        val items = ArrayList<Pair<String, Double?>>()
        val nameKey = w.optString("nameKey", "name")
        val valueKey = w.optString("valueKey", "value")
        when (data) {
            is JSONArray -> for (i in 0 until data.length()) {
                when (val e = data.opt(i)) {
                    is JSONObject -> items.add(
                        (e.optString(nameKey).ifEmpty { e.optString("name").ifEmpty { "#$i" } })
                                to Store.toNum(e.opt(valueKey))
                    )
                    else -> items.add("#$i" to Store.toNum(e))
                }
            }
            is JSONObject -> data.keys().forEach { k -> items.add(k to Store.toNum(data.opt(k))) }
            else -> Unit
        }
        val upWhen = w.optDouble("upWhen", 1.0)
        val filter = w.optString("filterKey").takeIf { it.isNotEmpty() }

        if (items.isEmpty()) {
            dc.text("no data", r.left, r.top + dc.sp(12f), dc.sp(11f), Cfg.color("dim"))
            return
        }
        val up = items.count { it.second == upWhen }
        dc.text("$up/${items.size}", r.right, r.top + dc.sp(10f), dc.sp(10f),
            if (up == items.size) Cfg.color("good") else Cfg.color("warn"), Paint.Align.RIGHT)

        val rowH = dc.sp(13f)
        val fitRows = Math.max(1, (r.height() / rowH).toInt())
        val cols = w.optInt("cols", if (items.size > fitRows) 2 else 1).coerceIn(1, 4)
        val colW = r.width() / cols
        // Spread the entries evenly instead of filling column one to the brim.
        val maxRows = Math.min(fitRows, Math.ceil(items.size / cols.toDouble()).toInt().coerceAtLeast(1))
        var shown = 0
        for (entry in items) {
            if (filter != null && !entry.first.contains(filter, true)) continue
            if (shown >= maxRows * cols) break
            val col = shown / maxRows
            val row = shown % maxRows
            val x = r.left + col * colW
            val y = r.top + rowH * (row + 1) - dc.sp(2f)
            val ok = entry.second == upWhen
            Skin.statusDot(dc, x + dc.sp(3f), y - dc.sp(3f), dc.sp(2.5f),
                if (ok) Cfg.color("good") else Cfg.color("bad"))
            val name = ellipsize(dc, entry.first, colW - dc.sp(12f), dc.sp(10.5f), dc.label)
            dc.textFit(name, x + dc.sp(9f), y, dc.sp(10.5f), colW - dc.sp(11f),
                Cfg.color(if (ok) "fg" else "bad"))
            shown++
        }
    }

    /** Explicit label/value rows — the flexible fallback widget. */
    private fun drawList(dc: Dc, r: RectF, w: JSONObject) {
        val items = w.optJSONArray("items") ?: JSONArray()
        val n = items.length().coerceAtLeast(1)
        val rowH = Math.min(dc.sp(15f), r.height() / n)
        val size = Math.min(dc.sp(11.5f), rowH * 0.85f)
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val y = r.top + rowH * (i + 1) - rowH * 0.2f
            dc.textFit(it.optString("label"), r.left, y, size, r.width() * 0.42f, Cfg.color("dim"))
            val v = Store.num(it.optString("value"))
            val txt = if (v != null)
                Fmt.apply(scaled(it, v), it.optString("format").ifEmpty { null }, it.optInt("decimals", 0)) +
                        it.optString("unit")
            else Store.str(it.optString("value")) ?: "—"
            dc.textFit(txt, r.right, y, size, r.width() * 0.56f, colorFor(it, v),
                Paint.Align.RIGHT, dc.strong)
        }
    }

    private fun drawText(dc: Dc, r: RectF, w: JSONObject) {
        val lines = template(w.optString("text")).split("\n")
        val rowH = r.height() / lines.size.coerceAtLeast(1)
        val align = when (w.optString("align", "left")) {
            "center" -> Paint.Align.CENTER
            "right" -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        val x = when (align) {
            Paint.Align.CENTER -> r.centerX()
            Paint.Align.RIGHT -> r.right
            else -> r.left
        }
        lines.forEachIndexed { i, l ->
            val size = dc.fit(l, r.width(), Math.min(dc.sp(w.optInt("size", 14).toFloat()), rowH * 0.9f),
                dc.sp(8f), dc.strong)
            dc.text(l, x, r.top + rowH * (i + 1) - rowH * 0.25f, size,
                colorFor(w, null), align, dc.strong)
        }
    }

    /**
     * Dua bentuk: `mode:"list"` menampilkan daftar alarm (jam + label per baris), selain itu
     * satu alarm terdekat dengan jam besar.
     */
    private fun drawAlarm(dc: Dc, r: RectF, w: JSONObject) {
        if (w.optString("mode") == "list") { drawAlarmList(dc, r, w); return }
        val n = Alarms.next()
        val subH = dc.sp(12.5f)
        if (n == null) {
            dc.textFit(I18n.t("tidak ada alarm"), r.centerX(), r.centerY(), dc.sp(11f), r.width(),
                Cfg.color("dim"), Paint.Align.CENTER)
            return
        }
        val (a, at) = n
        val jam = SimpleDateFormat("HH:mm", I18n.locale()).format(Date(at))
        val size = dc.fitBox(jam, r.width(), (r.height() - subH) * 0.72f,
            (r.height() - subH) * 1.3f, dc.sp(10f), dc.strong)
        dc.text(jam, r.centerX(),
            dc.baselineFor(jam, size, dc.strong, r.top + (r.height() - subH) / 2), size,
            colorFor(w, null), Paint.Align.CENTER, dc.strong)

        val tunda = Alarms.snoozedUntil(a.optString("id"))
        val sub = when {
            tunda != null -> I18n.t("ditunda")
            else -> a.optString("label").ifEmpty { hariRingkas(a) }
        }
        dc.textFit(sub, r.centerX(), r.bottom - dc.sp(1f), dc.sp(10f), r.width(),
            Cfg.color(if (tunda != null) "warn" else "dim"), Paint.Align.CENTER)
    }

    /** Daftar alarm: yang aktif diurut menurut waktu bunyi berikutnya, yang mati ditaruh terakhir. */
    private fun drawAlarmList(dc: Dc, r: RectF, w: JSONObject) {
        val semua = Alarms.all()
        if (semua.isEmpty()) {
            dc.textFit(I18n.t("tidak ada alarm"), r.centerX(), r.centerY(), dc.sp(11f), r.width(),
                Cfg.color("dim"), Paint.Align.CENTER)
            return
        }
        val maks = w.optInt("count", 4).coerceIn(1, 8)
        val urut = semua.sortedWith(compareBy({ Alarms.nextFire(it) ?: Long.MAX_VALUE }, { it.optString("time") }))
            .take(maks)
        val rowH = Math.min(dc.sp(15f), r.height() / urut.size.coerceAtLeast(1))
        val size = Math.min(dc.sp(12f), rowH * 0.85f)
        val fmt = SimpleDateFormat("HH:mm", I18n.locale())
        urut.forEachIndexed { i, a ->
            val y = r.top + rowH * (i + 1) - rowH * 0.2f
            val mati = !a.optBoolean("enabled", true)
            val tunda = Alarms.snoozedUntil(a.optString("id"))
            val warnaJam = when {
                mati -> Cfg.color("dim")
                tunda != null -> Cfg.color("warn")
                else -> colorFor(w, null)
            }
            val jam = a.optString("time").ifEmpty { Alarms.nextFire(a)?.let { fmt.format(Date(it)) } ?: "--:--" }
            dc.textFit(jam, r.left, y, size, r.width() * 0.40f, warnaJam, Paint.Align.LEFT, dc.strong)
            val ket = if (tunda != null) I18n.t("ditunda")
                      else a.optString("label").ifEmpty { hariRingkas(a) }
            dc.textFit(ket, r.right, y, size * 0.86f, r.width() * 0.58f,
                Cfg.color(if (mati) "line" else "dim"), Paint.Align.RIGHT)
        }
    }

    private val namaHari = listOf("sen", "sel", "rab", "kam", "jum", "sab", "min")

    fun hariRingkas(a: JSONObject): String {
        val d = a.optJSONArray("days") ?: return I18n.t("tiap hari")
        if (d.length() == 0 || d.length() == 7) return I18n.t("tiap hari")
        val set = (0 until d.length()).map { d.optInt(it) }.sorted()
        if (set == listOf(1, 2, 3, 4, 5)) return I18n.t("hari kerja")
        if (set == listOf(6, 7)) return I18n.t("akhir pekan")
        return set.joinToString(" ") { I18n.t("@day:" + namaHari.getOrElse(it - 1) { "?" }) }
    }

    private fun drawClock(dc: Dc, r: RectF, w: JSONObject) {
        val now = Date()
        val time = SimpleDateFormat(w.optString("format").ifEmpty { "HH:mm" }, I18n.locale()).format(now)
        val sub = w.optString("sub").ifEmpty { "EEE, d MMM" }
        val subText = if (sub.contains("{")) template(sub)
        else SimpleDateFormat(sub, I18n.locale()).format(now)

        val subH = dc.sp(12.5f)
        val size = dc.fitBox(time, r.width(), (r.height() - subH) * 0.72f,
            (r.height() - subH) * 1.3f, dc.sp(10f), dc.strong)
        dc.text(time, r.centerX(),
            dc.baselineFor(time, size, dc.strong, r.top + (r.height() - subH) / 2), size,
            colorFor(w, null), Paint.Align.CENTER, dc.strong)
        dc.textFit(subText, r.centerX(), r.bottom - dc.sp(1f), dc.sp(10f), r.width(),
            Cfg.color("dim"), Paint.Align.CENTER)
    }
}
