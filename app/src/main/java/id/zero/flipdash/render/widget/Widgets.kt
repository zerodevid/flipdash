package id.zero.flipdash.render.widget

import android.graphics.Paint
import android.graphics.RectF
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.I18n
import id.zero.flipdash.core.Store
import id.zero.flipdash.render.Dc
import id.zero.flipdash.render.Skin
import org.json.JSONObject

/**
 * The one door into a widget: the frame around it (title, timeframe corner, stale/error marks)
 * is drawn here, and the body is handed to whichever file owns that type — meters, charts,
 * boards or clocks. Everything they share lives in WidgetData.kt.
 */
object Widgets {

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
}
