package app.shilex.android.localonly

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build

/** Device-local health snapshot. It does not upload diagnostics. */
class LocalDiagnostics(context: Context) {
    private val app = context.applicationContext
    data class Snapshot(val sdk: Int, val memoryAvailableBytes: Long, val lowMemory: Boolean, val batteryPercent: Int?, val storage: StorageBudget.Snapshot)

    fun snapshot(): Snapshot {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        val battery = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = if (Build.VERSION.SDK_INT >= 21) battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } else null
        return Snapshot(Build.VERSION.SDK_INT, mem.availMem, mem.lowMemory, level, StorageBudget.snapshot(app.filesDir))
    }
}
