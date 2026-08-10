package id.zero.flipdash.system

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Store
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/**
 * Subscribes to ntfy topics over a long-lived JSON stream, so a message shows up on the cover
 * screen the moment it is published — no polling interval to wait out.
 */
object Ntfy {

    class Msg(
        val id: String, val topic: String, val title: String, val message: String,
        val priority: Int, val tags: String, val timeSec: Long, val arrivedAt: Long
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id); put("topic", topic); put("title", title); put("message", message)
            put("priority", priority); put("tags", tags); put("time", timeSec)
            put("ageSec", (System.currentTimeMillis() - arrivedAt) / 1000)
        }
    }

    /**
     * Warna satu pesan, dipakai widget ntfy maupun popup layar penuh: merah untuk prioritas
     * darurat, kuning untuk tinggi, aksen untuk sisanya.
     */
    fun accentColor(m: Msg): Int = when {
        m.priority >= 5 -> Cfg.color("bad")
        m.priority == 4 -> Cfg.color("warn")
        else -> Cfg.color("accent")
    }

    // Thread lama bisa masih hidup sesaat setelah reload; hanya generasi terkini boleh
    // menulis status, kalau tidak pesan error basi menimpa "tersambung".
    @Volatile private var generation = 0
    private val threads = ArrayList<Thread>()
    private val seen = LinkedHashSet<String>()
    private val recent = ArrayDeque<Msg>()
    @Volatile private var running = false
    @Volatile private var appCtx: Context? = null

    @Volatile var latest: Msg? = null
        private set
    /** Diset saat pesan baru datang, dinolkan saat popup ditutup / kedaluwarsa. */
    @Volatile private var popupSince = 0L
    @Volatile private var popupMsg: Msg? = null

    @Volatile var status: String = "mati"
        private set
    /** Status per topic, supaya kalau berlangganan banyak topic ketahuan mana yang bermasalah. */
    private val perTopic = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        stop()
        val cfg = Cfg.json.optJSONObject("ntfy") ?: return
        if (!cfg.optBoolean("enabled", false)) { status = "mati"; perTopic.clear(); publish(); return }
        val server = cfg.optString("server").ifEmpty { "https://ntfy.sh" }.trimEnd('/')
        val topics = topicsOf(cfg)
        if (topics.isEmpty()) { status = "belum ada topic"; publish(); return }
        running = true
        val gen = ++generation
        perTopic.clear()
        topics.forEach { perTopic[it] = "menyambung…" }
        status = "menyambung…"
        for (t in topics) {
            val th = Thread({ listen(server, t, cfg, gen) }, "ntfy-$t")
            th.isDaemon = true
            th.start()
            threads.add(th)
        }
        publish()
    }

    fun stop() {
        running = false
        synchronized(threads) { threads.forEach { it.interrupt() }; threads.clear() }
    }

    private fun topicsOf(cfg: JSONObject): List<String> {
        cfg.optJSONArray("topics")?.let { a ->
            return (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        return cfg.optString("topic").split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun listen(server: String, topic: String, cfg: JSONObject, gen: Int) {
        fun setStatus(s: String) {
            if (gen != generation) return
            perTopic[topic] = s
            // ringkasan: berapa topic yang benar-benar tersambung
            val ok = perTopic.values.count { it == "tersambung" }
            status = when {
                perTopic.size == 1 -> perTopic.values.first()
                ok == perTopic.size -> "tersambung ($ok topic)"
                else -> "$ok/${perTopic.size} tersambung"
            }
            publish()
        }
        var backoff = 2000L
        var since = "" // kosong = hanya pesan baru; setelah reconnect pakai waktu terakhir
        while (running && gen == generation) {
            var conn: HttpURLConnection? = null
            try {
                val url = "$server/$topic/json" + if (since.isEmpty()) "" else "?since=$since"
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    // ntfy mengirim keepalive tiap ~45 detik; lebih lama dari itu berarti mati
                    readTimeout = 90_000
                    setRequestProperty("User-Agent", "FlipDash/1.0")
                    cfg.optString("token").takeIf { it.isNotEmpty() }
                        ?.let { setRequestProperty("Authorization", "Bearer $it") }
                }
                if (conn.responseCode !in 200..299) {
                    val msg = "HTTP ${conn.responseCode} @$topic"
                    setStatus(msg); throw IllegalStateException(msg)
                }
                setStatus("tersambung")
                backoff = 2000L
                conn.inputStream.bufferedReader().use { r ->
                    while (running) {
                        val line = r.readLine() ?: break
                        if (line.isBlank()) continue
                        val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                        when (o.optString("event")) {
                            "message" -> {
                                since = (o.optLong("time").takeIf { it > 0 } ?: 0L).toString()
                                onMessage(o)
                            }
                            else -> Unit                       // open / keepalive / poll_request
                        }
                    }
                }
            } catch (e: Exception) {
                if (!running || gen != generation) return
                setStatus("putus: ${e.message?.take(40)}")
            } finally {
                runCatching { conn?.disconnect() }
            }
            if (!running || gen != generation) return
            try { Thread.sleep(backoff) } catch (e: InterruptedException) { return }
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
    }

    private fun onMessage(o: JSONObject) {
        val id = o.optString("id")
        synchronized(seen) {
            if (id.isNotEmpty() && !seen.add(id)) return          // reconnect bisa mengulang pesan
            while (seen.size > 300) seen.remove(seen.first())
        }
        val tags = o.optJSONArray("tags")?.let { a ->
            (0 until a.length()).joinToString(" ") { a.optString(it) }
        } ?: ""
        val msg = Msg(
            id = id,
            topic = o.optString("topic"),
            title = o.optString("title"),
            message = o.optString("message"),
            priority = o.optInt("priority", 3),
            tags = tags,
            timeSec = o.optLong("time"),
            arrivedAt = System.currentTimeMillis()
        )
        latest = msg
        synchronized(recent) {
            recent.addFirst(msg)
            val keep = Cfg.json.optJSONObject("ntfy")?.optInt("keep", 20) ?: 20
            while (recent.size > keep.coerceIn(1, 100)) recent.removeLast()
        }
        popupMsg = msg
        popupSince = SystemClock.elapsedRealtime()
        alert(msg)
        publish()
        Log.d("ntfy: ${msg.topic} · ${msg.title} · ${msg.message.take(60)}")
    }

    private fun alert(msg: Msg) {
        val ctx = appCtx ?: return
        val cfg = Cfg.json.optJSONObject("ntfy") ?: return
        if (msg.priority < cfg.optInt("minPriority", 1)) return
        if (cfg.optBoolean("sound", true)) {
            Handler(Looper.getMainLooper()).post {
                runCatching {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    RingtoneManager.getRingtone(ctx, uri)?.apply {
                        audioAttributes = AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        play()
                    }
                }.onFailure { Log.w("ntfy sound gagal: ${it.message}") }
            }
        }
        if (cfg.optBoolean("vibrate", true)) {
            runCatching {
                val v = if (Build.VERSION.SDK_INT >= 31) {
                    (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                v.vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
            }.onFailure { Log.w("ntfy getar gagal: ${it.message}") }
        }
    }

    /** Pesan yang sedang layak ditampilkan sebagai popup, atau null. */
    fun popup(): Msg? {
        val m = popupMsg ?: return null
        val secs = Cfg.json.optJSONObject("ntfy")?.optInt("popupSec", 20) ?: 20
        if (secs <= 0) return null
        if (SystemClock.elapsedRealtime() - popupSince > secs * 1000L) { popupMsg = null; return null }
        return m
    }

    fun dismissPopup() { popupMsg = null }

    fun recent(): List<Msg> = synchronized(recent) { recent.toList() }

    /** Muncul di /state.json dan pemilih data, jadi bisa dipakai widget biasa juga. */
    private fun publish() {
        val out = JSONObject()
        out.put("status", status)
        out.put("topics", JSONObject(perTopic as Map<*, *>))
        out.put("count", synchronized(recent) { recent.size })
        latest?.let { out.put("last", it.toJson()) }
        val arr = JSONArray()
        recent().take(10).forEach { arr.put(it.toJson()) }
        out.put("messages", arr)
        Store.put("ntfy", out, null)
    }

    /** Dipakai tombol "Kirim tes" di halaman setting. */
    fun publishTest(topicOverride: String?): String {
        val cfg = Cfg.json.optJSONObject("ntfy") ?: return "ntfy belum diatur"
        val server = cfg.optString("server").ifEmpty { "https://ntfy.sh" }.trimEnd('/')
        val topic = topicOverride?.takeIf { it.isNotEmpty() } ?: topicsOf(cfg).firstOrNull()
        ?: return "belum ada topic"
        val conn = (URL("$server/$topic").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000; readTimeout = 10_000
            setRequestProperty("Title", "FlipDash")
            setRequestProperty("Tags", "white_check_mark")
            cfg.optString("token").takeIf { it.isNotEmpty() }
                ?.let { setRequestProperty("Authorization", "Bearer $it") }
        }
        return try {
            conn.outputStream.use { it.write("Tes dari halaman setting".toByteArray()) }
            if (conn.responseCode in 200..299) "terkirim ke $topic" else "HTTP ${conn.responseCode}"
        } catch (e: Exception) {
            "gagal: ${e.message}"
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
