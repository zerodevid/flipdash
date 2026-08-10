package id.zero.flipdash.render.widget

import android.graphics.Paint
import android.graphics.RectF
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.I18n
import id.zero.flipdash.render.Dc
import id.zero.flipdash.system.Alarms
import java.text.SimpleDateFormat
import java.util.Date
import org.json.JSONObject

/** Clock and alarm widgets: one big time above one small line of context. */

/** Jam besar di tengah sel dengan satu baris keterangan kecil di bawahnya. */
private fun drawBigTime(dc: Dc, r: RectF, time: String, timeColor: Int, sub: String, subColor: Int) {
    val subH = dc.sp(12.5f)
    val size = dc.fitBox(time, r.width(), (r.height() - subH) * 0.72f,
        (r.height() - subH) * 1.3f, dc.sp(10f), dc.strong)
    dc.text(time, r.centerX(),
        dc.baselineFor(time, size, dc.strong, r.top + (r.height() - subH) / 2), size,
        timeColor, Paint.Align.CENTER, dc.strong)
    dc.textFit(sub, r.centerX(), r.bottom - dc.sp(1f), dc.sp(10f), r.width(),
        subColor, Paint.Align.CENTER)
}

internal fun drawClock(dc: Dc, r: RectF, w: JSONObject) {
    val now = Date()
    val time = SimpleDateFormat(w.optString("format").ifEmpty { "HH:mm" }, I18n.locale()).format(now)
    val sub = w.optString("sub").ifEmpty { "EEE, d MMM" }
    val subText = if (sub.contains("{")) template(sub)
    else SimpleDateFormat(sub, I18n.locale()).format(now)

    drawBigTime(dc, r, time, colorFor(w, null), subText, Cfg.color("dim"))
}

/**
 * Dua bentuk: `mode:"list"` menampilkan daftar alarm (jam + label per baris), selain itu
 * satu alarm terdekat dengan jam besar.
 */
internal fun drawAlarm(dc: Dc, r: RectF, w: JSONObject) {
    if (w.optString("mode") == "list") { drawAlarmList(dc, r, w); return }
    val n = Alarms.next()
    if (n == null) {
        dc.textFit(I18n.t("tidak ada alarm"), r.centerX(), r.centerY(), dc.sp(11f), r.width(),
            Cfg.color("dim"), Paint.Align.CENTER)
        return
    }
    val (a, at) = n
    val jam = SimpleDateFormat("HH:mm", I18n.locale()).format(Date(at))
    val tunda = Alarms.snoozedUntil(a.optString("id"))
    val sub = when {
        tunda != null -> I18n.t("ditunda")
        else -> a.optString("label").ifEmpty { hariRingkas(a) }
    }
    drawBigTime(dc, r, jam, colorFor(w, null), sub, Cfg.color(if (tunda != null) "warn" else "dim"))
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

/** "tiap hari", "hari kerja", atau daftar hari singkat — keterangan di bawah jam alarm. */
internal fun hariRingkas(a: JSONObject): String {
    val d = a.optJSONArray("days") ?: return I18n.t("tiap hari")
    if (d.length() == 0 || d.length() == 7) return I18n.t("tiap hari")
    val set = (0 until d.length()).map { d.optInt(it) }.sorted()
    if (set == listOf(1, 2, 3, 4, 5)) return I18n.t("hari kerja")
    if (set == listOf(6, 7)) return I18n.t("akhir pekan")
    return set.joinToString(" ") { I18n.t("@day:" + namaHari.getOrElse(it - 1) { "?" }) }
}
