package app.shilex.android.tools

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import app.shilex.android.control.ControlService
import app.shilex.android.local.LocalActions
import app.shilex.android.local.LocalCommand
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * The phone's own controls for Gemini: the same [LocalActions] that local commands use, so
 * "torch off" or "volume 30" works the same whether the phone or Gemini heard it.
 */
object DeviceTools {
    fun all(): List<PhoneTool> = listOf(DeviceControl)

    private val ACTIONS = listOf(
        "volume_set", "volume_up", "volume_down", "mute", "unmute",
        "torch_on", "torch_off", "battery",
        "screenshot", "lock_screen",
        "brightness_set", "brightness_up", "brightness_down",
        "ringer_normal", "ringer_vibrate", "ringer_silent", "dnd_on", "dnd_off",
        "clipboard_read", "clipboard_write",
    )

    private object DeviceControl : PhoneTool {
        override val name = "device_control"

        override fun declaration() = Schema.function(
            name,
            "Phone controls: media volume (set a percent, up, down), mute or unmute, " +
                "flashlight on/off, battery, screenshot, lock screen, brightness, ringer/DND mode, and clipboard read/write.",
            Schema.string("action", "What to do.", required = true, choices = ACTIONS),
            Schema.integer("percent", "For volume_set or brightness_set: 0 to 100."),
            Schema.string("text", "For clipboard_write: the text to copy."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val action = args.text("action")
            val percent = args.optInt("percent", -1)
            val text = args.optString("text", "")

            // Legacy/local actions
            command(action, percent)?.let { command ->
                val result = LocalActions(host.context).run(command)
                return Results.done(result.reply.ifEmpty { "Done." })
            }

            return when (action) {
                "screenshot" -> screenshot()
                "lock_screen" -> lockScreen()
                "brightness_set" -> brightnessSet(host.context, percent)
                "brightness_up" -> brightnessStep(host.context, +15)
                "brightness_down" -> brightnessStep(host.context, -15)
                "ringer_normal" -> ringer(host.context, AudioManager.RINGER_MODE_NORMAL, "রিঙ্গার নরমাল করা হয়েছে।")
                "ringer_vibrate" -> ringer(host.context, AudioManager.RINGER_MODE_VIBRATE, "ফোন ভাইব্রেট মোডে দেওয়া হয়েছে।")
                "ringer_silent" -> ringer(host.context, AudioManager.RINGER_MODE_SILENT, "ফোন সাইলেন্ট মোডে দেওয়া হয়েছে।")
                "dnd_on" -> dnd(host.context, true)
                "dnd_off" -> dnd(host.context, false)
                "clipboard_read" -> clipboardRead(host.context)
                "clipboard_write" -> clipboardWrite(host.context, text)
                else -> Results.failed("bad_action", "Ask what to change: volume, mute, flashlight, battery, screenshot, lock, brightness, ringer, or clipboard.")
            }
        }
    }

    /** The tool's action → the shared command; null when it can't be done as asked. */
    fun command(action: String, percent: Int): LocalCommand? = when (action) {
        "volume_set" -> if (percent in 0..100) LocalCommand.SetVolume(percent) else null
        "volume_up" -> LocalCommand.StepVolume(true)
        "volume_down" -> LocalCommand.StepVolume(false)
        "mute" -> LocalCommand.Mute(true)
        "unmute" -> LocalCommand.Mute(false)
        "torch_on" -> LocalCommand.Torch(true)
        "torch_off" -> LocalCommand.Torch(false)
        "battery" -> LocalCommand.Battery
        else -> null
    }

    private fun screenshot(): JSONObject {
        val svc = ControlService.instance ?: return Results.failed("no_accessibility", "স্ক্রিনশট নিতে ফোন কন্ট্রোল (Accessibility) চালু থাকতে হবে।")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ok = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            if (ok) Results.done("স্ক্রিনশট নেওয়া হয়েছে।") else Results.failed("failed", "স্ক্রিনশট নেওয়া যায়নি।")
        } else {
            Results.failed("unsupported", "এই Android ভার্সনে স্ক্রিনশট অ্যাকশন সাপোর্ট নেই।")
        }
    }

    private fun lockScreen(): JSONObject {
        val svc = ControlService.instance ?: return Results.failed("no_accessibility", "স্ক্রিন লক করতে ফোন কন্ট্রোল (Accessibility) চালু থাকতে হবে।")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val ok = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
            if (ok) Results.done("স্ক্রিন লক করা হয়েছে।") else Results.failed("failed", "স্ক্রিন লক করা যায়নি।")
        } else {
            Results.failed("unsupported", "এই Android ভার্সনে লক স্ক্রিন অ্যাকশন সাপোর্ট নেই।")
        }
    }

    private fun canWriteSettings(c: Context): Boolean = Settings.System.canWrite(c)

    private fun brightnessSet(c: Context, percent: Int): JSONObject {
        if (percent !in 0..100) return Results.failed("bad_percent", "ব্রাইটনেস ০ থেকে ১০০ এর মধ্যে দিন।")
        if (!canWriteSettings(c)) return Results.failed("needs_permission", "ব্রাইটনেস বদলাতে Settings permission লাগবে। ব্যবহারকারীকে WRITE_SETTINGS অনুমতি দিতে বলুন।")
        val value = ((percent / 100f) * 255f).roundToInt().coerceIn(1, 255)
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return Results.done("ব্রাইটনেস ${percent}% করা হয়েছে।")
    }

    private fun brightnessStep(c: Context, delta: Int): JSONObject {
        val current = runCatching { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
        val currentPct = ((current / 255f) * 100f).roundToInt()
        return brightnessSet(c, (currentPct + delta).coerceIn(0, 100))
    }

    private fun ringer(c: Context, mode: Int, msg: String): JSONObject {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return runCatching {
            am.ringerMode = mode
            Results.done(msg)
        }.getOrElse { Results.failed("failed", "রিঙ্গার মোড বদলানো যায়নি।") }
    }

    private fun dnd(c: Context, on: Boolean): JSONObject {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return if (nm.isNotificationPolicyAccessGranted) {
            nm.setInterruptionFilter(
                if (on) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else android.app.NotificationManager.INTERRUPTION_FILTER_ALL,
            )
            Results.done(if (on) "Do Not Disturb চালু করা হয়েছে।" else "Do Not Disturb বন্ধ করা হয়েছে।")
        } else {
            Results.failed("needs_permission", "DND নিয়ন্ত্রণ করতে Notification Policy access লাগবে। ব্যবহারকারীকে সেটিংসে অনুমতি দিতে বলুন।")
        }
    }

    private fun clipboardRead(c: Context): JSONObject {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty()
        return if (text.isBlank()) Results.done("ক্লিপবোর্ডে কিছু নেই।") else Results.done("ক্লিপবোর্ড: $text").apply { put("text", text) }
    }

    private fun clipboardWrite(c: Context, text: String): JSONObject {
        if (text.isBlank()) return Results.failed("no_text", "ক্লিপবোর্ডে কপি করার জন্য টেক্সট দিন।")
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("JARVIS", text))
        return Results.done("ক্লিপবোর্ডে কপি করা হয়েছে।")
    }
}
