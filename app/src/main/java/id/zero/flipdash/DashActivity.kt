package id.zero.flipdash

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log
import id.zero.flipdash.data.Engine
import id.zero.flipdash.render.DashView
import id.zero.flipdash.render.Skin
import id.zero.flipdash.system.Alarms
import java.util.Calendar

class DashActivity : Activity() {

    lateinit var view: DashView
        private set
    private val ui = Handler(Looper.getMainLooper())
    private var ticking = false
    private var tadiBerbunyi = false

    private val tick = object : Runnable {
        override fun run() {
            Alarms.tick(this@DashActivity)   // agar detiknya tepat saat dashboard memang tampil
            // terang layar dipasang ulang di kedua sisi peralihan, kalau tidak layar bisa
            // tertinggal terang penuh setelah alarm siang hari dimatikan
            val berbunyi = Alarms.ringing != null
            if (berbunyi != tadiBerbunyi) { tadiBerbunyi = berbunyi; applyBrightness() }
            applySchedule()
            view.tick()
            DashService.lastFrame = SystemClock.elapsedRealtime()
            if (ticking) ui.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Cfg.load(this)
        Cfg.watch(this)
        Skin.init(this)

        view = DashView(this)
        view.onMenuAction = { aksi ->
            when (aksi) {
                // beri tahu dulu cara kembalinya, baru benar-benar melepas layar
                "keluar" -> {
                    view.flashPesan("buka FlipDash lagi lewat SamSprung")
                    ui.postDelayed({ DashService.release(this, 0) }, 1600)
                }
                "jeda10" -> {
                    view.flashPesan("kembali otomatis 10 menit lagi")
                    ui.postDelayed({ DashService.release(this, 10) }, 1600)
                }
                "refresh" -> Engine.refreshNow()
            }
        }
        setContentView(view)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        hideSystemUi()

        Cfg.onChange {
            ui.post {
                Engine.reload()
                applyBrightness()
                view.resetPage()
                view.invalidate()
            }
        }
        Engine.onUpdate = { ui.post { view.invalidate() } }
        Engine.start(this)
        DashService.start(this)
        applyBrightness()
    }

    override fun onResume() {
        super.onResume()
        instance = this
        // Dashboard tampil lagi = tidak jadi "dilepas". Ini jalan pulang dari HP: cukup buka
        // FlipDash dari daftar aplikasi SamSprung, tanpa perlu halaman setting.
        DashService.releasedUntil = 0L
        DashService.activityAlive = true
        ticking = true
        ui.removeCallbacks(tick)
        ui.post(tick)
        hideSystemUi()
        Engine.refreshNow()
    }

    override fun onPause() {
        super.onPause()
        DashService.activityAlive = false
        ticking = false
        ui.removeCallbacks(tick)
        DashService.requestReclaim()
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun applyBrightness() {
        val b = Cfg.json.optDouble("brightness", 0.35).toFloat()
        val lp = window.attributes
        // alarm berbunyi = layar terang penuh, apa pun jadwal malamnya
        lp.screenBrightness = when {
            Alarms.ringing != null -> 1f
            view.nightMode -> Cfg.json.optDouble("nightBrightness", 0.02).toFloat()
            else -> b.coerceIn(0.01f, 1f)
        }
        window.attributes = lp
    }

    /**
     * `"schedule": {"from": "06:30", "to": "23:30", "mode": "dim"}` — outside the window the
     * dashboard either dims to a clock or lets the screen sleep.
     */
    private fun applySchedule() {
        // alarm menang atas jadwal malam: layar tidak boleh tetap redup saat alarm berbunyi
        if (Alarms.ringing != null) {
            if (view.nightMode) { view.nightMode = false; applyBrightness() }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            return
        }
        val sch = Cfg.json.optJSONObject("schedule")
        val night = if (sch == null) false else {
            val now = Calendar.getInstance()
            val mins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val from = parseHm(sch.optString("from", "00:00"))
            val to = parseHm(sch.optString("to", "23:59"))
            if (from <= to) mins < from || mins > to else mins in (to + 1) until from
        }
        if (night == view.nightMode) return
        view.nightMode = night
        applyBrightness()
        val off = night && Cfg.json.optJSONObject("schedule")?.optString("mode") == "off"
        if (off) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Log.d("schedule: nightMode=$night mode=${if (off) "off" else "dim"}")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }

    companion object {
        /** Dipakai DashService untuk menutup dashboard saat user memilih "keluar". */
        @Volatile var instance: DashActivity? = null
    }

    private fun parseHm(s: String): Int {
        val p = s.split(":")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }
}
