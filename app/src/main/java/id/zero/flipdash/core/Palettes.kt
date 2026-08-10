package id.zero.flipdash.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Ready-made palettes rather than hand-rolled colours: these are the published values of
 * well-known editor themes, so contrast and hue relationships are already solved.
 * Config picks one with `"palette": "<id>"`; anything in `"theme"` overrides it per key.
 */
object Palettes {

    private fun p(
        bg: String, panel: String, line: String, fg: String, dim: String,
        accent: String, accent2: String, good: String, warn: String, bad: String
    ) = mapOf(
        "bg" to bg, "panel" to panel, "line" to line, "fg" to fg, "dim" to dim,
        "accent" to accent, "accent2" to accent2, "good" to good, "warn" to warn, "bad" to bad
    )

    /** id to (nama tampil, warna). Urutan dipertahankan untuk galeri di halaman setting. */
    val all: LinkedHashMap<String, Pair<String, Map<String, String>>> = linkedMapOf(
        "midnight" to ("Midnight" to p(
            "#000000", "#0B0E13", "#1A212B", "#E8EDF2", "#6D7A88",
            "#4CC2FF", "#7FD8FF", "#3DDC84", "#FFB020", "#FF4D4D")),

        "catppuccin-mocha" to ("Catppuccin Mocha" to p(
            "#11111B", "#1E1E2E", "#313244", "#CDD6F4", "#7F849C",
            "#89B4FA", "#B4BEFE", "#A6E3A1", "#F9E2AF", "#F38BA8")),

        "tokyo-night" to ("Tokyo Night" to p(
            "#16161E", "#1A1B26", "#292E42", "#C0CAF5", "#565F89",
            "#7AA2F7", "#BB9AF7", "#9ECE6A", "#E0AF68", "#F7768E")),

        "nord" to ("Nord" to p(
            "#242933", "#2E3440", "#434C5E", "#ECEFF4", "#7B88A1",
            "#88C0D0", "#8FBCBB", "#A3BE8C", "#EBCB8B", "#BF616A")),

        "dracula" to ("Dracula" to p(
            "#1E1F29", "#282A36", "#44475A", "#F8F8F2", "#6272A4",
            "#8BE9FD", "#BD93F9", "#50FA7B", "#FFB86C", "#FF5555")),

        "gruvbox" to ("Gruvbox Dark" to p(
            "#1D2021", "#282828", "#3C3836", "#EBDBB2", "#928374",
            "#83A598", "#8EC07C", "#B8BB26", "#FABD2F", "#FB4934")),

        "rose-pine" to ("Rosé Pine" to p(
            "#191724", "#1F1D2E", "#403D52", "#E0DEF4", "#6E6A86",
            "#9CCFD8", "#C4A7E7", "#31748F", "#F6C177", "#EB6F92")),

        "everforest" to ("Everforest" to p(
            "#272E33", "#2D353B", "#414B50", "#D3C6AA", "#859289",
            "#7FBBB3", "#A7C080", "#A7C080", "#DBBC7F", "#E67E80")),

        "solarized" to ("Solarized Dark" to p(
            "#002B36", "#073642", "#0E4B59", "#93A1A1", "#586E75",
            "#268BD2", "#2AA198", "#859900", "#B58900", "#DC322F")),

        "phosphor" to ("Phosphor CRT" to p(
            "#050C05", "#0A1A0A", "#1D4D1D", "#7CF47C", "#3F8F3F",
            "#B6FF6B", "#7CF47C", "#7CF47C", "#F4E04D", "#FF5D5D")),

        "amber" to ("Amber CRT" to p(
            "#140A00", "#241703", "#4A2F08", "#FFB000", "#8A5F00",
            "#FFD166", "#FFB000", "#A3E635", "#FFB000", "#FF5C39")),

        "neon" to ("Neon" to p(
            "#05010D", "#120A26", "#2A1A4D", "#F2E9FF", "#7A6FA3",
            "#00F0FF", "#B14BFF", "#39FF88", "#FFD400", "#FF2E6A"))
    )

    /** Gaya penggambaran; warna dan gaya sengaja dipisah supaya bisa dicampur bebas. */
    val styles: LinkedHashMap<String, Pair<String, String>> = linkedMapOf(
        "modern" to ("Modern" to "kotak membulat, gradasi halus, garis grafik melengkung"),
        "pixel" to ("Pixel" to "kotak siku, blok-blok kasar, font pixel — tanpa anti-aliasing"),
        "terminal" to ("Terminal" to "gaya CRT lama, font VT323, garis tipis"),
        "minimal" to ("Minimal" to "polos dan datar, paling hemat piksel")
    )

    fun colors(id: String?): Map<String, String> =
        all[id ?: "midnight"]?.second ?: all["midnight"]!!.second

    fun asJson(): JSONObject {
        val out = JSONObject()
        val pal = JSONArray()
        for ((id, entry) in all) {
            pal.put(JSONObject().apply {
                put("id", id); put("name", entry.first)
                put("colors", JSONObject(entry.second as Map<*, *>))
            })
        }
        val st = JSONArray()
        for ((id, entry) in styles) {
            st.put(JSONObject().apply { put("id", id); put("name", entry.first); put("desc", entry.second) })
        }
        out.put("palettes", pal)
        out.put("styles", st)
        return out
    }
}
