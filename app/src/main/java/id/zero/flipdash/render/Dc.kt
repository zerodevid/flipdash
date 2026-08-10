package id.zero.flipdash.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import id.zero.flipdash.core.Cfg

/** Drawing context: one paint, one scale factor, a few helpers tuned for a 512x260 panel. */
class Dc(val canvas: Canvas, val s: Float) {

    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private val baseLabel: Typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    private val baseStrong: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    /** Faces follow the active style, so a pixel theme really is drawn in a pixel font. */
    val label: Typeface get() = Skin.labelFace(baseLabel)
    val strong: Typeface get() = Skin.numberFace(baseStrong)
    val mono: Typeface = Typeface.create("monospace", Typeface.BOLD)

    fun sp(v: Float) = v * s

    /**
     * Small fixed-size text (titles, units) needs a nudge per font: Press Start 2P renders huge
     * for its point size and VT323 renders small. Values are size-fitted already, so they pass through.
     */
    private fun effSize(size: Float, tf: Typeface): Float =
        if (tf === strong) size else size * Skin.labelScale() * Cfg.textScale()

    fun text(
        str: String, x: Float, y: Float, size: Float, color: Int,
        align: Paint.Align = Paint.Align.LEFT, tf: Typeface = label,
        alpha: Int = 255, spacing: Float = 0f
    ): Float {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.textSize = effSize(size, tf); p.color = color; p.alpha = alpha
        p.textAlign = align; p.typeface = tf; p.letterSpacing = spacing
        canvas.drawText(str, x, y, p)
        return p.measureText(str)
    }

    fun measure(str: String, size: Float, tf: Typeface): Float {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.textSize = effSize(size, tf); p.typeface = tf
        return p.measureText(str)
    }

    /** Largest size (<= start) at which [str] still fits [maxW]. */
    fun fit(str: String, maxW: Float, start: Float, min: Float, tf: Typeface): Float {
        var size = start
        while (size > min && measure(str, size, tf) > maxW) size -= 1f
        return size
    }

    private val bounds = android.graphics.Rect()

    private fun bounds(str: String, size: Float, tf: Typeface): android.graphics.Rect {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.textSize = effSize(size, tf); p.typeface = tf
        p.getTextBounds(str, 0, str.length, bounds)
        return bounds
    }

    /**
     * Fits width *and* height. Necessary because a pixel font draws far taller than its point
     * size, so width-only fitting sends big numbers straight out of their cell.
     */
    fun fitBox(str: String, maxW: Float, maxH: Float, start: Float, min: Float, tf: Typeface): Float {
        var size = start
        while (size > min) {
            val b = bounds(str, size, tf)
            if (b.width() <= maxW && b.height() <= maxH) break
            size -= 1f
        }
        return size
    }

    /** Baseline that puts the ink of [str] centred on [centerY], whatever the font's metrics. */
    fun baselineFor(str: String, size: Float, tf: Typeface, centerY: Float): Float {
        val b = bounds(str, size, tf)
        return centerY - (b.top + b.bottom) / 2f
    }

    /**
     * Draws small text, shrinking it until it fits [maxW]. Needed because label sizes are user
     * scalable and the pixel font is very wide — otherwise sub-labels run into their neighbours.
     */
    fun textFit(
        str: String, x: Float, y: Float, size: Float, maxW: Float, color: Int,
        align: Paint.Align = Paint.Align.LEFT, tf: Typeface = label, alpha: Int = 255
    ): Float {
        var s = size
        while (s > sp(6f) && measure(str, s, tf) > maxW) s -= 0.5f
        return text(str, x, y, s, color, align, tf, alpha)
    }

    fun rect(r: RectF, fill: Int, stroke: Int? = null, radius: Float = sp(6f), strokeW: Float = sp(1f)) {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.style = Paint.Style.FILL; p.color = fill
        canvas.drawRoundRect(r, radius, radius, p)
        if (stroke != null) {
            p.style = Paint.Style.STROKE; p.color = stroke; p.strokeWidth = strokeW
            canvas.drawRoundRect(r, radius, radius, p)
        }
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, w: Float) {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.color = color; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x0, y0, x1, y1, p)
    }

    fun dot(x: Float, y: Float, r: Float, color: Int) {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.color = color; p.style = Paint.Style.FILL
        canvas.drawCircle(x, y, r, p)
    }

    fun arc(r: RectF, start: Float, sweep: Float, color: Int, w: Float, round: Boolean = true) {
        p.reset(); p.isAntiAlias = Skin.antiAlias()
        p.style = Paint.Style.STROKE; p.color = color; p.strokeWidth = w
        if (round) p.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(r, start, sweep, false, p)
    }
}
