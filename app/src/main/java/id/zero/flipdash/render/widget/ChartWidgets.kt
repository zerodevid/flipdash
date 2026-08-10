package id.zero.flipdash.render.widget

import android.graphics.Paint
import android.graphics.RectF
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Fmt
import id.zero.flipdash.core.I18n
import id.zero.flipdash.render.Dc
import id.zero.flipdash.render.Skin
import org.json.JSONObject

/** Price series: a line with its change, or the same data as candles. */

/** Header yang sama untuk keduanya: harga terakhir besar di kiri, perubahan kecil di kanan. */
private fun drawSeriesHeader(dc: Dc, r: RectF, w: JSONObject, last: Double, changePct: Double,
                             changeColor: Int, headFrac: Float, headCap: Float): Float {
    val up = changePct >= 0
    val txt = Fmt.apply(last, w.optString("format").ifEmpty { "compact" }, w.optInt("decimals", 0)) +
            w.optString("unit")
    val chg = (if (up) "▲" else "▼") + Fmt.num(Math.abs(changePct), 1) + "%"
    val chgW = dc.measure(chg, dc.sp(10f), dc.label) + dc.sp(4f)
    // dibatasi angka mutlak juga: di sel setinggi 2 baris, sepertiga tinggi jadi raksasa
    val headH = Math.min(r.height() * headFrac, dc.sp(headCap))
    val size = dc.fitBox(txt, r.width() - chgW, headH, headH * 1.3f, dc.sp(9f), dc.strong)
    dc.text(txt, r.left, r.top + size, size, Cfg.color("fg"), tf = dc.strong)
    if (w.optBoolean("showChange", true)) {
        dc.textFit(chg, r.right, r.top + size, dc.sp(10f), chgW, changeColor, Paint.Align.RIGHT)
    }
    return size
}

internal fun drawChart(dc: Dc, r: RectF, w: JSONObject) {
    val data = series(w)
    if (data.size < 2) {
        dc.text(I18n.t("menunggu data…"), r.left, r.top + dc.sp(11f), dc.sp(10f), Cfg.color("dim"))
        return
    }
    val last = data.last().toDouble()
    val first = data.first().toDouble()
    val changePct = if (first == 0.0) 0.0 else (last - first) / first * 100.0
    // warna mengikuti arah pergerakan, kecuali widget memaksa warnanya sendiri
    val color = if (w.has("color") || w.has("colorRules")) colorFor(w, last)
    else Cfg.color(if (changePct >= 0) "good" else "bad")

    val size = drawSeriesHeader(dc, r, w, last, changePct, color, 0.34f, 24f)
    Skin.spark(dc, RectF(r.left, r.top + size + dc.sp(3f), r.right, r.bottom), data, color, true)
}

internal fun drawCandle(dc: Dc, r: RectF, w: JSONObject) {
    val cs = candles(w)
    if (cs.size < 2) {
        dc.text(I18n.t("menunggu data…"), r.left, r.top + dc.sp(11f), dc.sp(10f), Cfg.color("dim"))
        return
    }
    val last = cs.last().c.toDouble()
    val first = cs.first().o.toDouble()
    val changePct = if (first == 0.0) 0.0 else (last - first) / first * 100.0
    val good = Cfg.color("good"); val bad = Cfg.color("bad")

    // header sengaja ditahan kecil — lilinnya yang butuh ruang, bukan angkanya
    val size = drawSeriesHeader(dc, r, w, last, changePct,
        if (changePct >= 0) good else bad, 0.26f, 22f)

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
