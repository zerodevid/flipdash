package id.zero.flipdash.system

import id.zero.flipdash.DashService
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Shell
import id.zero.flipdash.data.Engine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Ganti mode layar Z Flip 3 dari jarak jauh. Butuh root: `cmd device_state` hanya boleh dipanggil
 * shell, bukan aplikasi biasa.
 *
 * Penting: memilih mode yang mematikan cover screen juga mematikan pengejar layar di DashService,
 * kalau tidak keduanya akan saling rebut — watchdog melempar dashboard ke display 1 sementara
 * user justru sedang ingin memakai layar depan.
 */
object Displays {

    /** id → (kunci mode, nama tampil, penjelasan). */
    val modes: List<Triple<String, String, String>> = listOf(
        Triple("cover", "Belakang saja", "layar depan mati, cover screen hidup (seperti HP dilipat)"),
        Triple("main", "Depan saja", "layar depan hidup, cover mati"),
        Triple("both", "Keduanya hidup", "layar depan dan cover menyala bersamaan"),
        Triple("tent", "Mode tenda", "posisi HP setengah berdiri"),
        Triple("half", "Setengah terbuka", "engsel setengah, layar depan aktif"),
        Triple("auto", "Ikuti engsel", "kembali normal: mengikuti HP dilipat/dibuka")
    )

    private val stateArg = mapOf(
        "cover" to "0", "tent" to "1", "half" to "2", "main" to "3", "both" to "4", "auto" to "reset"
    )
    private val stateName = mapOf(
        "0" to "CLOSED (cover saja)", "1" to "TENT", "2" to "HALF_OPENED",
        "3" to "OPENED (layar depan)", "4" to "CONCURRENT (keduanya)"
    )

    /** Mode terakhir yang diminta lewat halaman setting; "auto" berarti ikut engsel. */
    @Volatile var mode: String = "auto"
        private set

    /** Apakah dashboard boleh direbut kembali ke cover screen pada mode sekarang. */
    fun wantCover(): Boolean = mode != "main" && mode != "half" && mode != "off"

    /** Identifier device_state yang seharusnya aktif untuk mode pilihan; null = ikut engsel. */
    private fun expected(): String? = when (mode) {
        "cover" -> "0"; "tent" -> "1"; "half" -> "2"; "main" -> "3"; "both" -> "4"
        else -> null
    }

    private fun rawState(): String? =
        runCatching { Shell.run("cmd device_state print-state", root = true, timeoutSec = 8) }
            .getOrNull()?.trim()

    /**
     * CONCURRENT (`4`) dideklarasikan `cancel_when_requester_not_on_top=true`, dan yang meminta
     * adalah shell — yang tidak pernah jadi app teratas — jadi Android membatalkannya sendiri
     * setelah beberapa saat. Mode pilihan user karena itu dipasang ulang kalau tergeser.
     */
    fun enforce() {
        val want = expected() ?: return
        val now = rawState() ?: return
        if (now == want) return
        Log.d("mode layar tergeser ($now, seharusnya $want) — dipasang ulang")
        runCatching { Shell.run("cmd device_state state $want", root = true, timeoutSec = 10) }
    }

    fun current(): String {
        val raw = runCatching { Shell.run("cmd device_state print-state", root = true, timeoutSec = 8) }
            .getOrNull()?.trim() ?: return "tidak diketahui"
        return stateName[raw] ?: raw
    }

    /** @return pesan hasil untuk ditampilkan di halaman setting. */
    /** Rotasi tampilan dashboard (0/90/180/270), untuk HP yang disandarkan miring. */
    fun rotation(): Int = ((Cfg.json.optInt("rotate", 0) % 360) + 360) % 360 / 90 * 90

    fun set(mode: String): String {
        if (mode == "on" || mode == "off") return power(mode)
        val arg = stateArg[mode] ?: return "mode '$mode' tidak dikenal"
        if (!Shell.hasRoot()) return "butuh root"
        return try {
            Shell.run("cmd device_state state $arg", root = true, timeoutSec = 10)
            this.mode = mode
            // kembalikan dashboard ke cover begitu modenya memang memakai cover
            if (wantCover()) DashService.relaunch(Engine.appContext())
            "mode: ${current()}"
        } catch (e: Exception) {
            "gagal: ${e.message}"
        }
    }

    private fun power(what: String): String {
        if (!Shell.hasRoot()) return "butuh root"
        // 224 = WAKEUP, 223 = SLEEP; dipakai supaya tidak menyalakan-mematikan bergantian
        val key = if (what == "on") 224 else 223
        return try {
            mode = if (what == "off") "off" else mode
            Shell.run("input keyevent $key", root = true, timeoutSec = 8)
            if (what == "on") {
                mode = if (mode == "off") "auto" else mode
                if (wantCover()) DashService.relaunch(Engine.appContext())
            }
            if (what == "on") "layar dinyalakan" else "layar dimatikan"
        } catch (e: Exception) {
            "gagal: ${e.message}"
        }
    }

    fun asJson(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("state", current())
        val arr = JSONArray()
        modes.forEach { (id, nama, ket) ->
            arr.put(JSONObject().put("id", id).put("nama", nama).put("ket", ket))
        }
        put("modes", arr)
    }
}
