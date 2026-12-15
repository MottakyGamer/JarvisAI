package app.shilex.android.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Local-only usage history. No analytics SDK, upload, sync, or network call is made here. */
object UsageStats {
    object Allowlist {
        const val COMMAND_DONE = "command_done"
        const val TASK_DONE = "task_done"
        const val AD_FREE_VERIFIED = "ad_free_verified"
        const val HANDS_FREE = "hands_free_set"
        val COMMANDS = setOf(
            "Volume", "Mute", "Unmute", "Music: play", "Music: pause", "Music: next", "Music: previous", "Flashlight",
            "Battery", "Time", "Date", "Timer", "Alarm", "Open app", "Stop", "Back", "Home", "Scroll", "Show numbers",
            "Show grid", "Hide numbers", "Tap a number", "YouTube", "Skip ad", "Hands-free off", "Gemini request",
        )
        val DURATIONS = listOf(2_000L to "under_2s", 5_000L to "2_5s", 15_000L to "5_15s", 60_000L to "15_60s")
        fun duration(ms: Long): String = DURATIONS.firstOrNull { ms < it.first }?.second ?: "over_60s"
        fun command(label: String): String = when {
            label in COMMANDS -> label
            label.startsWith("Open ") -> "Open app"
            label.startsWith("Music: ") -> "Music: play"
            else -> "Other"
        }
        fun clean(event: String, params: Map<String, String>): Map<String, String>? {
            val allowed = when (event) {
                COMMAND_DONE, TASK_DONE -> mapOf(
                    "command" to COMMANDS + "Other", "engine" to setOf("local", "gemini"),
                    "result" to setOf("ok", "failed"), "duration" to DURATIONS.map { it.second }.toSet() + "over_60s",
                )
                AD_FREE_VERIFIED -> mapOf("store" to setOf("play"))
                HANDS_FREE -> mapOf("on" to setOf("true", "false"))
                else -> return null
            }
            return params.filter { (k, v) -> allowed[k]?.contains(v) == true }
        }
    }

    fun commandDone(context: Context, label: String, local: Boolean, ok: Boolean, ms: Long) = log(
        context, Allowlist.COMMAND_DONE,
        mapOf("command" to Allowlist.command(label), "engine" to if (local) "local" else "gemini", "result" to if (ok) "ok" else "failed", "duration" to Allowlist.duration(ms)),
    )
    fun geminiDone(context: Context, reason: String, ms: Long) = commandDone(
        context, "Gemini request", false, reason !in setOf("connection lost", "mic busy", "mic permission refused"), ms,
    )
    fun adFreeVerified(context: Context) = log(context, Allowlist.AD_FREE_VERIFIED, mapOf("store" to "play"))
    fun handsFree(context: Context, on: Boolean) = log(context, Allowlist.HANDS_FREE, mapOf("on" to on.toString()))

    /** Kept for compatibility with the existing settings screen; events are always device-local. */
    fun applyConsent(context: Context) = Unit

    fun recent(context: Context, limit: Int = 100): List<JSONObject> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }.takeLast(limit.coerceIn(1, 500))
    }

    private fun log(context: Context, event: String, params: Map<String, String>) {
        if (Settings(context).analyticsConsent != true) return
        val clean = Allowlist.clean(event, params) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrDefault(JSONArray())
        array.put(JSONObject().put("event", event).put("at", System.currentTimeMillis()).put("params", JSONObject(clean)))
        val bounded = JSONArray()
        for (i in (array.length() - 500).coerceAtLeast(0) until array.length()) bounded.put(array.getJSONObject(i))
        prefs.edit().putString(KEY, bounded.toString()).apply()
    }

    private const val PREFS = "jarvis_local_usage_history"
    private const val KEY = "events"
}
