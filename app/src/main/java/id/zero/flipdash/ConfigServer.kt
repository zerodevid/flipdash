package id.zero.flipdash

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * A ~200 line HTTP server so the dashboard can be configured from a real keyboard.
 * The phone's main screen is dead and the cover screen is 1.9", so this is the primary UI.
 */
class ConfigServer(private val ctx: Context, private val port: Int) {

    private var socket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4)
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        Thread({
            try {
                val s = ServerSocket(port)
                socket = s
                Log.d("config server on :$port")
                while (running) {
                    val c = try { s.accept() } catch (e: Exception) { if (running) Log.w("accept: ${e.message}"); break }
                    pool.execute { handleSafely(c) }
                }
            } catch (e: Exception) {
                Log.e("config server failed to bind :$port", e)
            }
        }, "flipdash-http").start()
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        pool.shutdownNow()
    }

    private fun handleSafely(c: Socket) {
        try { handle(c) } catch (e: Exception) { Log.w("http: ${e.message}") } finally { runCatching { c.close() } }
    }

    private fun handle(c: Socket) {
        c.soTimeout = 15_000
        val input = BufferedInputStream(c.getInputStream())
        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0]
        val target = parts[1]
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "")

        val headers = HashMap<String, String>()
        while (true) {
            val h = readLine(input) ?: break
            if (h.isEmpty()) break
            val i = h.indexOf(':')
            if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
        }
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        val body = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var read = 0
            while (read < contentLength) {
                val n = input.read(buf, read, contentLength - read)
                if (n <= 0) break
                read += n
            }
            String(buf, 0, read, Charsets.UTF_8)
        } else ""

        // Static assets carry no config and are needed before the page can ask for a token —
        // gating them only breaks fonts and translations on a token-protected phone.
        // The browser fetches the icons before the page can attach a token, so they stay public.
        val publicAsset = path.startsWith("/fonts/") || path == "/i18n.js" ||
            path == "/icon.svg" || path == "/icon-180.png"
        val token = Cfg.json.optString("configToken")
        if (token.isNotEmpty() && !publicAsset && param(query, "t") != token) {
            respond(c, 403, "text/plain", "forbidden"); return
        }

        when {
            path == "/" || path == "/index.html" ->
                respond(c, 200, "text/html; charset=utf-8", asset("editor.html"))

            // The dictionaries live in their own asset: adding a language means editing
            // one file, and the settings page falls back to Indonesian if it fails to load.
            path == "/i18n.js" ->
                respond(c, 200, "application/javascript; charset=utf-8", asset("i18n.js"))

            path == "/config.json" && method == "GET" ->
                respond(c, 200, "text/plain; charset=utf-8", Cfg.file(ctx).readText(),
                    mapOf("X-Config-Version" to version(ctx)))

            path == "/config.json" && method == "POST" -> {
                // A settings tab left open elsewhere holds a stale copy; without this check the
                // last tab to hit save silently reinstates whatever it happened to remember.
                val seen = headers["x-config-version"]
                if (seen != null && seen.isNotEmpty() && seen != version(ctx)) {
                    respond(c, 409, "application/json", JSONObject()
                        .put("ok", false).put("conflict", true)
                        .put("error", "config di HP sudah berubah dari tempat lain").toString())
                } else {
                    val err = Cfg.save(ctx, body)
                    if (err == null) {
                        Engine.reload(); Engine.refreshNow()
                        respond(c, 200, "application/json",
                            JSONObject().put("ok", true).put("version", version(ctx)).toString())
                    } else {
                        respond(c, 400, "application/json",
                            JSONObject().put("ok", false).put("error", err).toString())
                    }
                }
            }

            path == "/state.json" -> {
                val out = JSONObject()
                out.put("sources", Store.dump())
                out.put("sensorsAvailable", JSONArray(SensorHub.available()))
                out.put("root", Shell.rootAvailable ?: JSONObject.NULL)
                out.put("configPath", Cfg.file(ctx).absolutePath)
                out.put("screen", JSONObject().put("cornerRadius", Screen.lastRadius))
                // halaman yang sedang tampil — satu-satunya cara memastikan halaman mati
                // benar-benar dilewati tanpa harus melihat layarnya
                out.put("page", DashActivity.instance?.view?.pageIndex ?: -1)
                out.put("display", Displays.asJson())
                out.put("alarm", Alarms.asJson())
                // penanda versi: halaman setting yang terbuka sejak sebelum update bisa tahu
                out.put("build", runCatching {
                    ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
                }.getOrDefault(0L))
                respond(c, 200, "application/json", out.toString(2))
            }

            // Everything this phone can offer, with a live sample of each — the settings page
            // turns this into a "pick what you want" gallery.
            path == "/catalog.json" -> {
                val out = JSONObject()
                val dev = JSONArray()
                for (m in listOf("battery", "cpu", "mem", "net", "storage", "uptime", "wifi", "thermal")) {
                    val entry = JSONObject().put("metric", m)
                    try {
                        entry.put("sample", DeviceMetrics.read(ctx, m, JSONObject()))
                    } catch (e: Exception) {
                        entry.put("error", e.message ?: "gagal")
                    }
                    dev.put(entry)
                }
                out.put("device", dev)
                out.put("sensors", SensorHub.probeAll())
                out.put("root", Shell.hasRoot())
                respond(c, 200, "application/json", out.toString())
            }

            // One source of truth for palettes/styles: the settings page renders whatever ships here.
            path == "/palettes.json" ->
                respond(c, 200, "application/json", Palettes.asJson().toString())

            path == "/ntfy-test" && method == "POST" -> {
                val topic = runCatching { JSONObject(body).optString("topic") }.getOrNull()
                val res = Ntfy.publishTest(topic)
                respond(c, 200, "application/json", JSONObject().put("ok", true).put("msg", res).toString())
            }

            path == "/exit" && method == "POST" -> {
                val menit = runCatching { JSONObject(body).optInt("minutes", 0) }.getOrDefault(0)
                val msg = DashService.release(ctx, menit)
                respond(c, 200, "application/json", JSONObject().put("ok", true).put("msg", msg).toString())
            }

            path == "/display" -> {
                val res = JSONObject()
                if (method == "POST") {
                    val mode = runCatching { JSONObject(body).optString("mode") }.getOrNull() ?: ""
                    res.put("msg", Displays.set(mode))
                }
                res.put("ok", true)
                res.put("display", Displays.asJson())
                respond(c, 200, "application/json", res.toString())
            }

            // tunda / matikan / uji alarm dari halaman setting — tombol yang sama ada di HP
            path == "/alarm" && method == "POST" -> {
                val b = JSONObject(body.ifEmpty { "{}" })
                val msg = when (b.optString("action")) {
                    "snooze" -> Alarms.snooze()
                    "dismiss" -> Alarms.dismiss()
                    "test" -> Alarms.test(ctx, b.optInt("index", 0))
                    else -> "aksi tidak dikenal"
                }
                respond(c, 200, "application/json",
                    JSONObject().put("ok", true).put("msg", msg).put("alarm", Alarms.asJson()).toString())
            }

            path == "/refresh" -> { Engine.refreshNow(); respond(c, 200, "application/json", """{"ok":true}""") }

            // "Coba" in the settings UI: run one source definition and hand back what it returns,
            // so a new API or shell command can be verified before it is saved.
            path == "/probe" && method == "POST" -> {
                val res = JSONObject()
                try {
                    val def = JSONObject(body)
                    val v = Sources.fetch(ctx, "probe", def)
                    res.put("ok", true).put("value", v ?: JSONObject.NULL)
                } catch (e: Exception) {
                    res.put("ok", false).put("error", e.message ?: e.javaClass.simpleName)
                }
                respond(c, 200, "application/json", res.toString())
            }

            path == "/relaunch" -> {
                DashService.relaunch(ctx)
                respond(c, 200, "application/json", """{"ok":true}""")
            }

            // Lompat ke halaman tertentu. Dihormati apa adanya, termasuk ke halaman yang
            // dimatikan — ini permintaan langsung, bukan rotasi otomatis.
            path == "/page" -> {
                val i = runCatching { JSONObject(body.ifEmpty { "{}" }).optInt("index", -1) }.getOrDefault(-1)
                val act = DashActivity.instance
                if (i >= 0 && act != null) {
                    // goTo memanggil invalidate(), jadi harus di thread UI
                    android.os.Handler(android.os.Looper.getMainLooper()).post { act.view.goTo(i) }
                    Thread.sleep(120)
                }
                respond(c, 200, "application/json", JSONObject()
                    .put("ok", true)
                    .put("page", DashActivity.instance?.view?.pageIndex ?: -1).toString())
            }

            // The settings preview loads the very same font files the dashboard draws with.
            path.startsWith("/fonts/") && !path.contains("..") -> {
                val name = path.removePrefix("/fonts/")
                try {
                    val bytes = ctx.assets.open("fonts/$name").use { it.readBytes() }
                    val tipe = when {
                        name.endsWith(".ttf") -> "font/ttf"
                        name.endsWith(".woff2") -> "font/woff2"
                        else -> "text/plain"
                    }
                    respondBytes(c, 200, tipe, bytes, mapOf("Cache-Control" to "max-age=604800"))
                } catch (e: Exception) {
                    respond(c, 404, "text/plain", "font tidak ada")
                }
            }

            // Favicon and the home-screen icon, both generated by tools-logo.py.
            path == "/icon.svg" ->
                respond(c, 200, "image/svg+xml", asset("icon.svg"),
                    mapOf("Cache-Control" to "max-age=604800"))

            path == "/icon-180.png" ->
                respondBytes(c, 200, "image/png",
                    ctx.assets.open("icon-180.png").use { it.readBytes() },
                    mapOf("Cache-Control" to "max-age=604800"))

            path == "/log.txt" -> respond(c, 200, "text/plain; charset=utf-8", Log.tail())

            path == "/health" -> respond(c, 200, "text/plain", "ok")

            else -> respond(c, 404, "text/plain", "not found")
        }
    }

    private fun param(query: String, key: String): String? = query.split("&")
        .map { it.split("=", limit = 2) }
        .firstOrNull { it[0] == key }?.getOrNull(1)

    private fun asset(name: String): String =
        ctx.assets.open(name).bufferedReader().use { it.readText() }

    private fun readLine(input: BufferedInputStream): String? {
        val bos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (bos.size() == 0) null else bos.toString("UTF-8")
            if (b == '\n'.code) return bos.toString("UTF-8").trimEnd('\r')
            bos.write(b)
        }
    }

    /** File mtime doubles as a config version: cheap, and it also catches `adb push`. */
    private fun version(ctx: Context): String = Cfg.file(ctx).lastModified().toString()

    private fun respond(c: Socket, code: Int, type: String, body: String, extra: Map<String, String> = emptyMap()) =
        respondBytes(c, code, type, body.toByteArray(Charsets.UTF_8), extra)

    private fun respondBytes(c: Socket, code: Int, type: String, bytes: ByteArray,
                             extra: Map<String, String> = emptyMap()) {
        val head = buildString {
            append("HTTP/1.1 $code ${if (code == 200) "OK" else "ERR"}\r\n")
            append("Content-Type: $type\r\n")
            extra.forEach { (k, v) -> append("$k: $v\r\n") }
            append("Content-Length: ${bytes.size}\r\n")
            // fonts ship their own caching header; everything else must never be cached
            if (extra.keys.none { it.equals("Cache-Control", true) }) append("Cache-Control: no-store\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        c.getOutputStream().apply {
            write(head.toByteArray(Charsets.UTF_8))
            write(bytes)
            flush()
        }
    }
}
