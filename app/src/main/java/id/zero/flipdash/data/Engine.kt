package id.zero.flipdash.data

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Store
import org.json.JSONObject

/**
 * One background thread per source group is overkill for a 1.9" screen; a single worker
 * thread with staggered postDelayed loops keeps wakeups cheap and predictable.
 */
object Engine {

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private lateinit var appCtx: Context
    private val tokens = ArrayList<Any>()

    @Volatile
    var onUpdate: (() -> Unit)? = null

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        if (thread == null) {
            thread = HandlerThread("flipdash-engine").also { it.start() }
            handler = Handler(thread!!.looper)
        }
        SensorHub.init(appCtx)
        schedule()
    }

    /** Dipakai Displays untuk melempar dashboard kembali ke cover screen. */
    fun appContext(): Context = appCtx

    fun stop() {
        cancelAll()
        thread?.quitSafely()
        thread = null; handler = null
    }

    fun reload() {
        cancelAll()
        schedule()
    }

    private fun cancelAll() {
        val h = handler ?: return
        synchronized(tokens) {
            tokens.forEach { h.removeCallbacksAndMessages(it) }
            tokens.clear()
        }
    }

    private fun schedule() {
        val h = handler ?: return
        SensorHub.syncWithConfig()
        registerHistory()
        val sources = Cfg.sources()
        var stagger = 0L
        for (id in sources.keys()) {
            val def = sources.optJSONObject(id) ?: continue
            if (def.optBoolean("disabled", false)) continue
            val token = Any()
            synchronized(tokens) { tokens.add(token) }
            val interval = (def.optDouble("intervalSec", 30.0) * 1000).toLong().coerceAtLeast(500L)
            val loop = object : Runnable {
                override fun run() {
                    tick(id, def)
                    h.postAtTime(this, token, android.os.SystemClock.uptimeMillis() + interval)
                }
            }
            h.postAtTime(loop, token, android.os.SystemClock.uptimeMillis() + stagger)
            stagger += 120     // avoid a thundering herd of HTTP calls on startup
        }
    }

    private fun tick(id: String, def: JSONObject) {
        try {
            val v = Sources.fetch(appCtx, id, def)
            Store.put(id, v, null)
        } catch (e: Exception) {
            Store.put(id, null, e.message ?: e.javaClass.simpleName)
            Log.w("source '$id' failed: ${e.message}")
        }
        Store.sampleSourceHistory(id)
        onUpdate?.invoke()
    }

    /** Sparkline widgets declare what they want to remember; register it before the first tick. */
    private fun registerHistory() {
        Store.clearHistoryKeys()
        for (page in Cfg.pages()) {
            val ws = page.optJSONArray("widgets") ?: continue
            for (i in 0 until ws.length()) {
                val w = ws.optJSONObject(i) ?: continue
                if (w.optString("type") != "spark") continue
                val spec = Cfg.widgetSpec(w) ?: continue
                Store.track(spec, w.optInt("points", 60))
            }
        }
    }

    /** Forced refresh (long-press on the screen, or POST /refresh). */
    fun refreshNow() {
        val h = handler ?: return
        h.post {
            val sources = Cfg.sources()
            for (id in sources.keys()) {
                val def = sources.optJSONObject(id) ?: continue
                if (!def.optBoolean("disabled", false)) tick(id, def)
            }
        }
    }
}
