package ge.usltd.autoconnect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (Intent.ACTION_BOOT_COMPLETED != i.action) return
        val p = State.prefs(c)
        if (!p.getBoolean("enabled", false) || !p.getBoolean("boot", false)) return
        if (!Adapters.anyEnabled(c)) {
            Adapters.reconcile(c)
            return
        }
        if (!State.fine(c) || !State.background(c) || !State.location(c)) {
            State.log(c, "Boot start skipped: location permission/settings missing")
            return
        }
        try {
            c.startForegroundService(Intent(c, MonitorService::class.java))
        } catch (e: RuntimeException) {
            State.log(c, "Boot start blocked by Android: ${e.javaClass.simpleName}")
        }
    }
}
