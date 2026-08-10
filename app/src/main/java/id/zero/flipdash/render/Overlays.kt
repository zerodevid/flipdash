package id.zero.flipdash.render

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.I18n
import id.zero.flipdash.system.Ntfy
import id.zero.flipdash.system.Screen
import java.text.SimpleDateFormat
import java.util.Date
import org.json.JSONObject

/**
 * Everything that covers the page instead of living in it: the hold-to-open menu, an incoming
 * ntfy message, a ringing alarm, and the dim night clock. They all take over the whole panel,
 * so they share one owner rather than being scattered through [DashView].
 */
internal class Overlays(private val v: DashView) {

    private val menuRects = ArrayList<Pair<RectF, String>>()

    private val vw: Int get() = v.vw
    private val vh: Int get() = v.vh

    /** Latar gelap di seluruh layar; isi di belakang overlay tinggal bayangan. */
    private fun redupkan(dc: Dc, alpha: Int) {
        dc.p.reset(); dc.p.color = Cfg.color("bg"); dc.p.alpha = alpha
        dc.canvas.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), dc.p)
    }

    /** Kotak overlay, sudah masuk mengikuti lengkungan sudut layar. */
    private fun kotak(pad: Float): RectF {
        val p = Screen.safeInset(v, pad)
        return RectF(p, p, vw - p, vh - p)
    }

    private fun bingkai(dc: Dc, box: RectF, warna: Int, tebal: Float, radius: Float) {
        dc.p.reset(); dc.p.isAntiAlias = Skin.antiAlias()
        dc.p.style = Paint.Style.STROKE; dc.p.strokeWidth = tebal; dc.p.color = warna
        dc.canvas.drawRoundRect(box, radius, radius, dc.p)
    }

    // ---- menu --------------------------------------------------------------------

    /** Dibaca ulang tiap kali menu digambar supaya ganti bahasa langsung terlihat. */
    private fun menuItems() = listOf(
        "keluar" to I18n.t("Keluar (beri layar ke SamSprung)"),
        "jeda10" to I18n.t("Jeda 10 menit"),
        "refresh" to I18n.t("Refresh data sekarang"),
        "batal" to I18n.t("Batal")
    )

    /**
     * Menu di layar itu sendiri — cover screen adalah satu-satunya layar yang bisa dipakai user,
     * jadi jalan keluar dari dashboard tidak boleh cuma ada di halaman setting.
     */
    fun menu(dc: Dc) {
        val box = kotak(dc.sp(6f))
        redupkan(dc, 235)
        Skin.panel(dc, box)

        val judul = dc.sp(10f)
        dc.textFit(I18n.t("MENU  ·  tap salah satu"), box.left + dc.sp(8f), box.top + dc.sp(13f), judul,
            box.width() - dc.sp(16f), Cfg.color("dim"))

        menuRects.clear()
        val items = menuItems()
        val atas = box.top + dc.sp(20f)
        val tinggi = (box.bottom - atas - dc.sp(4f)) / items.size
        items.forEachIndexed { i, (kunci, teks) ->
            val r = RectF(box.left + dc.sp(6f), atas + tinggi * i,
                          box.right - dc.sp(6f), atas + tinggi * (i + 1) - dc.sp(2f))
            val warna = when (kunci) {
                "keluar" -> Cfg.color("bad"); "batal" -> Cfg.color("dim"); else -> Cfg.color("accent")
            }
            dc.rect(r, Skin.alpha(warna, 28), warna, radius = dc.sp(6f))
            dc.textFit(teks, r.centerX(), r.centerY() + dc.sp(4f), dc.sp(12f), r.width() - dc.sp(10f),
                warna, Paint.Align.CENTER, dc.strong)
            menuRects.add(r to kunci)
        }
    }

    /** Kunci menu di titik sentuh (ruang logis), atau null kalau tap jatuh di luar tombol. */
    fun menuHit(x: Float, y: Float): String? =
        menuRects.firstOrNull { it.first.contains(x, y) }?.second

    // ---- alarm -------------------------------------------------------------------

    /** Dua tombol besar, satu-satunya cara menghentikannya — persis alarm sungguhan. */
    fun alarmButtons(): Pair<RectF, RectF> {
        val pad = Screen.safeInset(v, v.sp(6f))
        val top = vh - pad - v.sp(42f)
        val mid = vw / 2f
        return RectF(pad, top, mid - v.sp(3f), vh - pad) to RectF(mid + v.sp(3f), top, vw - pad, vh - pad)
    }

    fun alarm(dc: Dc, a: JSONObject) {
        // latar merah/aksen berdenyut sekali per detik: tidak mungkin dikira widget biasa
        val denyut = ((SystemClock.elapsedRealtime() / 500) % 2L).toInt()
        val warna = Cfg.color(if (denyut == 0) "bad" else "warn")
        redupkan(dc, 255)

        val box = kotak(dc.sp(5f))
        bingkai(dc, box, warna, dc.sp(2.5f), dc.sp(8f))

        val (tundaBtn, matikanBtn) = alarmButtons()
        val jam = SimpleDateFormat("HH:mm", I18n.locale()).format(Date())
        val label = a.optString("label").ifEmpty { I18n.t("alarm") }

        val isi = RectF(box.left + dc.sp(6f), box.top + dc.sp(4f), box.right - dc.sp(6f), tundaBtn.top - dc.sp(4f))
        val labelH = dc.sp(13f)
        val size = dc.fitBox(jam, isi.width(), (isi.height() - labelH) * 0.86f,
            isi.height() * 1.2f, dc.sp(12f), dc.strong)
        dc.text(jam, isi.centerX(),
            dc.baselineFor(jam, size, dc.strong, isi.top + (isi.height() - labelH) / 2),
            size, warna, Paint.Align.CENTER, dc.strong)
        dc.textFit(label.uppercase(I18n.locale()), isi.centerX(), isi.bottom, dc.sp(12f),
            isi.width(), Cfg.color("fg"), Paint.Align.CENTER, dc.strong)

        val menit = a.optInt("snoozeMin", 5).coerceIn(1, 60)
        tombolAlarm(dc, tundaBtn, I18n.t("TUNDA {n}m", "n" to menit), Cfg.color("dim"))
        tombolAlarm(dc, matikanBtn, I18n.t("MATIKAN"), warna)
    }

    private fun tombolAlarm(dc: Dc, r: RectF, teks: String, warna: Int) {
        dc.rect(r, Cfg.color("card"), radius = dc.sp(7f))
        bingkai(dc, r, warna, dc.sp(1.4f), dc.sp(7f))
        dc.textFit(teks, r.centerX(), r.centerY() + dc.sp(4f), dc.sp(13f), r.width() - dc.sp(8f),
            warna, Paint.Align.CENTER, dc.strong)
    }

    // ---- pesan ntfy ---------------------------------------------------------------

    /** Pesan ntfy menimpa seluruh layar sebentar — itu gunanya notifikasi. */
    fun ntfy(dc: Dc, m: Ntfy.Msg) {
        val box = kotak(dc.sp(6f))
        // redupkan isi di belakangnya dulu supaya pesan benar-benar menonjol
        redupkan(dc, 225)

        val accent = Ntfy.accentColor(m)
        Skin.panel(dc, box)
        bingkai(dc, box, accent, dc.sp(2f), dc.sp(8f))

        val ix = box.left + dc.sp(8f)
        val iw = box.width() - dc.sp(16f)

        // baris kecil di atas: asal pesan dan cara menutup
        val head = (if (m.tags.isNotEmpty()) "${m.tags} · " else "") + m.topic
        dc.textFit(head.uppercase(I18n.locale()), ix, box.top + dc.sp(13f), dc.sp(10f),
            iw * 0.7f, accent)
        dc.textFit(I18n.t("tap = tutup"), box.right - dc.sp(8f), box.top + dc.sp(13f), dc.sp(9f),
            iw * 0.28f, Cfg.color("dim"), Paint.Align.RIGHT)

        val avail = RectF(ix, box.top + dc.sp(20f), box.right - dc.sp(8f), box.bottom - dc.sp(6f))
        if (avail.height() < dc.sp(12f)) return

        // Cari ukuran terbesar yang masih memuat seluruh pesan; baru mengecil kalau perlu.
        var size = dc.sp(22f)
        var lines: List<String>
        var titleH: Float
        var lineH: Float
        while (true) {
            lineH = size * 1.3f
            titleH = if (m.title.isEmpty()) 0f else size * 1.55f
            lines = wrap(dc, m.message, avail.width(), size, dc.strong, 99)
            val total = titleH + lines.size * lineH
            if (total <= avail.height() || size <= dc.sp(9f)) break
            size -= dc.sp(1f)
        }
        // pesan sangat panjang: potong seperlunya, sisanya diberi elipsis
        val maxLines = Math.max(1, ((avail.height() - titleH) / lineH).toInt())
        var truncated = false
        if (lines.size > maxLines) { lines = lines.take(maxLines); truncated = true }

        val total = titleH + lines.size * lineH
        var y = avail.top + (avail.height() - total) / 2f      // blok pesan ditaruh di tengah
        val cx = box.centerX()
        if (m.title.isNotEmpty()) {
            y += size * 1.2f
            dc.textFit(m.title, cx, y, size * 1.2f, avail.width(), Cfg.color("fg"),
                Paint.Align.CENTER, dc.strong)
            y += titleH - size * 1.2f
        }
        for ((i, l) in lines.withIndex()) {
            y += lineH
            val text = if (truncated && i == lines.size - 1) "$l…" else l
            dc.text(text, cx, y - lineH * 0.25f, size, Cfg.color("fg"), Paint.Align.CENTER, dc.strong)
        }
    }

    /** Pemenggal baris sederhana; cukup untuk pesan pendek di layar 512 px. */
    private fun wrap(dc: Dc, text: String, maxW: Float, size: Float, tf: Typeface,
                     maxLines: Int): List<String> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        var line = StringBuilder()
        for (word in text.replace("\n", " ").split(Regex("\\s+"))) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (dc.measure(candidate, size, tf) <= maxW) {
                line = StringBuilder(candidate)
            } else {
                if (line.isNotEmpty()) out.add(line.toString())
                if (out.size >= maxLines) return out
                // satu kata pun bisa lebih panjang dari barisnya
                var w = word
                while (dc.measure(w, size, tf) > maxW && w.length > 1) w = w.dropLast(1)
                line = StringBuilder(w)
            }
        }
        if (line.isNotEmpty() && out.size < maxLines) out.add(line.toString())
        return out
    }

    // ---- mode malam ---------------------------------------------------------------

    fun night(dc: Dc, shiftIndex: Int) {
        val time = SimpleDateFormat("HH:mm", I18n.locale()).format(Date())
        // Dim, small and re-positioned each shift: the screen may sit like this for hours.
        val x = vw * (0.25f + 0.5f * (shiftIndex / 7f))
        val y = vh * (0.35f + 0.3f * ((shiftIndex * 3 % 8) / 7f))
        dc.text(time, x, y, dc.sp(22f), Cfg.color("dim"), Paint.Align.CENTER, dc.strong, alpha = 120)
    }
}
