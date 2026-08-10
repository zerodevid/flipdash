package id.zero.flipdash.render.widget

import android.graphics.Paint
import android.graphics.RectF
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Fmt
import id.zero.flipdash.core.I18n
import id.zero.flipdash.core.Store
import id.zero.flipdash.render.Dc
import id.zero.flipdash.render.Skin
import id.zero.flipdash.system.Ntfy
import org.json.JSONArray
import org.json.JSONObject

/** Widgets that show several things at once: up/down dots, label/value rows, free text, messages. */

/** Dot-per-entry list, built for prometheus-style arrays (Uptime Kuma monitors). */
internal fun drawStatus(dc: Dc, r: RectF, w: JSONObject) {
    val data = Store.resolve(Cfg.widgetSpec(w))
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
internal fun drawList(dc: Dc, r: RectF, w: JSONObject) {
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

internal fun drawText(dc: Dc, r: RectF, w: JSONObject) {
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

/** Pesan ntfy terakhir, biar tetap terlihat setelah popup-nya hilang. */
internal fun drawNtfy(dc: Dc, r: RectF, w: JSONObject) {
    val m = Ntfy.latest
    if (m == null) {
        val st = (Store.resolve("ntfy.status") as? String) ?: "mati"
        dc.textFit(I18n.t("belum ada pesan"), r.left, r.top + dc.sp(12f), dc.sp(11f), r.width(),
            Cfg.color("dim"))
        dc.textFit(I18n.status(st), r.left, r.bottom - dc.sp(1f), dc.sp(9f), r.width(), Cfg.color("dim"))
        return
    }
    val accent = Ntfy.accentColor(m)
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
