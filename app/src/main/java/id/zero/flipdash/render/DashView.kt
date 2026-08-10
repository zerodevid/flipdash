package id.zero.flipdash.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.I18n
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Store
import id.zero.flipdash.render.widget.Widgets
import id.zero.flipdash.system.Alarms
import id.zero.flipdash.system.Displays
import id.zero.flipdash.system.Ntfy
import id.zero.flipdash.system.Screen
import java.text.SimpleDateFormat
import java.util.Date
import org.json.JSONObject

/**
 * The cover screen itself: which page is showing, the bar and the widget grid, and the touches
 * that move between pages. Anything drawn *over* the page — menu, ntfy popup, ringing alarm,
 * night clock — lives in [Overlays].
 */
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

    /** Menu yang muncul saat layar ditahan; jalan keluar dari dashboard ada di sini. */
    var onMenuAction: ((String) -> Unit)? = null
    private var menuOpen = false
    private val overlays = Overlays(this)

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

    // ---- halaman ----------------------------------------------------------------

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
        flash(namaHalaman(pages[pageIndex], pageIndex))
    }

    /** Lompatan langsung (endpoint /page) dihormati apa adanya, termasuk ke halaman mati. */
    fun goTo(index: Int) {
        val pages = Cfg.pages()
        if (pages.isEmpty()) return
        pageIndex = ((index % pages.size) + pages.size) % pages.size
        lastPageSwitch = SystemClock.elapsedRealtime()
        flash(namaHalaman(pages[pageIndex], pageIndex))
    }

    fun resetPage() { pageIndex = 0; lastPageSwitch = SystemClock.elapsedRealtime() }

    private fun namaHalaman(p: JSONObject, index: Int): String =
        p.optString("name", I18n.t("hal {n}", "n" to (index + 1)))

    private fun flash(msg: String, durasiMs: Long = 1200) {
        flash = msg
        flashUntil = SystemClock.elapsedRealtime() + durasiMs
        invalidate()
    }

    /** Pesan singkat di layar, dipakai untuk memberi tahu cara kembali sebelum dashboard keluar. */
    fun flashPesan(teks: String) { flash(teks, 1800) }

    fun closeMenu() { menuOpen = false; invalidate() }

    // ---- menggambar --------------------------------------------------------------

    /** Lebar/tinggi logis: pada rotasi 90/270 sisi-sisinya bertukar. */
    internal val vw: Int get() = if (Displays.rotation() % 180 == 90) height else width
    internal val vh: Int get() = if (Displays.rotation() % 180 == 90) width else height

    /** Skala gambar terhadap panel acuan 512 × 260, juga dipakai di luar onDraw. */
    internal fun sp(v: Float) = v * Math.min(vw / 512f, vh / 260f).coerceAtLeast(0.4f)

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

        if (nightMode && Alarms.ringing == null) { overlays.night(dc, shiftIndex); return }

        // Anti burn-in: nudge the whole frame around a few pixels every so often.
        val amp = Cfg.json.optInt("burnInShiftPx", 2).toFloat()
        val dx = arrayOf(0f, amp, amp, 0f, -amp, -amp, -amp, 0f)[shiftIndex] * s
        val dy = arrayOf(0f, 0f, amp, amp, amp, 0f, -amp, -amp)[shiftIndex] * s
        canvas.save()
        canvas.translate(dx, dy)

        val pages = Cfg.pages()
        if (pages.isEmpty()) {
            pesanKosong(dc, I18n.t("config kosong"), dc.sp(16f),
                I18n.t("buka http://<ip>:{port}", "port" to Cfg.json.optInt("configPort", 8099)),
                dc.sp(10f), dc.sp(16f))
            canvas.restore()
            return
        }
        if (pageIndex >= pages.size) pageIndex = 0
        val terlihat = pages.indices.filter { tampil(pages[it]) }
        // Kalau semua halaman dimatikan/kosong, layar hitam tanpa keterangan bikin bingung.
        if (terlihat.isEmpty() && pages.any { it.optBoolean("disabled", false) }) {
            pesanKosong(dc, I18n.t("semua halaman mati"), dc.sp(14f),
                I18n.t("hidupkan lewat http://<ip>:{port}", "port" to Cfg.json.optInt("configPort", 8099)),
                dc.sp(9f), dc.sp(15f))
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

        if (menuOpen) overlays.menu(dc)
        Ntfy.popup()?.let { overlays.ntfy(dc, it) }
        // alarm menimpa segalanya, termasuk popup ntfy dan menu
        Alarms.ringing?.let { overlays.alarm(dc, it) }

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

    /** Layar tanpa isi: satu baris sebab, satu baris jalan keluarnya. */
    private fun pesanKosong(dc: Dc, judul: String, judulSize: Float,
                            petunjuk: String, petunjukSize: Float, jarak: Float) {
        dc.text(judul, vw / 2f, vh / 2f, judulSize, Cfg.color("warn"), Paint.Align.CENTER, dc.strong)
        dc.text(petunjuk, vw / 2f, vh / 2f + jarak, petunjukSize, Cfg.color("dim"), Paint.Align.CENTER)
    }

    private fun drawBar(dc: Dc, page: JSONObject, terlihat: List<Int>, pad: Float): Float {
        val h = dc.sp(13f)
        // teks bar menempel tepi; di layar membulat ia harus ikut masuk
        val name = namaHalaman(page, pageIndex).uppercase(I18n.locale())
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

    // ---- sentuhan ----------------------------------------------------------------

    /** Titik sentuh dipetakan balik ke ruang logis, sesuai rotasi layar. */
    private fun logicalX(e: MotionEvent): Float = when (Displays.rotation()) {
        90 -> e.y; 180 -> width - e.x; 270 -> height - e.y; else -> e.x
    }

    private fun logicalY(e: MotionEvent): Float = when (Displays.rotation()) {
        90 -> width - e.x; 180 -> height - e.y; 270 -> e.x; else -> e.y
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downAt = SystemClock.elapsedRealtime(); return true }
            MotionEvent.ACTION_UP -> {
                // Alarm menyerap seluruh sentuhan: tap di luar tombol sengaja tidak melakukan
                // apa-apa, supaya tidak terhenti karena tersenggol di saku.
                Alarms.ringing?.let {
                    val (kiri, kanan) = overlays.alarmButtons()
                    val px = logicalX(event); val py = logicalY(event)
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
                    val pilih = overlays.menuHit(logicalX(event), logicalY(event))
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
                val x = logicalX(event) / vw            // sepertiga kiri/kanan = ganti halaman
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
