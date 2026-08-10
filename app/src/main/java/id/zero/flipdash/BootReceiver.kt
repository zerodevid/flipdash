package id.zero.flipdash

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import id.zero.flipdash.core.Cfg
import id.zero.flipdash.core.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d("boot receiver: ${intent.action}")
        Cfg.load(context)
        if (!Cfg.json.optBoolean("startOnBoot", true)) return
        DashService.start(context)
        // Give the system a moment to settle before claiming the cover display.
        android.os.Handler(context.mainLooper).postDelayed(
            { DashService.relaunch(context) },
            Cfg.json.optInt("bootDelaySec", 25) * 1000L
        )
    }
}
