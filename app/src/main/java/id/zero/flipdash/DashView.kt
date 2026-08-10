package id.zero.flipdash

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date

class DashView(context: Context) : View(context) {

    var pageIndex = 0
        private set
    var autoRotate = true
        private set
    /** Set by the activity when the configured display schedule says "sleep". */
    var nightMode = false

    private var lastPageSwitch = SystemClock.elapsedRealtime()
    private var shiftIndex = 0
    private var lastShift = SystemClock.elapsedRealtime()
    private var flash: String? = null
    private var flashUntil = 0L
    private var downAt = 0L

    var onLongPress: (() -> Unit)? = null
    /** Menu yang muncul saat layar ditahan; jalan keluar dari dashboard ada di sini. */
    var onMenuAction: ((String) -> Unit)? = null
    private var menuOpen = false
    private var menuRects = ArrayList<Pair<RectF, String>>()

    /** Called once a second from the activity: clock, page rotation, burn-in shift. */
    fun tick() {
        val now = SystemClock.elapsedRealtime()
        val pages = Cfg.pages()
        val rotateSec = Cfg.json.optInt("pageIntervalSec", 15)
        if (autoRotate && !nightMode && pages.size > 1 && rotateSec > 0 &&
            now - lastPageSwitch >= rotateSec * 1000L
        ) {
            pageIndex = langkah(pages, 1)
            lastPageSwitch = now
        }
        val shiftSec = Cfg.json.optInt("burnInShiftSec", 90)
        if (shiftSec > 0 && now - lastShift >= shiftSec * 1000L) {
            shiftIndex = (shiftIndex + 1) % 8
            lastShift = now
        }
        invalidate()
    }

    /**
     * Halaman dilewati kalau dimatikan lewat halaman setting, atau kalau tidak punya widget:
     * keduanya sama-sama cuma menyisakan layar hampa selama satu putaran penuh.
     */
    private fun tampil(p: JSONObject): Boolean =
        !p.optBoolean("disabled", false) && (p.optJSONArray("widgets")?.length() ?: 0) > 0

    /** Halaman tampil berikutnya ke arah [arah]; tetap di tempat kalau tidak ada kandidat. */
    private fun langkah(pages: List<JSONObject>, arah: Int): Int {
        for (i in 1..pages.size) {
            val cand = ((pageIndex + arah * i) % pages.size + pages.size) % pages.size
            if (tampil(pages[cand])) return cand
        }
        return pageIndex
    }

    /** Tap kiri/kanan: ikut melewati halaman mati, supaya "mati" berarti benar-benar hilang. */
    fun step(arah: Int) {
        val pages = Cfg.pages()
        if (pages.isEmpty()) return
        val next = langkah(pages, arah)
        if (next == pageIndex) return
        pageIndex = next
        lastPageSwitch = SystemClock.elapsedRealtime()
        flash(pages[pageIndex].optString("name", I18n.t("hal {n}", "n" to (pageIndex + 1))))
    }

    /** Lompatan langsung (endpoint /page) dihormati apa adanya, termasuk ke halaman mati. */
    fun goTo(index: Int) {
        val pages = Cfg.pages()
        if (pages.isEmpty()) return
        pageIndex = ((index % pages.size) + pages.size) % pages.size
        lastPageSwitch = SystemClock.elapsedRealtime()
        flash(pages[pageIndex].optString("name", I18n.t("hal {n}", "n" to (pageIndex + 1))))
    }

    fun resetPage() { pageIndex = 0; lastPageSwitch = SystemClock.elapsedRealtime() }

    private fun flash(msg: String, durasiMs: Long = 1200) {
        flash = msg
        flashUntil = SystemClock.elapsedRealtime() + durasiMs
        invalidate()
    }

    /** Lebar/tinggi logis: pada rotasi 90/270 sisi-sisinya bertukar. */
    private val vw: Int get() = if (Displays.rotation() % 180 == 90) height else width
    private val vh: Int get() = if (Displays.rotation() % 180 == 90) width else height

    override fun onDraw(canvas: Canvas) {
        val rot = Displays.rotation()
        if (rot != 0) {
            // gambar di ruang logis lalu diputar; isi tetap dihitung seolah layar tidak diputar
            canvas.translate(width / 2f, height / 2f)
            canvas.rotate(rot.toFloat())
            canvas.translate(-vw / 2f, -vh / 2f)
        }
        val s = Math.min(vw / 512f, vh / 260f).coerceAtLeast(0.4f)
        val dc = Dc(canvas, s)
        // Panel fisiknya bersudut membulat: kanvas dipangkas mengikuti bentuk itu supaya kotak
        // widget ikut melengkung dan tidak ada yang tampak "terpotong" di pojok.
        val corner = Screen.radius(this)
        if (corner > 0f && Cfg.json.optBoolean("cornerClip", true)) {
            canvas.clipPath(Screen.roundedPath(vw.toFloat(), vh.toFloat(), corner))
        }
        Skin.background(canvas, vw, vh, s)

        if (nightMode && Alarms.ringing == null) { drawNight(dc); return }

        // Anti burn-in: nudge the whole frame around a few pixels every so often.
        val amp = Cfg.json.optInt("burnInShiftPx", 2).toFloat()
        val dx = arrayOf(0f, amp, amp, 0f, -amp, -amp, -amp, 0f)[shiftIndex] * s
        val dy = arrayOf(0f, 0f, amp, amp, amp, 0f, -amp, -amp)[shiftIndex] * s
        canvas.save()
        canvas.translate(dx, dy)

        val pages = Cfg.pages()
        if (pages.isEmpty()) {
            dc.text(I18n.t("config kosong"), vw / 2f, vh / 2f, dc.sp(16f), Cfg.color("warn"), Paint.Align.CENTER, dc.strong)
            dc.text(I18n.t("buka http://<ip>:{port}", "port" to Cfg.json.optInt("configPort", 8099)), vw / 2f,
                vh / 2f + dc.sp(16f), dc.sp(10f), Cfg.color("dim"), Paint.Align.CENTER)
            canvas.restore()
            return
        }
        if (pageIndex >= pages.size) pageIndex = 0
        val terlihat = pages.indices.filter { tampil(pages[it]) }
        // Kalau semua halaman dimatikan/kosong, layar hitam tanpa keterangan bikin bingung.
        if (terlihat.isEmpty() && pages.any { it.optBoolean("disabled", false) }) {
            dc.text(I18n.t("semua halaman mati"), vw / 2f, vh / 2f, dc.sp(14f), Cfg.color("warn"),
                Paint.Align.CENTER, dc.strong)
            dc.text(I18n.t("hidupkan lewat http://<ip>:{port}", "port" to Cfg.json.optInt("configPort", 8099)), vw / 2f,
                vh / 2f + dc.sp(15f), dc.sp(9f), Cfg.color("dim"), Paint.Align.CENTER)
            canvas.restore()
            return
        }
        val page = pages[pageIndex]

        // isi digeser masuk sesuai lengkungan sudut
        val pad = Screen.safeInset(this, dc.sp(4f))
        var top = pad
        if (Cfg.json.optBoolean("showBar", true)) {
            top = drawBar(dc, page, terlihat, pad)
        }
        drawGrid(dc, page, RectF(pad, top, vw - pad, vh - pad))

        if (menuOpen) drawMenu(dc)
        Ntfy.popup()?.let { drawNtfy(dc, it) }
        // alarm menimpa segalanya, termasuk popup ntfy dan menu
        Alarms.ringing?.let { drawAlarm(dc, it) }

        flash?.let {
            if (SystemClock.elapsedRealtime() < flashUntil) {
                val w = dc.measure(it, dc.sp(11f), dc.strong) + dc.sp(14f)
                val box = RectF(vw / 2f - w / 2, vh - dc.sp(20f), vw / 2f + w / 2, vh - dc.sp(4f))
                dc.rect(box, Cfg.color("accent"), radius = dc.sp(8f))
                dc.text(it, box.centerX(), box.centerY() + dc.sp(4f), dc.sp(11f),
                    Cfg.color("bg"), Paint.Align.CENTER, dc.strong)
            } else flash = null
        }
        canvas.restore()
    }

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
    private fun drawMenu(dc: Dc) {
        val pad = Screen.safeInset(this, dc.sp(6f))
        val box = RectF(pad, pad, vw - pad, vh - pad)
        dc.p.reset(); dc.p.color = Cfg.color("bg"); dc.p.alpha = 235
        dc.canvas.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), dc.p)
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

    fun closeMenu() { menuOpen = false; invalidate() }

    /** Pesan singkat di layar, dipakai untuk memberi tahu cara kembali sebelum dashboard keluar. */
    fun flashPesan(teks: String) { flash(teks, 1800) }

    /** Pesan ntfy menimpa seluruh layar sebentar — itu gunanya notifikasi. */
    /** Dua tombol besar, satu-satunya cara menghentikannya — persis alarm sungguhan. */
    private fun alarmButtons(): Pair<RectF, RectF> {
        val pad = Screen.safeInset(this, sp(6f))
        val top = vh - pad - sp(42f)
        val mid = vw / 2f
        return RectF(pad, top, mid - sp(3f), vh - pad) to RectF(mid + sp(3f), top, vw - pad, vh - pad)
    }

    private fun sp(v: Float) = v * Math.min(vw / 512f, vh / 260f).coerceAtLeast(0.4f)

    private fun drawAlarm(dc: Dc, a: JSONObject) {
        // latar merah/aksen berdenyut sekali per detik: tidak mungkin dikira widget biasa
        val denyut = ((SystemClock.elapsedRealtime() / 500) % 2L).toInt()
        val warna = Cfg.color(if (denyut == 0) "bad" else "warn")
        dc.p.reset(); dc.p.color = Cfg.color("bg")
        dc.canvas.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), dc.p)

        val pad = Screen.safeInset(this, dc.sp(5f))
        val box = RectF(pad, pad, vw - pad, vh - pad)
        dc.p.reset(); dc.p.isAntiAlias = Skin.antiAlias()
        dc.p.style = Paint.Style.STROKE; dc.p.strokeWidth = dc.sp(2.5f); dc.p.color = warna
        dc.canvas.drawRoundRect(box, dc.sp(8f), dc.sp(8f), dc.p)

        val (kiri, kanan) = alarmButtons()
        val jam = SimpleDateFormat("HH:mm", I18n.locale()).format(Date())
        val label = a.optString("label").ifEmpty { I18n.t("alarm") }

        val isi = RectF(box.left + dc.sp(6f), box.top + dc.sp(4f), box.right - dc.sp(6f), kiri.top - dc.sp(4f))
        val labelH = dc.sp(13f)
        val size = dc.fitBox(jam, isi.width(), (isi.height() - labelH) * 0.86f,
            isi.height() * 1.2f, dc.sp(12f), dc.strong)
        dc.text(jam, isi.centerX(),
            dc.baselineFor(jam, size, dc.strong, isi.top + (isi.height() - labelH) / 2),
            size, warna, Paint.Align.CENTER, dc.strong)
        dc.textFit(label.uppercase(I18n.locale()), isi.centerX(), isi.bottom, dc.sp(12f),
            isi.width(), Cfg.color("fg"), Paint.Align.CENTER, dc.strong)

        val menit = a.optInt("snoozeMin", 5).coerceIn(1, 60)
        tombolAlarm(dc, kiri, I18n.t("TUNDA {n}m", "n" to menit), Cfg.color("dim"))
        tombolAlarm(dc, kanan, I18n.t("MATIKAN"), warna)
    }

    private fun tombolAlarm(dc: Dc, r: RectF, teks: String, warna: Int) {
        dc.rect(r, Cfg.color("card"), radius = dc.sp(7f))
        dc.p.reset(); dc.p.isAntiAlias = Skin.antiAlias()
        dc.p.style = Paint.Style.STROKE; dc.p.strokeWidth = dc.sp(1.4f); dc.p.color = warna
        dc.canvas.drawRoundRect(r, dc.sp(7f), dc.sp(7f), dc.p)
        dc.textFit(teks, r.centerX(), r.centerY() + dc.sp(4f), dc.sp(13f), r.width() - dc.sp(8f),
            warna, Paint.Align.CENTER, dc.strong)
    }

    private fun drawNtfy(dc: Dc, m: Ntfy.Msg) {
        val pad = Screen.safeInset(this, dc.sp(6f))
        val box = RectF(pad, pad, vw - pad, vh - pad)
        // redupkan isi di belakangnya dulu supaya pesan benar-benar menonjol
        dc.p.reset(); dc.p.color = Cfg.color("bg"); dc.p.alpha = 225
        dc.canvas.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), dc.p)

        val accent = when {
            m.priority >= 5 -> Cfg.color("bad")
            m.priority == 4 -> Cfg.color("warn")
            else -> Cfg.color("accent")
        }
        Skin.panel(dc, box)
        dc.p.reset(); dc.p.isAntiAlias = Skin.antiAlias()
        dc.p.style = android.graphics.Paint.Style.STROKE
        dc.p.strokeWidth = dc.sp(2f); dc.p.color = accent
        dc.canvas.drawRoundRect(box, dc.sp(8f), dc.sp(8f), dc.p)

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
    private fun wrap(dc: Dc, text: String, maxW: Float, size: Float, tf: android.graphics.Typeface,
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

    private fun drawNight(dc: Dc) {
        val time = SimpleDateFormat("HH:mm", I18n.locale()).format(Date())
        // Dim, small and re-positioned each shift: the screen may sit like this for hours.
        val x = vw * (0.25f + 0.5f * (shiftIndex / 7f))
        val y = vh * (0.35f + 0.3f * ((shiftIndex * 3 % 8) / 7f))
        dc.text(time, x, y, dc.sp(22f), Cfg.color("dim"), Paint.Align.CENTER, dc.strong, alpha = 120)
    }

    private fun drawBar(dc: Dc, page: JSONObject, terlihat: List<Int>, pad: Float): Float {
        val h = dc.sp(13f)
        // teks bar menempel tepi; di layar membulat ia harus ikut masuk
        val name = page.optString("name", I18n.t("hal {n}", "n" to (pageIndex + 1))).uppercase(I18n.locale())
        dc.text(name, pad, pad + dc.sp(9f), dc.sp(10f), Cfg.color("accent"), spacing = 0.1f)

        val clock = SimpleDateFormat(Cfg.json.optString("barClock", "HH:mm"), I18n.locale()).format(Date())
        var right = vw - pad
        val batt = Store.num("batt.level")
        if (batt != null) {
            val txt = "${batt.toInt()}%"
            val charging = (Store.resolve("batt.charging") as? Boolean) == true
            val color = when {
                charging -> Cfg.color("good")
                batt < 15 -> Cfg.color("bad")
                batt < 30 -> Cfg.color("warn")
                else -> Cfg.color("dim")
            }
            right -= dc.text(txt, right, pad + dc.sp(9f), dc.sp(10f), color, Paint.Align.RIGHT) + dc.sp(6f)
        }
        right -= dc.text(clock, right, pad + dc.sp(9f), dc.sp(10f), Cfg.color("fg"), Paint.Align.RIGHT, dc.strong) + dc.sp(8f)

        if (terlihat.size > 1) {
            val r = dc.sp(1.6f)
            val gap = dc.sp(6f)
            var x = right - (terlihat.size - 1) * gap
            for (i in terlihat) {
                dc.dot(x, pad + dc.sp(6f), r, if (i == pageIndex) Cfg.color("accent") else Cfg.color("line"))
                x += gap
            }
        }
        return pad + h
    }

    private fun drawGrid(dc: Dc, page: JSONObject, area: RectF) {
        val widgets = page.optJSONArray("widgets") ?: return
        val cols = page.optInt("cols", 3).coerceIn(1, 8)
        val rows = page.optInt("rows", 2).coerceIn(1, 8)
        val gap = dc.sp(page.optInt("gap", 4).toFloat())
        val cellW = (area.width() - gap * (cols - 1)) / cols
        val cellH = (area.height() - gap * (rows - 1)) / rows
        val taken = Array(rows) { BooleanArray(cols) }

        for (i in 0 until widgets.length()) {
            val w = widgets.optJSONObject(i) ?: continue
            val ww = w.optInt("w", 1).coerceIn(1, cols)
            val wh = w.optInt("h", 1).coerceIn(1, rows)
            val slot = findSlot(taken, w.optInt("col", -1), w.optInt("row", -1), ww, wh) ?: continue
            val (row, col) = slot
            for (r in row until row + wh) for (c in col until col + ww) taken[r][c] = true
            val rect = RectF(
                area.left + col * (cellW + gap),
                area.top + row * (cellH + gap),
                area.left + col * (cellW + gap) + cellW * ww + gap * (ww - 1),
                area.top + row * (cellH + gap) + cellH * wh + gap * (wh - 1)
            )
            runCatching { Widgets.draw(dc, rect, w) }
                .onFailure { Log.e("widget $i draw failed", it) }
        }
    }

    private fun findSlot(taken: Array<BooleanArray>, wantCol: Int, wantRow: Int, w: Int, h: Int): Pair<Int, Int>? {
        val rows = taken.size
        val cols = taken[0].size
        fun free(r: Int, c: Int): Boolean {
            if (r + h > rows || c + w > cols) return false
            for (rr in r until r + h) for (cc in c until c + w) if (taken[rr][cc]) return false
            return true
        }
        if (wantRow >= 0 && wantCol >= 0) return if (free(wantRow, wantCol)) wantRow to wantCol else null
        for (r in 0 until rows) for (c in 0 until cols) if (free(r, c)) return r to c
        return null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downAt = SystemClock.elapsedRealtime(); return true }
            MotionEvent.ACTION_UP -> {
                // Alarm menyerap seluruh sentuhan: tap di luar tombol sengaja tidak melakukan
                // apa-apa, supaya tidak terhenti karena tersenggol di saku.
                Alarms.ringing?.let {
                    val rot = Displays.rotation()
                    val px = when (rot) {
                        90 -> event.y; 180 -> width - event.x; 270 -> height - event.y; else -> event.x
                    }
                    val py = when (rot) {
                        90 -> width - event.x; 180 -> height - event.y; 270 -> event.x; else -> event.y
                    }
                    val (kiri, kanan) = alarmButtons()
                    when {
                        kiri.contains(px, py) -> flash(Alarms.snooze())
                        kanan.contains(px, py) -> flash(Alarms.dismiss())
                    }
                    invalidate()
                    return true
                }
                if (Ntfy.popup() != null) {          // tap pertama menutup pesan, bukan ganti halaman
                    Ntfy.dismissPopup(); invalidate(); return true
                }
                if (menuOpen) {
                    val rot = Displays.rotation()
                    val px = when (rot) {            // titik sentuh dipetakan ke ruang logis
                        90 -> event.y; 180 -> width - event.x; 270 -> height - event.y; else -> event.x
                    }
                    val py = when (rot) {
                        90 -> width - event.x; 180 -> height - event.y; 270 -> event.x; else -> event.y
                    }
                    val pilih = menuRects.firstOrNull { it.first.contains(px, py) }?.second
                    menuOpen = false
                    invalidate()
                    if (pilih != null && pilih != "batal") onMenuAction?.invoke(pilih)
                    return true
                }
                val held = SystemClock.elapsedRealtime() - downAt
                if (held > 700) {                       // tahan lama membuka menu, termasuk jalan keluar
                    menuOpen = true
                    invalidate()
                    return true
                }
                val rot = Displays.rotation()
                val lx = when (rot) {              // koordinat sentuh dipetakan balik ke ruang logis
                    90 -> event.y / height
                    180 -> 1f - event.x / width
                    270 -> 1f - event.y / height
                    else -> event.x / width
                }
                val x = lx
                when {
                    x < 0.3f -> step(-1)
                    x > 0.7f -> step(1)
                    else -> {
                        autoRotate = !autoRotate
                        flash(if (autoRotate) "auto" else "pause")
                    }
                }
                return true
            }
        }
        return true
    }
}
