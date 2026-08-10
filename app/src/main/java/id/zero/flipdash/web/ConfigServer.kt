package id.zero.flipdash.web

import android.content.Context
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import java.io.BufferedInputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * The phone's main screen is dead and the cover screen is 1.9", so this little server is the
 * primary UI: it accepts connections, checks the token, and hands the request to [Routes].
 */
class ConfigServer(private val ctx: Context, private val port: Int) {

    private var socket: ServerSocket? = null
    private val pool = Executors.newFixedThreadPool(4)
    private val routes = Routes(ctx)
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
        val req = readRequest(BufferedInputStream(c.getInputStream())) ?: return
        c.send(if (allowed(req)) routes.handle(req) else reply(403, "text/plain", "forbidden"))
    }

    /**
     * Static assets carry no config and are needed before the page can ask for a token —
     * gating them only breaks fonts and translations on a token-protected phone.
     * The browser fetches the icons before the page can attach a token, so they stay public.
     */
    private fun allowed(req: Request): Boolean {
        val token = Cfg.json.optString("configToken")
        if (token.isEmpty()) return true
        val publicAsset = req.path.startsWith("/fonts/") || req.path == "/i18n.js" ||
            req.path == "/icon.svg" || req.path == "/icon-180.png"
        return publicAsset || req.param("t") == token
    }
}
