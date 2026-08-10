package id.zero.flipdash

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.I18n
import id.zero.flipdash.core.Log
import id.zero.flipdash.core.Shell
import id.zero.flipdash.data.Engine
import id.zero.flipdash.render.Skin
import id.zero.flipdash.system.Alarms
import id.zero.flipdash.system.Displays
import id.zero.flipdash.system.Ntfy
import id.zero.flipdash.web.ConfigServer

/**
 * Keeps the dashboard alive: foreground notification so Android leaves the process alone,
 * a wakelock so polling survives doze, the config web server, and a watchdog that puts the
 * activity back on the cover display if anything (fold, lock, crash) knocks it off.
 */
class DashService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var watchdog: Handler? = null
    private var thread: HandlerThread? = null
    private var server: ConfigServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Cfg.load(this)
        Cfg.watch(this)
        Skin.init(this)
        startForeground(1, buildNotification())

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flipdash:engine").apply {
            setReferenceCounted(false)
            acquire()
        }

        Engine.start(this)
        Ntfy.start(this)
        Cfg.onChange { Ntfy.start(this) }

        if (Cfg.json.optBoolean("configServer", true)) {
            server = ConfigServer(this, Cfg.json.optInt("configPort", 8099)).also { it.start() }
        }

        thread = HandlerThread("flipdash-watchdog").also { it.start() }
        watchdog = Handler(thread!!.looper).also {
            it.postDelayed(watch, 20_000)
            it.post(alarmTick)
        }
        instance = this
        Log.d("service started")
    }

    /**
     * Alarm diperiksa dari service, bukan dari activity: dashboard bisa saja sedang dilepas ke
     * SamSprung atau layarnya mati, dan alarm tetap harus berbunyi. 5 detik cukup — alarm
     * berbutir menit — dan perbandingannya sendiri praktis gratis.
     */
    private val alarmTick = object : Runnable {
        override fun run() {
            try { Alarms.tick(this@DashService) } catch (e: Exception) { Log.e("alarm", e) }
            watchdog?.postDelayed(this, 5_000)
        }
    }

    private val watch = object : Runnable {
        override fun run() {
            try {
                val silentFor = SystemClock.elapsedRealtime() - lastFrame
                // kalau user sedang memilih mode layar depan, jangan direbut
                Displays.enforce()          // mode layar pilihan user jangan sampai tergeser sistem
                if (released() || !Displays.wantCover()) { watchdog?.postDelayed(this, 15_000); return }
                if (!activityAlive || silentFor > 90_000) {
                    Log.w("dashboard not drawing (alive=$activityAlive, ${silentFor / 1000}s) — relaunching")
                    relaunch(this@DashService)
                }
            } catch (e: Exception) {
                Log.e("watchdog", e)
            }
            watchdog?.postDelayed(this, 15_000)
        }
    }

    /**
     * Folding the phone hands the cover display to Samsung's own cover home, which pauses us.
     * Taking it straight back is what makes this feel like a dedicated monitor.
     */
    private val reclaim = Runnable {
        if (released() || !Displays.wantCover()) return@Runnable
        if (!activityAlive) {
            Log.d("reclaiming cover display")
            relaunch(this)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        watchdog?.removeCallbacksAndMessages(null)
        thread?.quitSafely()
        server?.stop()
        Ntfy.stop()
        wakeLock?.let { if (it.isHeld) it.release() }
        Log.d("service stopped")
    }

    private fun buildNotification(): Notification {
        val ch = "flipdash"
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(ch) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ch, "FlipDash", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                }
            )
        }
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, DashActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, ch)
            .setContentTitle("FlipDash")
            .setContentText(I18n.t("dashboard cover screen aktif"))
            .setSmallIcon(R.drawable.ic_stat_flipdash)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    companion object {
        /**
         * Sampai kapan dashboard melepas cover screen. Ada SamSprung dan aplikasi lain yang juga
         * memakai layar itu; tanpa ini watchdog merebutnya kembali tiap 15 detik.
         */
        @Volatile var releasedUntil = 0L

        fun released(): Boolean = System.currentTimeMillis() < releasedUntil

        /** @param minutes 0 = lepas sampai dipanggil kembali secara manual. */
        fun release(ctx: Context, minutes: Int): String {
            releasedUntil = if (minutes <= 0) Long.MAX_VALUE
                            else System.currentTimeMillis() + minutes * 60_000L
            Handler(Looper.getMainLooper()).post { runCatching { DashActivity.instance?.finish() } }
            // beri kesempatan SamSprung mengambil alih setelah kita benar-benar melepas layarnya
            Thread {
                try { Thread.sleep(700) } catch (e: InterruptedException) { return@Thread }
                if (Shell.hasRoot()) runCatching {
                    Shell.run("am start --display 1 -n com.eightbit.samsprung/.SamSprungOverlay",
                        root = true, timeoutSec = 10)
                }.onFailure { Log.w("SamSprung tidak bisa dipanggil: ${it.message}") }
            }.start()
            Log.d("cover screen dilepas" + if (minutes > 0) " selama $minutes menit" else " sampai dipanggil lagi")
            return if (minutes > 0) "dashboard keluar, kembali otomatis $minutes menit lagi"
                   else "dashboard keluar sampai dipanggil lagi"
        }

        @Volatile var activityAlive = false
        @Volatile var lastFrame = 0L
        @Volatile private var instance: DashService? = null

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, DashService::class.java))
        }

        /** Called from the activity's onPause; `reclaim: false` in the config opts out. */
        fun requestReclaim() {
            if (!Cfg.json.optBoolean("reclaim", true)) return
            val svc = instance ?: return
            val delay = (Cfg.json.optDouble("reclaimSec", 4.0) * 1000).toLong().coerceAtLeast(1000L)
            svc.watchdog?.removeCallbacks(svc.reclaim)
            svc.watchdog?.postDelayed(svc.reclaim, delay)
        }

        /**
         * The cover screen is display 1 and only the shell may target it, so root is the
         * reliable path; the in-process attempt covers the case where we're already there.
         */
        fun relaunch(ctx: Context) {
            releasedUntil = 0L          // dipanggil kembali = batalkan keadaan "dilepas"
            val display = Cfg.json.optInt("coverDisplayId", 1)
            val pkg = ctx.packageName
            if (Shell.hasRoot()) {
                val extra = Cfg.json.optString("wakeCmd")
                runCatching {
                    if (extra.isNotEmpty()) Shell.run(extra, root = true, timeoutSec = 8)
                    Shell.run("am start --display $display -n $pkg/.DashActivity", root = true, timeoutSec = 12)
                }.onFailure { Log.e("root relaunch failed", it) }.onSuccess { return }
            }
            runCatching {
                ctx.startActivity(Intent(ctx, DashActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }.onFailure { Log.e("plain relaunch failed", it) }
        }
    }
}
