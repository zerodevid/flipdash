package id.zero.flipdash.system

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import id.zero.flipdash.DashService
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Shell
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

/**
 * Alarm sungguhan, bukan sekadar tampilan: berbunyi memakai stream ALARM (jadi tetap terdengar
 * walau dering diheningkan), bergetar berulang, menyalakan layar, dan merebut cover screen
 * meski dashboard sedang dilepas ke SamSprung. Berhenti hanya kalau ditunda atau dimatikan.
 *
 * Waktunya dihitung ulang tiap detik dari jam dinding, bukan dari timer yang dipasang sekali —
 * HP ini sering tidur berjam-jam, dan timer yang hangus tidak akan pernah berbunyi.
 */
object Alarms {

    /** Alarm yang sedang berbunyi, atau null. */
    @Volatile var ringing: JSONObject? = null
        private set
    @Volatile private var ringSince = 0L

    /** id → kapan boleh berbunyi lagi (jam dinding, ms). Dipakai tunda. */
    private val snooze = HashMap<String, Long>()
    /** Penanda "sudah berbunyi" per menit, supaya satu alarm tidak berbunyi 60× dalam semenit. */
    private val sudah = HashSet<String>()

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    private fun list(): List<JSONObject> {
        val a = Cfg.json.optJSONArray("alarms") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun idOf(a: JSONObject, i: Int): String = a.optString("id").ifEmpty { "alarm$i" }

    private fun hm(s: String): Int {
        val p = s.split(":")
        val h = p.getOrNull(0)?.toIntOrNull() ?: return -1
        val m = p.getOrNull(1)?.toIntOrNull() ?: return -1
        return h * 60 + m
    }

    /** Hari ISO: 1 Senin … 7 Minggu. Daftar kosong berarti setiap hari. */
    private fun hariIni(): Int {
        val d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)   // 1 Minggu … 7 Sabtu
        return if (d == Calendar.SUNDAY) 7 else d - 1
    }

    private fun kena(a: JSONObject, hari: Int): Boolean {
        val days = a.optJSONArray("days") ?: return true
        if (days.length() == 0) return true
        for (i in 0 until days.length()) if (days.optInt(i) == hari) return true
        return false
    }

    /**
     * Kapan alarm ini berbunyi berikutnya (epoch ms), atau null kalau mati / tidak punya hari.
     * Dipakai widget "alarm" dan halaman setting.
     */
    fun nextFire(a: JSONObject): Long? {
        if (!a.optBoolean("enabled", true)) return null
        val menit = hm(a.optString("time", "")).takeIf { it >= 0 } ?: return null
        val now = Calendar.getInstance()
        for (lompat in 0..7) {
            val c = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, lompat)
                set(Calendar.HOUR_OF_DAY, menit / 60)
                set(Calendar.MINUTE, menit % 60)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis <= now.timeInMillis) continue
            val d = c.get(Calendar.DAY_OF_WEEK).let { if (it == Calendar.SUNDAY) 7 else it - 1 }
            if (kena(a, d)) return c.timeInMillis
        }
        return null
    }

    /** Semua alarm di config, termasuk yang dimatikan — dipakai widget daftar. */
    fun all(): List<JSONObject> = list().mapIndexed { i, a ->
        if (a.optString("id").isEmpty()) JSONObject(a.toString()).put("id", idOf(a, i)) else a
    }

    /** Alarm terdekat yang akan berbunyi, sebagai (alarm, waktu) — null kalau tidak ada. */
    fun next(): Pair<JSONObject, Long>? =
        list().mapNotNull { a -> nextFire(a)?.let { a to it } }.minByOrNull { it.second }

    /** Sisa waktu tunda alarm yang sedang ditunda, atau null. */
    fun snoozedUntil(id: String): Long? = snooze[id]?.takeIf { it > System.currentTimeMillis() }

    /**
     * Dipanggil tiap detik dari activity dan tiap beberapa detik dari service, jadi alarm tetap
     * berbunyi walau dashboard sedang tidak di depan.
     */
    fun tick(ctx: Context) {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val menitKini = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val hari = hariIni()
        val kunciMenit = "${cal.get(Calendar.DAY_OF_YEAR)}-$menitKini"

        // berhenti sendiri kalau dibiarkan — alarm yang berbunyi sejam menguras baterai
        ringing?.let { r ->
            val batas = r.optInt("autoStopMin", 5).coerceIn(1, 60) * 60_000L
            if (SystemClock.elapsedRealtime() - ringSince > batas) {
                Log.d("alarm '${r.optString("label")}' berhenti sendiri setelah ${batas / 60000} menit")
                stop()
            }
            return
        }

        list().forEachIndexed { i, a ->
            if (!a.optBoolean("enabled", true)) return@forEachIndexed
            val id = idOf(a, i)

            snooze[id]?.let { sampai ->
                if (now >= sampai) { snooze.remove(id); mulai(ctx, a, id) }
                return@forEachIndexed
            }

            if (hm(a.optString("time", "")) != menitKini) return@forEachIndexed
            if (!kena(a, hari)) return@forEachIndexed
            val tanda = "$id@$kunciMenit"
            if (!sudah.add(tanda)) return@forEachIndexed
            if (sudah.size > 64) { sudah.clear(); sudah.add(tanda) }
            mulai(ctx, a, id)
        }
    }

    private fun mulai(ctx: Context, a: JSONObject, id: String) {
        val salinan = JSONObject(a.toString()).put("id", id)
        ringing = salinan
        ringSince = SystemClock.elapsedRealtime()
        Log.d("alarm berbunyi: '${a.optString("label", id)}' ${a.optString("time")}")

        // Alarm yang tidak menyalakan layar bukan alarm. Ini juga menarik dashboard kembali
        // kalau sedang dilepas ke SamSprung.
        DashService.releasedUntil = 0L
        runCatching { DashService.relaunch(ctx) }
        if (Shell.hasRoot()) Thread {
            runCatching { Shell.run("input keyevent 224", root = true, timeoutSec = 8) }
        }.start()

        if (salinan.optBoolean("sound", true)) bunyikan(ctx)
        if (salinan.optBoolean("vibrate", true)) getarkan(ctx)
    }

    private fun bunyikan(ctx: Context) {
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                runCatching { player?.stop(); player?.release() }
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)          // ikut volume alarm, bukan dering
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(ctx, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }.onFailure { Log.w("alarm bunyi gagal: ${it.message}") }
        }
    }

    private fun vib(ctx: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= 31)
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
    }.getOrNull()

    private fun getarkan(ctx: Context) {
        runCatching {
            val v = vib(ctx) ?: return
            vibrator = v
            val pola = longArrayOf(0, 500, 700)
            v.vibrate(
                VibrationEffect.createWaveform(pola, 0),                    // 0 = ulang terus
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            )
        }.onFailure { Log.w("alarm getar gagal: ${it.message}") }
    }

    private fun stop() {
        ringing = null
        runCatching { player?.stop(); player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    /** Matikan alarm yang sedang berbunyi sampai jadwal berikutnya. */
    fun dismiss(): String {
        val r = ringing ?: return "tidak ada alarm berbunyi"
        stop()
        return "alarm '${r.optString("label", r.optString("id"))}' dimatikan"
    }

    /** Tunda: berbunyi lagi setelah `snoozeMin` menit. */
    fun snooze(): String {
        val r = ringing ?: return "tidak ada alarm berbunyi"
        val menit = r.optInt("snoozeMin", 5).coerceIn(1, 60)
        snooze[r.optString("id")] = System.currentTimeMillis() + menit * 60_000L
        stop()
        return "ditunda $menit menit"
    }

    /** Bunyikan alarm pertama sekarang juga — tombol "Tes" di halaman setting. */
    fun test(ctx: Context, index: Int): String {
        val l = list()
        val a = l.getOrNull(index) ?: return "alarm tidak ada"
        mulai(ctx, a, idOf(a, index))
        return "alarm '${a.optString("label", a.optString("time"))}' dibunyikan"
    }

    fun asJson(): JSONObject = JSONObject().apply {
        put("ringing", ringing ?: JSONObject.NULL)
        val n = next()
        put("nextAt", n?.second ?: JSONObject.NULL)
        put("nextLabel", n?.first?.optString("label") ?: JSONObject.NULL)
        val s = JSONArray()
        list().forEachIndexed { i, a ->
            val id = idOf(a, i)
            s.put(JSONObject()
                .put("id", id)
                .put("nextAt", nextFire(a) ?: JSONObject.NULL)
                .put("snoozedUntil", snoozedUntil(id) ?: JSONObject.NULL))
        }
        put("alarms", s)
    }
}
