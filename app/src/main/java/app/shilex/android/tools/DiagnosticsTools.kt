package app.shilex.android.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import app.shilex.android.reminders.Reminders
import org.json.JSONObject
import kotlin.math.roundToInt

object DiagnosticsTools {
    fun all(): List<PhoneTool> = listOf(SystemDiagnostics, DeviceDefenseStatus)

    private object SystemDiagnostics : PhoneTool {
        override val name = "system_diagnostics"

        override fun declaration() = Schema.function(
            name,
            "Get a JARVIS-style phone system report: battery, temperature, RAM, storage, network, brightness, and pending reminders.",
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val c = host.context
            return runCatching {
                val battery = battery(c)
                val mem = memory(c)
                val disk = storage()
                val net = network(c)
                val brightness = brightness(c)
                val reminders = runCatching { Reminders(c).all().size }.getOrDefault(0)

                val report = buildString {
                    append("স্যার, সিস্টেম রিপোর্ট প্রস্তুত। ")
                    append("ব্যাটারি ${battery.percent}%")
                    if (battery.tempC != null) append(", তাপমাত্রা ${"%.1f".format(battery.tempC)}°C")
                    append(if (battery.charging) ", চার্জ হচ্ছে" else ", চার্জিংয়ে নেই")
                    append(". RAM ফ্রি ${mem.availMb}MB / ${mem.totalMb}MB")
                    append(". স্টোরেজ ফ্রি ${disk.freeGb}GB / ${disk.totalGb}GB")
                    append(". নেটওয়ার্ক: $net")
                    append(". ব্রাইটনেস: $brightness")
                    append(". পেন্ডিং রিমাইন্ডার: $reminders টি।")
                }

                Results.done(report).apply {
                    put("battery_percent", battery.percent)
                    put("charging", battery.charging)
                    battery.tempC?.let { put("temperature_c", it) }
                    put("ram_free_mb", mem.availMb)
                    put("ram_total_mb", mem.totalMb)
                    put("storage_free_gb", disk.freeGb)
                    put("storage_total_gb", disk.totalGb)
                    put("network", net)
                    put("brightness", brightness)
                    put("pending_reminders", reminders)
                }
            }.getOrElse {
                Results.failed("error", "সিস্টেম রিপোর্ট নেওয়া যায়নি: ${it.message ?: "unknown error"}")
            }
        }
    }

    private data class BatteryInfo(val percent: Int, val charging: Boolean, val tempC: Float?)
    private data class MemInfo(val availMb: Long, val totalMb: Long)
    private data class DiskInfo(val freeGb: Long, val totalGb: Long)

    private fun battery(c: Context): BatteryInfo {
        val intent = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val tempC = if (tempTenths > 0) tempTenths / 10f else null
        return BatteryInfo(pct, charging, tempC)
    }

    private fun memory(c: Context): MemInfo {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return MemInfo(availMb = mi.availMem / (1024 * 1024), totalMb = mi.totalMem / (1024 * 1024))
    }

    private fun storage(): DiskInfo {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes / (1024 * 1024 * 1024)
        val free = stat.availableBytes / (1024 * 1024 * 1024)
        return DiskInfo(freeGb = free, totalGb = total)
    }

    private fun network(c: Context): String {
        val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "অজানা"
        val net = cm.activeNetwork ?: return "অফলাইন"
        val caps = cm.getNetworkCapabilities(net) ?: return "অফলাইন"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi সংযুক্ত"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "মোবাইল ডাটা সংযুক্ত"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet সংযুক্ত"
            else -> "সংযুক্ত"
        }
    }

    private fun brightness(c: Context): String {
        return runCatching {
            val value = Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
            if (value < 0) "অজানা" else "${((value / 255f) * 100).roundToInt()}%"
        }.getOrDefault("অজানা")
    }

    private object DeviceDefenseStatus : PhoneTool {
        override val name = "device_defense_status"

        override fun declaration() = Schema.function(
            name,
            "Check local device defense/security status (lock screen, accessibility, owner-voice lock, network, battery). Local-only report.",
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val c = host.context
            return runCatching {
                val km = c.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                val deviceSecure = km?.isDeviceSecure == true
                val keyguardLocked = km?.isKeyguardLocked == true
                val accEnabled = app.shilex.android.control.ControlRecovery.enabledInSystem(c)
                val accConnected = app.shilex.android.control.ControlService.instance != null
                val ownerVoice = app.shilex.android.data.Settings(c).ownerVoiceOnly
                val battery = battery(c)
                val net = network(c)
                val issues = mutableListOf<String>()
                if (!deviceSecure) issues += "ডিভাইসে screen lock/PIN নেই"
                if (!accConnected) issues += "Accessibility এখন connected না"
                if (!ownerVoice) issues += "Owner voice lock বন্ধ"
                if (battery.percent in 0..15 && !battery.charging) issues += "ব্যাটারি খুব কম (${battery.percent}%)"
                if (net.contains("অফলাইন")) issues += "ইন্টারনেট অফলাইন"
                val status = if (issues.isEmpty()) "সব প্রধান ডিফেন্স চেক ঠিক আছে।" else "সতর্কতা: ${issues.joinToString("; ")}।"
                val report = buildString {
                    append("স্যার, ডিভাইস ডিফেন্স রিপোর্ট। ")
                    append("Screen lock: ${if (deviceSecure) "ON" else "OFF"}. ")
                    append("Keyguard locked: ${if (keyguardLocked) "YES" else "NO"}. ")
                    append("Accessibility: ${if (accConnected) "CONNECTED" else if (accEnabled) "ENABLED but disconnected" else "OFF"}. ")
                    append("Owner voice lock: ${if (ownerVoice) "ON" else "OFF"}. ")
                    append("Network: $net. ")
                    append("Battery: ${battery.percent}%${if (battery.charging) " (charging)" else ""}. ")
                    append(status)
                }
                Results.done(report).apply {
                    put("device_secure", deviceSecure)
                    put("keyguard_locked", keyguardLocked)
                    put("accessibility_enabled", accEnabled)
                    put("accessibility_connected", accConnected)
                    put("owner_voice_only", ownerVoice)
                    put("battery_percent", battery.percent)
                    put("network", net)
                    put("issues", org.json.JSONArray(issues))
                }
            }.getOrElse {
                Results.failed("error", "ডিফেন্স রিপোর্ট নেওয়া যায়নি: ${it.message ?: "unknown error"}")
            }
        }
    }
}
