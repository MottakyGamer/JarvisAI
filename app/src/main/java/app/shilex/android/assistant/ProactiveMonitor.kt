package app.shilex.android.assistant

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import app.shilex.android.Diag
import app.shilex.android.data.Settings
import app.shilex.android.local.LocalTurn

/**
 * Simple proactive JARVIS alerts (settings-controlled).
 * Called opportunistically (e.g. from keep-alive watchdog / app resume).
 */
object ProactiveMonitor {
    private var lastLowBatteryAt = 0L
    private var lastFullBatteryAt = 0L
    private var lastInternetBackAt = 0L
    private var wasOffline: Boolean? = null

    fun check(context: Context) {
        val s = Settings(context)
        if (!s.proactiveAlerts) return
        val app = context.applicationContext

        runCatching {
            val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

            val now = System.currentTimeMillis()
            if (pct in 1..15 && !charging && now - lastLowBatteryAt > 30 * 60_000L) {
                lastLowBatteryAt = now
                Diag.i("proactive: low battery $pct%")
                LocalTurn.get(app).speak("স্যার, ব্যাটারি $pct শতাংশ। চার্জার লাগালে ভালো হবে।")
            }
            if (pct >= 100 && charging && now - lastFullBatteryAt > 60 * 60_000L) {
                lastFullBatteryAt = now
                Diag.i("proactive: battery full")
                LocalTurn.get(app).speak("স্যার, ব্যাটারি পুরো চার্জ হয়েছে।")
            }
        }

        runCatching {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val net = cm?.activeNetwork
            val caps = net?.let { cm.getNetworkCapabilities(it) }
            val online = caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            val prev = wasOffline
            wasOffline = !online
            if (prev == true && online) {
                val now = System.currentTimeMillis()
                if (now - lastInternetBackAt > 10 * 60_000L) {
                    lastInternetBackAt = now
                    Diag.i("proactive: internet back")
                    LocalTurn.get(app).speak("স্যার, ইন্টারনেট সংযোগ ফিরে এসেছে।")
                }
            }
        }
    }
}
