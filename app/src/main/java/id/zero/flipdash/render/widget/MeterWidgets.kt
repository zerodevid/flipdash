package id.zero.flipdash.render.widget

import android.graphics.Paint
import android.graphics.RectF
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Fmt
import id.zero.flipdash.core.Store
import id.zero.flipdash.render.Dc
import id.zero.flipdash.render.Skin
import org.json.JSONObject

/** One number, four ways of showing it: plain, as an arc, as a bar, as a trace. */

internal fun drawValue(dc: Dc, r: RectF, w: JSONObject) {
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
        Skin.spark(dc, RectF(r.left, r.bottom - subH - sparkH, r.right, r.bottom - subH),
            Store.historyOf(Cfg.widgetSpec(w) ?: ""), color, false)
    }
    if (sub.isNotEmpty()) {
        dc.textFit(template(sub), zone.centerX(), r.bottom - dc.sp(1f), dc.sp(10f),
            zone.width(), Cfg.color("dim"), Paint.Align.CENTER)
    }
}

internal fun drawGauge(dc: Dc, r: RectF, w: JSONObject) {
    val v = numOf(w)?.let { scaled(w, it) }
    val frac = fraction(w, v)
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

internal fun drawBar(dc: Dc, r: RectF, w: JSONObject) {
    val v = numOf(w)?.let { scaled(w, it) }
    val frac = fraction(w, v)
    val color = colorFor(w, v)
    val text = numberWithUnit(w, v)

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

internal fun drawSpark(dc: Dc, r: RectF, w: JSONObject) {
    val spec = Cfg.widgetSpec(w) ?: return
    val hist = Store.historyOf(spec)
    val v = numOf(w)?.let { scaled(w, it) }
    val color = colorFor(w, v)
    val text = numberWithUnit(w, v)
    val size = dc.fitBox(text, r.width() * 0.6f, r.height() * 0.42f, r.height() * 0.5f,
        dc.sp(9f), dc.strong)
    dc.text(text, r.left, r.top + size, size, color, tf = dc.strong)
    if (hist.size >= 2) {
        // Only the peak is worth the pixels; a floor label collides with the trace.
        dc.textFit("↑${Fmt.compact(hist.max().toDouble())}", r.right, r.top + dc.sp(9f), dc.sp(9f),
            r.width() * 0.38f, Cfg.color("dim"), Paint.Align.RIGHT)
    }
    Skin.spark(dc, RectF(r.left, r.top + size + dc.sp(2f), r.right, r.bottom), hist, color, true)
}
