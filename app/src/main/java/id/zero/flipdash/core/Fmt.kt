package id.zero.flipdash.core

import java.util.Locale

object Fmt {

    fun num(v: Double, decimals: Int): String {
        val s = String.format(Locale.US, "%.${decimals.coerceIn(0, 6)}f", v)
        // -0.4 rounded to 0 decimals must read "0", not "-0"
        return if (s.startsWith("-") && s.drop(1).all { it == '0' || it == '.' }) s.drop(1) else s
    }

    /** 1536 -> "1.5K", 2_400_000 -> "2.4M". Keeps a 1.9" screen readable. */
    fun compact(v: Double, decimals: Int = 1): String {
        val a = Math.abs(v)
        return when {
            a >= 1_000_000_000 -> num(v / 1_000_000_000, decimals) + "G"
            a >= 1_000_000 -> num(v / 1_000_000, decimals) + "M"
            a >= 1_000 -> num(v / 1_000, decimals) + "K"
            else -> num(v, if (a < 10) decimals else 0)
        }
    }

    fun bytes(b: Double): String {
        val u = arrayOf("B", "KB", "MB", "GB", "TB")
        var v = b; var i = 0
        while (v >= 1024 && i < u.size - 1) { v /= 1024; i++ }
        return num(v, if (v < 10 && i > 0) 1 else 0) + u[i]
    }

    fun duration(sec: Long): String {
        val d = sec / 86400; val h = (sec % 86400) / 3600; val m = (sec % 3600) / 60
        // satuannya ikut bahasa: hari/jam/menit vs day/hour/minute
        val uD = I18n.t("@unit:h"); val uH = I18n.t("@unit:j"); val uM = I18n.t("@unit:m")
        return when {
            d > 0 -> "$d$uD $h$uH"
            h > 0 -> "$h$uH $m$uM"
            else -> "$m$uM"
        }
    }

    /** Applies the widget's `format` option to a raw number. */
    fun apply(v: Double, format: String?, decimals: Int): String = when (format) {
        "compact" -> compact(v)
        "bytes" -> bytes(v)
        "duration" -> duration(v.toLong())
        "int" -> num(v, 0)
        else -> num(v, decimals)
    }
}
