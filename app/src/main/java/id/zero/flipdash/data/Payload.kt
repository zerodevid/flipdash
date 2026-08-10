package id.zero.flipdash.data

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Whatever came back over the wire — JSON, prometheus text, `key=value` lines, or a number
 * buried in prose — turned into something [id.zero.flipdash.core.Store] can hold.
 */
internal object Payload {

    fun parse(text: String, format: String, def: JSONObject): Any? = when (format) {
        "json" -> JSONTokener(text).nextValue()
        "prom" -> prometheus(text)
        "lines" -> JSONArray(text.lines().filter { it.isNotBlank() })
        "number" -> extract(text, def)?.trim()?.toDoubleOrNull()
            ?: throw IllegalStateException("no number in '${text.take(60).trim()}'")
        "kv" -> keyValue(text)
        else -> extract(text, def)?.trim() ?: text.trim()
    }

    /** Optional `regex` narrows raw text down to capture group 1 (or the whole match). */
    private fun extract(text: String, def: JSONObject): String? {
        val re = def.optString("regex")
        if (re.isEmpty()) return text
        val m = Regex(re).find(text) ?: return null
        return if (m.groupValues.size > 1) m.groupValues[1] else m.value
    }

    /** `key=value` or `key: value` lines (df, getprop, tailscale-ish output). */
    private fun keyValue(text: String): JSONObject {
        val o = JSONObject()
        text.lineSequence().forEach { l ->
            val m = Regex("^\\s*\\[?([\\w.\\-/ ]+?)\\]?\\s*[:=]\\s*\\[?(.*?)\\]?\\s*$").find(l) ?: return@forEach
            val k = m.groupValues[1].trim()
            val v = m.groupValues[2].trim()
            if (k.isNotEmpty()) o.put(k, v.toDoubleOrNull() ?: v)
        }
        return o
    }

    /**
     * Prometheus text exposition (Uptime Kuma's /metrics, node_exporter, AdGuard, …) becomes:
     * `{ "metric_name": [ { "<label>": "...", "value": 1.0 }, ... ] }`
     * so a status widget can list every monitor without extra plumbing.
     */
    private fun prometheus(text: String): JSONObject {
        val out = JSONObject()
        val line = Regex("^([a-zA-Z_:][a-zA-Z0-9_:]*)(\\{(.*)\\})?\\s+(-?[\\d.eE+]+|NaN|\\+Inf|-Inf)\\s*$")
        val label = Regex("([a-zA-Z_][a-zA-Z0-9_]*)=\"((?:[^\"\\\\]|\\\\.)*)\"")
        for (raw in text.lineSequence()) {
            val l = raw.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val m = line.find(l) ?: continue
            val name = m.groupValues[1]
            val entry = JSONObject()
            label.findAll(m.groupValues[3]).forEach { lm ->
                entry.put(lm.groupValues[1], lm.groupValues[2].replace("\\\"", "\""))
            }
            entry.put("value", m.groupValues[4].toDoubleOrNull() ?: Double.NaN)
            (out.optJSONArray(name) ?: JSONArray().also { out.put(name, it) }).put(entry)
        }
        return out
    }
}
