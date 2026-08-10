package id.zero.flipdash.core

import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/** Latest value of every source, plus rolling history for sparklines. */
object Store {

    class Meta(@Volatile var updatedAt: Long = 0L, @Volatile var error: String? = null)

    private val values = ConcurrentHashMap<String, Any>()
    private val meta = ConcurrentHashMap<String, Meta>()
    private val history = ConcurrentHashMap<String, Hist>()

    class Hist(val max: Int) {
        private val buf = ArrayDeque<Float>()
        fun add(v: Float) = synchronized(buf) {
            buf.addLast(v); while (buf.size > max) buf.removeFirst()
        }
        fun snapshot(): List<Float> = synchronized(buf) { buf.toList() }
    }

    fun put(id: String, value: Any?, error: String? = null) {
        if (value != null) values[id] = value
        val m = meta.getOrPut(id) { Meta() }
        m.error = error
        if (error == null) m.updatedAt = System.currentTimeMillis()
    }

    fun metaOf(id: String): Meta = meta.getOrPut(id) { Meta() }
    fun rootOf(id: String): Any? = values[id]
    fun ids(): Set<String> = values.keys

    /** `"batt.level"`, `"kuma.monitor_status.0.value"`, `"tail.Peer[2].Online"`. */
    fun resolve(spec: String?): Any? {
        if (spec.isNullOrBlank()) return null
        val parts = splitPath(spec)
        if (parts.isEmpty()) return null
        var cur: Any? = values[parts[0]] ?: return null
        for (i in 1 until parts.size) cur = step(cur, parts[i]) ?: return null
        return cur
    }

    private fun step(cur: Any?, key: String): Any? = when (cur) {
        is JSONObject -> cur.opt(key)
        is JSONArray -> key.toIntOrNull()?.let { if (it in 0 until cur.length()) cur.opt(it) else null }
        else -> null
    }

    fun splitPath(spec: String): List<String> =
        spec.replace("[", ".").replace("]", "").split('.').filter { it.isNotEmpty() }

    fun num(spec: String?): Double? = toNum(resolve(spec))

    fun toNum(v: Any?): Double? = when (v) {
        null -> null
        is Number -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull()
            ?: Regex("-?\\d+(\\.\\d+)?").find(v)?.value?.toDoubleOrNull()
        else -> null
    }

    fun str(spec: String?): String? = when (val v = resolve(spec)) {
        null -> null
        is Double -> Fmt.num(v, if (v == Math.floor(v)) 0 else 2)
        else -> v.toString()
    }

    // ---- history ---------------------------------------------------------------

    fun track(spec: String, max: Int) { history.getOrPut(spec) { Hist(max.coerceIn(2, 600)) } }

    fun sampleSourceHistory(sourceId: String) {
        for ((spec, h) in history) {
            if (spec == sourceId || spec.startsWith("$sourceId.")) num(spec)?.let { h.add(it.toFloat()) }
        }
    }

    fun historyOf(spec: String): List<Float> = history[spec]?.snapshot() ?: emptyList()

    fun clearHistoryKeys() = history.clear()

    /** Everything currently known, for the /state.json endpoint of the config server. */
    fun dump(): JSONObject {
        val out = JSONObject()
        for ((id, v) in values) {
            val m = meta[id]
            out.put(id, JSONObject().apply {
                put("value", v)
                put("ageSec", if (m == null || m.updatedAt == 0L) JSONObject.NULL
                    else (System.currentTimeMillis() - m.updatedAt) / 1000)
                put("error", m?.error ?: JSONObject.NULL)
            })
        }
        return out
    }
}
