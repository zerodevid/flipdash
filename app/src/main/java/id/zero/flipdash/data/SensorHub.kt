package id.zero.flipdash.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONObject

/**
 * Sensors push rather than poll, so they get their own always-registered listener and the
 * source layer just reads the last event.
 */
object SensorHub : SensorEventListener {

    private val latest = ConcurrentHashMap<String, JSONObject>()
    private var sm: SensorManager? = null
    private val registered = HashSet<Int>()

    private val types = mapOf(
        "light" to Sensor.TYPE_LIGHT,
        "proximity" to Sensor.TYPE_PROXIMITY,
        "pressure" to Sensor.TYPE_PRESSURE,
        "humidity" to Sensor.TYPE_RELATIVE_HUMIDITY,
        "ambient_temp" to Sensor.TYPE_AMBIENT_TEMPERATURE,
        "accelerometer" to Sensor.TYPE_ACCELEROMETER,
        "gyroscope" to Sensor.TYPE_GYROSCOPE,
        "magnetic" to Sensor.TYPE_MAGNETIC_FIELD,
        "rotation" to Sensor.TYPE_ROTATION_VECTOR,
        "step_counter" to Sensor.TYPE_STEP_COUNTER
        // TYPE_SIGNIFICANT_MOTION is a one-shot trigger sensor, not a readable stream — leaving it
        // out keeps it from showing up in the catalog as a source that never produces a value.
    )

    fun init(ctx: Context) {
        sm = ctx.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    /** Called when the config is (re)loaded, so we only keep the sensors actually used. */
    fun syncWithConfig() {
        val mgr = sm ?: return
        val wanted = HashSet<Int>()
        val src = Cfg.sources()
        src.keys().forEach { k ->
            val d = src.optJSONObject(k) ?: return@forEach
            if (d.optString("type") == "sensor") types[d.optString("sensor")]?.let { wanted.add(it) }
        }
        if (wanted == registered) return
        mgr.unregisterListener(this)
        registered.clear()
        for (t in wanted) {
            val s = mgr.getDefaultSensor(t)
            if (s == null) { Log.w("sensor type $t not present on this device"); continue }
            mgr.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
            registered.add(t)
        }
        Log.d("sensors registered: $registered")
    }

    fun value(name: String): JSONObject? = latest[name]

    /**
     * Briefly listens to every sensor this phone actually has, so the settings page can show a
     * live reading next to each one instead of a bare list of names.
     */
    fun probeAll(waitMs: Long = 1200): JSONObject {
        val mgr = sm ?: return JSONObject()
        val present = types.filterValues { mgr.getDefaultSensor(it) != null }
        for (t in present.values) mgr.registerListener(this, mgr.getDefaultSensor(t), SensorManager.SENSOR_DELAY_UI)
        try { Thread.sleep(waitMs) } catch (e: InterruptedException) { /* ignore */ }
        val out = JSONObject()
        for (name in present.keys) out.put(name, latest[name] ?: JSONObject.NULL)
        mgr.unregisterListener(this)
        registered.clear()
        syncWithConfig()                      // back to only what the config uses
        return out
    }

    fun available(): List<String> {
        val mgr = sm ?: return emptyList()
        return types.filterValues { mgr.getDefaultSensor(it) != null }.keys.sorted()
    }

    override fun onSensorChanged(e: SensorEvent) {
        val name = types.entries.firstOrNull { it.value == e.sensor.type }?.key ?: return
        val v = e.values
        latest[name] = JSONObject().apply {
            put("value", v.getOrElse(0) { 0f }.toDouble())
            put("x", v.getOrElse(0) { 0f }.toDouble())
            put("y", v.getOrElse(1) { 0f }.toDouble())
            put("z", v.getOrElse(2) { 0f }.toDouble())
            if (v.size >= 3) {
                put("magnitude", Math.sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble()))
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
