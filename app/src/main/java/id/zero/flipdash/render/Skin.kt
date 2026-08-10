package id.zero.flipdash.render

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log

/**
 * How things are drawn, separate from what colour they are. Widgets ask Skin for a panel, a
 * gauge, a bar or a sparkline and get whatever the chosen style says those look like.
 */
object Skin {

    // Normal and bold are kept as distinct objects on purpose: Dc tells label text from value
    // text by identity, and these fonts have no real bold of their own.
    private var pixelN: Typeface? = null
    private var pixelB: Typeface? = null
    private var termN: Typeface? = null
    private var termB: Typeface? = null

    fun init(ctx: Context) {
        if (pixelN != null) return
        val pixel = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/PressStart2P.ttf") }
            .getOrElse { Log.w("pixel font missing: ${it.message}"); Typeface.MONOSPACE }
        val term = runCatching { Typeface.createFromAsset(ctx.assets, "fonts/VT323.ttf") }
            .getOrElse { Log.w("terminal font missing: ${it.message}"); Typeface.MONOSPACE }
        pixelN = Typeface.create(pixel, Typeface.NORMAL)
        pixelB = Typeface.create(pixel, Typeface.BOLD)
        termN = Typeface.create(term, Typeface.NORMAL)
        termB = Typeface.create(term, Typeface.BOLD)
    }

    fun style(): String = Cfg.style()
    private val pixel get() = style() == "pixel"
    private val terminal get() = style() == "terminal"
    private val modern get() = style() == "modern"

    fun antiAlias(): Boolean = !pixel

    /** Big numbers. Pixel and terminal styles bring their own face. */
    fun numberFace(fallback: Typeface): Typeface = when (style()) {
        "pixel" -> pixelB ?: fallback
        "terminal" -> termB ?: fallback
        else -> fallback
    }

    fun labelFace(fallback: Typeface): Typeface = when (style()) {
        "pixel" -> pixelN ?: fallback
        "terminal" -> termN ?: fallback
        else -> fallback
    }

    /** Press Start 2P renders huge for its point size; VT323 renders small. */
    fun labelScale(): Float = when (style()) {
        "pixel" -> 0.85f      // Press Start 2P memang lebar, tapi 0,72 bikin judul nyaris tak terbaca
        "terminal" -> 1.35f
        else -> 1f
    }

    fun titleSpacing(): Float = if (pixel) 0f else 0.08f

    // ---- helpers ---------------------------------------------------------------

    fun lighten(c: Int, f: Float): Int = Color.rgb(
        (Color.red(c) + (255 - Color.red(c)) * f).toInt().coerceIn(0, 255),
        (Color.green(c) + (255 - Color.green(c)) * f).toInt().coerceIn(0, 255),
        (Color.blue(c) + (255 - Color.blue(c)) * f).toInt().coerceIn(0, 255)
    )

    fun alpha(c: Int, a: Int): Int = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    private fun snap(v: Float, grid: Float): Float = Math.round(v / grid) * grid

    // ---- panel -----------------------------------------------------------------

    fun panel(dc: Dc, r: RectF, selected: Boolean = false) {
        val bg = Cfg.color("panel")
        val line = Cfg.color("line")
        val p = dc.p
        p.reset(); p.isAntiAlias = antiAlias()
        when (style()) {
            "pixel" -> {
                val g = dc.sp(2f)
                val q = RectF(snap(r.left, g), snap(r.top, g), snap(r.right, g), snap(r.bottom, g))
                p.style = Paint.Style.FILL; p.color = bg
                dc.canvas.drawRect(q, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = g; p.color = line
                dc.canvas.drawRect(q, p)
            }
            "terminal" -> {
                p.style = Paint.Style.FILL; p.color = alpha(bg, 170)
                dc.canvas.drawRect(r, p)
                // sudut bertanda, bukan bingkai penuh — khas antarmuka terminal
                p.style = Paint.Style.STROKE; p.strokeWidth = dc.sp(1f); p.color = line
                val t = dc.sp(6f)
                val c = dc.canvas
                c.drawLine(r.left, r.top, r.left + t, r.top, p);  c.drawLine(r.left, r.top, r.left, r.top + t, p)
                c.drawLine(r.right - t, r.top, r.right, r.top, p); c.drawLine(r.right, r.top, r.right, r.top + t, p)
                c.drawLine(r.left, r.bottom - t, r.left, r.bottom, p); c.drawLine(r.left, r.bottom, r.left + t, r.bottom, p)
                c.drawLine(r.right, r.bottom - t, r.right, r.bottom, p); c.drawLine(r.right - t, r.bottom, r.right, r.bottom, p)
            }
            "minimal" -> {
                p.style = Paint.Style.FILL; p.color = bg
                dc.canvas.drawRoundRect(r, dc.sp(6f), dc.sp(6f), p)
                p.style = Paint.Style.STROKE; p.strokeWidth = dc.sp(1f); p.color = line
                dc.canvas.drawRoundRect(r, dc.sp(6f), dc.sp(6f), p)
            }
            else -> {
                val rad = dc.sp(8f)
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(r.left, r.top, r.left, r.bottom,
                    lighten(bg, 0.06f), bg, Shader.TileMode.CLAMP)
                dc.canvas.drawRoundRect(r, rad, rad, p)
                p.shader = null
                // garis tipis di tepi atas bikin kotak terlihat sedikit "terangkat"
                p.style = Paint.Style.STROKE; p.strokeWidth = dc.sp(1f)
                p.color = alpha(Color.WHITE, 14)
                dc.canvas.drawRoundRect(RectF(r.left + 1, r.top + 1, r.right - 1, r.bottom - 1), rad, rad, p)
                p.color = line
                dc.canvas.drawRoundRect(r, rad, rad, p)
            }
        }
        if (selected) {
            p.reset(); p.isAntiAlias = antiAlias()
            p.style = Paint.Style.STROKE; p.strokeWidth = dc.sp(1.5f); p.color = Cfg.color("accent")
            if (pixel) dc.canvas.drawRect(r, p) else dc.canvas.drawRoundRect(r, dc.sp(8f), dc.sp(8f), p)
        }
    }

    /** Latar seluruh layar; terminal dapat garis pindai, pixel dapat titik-titik kisi. */
    fun background(canvas: Canvas, w: Int, h: Int, s: Float) {
        canvas.drawColor(Cfg.color("bg"))
        val p = Paint()
        when (style()) {
            "terminal" -> {
                p.color = alpha(Cfg.color("fg"), 10)
                p.strokeWidth = 1f
                var y = 0f
                while (y < h) { canvas.drawLine(0f, y, w.toFloat(), y, p); y += 3f * s }
            }
            "pixel" -> {
                p.color = alpha(Cfg.color("line"), 60)
                val step = 8f * s
                var y = step
                while (y < h) { var x = step
                    while (x < w) { canvas.drawPoint(x, y, p); x += step }
                    y += step }
            }
        }
    }

    // ---- gauge -----------------------------------------------------------------

    fun gauge(dc: Dc, box: RectF, frac: Float, color: Int, stroke: Float) {
        val track = Cfg.color("line")
        val p = dc.p
        p.reset(); p.isAntiAlias = antiAlias()
        p.style = Paint.Style.STROKE
        when (style()) {
            "pixel" -> {
                // 18 blok terpisah, bukan busur mulus
                val seg = 18
                p.strokeWidth = stroke; p.strokeCap = Paint.Cap.BUTT
                for (i in 0 until seg) {
                    val a = 135f + 270f / seg * i
                    p.color = if (i < Math.round(frac * seg)) color else track
                    dc.canvas.drawArc(box, a + 1.5f, 270f / seg - 3f, false, p)
                }
            }
            "terminal" -> {
                p.strokeWidth = dc.sp(1.5f); p.color = track; p.strokeCap = Paint.Cap.BUTT
                dc.canvas.drawArc(box, 135f, 270f, false, p)
                p.strokeWidth = stroke * 0.7f; p.color = color
                if (frac > 0f) dc.canvas.drawArc(box, 135f, 270f * frac, false, p)
                // garis skala tiap 10%
                p.strokeWidth = dc.sp(1f); p.color = alpha(Cfg.color("dim"), 140)
                for (i in 0..10) {
                    val a = Math.toRadians((135f + 27f * i).toDouble())
                    val cx = box.centerX(); val cy = box.centerY()
                    val rr = box.width() / 2 + stroke * 0.6f
                    dc.canvas.drawPoint((cx + Math.cos(a) * rr).toFloat(), (cy + Math.sin(a) * rr).toFloat(), p)
                }
            }
            else -> {
                p.strokeWidth = stroke; p.strokeCap = Paint.Cap.ROUND
                p.color = if (modern) alpha(track, 200) else track
                dc.canvas.drawArc(box, 135f, 270f, false, p)
                if (frac > 0f) {
                    if (modern) {
                        p.shader = LinearGradient(box.left, box.top, box.right, box.bottom,
                            color, lighten(color, 0.45f), Shader.TileMode.CLAMP)
                    }
                    p.color = color
                    dc.canvas.drawArc(box, 135f, 270f * frac, false, p)
                    p.shader = null
                    if (modern) {
                        // titik di ujung busur, penanda posisi nilai
                        val a = Math.toRadians((135f + 270f * frac).toDouble())
                        val cx = box.centerX() + Math.cos(a) * box.width() / 2
                        val cy = box.centerY() + Math.sin(a) * box.height() / 2
                        p.style = Paint.Style.FILL; p.color = lighten(color, 0.6f)
                        dc.canvas.drawCircle(cx.toFloat(), cy.toFloat(), stroke * 0.28f, p)
                    }
                }
            }
        }
    }

    // ---- bar -------------------------------------------------------------------

    fun bar(dc: Dc, track: RectF, frac: Float, color: Int) {
        val line = Cfg.color("line")
        val p = dc.p
        p.reset(); p.isAntiAlias = antiAlias()
        p.style = Paint.Style.FILL
        val h = track.height()
        when (style()) {
            "pixel" -> {
                val block = dc.sp(6f); val gap = dc.sp(2f)
                var x = track.left
                val filledTo = track.left + track.width() * frac
                while (x + block <= track.right) {
                    p.color = if (x + block <= filledTo) color else line
                    dc.canvas.drawRect(x, track.top, x + block, track.bottom, p)
                    x += block + gap
                }
            }
            "terminal" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = dc.sp(1f); p.color = line
                dc.canvas.drawRect(track, p)
                p.style = Paint.Style.FILL; p.color = color
                val inset = dc.sp(2f)
                if (frac > 0f) dc.canvas.drawRect(track.left + inset, track.top + inset,
                    track.left + inset + (track.width() - inset * 2) * frac, track.bottom - inset, p)
            }
            else -> {
                p.color = line
                dc.canvas.drawRoundRect(track, h / 2, h / 2, p)
                if (frac > 0f) {
                    val w = Math.max(h, track.width() * frac)
                    if (modern) p.shader = LinearGradient(track.left, track.top, track.left + w, track.top,
                        color, lighten(color, 0.4f), Shader.TileMode.CLAMP)
                    p.color = color
                    dc.canvas.drawRoundRect(RectF(track.left, track.top, track.left + w, track.bottom),
                        h / 2, h / 2, p)
                    p.shader = null
                }
            }
        }
    }

    // ---- sparkline --------------------------------------------------------------

    fun spark(dc: Dc, r: RectF, hist: List<Float>, color: Int, fill: Boolean) {
        if (hist.size < 2 || r.height() <= 2f) return
        val lo = hist.min(); val hi = hist.max()
        val span = if (hi - lo < 1e-6f) 1f else hi - lo
        val dx = r.width() / (hist.size - 1)
        val px = { i: Int -> r.left + dx * i }
        val py = { v: Float -> r.bottom - (v - lo) / span * r.height() }
        val p = dc.p
        p.reset(); p.isAntiAlias = antiAlias()

        if (pixel) {
            // Diagram batang retro: riwayat diringkas jadi beberapa kolom bercelah, kalau tidak
            // ratusan titik menyatu jadi satu blok padat.
            p.style = Paint.Style.FILL
            val cols = (r.width() / dc.sp(7f)).toInt().coerceIn(6, 28)
            val colW = r.width() / cols
            val bar = colW - dc.sp(2f)
            for (c in 0 until cols) {
                val from = c * hist.size / cols
                val to = Math.max(from + 1, (c + 1) * hist.size / cols)
                val avg = hist.subList(from, Math.min(to, hist.size)).average().toFloat()
                val x = r.left + colW * c
                val y = py(avg)
                p.color = alpha(color, 80)
                if (fill) dc.canvas.drawRect(x, y, x + bar, r.bottom, p)
                p.color = color
                dc.canvas.drawRect(x, y, x + bar, y + dc.sp(2f), p)
            }
            return
        }

        val path = Path()
        path.moveTo(px(0), py(hist[0]))
        if (modern) {
            // haluskan dengan titik tengah — cukup untuk grafik selebar 150 px
            for (i in 1 until hist.size) {
                val x0 = px(i - 1); val y0 = py(hist[i - 1])
                val x1 = px(i); val y1 = py(hist[i])
                path.quadTo(x0, y0, (x0 + x1) / 2, (y0 + y1) / 2)
            }
            path.lineTo(px(hist.size - 1), py(hist.last()))
        } else {
            for (i in 1 until hist.size) path.lineTo(px(i), py(hist[i]))
        }

        if (fill && !terminal) {
            val f = Path(path)
            f.lineTo(r.right, r.bottom); f.lineTo(r.left, r.bottom); f.close()
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(r.left, r.top, r.left, r.bottom,
                alpha(color, if (modern) 110 else 60), alpha(color, 0), Shader.TileMode.CLAMP)
            dc.canvas.drawPath(f, p)
            p.shader = null
        }
        p.style = Paint.Style.STROKE
        p.color = color
        p.strokeWidth = if (terminal) dc.sp(1.2f) else dc.sp(1.8f)
        p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND
        dc.canvas.drawPath(path, p)

        if (modern) {
            p.style = Paint.Style.FILL
            p.color = alpha(color, 70)
            dc.canvas.drawCircle(px(hist.size - 1), py(hist.last()), dc.sp(3.2f), p)
            p.color = lighten(color, 0.5f)
            dc.canvas.drawCircle(px(hist.size - 1), py(hist.last()), dc.sp(1.7f), p)
        }
    }

    /** Titik status: kotak di gaya pixel, bulat + halo di gaya modern. */
    fun statusDot(dc: Dc, x: Float, y: Float, r: Float, color: Int) {
        val p = dc.p
        p.reset(); p.isAntiAlias = antiAlias()
        p.style = Paint.Style.FILL
        if (pixel) {
            p.color = color
            dc.canvas.drawRect(x - r, y - r, x + r, y + r, p)
        } else {
            if (modern) { p.color = alpha(color, 60); dc.canvas.drawCircle(x, y, r * 2f, p) }
            p.color = color
            dc.canvas.drawCircle(x, y, r, p)
        }
    }
}
