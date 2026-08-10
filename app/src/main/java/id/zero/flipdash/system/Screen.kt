package id.zero.flipdash.system

import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log

/**
 * Panel cover Z Flip 3 sudutnya membulat, jadi konten di pojok bisa terpotong panel fisik.
 * Radiusnya dicari berurutan: setelan manual → bentuk layar dari sistem → radius sudut yang
 * dilaporkan → tebakan aman. Hasilnya dipakai untuk memangkas kanvas dan memberi jarak isi.
 */
object Screen {

    private var cached: Float? = null
    private var cachedFor: Int = -1
    /** Nilai terakhir yang dipakai, supaya halaman setting bisa menampilkan bentuk yang sama. */
    @Volatile var lastRadius: Float = 0f
        private set

    /** Radius sudut dalam piksel layar. */
    fun radius(view: View): Float {
        val manual = Cfg.json.optDouble("cornerRadius", -1.0)
        if (manual >= 0) { lastRadius = manual.toFloat(); return lastRadius }

        val key = view.width * 31 + view.height
        cached?.let { if (cachedFor == key) { lastRadius = it; return it } }

        var r = 0f
        var how = "tidak terdeteksi"
        val d = runCatching { view.display }.getOrNull()

        if (Build.VERSION.SDK_INT >= 34 && d != null) {
            runCatching {
                d.shape?.getPath()?.let { p ->
                    val derived = deriveFromPath(p, view.width, view.height)
                    if (derived > 0f) { r = derived; how = "dari DisplayShape" }
                }
            }.onFailure { Log.w("DisplayShape tidak terbaca: ${it.message}") }
        }
        if (r <= 0f && d != null) {
            runCatching {
                val positions = intArrayOf(
                    RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
                    RoundedCorner.POSITION_BOTTOM_RIGHT, RoundedCorner.POSITION_BOTTOM_LEFT
                )
                for (pos in positions) d.getRoundedCorner(pos)?.let { c ->
                    if (c.radius > r) { r = c.radius.toFloat(); how = "dari RoundedCorner" }
                }
            }
        }
        if (r <= 0f) {
            // Panel kecil ini tidak melaporkan apa pun; 6% sisi pendek mendekati lengkungan aslinya.
            r = Math.min(view.width, view.height) * 0.06f
            how = "perkiraan"
        }
        cached = r; cachedFor = key; lastRadius = r
        Log.d("sudut membulat: ${r.toInt()}px ($how) untuk ${view.width}x${view.height}")
        return r
    }

    /**
     * Cari lengkungan dengan menanyakan bentuk layar: di baris paling atas, kolom pertama yang
     * masih termasuk layar kira-kira sama dengan radius sudutnya.
     */
    private fun deriveFromPath(path: Path, w: Int, h: Int): Float {
        if (w <= 0 || h <= 0) return 0f
        val region = Region()
        val clip = Region(Rect(0, 0, w, h))
        if (!region.setPath(path, clip)) return 0f
        val bounds = region.bounds
        if (bounds.width() < w / 2 || bounds.height() < h / 2) return 0f   // path bukan skala layar
        val limit = Math.min(w, h) / 3
        for (x in 0 until limit) if (region.contains(bounds.left + x, bounds.top)) return x.toFloat()
        return 0f
    }

    /** Jarak aman dari tepi supaya isi tidak masuk ke lengkungan. */
    fun safeInset(view: View, base: Float): Float =
        Math.max(base, radius(view) * 0.30f)

    fun roundedPath(w: Float, h: Float, r: Float): Path = Path().apply {
        addRoundRect(RectF(0f, 0f, w, h), r, r, Path.Direction.CW)
    }
}
