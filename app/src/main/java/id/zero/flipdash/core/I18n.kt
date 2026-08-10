package id.zero.flipdash.core

import java.util.Locale

/**
 * Teks yang digambar di cover screen, dalam beberapa bahasa.
 *
 * Sama seperti di halaman setting (assets/i18n.js): teks Indonesia itu sendiri yang jadi
 * kunci, jadi kunci yang belum diterjemahkan tampil apa adanya dalam bahasa Indonesia
 * dan bukan kotak kosong. Bahasanya dibaca dari `"lang"` di config.json — satu setelan
 * untuk halaman setting dan untuk HP.
 *
 * Yang masuk sini hanya teks yang dilihat pemakai. Log sengaja dibiarkan bahasa Inggris:
 * itu untuk yang membaca `./fd log`, bukan untuk layar 1,9".
 */
object I18n {

    /** Bahasa yang tersedia, dengan locale untuk format tanggal/jam. */
    private val locales = mapOf(
        "id" to Locale("id", "ID"),
        "en" to Locale.UK
    )

    private val en = mapOf(
        // menu di layar (tahan ±1 detik)
        "MENU  ·  tap salah satu" to "MENU  ·  tap one",
        "Keluar (beri layar ke SamSprung)" to "Exit (hand the screen to SamSprung)",
        "Jeda 10 menit" to "Pause 10 minutes",
        "Refresh data sekarang" to "Refresh data now",
        "Batal" to "Cancel",

        // keadaan kosong
        "config kosong" to "config is empty",
        "buka http://<ip>:{port}" to "open http://<ip>:{port}",
        "semua halaman mati" to "every page is off",
        "hidupkan lewat http://<ip>:{port}" to "turn one on at http://<ip>:{port}",
        "hal {n}" to "page {n}",

        // widget
        "menunggu data…" to "waiting for data…",
        "belum ada pesan" to "no messages yet",
        "tidak ada alarm" to "no alarms",
        "tiap hari" to "every day",
        "hari kerja" to "weekdays",
        "akhir pekan" to "weekends",
        // huruf kecil, sama seperti yang digambar Widgets.hariRingkas()
        "@day:sen" to "mon",
        "@day:sel" to "tue",
        "@day:rab" to "wed",
        "@day:kam" to "thu",
        "@day:jum" to "fri",
        "@day:sab" to "sat",
        "@day:min" to "sun",

        // alarm berbunyi
        "alarm" to "alarm",
        "TUNDA {n}m" to "SNOOZE {n}m",
        "MATIKAN" to "DISMISS",
        "ditunda" to "snoozed",

        // popup ntfy
        "tap = tutup" to "tap = close",

        // status ntfy
        "tersambung" to "connected",
        "menyambung…" to "connecting…",
        "belum ada topic" to "no topics yet",
        "mati" to "off",
        "tersambung ({n} topic)" to "connected ({n} topics)",
        "{a}/{b} tersambung" to "{a}/{b} connected",
        "putus: {e}" to "dropped: {e}",

        // notifikasi layanan latar
        "dashboard cover screen aktif" to "cover screen dashboard running",

        // satuan durasi ringkas — kuncinya huruf Indonesia (h=hari, j=jam, m=menit)
        "@unit:h" to "d",
        "@unit:j" to "h",
        "@unit:m" to "m"
    )

    private val dicts = mapOf("en" to en)

    fun lang(): String {
        val l = Cfg.json.optString("lang").ifEmpty { "id" }
        return if (l == "id" || dicts.containsKey(l)) l else "id"
    }

    fun locale(): Locale = locales[lang()] ?: locales["id"]!!

    /**
     * t("TUNDA {n}m", "n" to 5). Kunci ber-awalan `@ruang:` dipakai untuk kata pendek
     * (nama hari, satuan) supaya tidak bentrok dengan teks lain; kalau belum diterjemahkan
     * awalannya dibuang saja.
     */
    fun t(key: String, vararg vars: Pair<String, Any?>): String {
        val hit = dicts[lang()]?.get(key)
        var out = hit ?: key.replace(Regex("^@\\w+:"), "")
        for ((k, v) in vars) out = out.replace("{$k}", v.toString())
        return out
    }

    /**
     * Status ntfy dibiarkan tersimpan dalam bahasa Indonesia — nilainya juga terbaca sebagai
     * path data (`ntfy.status`), jadi tidak boleh berubah tiap ganti bahasa. Terjemahannya
     * dilakukan saat digambar; bentuk yang berangka dicocokkan dengan pola.
     */
    fun status(s: String): String {
        if (dicts[lang()] == null) return s
        Regex("^tersambung \\((\\d+) topic\\)$").find(s)?.let {
            return t("tersambung ({n} topic)", "n" to it.groupValues[1])
        }
        Regex("^(\\d+)/(\\d+) tersambung$").find(s)?.let {
            return t("{a}/{b} tersambung", "a" to it.groupValues[1], "b" to it.groupValues[2])
        }
        Regex("^putus: (.*)$").find(s)?.let { return t("putus: {e}", "e" to it.groupValues[1]) }
        return t(s)
    }
}
