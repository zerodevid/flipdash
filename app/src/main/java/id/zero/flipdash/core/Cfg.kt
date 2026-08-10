package id.zero.flipdash.core

import android.content.Context
import android.graphics.Color
import android.os.FileObserver
import java.io.File
import org.json.JSONObject

/**
 * The whole app is driven by one JSON file. It lives on external app storage so it can be
 * pushed with a plain `adb push` (no root needed) and edited from the browser config server.
 */
object Cfg {

    @Volatile
    var json: JSONObject = JSONObject()
        private set

    private val listeners = ArrayList<() -> Unit>()
    private var observer: FileObserver? = null

    fun file(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "config.json")

    fun load(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) {
            f.parentFile?.mkdirs()
            f.writeText(ctx.assets.open("default_config.json").bufferedReader().use { it.readText() })
        }
        json = try {
            JSONObject(stripComments(f.readText()))
        } catch (e: Exception) {
            Log.w("config unreadable, falling back to defaults: ${e.message}")
            try {
                JSONObject(stripComments(ctx.assets.open("default_config.json").bufferedReader().use { it.readText() }))
            } catch (e2: Exception) {
                JSONObject()
            }
        }
    }

    /** @return null on success, or the parse error message. */
    fun save(ctx: Context, text: String): String? {
        return try {
            JSONObject(stripComments(text))          // validate before touching the file
            file(ctx).writeText(text)
            load(ctx)
            notifyChanged()
            null
        } catch (e: Exception) {
            e.message ?: "invalid JSON"
        }
    }

    fun watch(ctx: Context) {
        val f = file(ctx)
        observer?.stopWatching()
        @Suppress("DEPRECATION")
        val o = object : FileObserver(f.parentFile!!.absolutePath, CLOSE_WRITE or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path == f.name) {
                    load(ctx)
                    notifyChanged()
                }
            }
        }
        o.startWatching()
        observer = o
    }

    fun onChange(l: () -> Unit) { synchronized(listeners) { listeners.add(l) } }

    private fun notifyChanged() {
        val copy = synchronized(listeners) { listeners.toList() }
        copy.forEach { runCatching { it() } }
    }

    /** JSON has no comments; allow whole-line `//` ones so the config stays self-documenting. */
    fun stripComments(s: String): String =
        s.lineSequence().filter { !it.trimStart().startsWith("//") }.joinToString("\n")

    // ---- convenience accessors -------------------------------------------------

    fun sources(): JSONObject = json.optJSONObject("sources") ?: JSONObject()
    fun pages(): List<JSONObject> {
        val a = json.optJSONArray("pages") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    fun style(): String = json.optString("style").ifEmpty { "modern" }

    /**
     * A widget points at data either as `"value": "src.path"` or `"source"` + `"path"`.
     * Config shape, not drawing: the engine reads it to know which values to remember.
     */
    fun widgetSpec(w: JSONObject): String? {
        w.optString("value").takeIf { it.isNotEmpty() }?.let { return it }
        val src = w.optString("source").takeIf { it.isNotEmpty() } ?: return null
        val path = w.optString("path")
        return if (path.isEmpty()) src else "$src.$path"
    }

    /** Pengali untuk semua teks kecil (judul, satuan, baris daftar) — layar 1,9" butuh ini. */
    fun textScale(): Float = json.optDouble("textScale", 1.15).toFloat().coerceIn(0.7f, 2.0f)

    /** Colours resolve as: per-key override in `theme` → chosen palette → Midnight. */
    fun color(name: String?, fallback: String = "fg"): Int {
        val n = name ?: fallback
        if (n.startsWith("#")) return runCatching { Color.parseColor(n) }.getOrDefault(Color.WHITE)
        val palette = Palettes.colors(json.optString("palette").ifEmpty { null })
        val override = json.optJSONObject("theme")?.optString(n).takeIf { !it.isNullOrEmpty() }
        val hex = override ?: palette[n] ?: palette[fallback] ?: "#FFFFFF"
        return runCatching { Color.parseColor(hex) }.getOrDefault(Color.WHITE)
    }
}
