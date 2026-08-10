package id.zero.flipdash.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import id.zero.flipdash.core.Fmt
import id.zero.flipdash.core.Shell
import java.io.File
import org.json.JSONObject

/** Metrics that come from the phone itself. Each returns a flat JSON object. */
object DeviceMetrics {

    private var prevCpu: LongArray? = null
    private var prevNet: Triple<Long, Long, Long>? = null   // rx, tx, timestamp

    fun read(ctx: Context, metric: String, def: JSONObject): JSONObject = when (metric) {
        "battery" -> battery(ctx)
        "cpu" -> cpu()
        "mem" -> mem()
        "storage" -> storage()
        "net" -> net()
        "uptime" -> uptime()
        "wifi" -> wifi(ctx)
        "thermal" -> thermal(def.optString("zone", "cpu"))
        else -> throw IllegalArgumentException("unknown device metric '$metric'")
    }

    private fun battery(ctx: Context): JSONObject {
        val i: Intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: throw IllegalStateException("no battery broadcast")
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val nowUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        return JSONObject().apply {
            put("level", level * 100.0 / scale)
            put("tempC", i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
            put("voltV", i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000.0)
            put("currentMa", nowUa / 1000.0)
            put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL)
            put("status", when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
                BatteryManager.BATTERY_STATUS_FULL -> "full"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "idle"
                else -> "unknown"
            })
            put("health", i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0))
        }
    }

    private fun cpu(): JSONObject {
        val line = Shell.readFile("/proc/stat")?.lineSequence()?.firstOrNull { it.startsWith("cpu ") }
            ?: throw IllegalStateException("/proc/stat unreadable")
        val v = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (v.size < 4) throw IllegalStateException("/proc/stat malformed")
        val idle = v[3] + (v.getOrNull(4) ?: 0)
        val total = v.sum()
        val prev = prevCpu
        prevCpu = longArrayOf(idle, total)
        val usage = if (prev == null) 0.0 else {
            val dt = (total - prev[1]).toDouble()
            val di = (idle - prev[0]).toDouble()
            if (dt <= 0) 0.0 else ((dt - di) / dt * 100.0).coerceIn(0.0, 100.0)
        }
        val cores = File("/sys/devices/system/cpu").listFiles()
            ?.count { Regex("cpu\\d+").matches(it.name) } ?: 0
        return JSONObject().apply {
            put("usage", usage)
            put("cores", cores)
            put("load1", loadAvg(0)); put("load5", loadAvg(1)); put("load15", loadAvg(2))
        }
    }

    private fun loadAvg(i: Int): Double =
        Shell.readFile("/proc/loadavg")?.trim()?.split(" ")?.getOrNull(i)?.toDoubleOrNull() ?: 0.0

    private fun mem(): JSONObject {
        val text = Shell.readFile("/proc/meminfo") ?: throw IllegalStateException("/proc/meminfo unreadable")
        val kv = HashMap<String, Double>()
        text.lineSequence().forEach { l ->
            val p = l.split(":")
            if (p.size == 2) kv[p[0].trim()] = p[1].trim().removeSuffix(" kB").trim().toDoubleOrNull() ?: 0.0
        }
        val total = kv["MemTotal"] ?: 1.0
        val avail = kv["MemAvailable"] ?: kv["MemFree"] ?: 0.0
        return JSONObject().apply {
            put("totalMb", total / 1024)
            put("availMb", avail / 1024)
            put("usedMb", (total - avail) / 1024)
            put("usedPct", (total - avail) / total * 100.0)
            put("swapUsedMb", ((kv["SwapTotal"] ?: 0.0) - (kv["SwapFree"] ?: 0.0)) / 1024)
        }
    }

    private fun storage(): JSONObject {
        fun of(path: File): JSONObject {
            val s = StatFs(path.absolutePath)
            val total = s.blockCountLong * s.blockSizeLong.toDouble()
            val free = s.availableBlocksLong * s.blockSizeLong.toDouble()
            return JSONObject().apply {
                put("totalGb", total / 1e9); put("freeGb", free / 1e9)
                put("usedGb", (total - free) / 1e9); put("usedPct", (total - free) / total * 100.0)
            }
        }
        return JSONObject().apply {
            put("data", of(Environment.getDataDirectory()))
            put("sdcard", of(Environment.getExternalStorageDirectory()))
        }
    }

    private fun net(): JSONObject {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val now = SystemClock.elapsedRealtime()
        val prev = prevNet
        prevNet = Triple(rx, tx, now)
        var rxKbps = 0.0; var txKbps = 0.0
        if (prev != null && now > prev.third) {
            val secs = (now - prev.third) / 1000.0
            rxKbps = (rx - prev.first) * 8 / 1000.0 / secs
            txKbps = (tx - prev.second) * 8 / 1000.0 / secs
        }
        return JSONObject().apply {
            put("rxKbps", rxKbps.coerceAtLeast(0.0)); put("txKbps", txKbps.coerceAtLeast(0.0))
            put("rxTotalGb", rx / 1e9); put("txTotalGb", tx / 1e9)
        }
    }

    private fun uptime(): JSONObject {
        val sec = SystemClock.elapsedRealtime() / 1000
        return JSONObject().apply {
            put("sec", sec); put("hours", sec / 3600.0); put("text", Fmt.duration(sec))
        }
    }

    @Suppress("DEPRECATION")
    private fun wifi(ctx: Context): JSONObject {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val info = wm.connectionInfo
        return JSONObject().apply {
            put("rssi", info.rssi)
            put("linkSpeedMbps", info.linkSpeed)
            put("freqMhz", info.frequency)
            put("ssid", info.ssid?.trim('"') ?: "")
            // rssi -30 excellent .. -90 unusable, mapped to 0..100 for gauges
            put("quality", ((info.rssi + 90) * 100.0 / 60.0).coerceIn(0.0, 100.0))
        }
    }

    /**
     * This SoC exposes ~90 zones; the per-core junction sensors spike constantly, so `tempC`
     * is the mean of the matching zones and `maxC` keeps the worst one for alerting.
     */
    private fun thermal(match: String): JSONObject {
        val out = JSONObject()
        // ~90 zona per bacaan; kalau ditaruh di akar, daftar path jadi tidak terpakai.
        val zonesOut = JSONObject()
        val matched = ArrayList<Double>()
        val all = ArrayList<Double>()
        val zones = File("/sys/class/thermal").listFiles()?.filter { it.name.startsWith("thermal_zone") }.orEmpty()
        for (z in zones) {
            val type = Shell.readFile("${z.absolutePath}/type")?.trim() ?: continue
            val raw = Shell.readFile("${z.absolutePath}/temp")?.trim()?.toDoubleOrNull() ?: continue
            val c = if (raw > 1000) raw / 1000.0 else raw
            if (c <= 0 || c > 150) continue
            zonesOut.put(type, c)
            all.add(c)
            if (type.contains(match, true)) matched.add(c)
        }
        val pool = matched.ifEmpty { all }
        out.put("tempC", if (pool.isEmpty()) 0.0 else pool.average())
        out.put("maxC", pool.maxOrNull() ?: 0.0)
        out.put("zoneCount", pool.size)
        out.put("zones", zonesOut)
        return out
    }
}
