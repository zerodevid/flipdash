package id.zero.flipdash.data

import android.content.Context
import android.util.Base64
import id.zero.flipdash.core.Shell
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/**
 * Turns one entry of `sources` in the config into a value tree.
 * Throws on failure; the engine records the message and the widgets grey out.
 */
object Sources {

    fun fetch(ctx: Context, id: String, def: JSONObject): Any? =
        when (val type = def.optString("type", "http")) {
            "http" -> http(def)
            "shell" -> shell(def)
            "device" -> DeviceMetrics.read(ctx, def.optString("metric"), def)
            "sensor" -> SensorHub.value(def.optString("sensor"))
                ?: throw IllegalStateException("sensor '${def.optString("sensor")}' has no reading yet")
            "static" -> def.opt("value")
            else -> throw IllegalArgumentException("unknown source type '$type'")
        }

    // ---- http ------------------------------------------------------------------

    private val timeToken = Regex("\\{now(_ms)?(-([0-9]+)([smhd]))?\\}")

    /**
     * Beberapa API (Indodax) minta rentang waktu di URL-nya, jadi URL boleh memuat
     * `{now}`, `{now_ms}`, `{now-48h}` yang diisi saat pengambilan data.
     */
    fun expandUrl(raw: String): String = timeToken.replace(raw) { m ->
        val ms = m.groupValues[1] == "_ms"
        val n = m.groupValues[3].toLongOrNull() ?: 0L
        val unitSec = when (m.groupValues[4]) {
            "s" -> 1L; "m" -> 60L; "h" -> 3600L; "d" -> 86400L; else -> 0L
        }
        val t = System.currentTimeMillis() / 1000 - n * unitSec
        (if (ms) t * 1000 else t).toString()
    }

    private fun http(def: JSONObject): Any? {
        val url = expandUrl(def.optString("url").ifEmpty { throw IllegalArgumentException("url missing") })
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = def.optString("method", "GET").uppercase()
            conn.connectTimeout = def.optInt("timeoutSec", 10) * 1000
            conn.readTimeout = def.optInt("timeoutSec", 10) * 1000
            conn.setRequestProperty("Accept", "application/json, text/plain, */*")
            conn.setRequestProperty("User-Agent", "FlipDash/1.0")
            def.optJSONObject("headers")?.let { h ->
                h.keys().forEach { k -> conn.setRequestProperty(k, h.optString(k)) }
            }
            def.optJSONObject("basicAuth")?.let { a ->
                val raw = "${a.optString("user")}:${a.optString("pass")}"
                conn.setRequestProperty("Authorization",
                    "Basic " + Base64.encodeToString(raw.toByteArray(), Base64.NO_WRAP))
            }
            val body = def.optString("body")
            if (body.isNotEmpty()) {
                conn.doOutput = true
                if (conn.getRequestProperty("Content-Type") == null)
                    conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let { s ->
                val bos = ByteArrayOutputStream()
                s.use { it.copyTo(bos) }
                bos.toString("UTF-8")
            } ?: ""
            if (code !in 200..299) throw IllegalStateException("HTTP $code ${text.take(120).trim()}")
            return Payload.parse(text, def.optString("format", "json"), def)
        } finally {
            conn.disconnect()
        }
    }

    // ---- shell -----------------------------------------------------------------

    private fun shell(def: JSONObject): Any? {
        val cmd = def.optString("cmd").ifEmpty { throw IllegalArgumentException("cmd missing") }
        val out = Shell.run(cmd, def.optBoolean("root", false), def.optInt("timeoutSec", 15).toLong())
        return Payload.parse(out, def.optString("format", "text"), def)
    }
}
