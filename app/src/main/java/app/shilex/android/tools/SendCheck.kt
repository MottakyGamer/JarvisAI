package app.shilex.android.tools

import app.shilex.android.control.ControlService
import app.shilex.android.control.ScreenElement
import app.shilex.android.task.TaskTracker
import kotlinx.coroutines.delay

/**
 * Was a message really sent? Only what the screen shows counts: the text sits in the chat
 * and no longer in the typing box. Opening the chat with the text typed in is not "sent".
 */
object SendCheck {
    fun sent(elements: List<ScreenElement>, message: String): Boolean {
        val head = key(message)
        if (head.isEmpty()) return false
        val stillTyped = elements.any { it.role == "field" && head in key(it.value) }
        return visibleMatchCount(elements, message) > 0 && !stillTyped
    }

    /** Visible message matches, used to distinguish a newly sent duplicate from an old bubble. */
    fun visibleMatchCount(elements: List<ScreenElement>, message: String): Int {
        val head = key(message)
        if (head.isEmpty()) return 0
        return elements.count { it.role != "field" && head in key(it.label) }
    }

    private fun key(text: String) = text.lowercase().filter { it.isLetterOrDigit() }.take(40)

    /**
     * Watches WhatsApp for up to [timeoutMs] after it opens; tells the task and the model what
     * really happened. Needs phone control; without it the result stays "you tap Send".
     */
    suspend fun watchWhatsApp(message: String, timeoutMs: Long = 90_000L): String? =
        watchApp(message, WHATSAPP, "WhatsApp", "WhatsApp chat", timeoutMs)

    /**
     * Watches Facebook Messenger for up to [timeoutMs] after it opens; tells the task and the model
     * what really happened. Needs phone control; without it the result stays "you tap Send".
     */
    suspend fun watchMessenger(message: String, timeoutMs: Long = 90_000L): String? =
        watchApp(message, MESSENGER, "Messenger", "Messenger chat", timeoutMs)

    private suspend fun watchApp(
        message: String,
        packages: Set<String>,
        appName: String,
        place: String,
        timeoutMs: Long,
    ): String? {
        val service = ControlService.instance ?: return null
        val until = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < until) {
            delay(1_500)
            val snap = service.snapshot() ?: continue
            if (snap.packageName !in packages) continue
            if (sent(snap.elements, message)) {
                TaskTracker.verified(true, "পাঠানো হয়েছে: মেসেজটি চ্যাটে দেখা গেছে।")
                return "মেসেজটি $place-এ দেখা গেছে, তাই এটি পাঠানো হয়েছে।"
            }
        }
        TaskTracker.verified(false, "পাঠানো হয়েছে বলে নিশ্চিত হওয়া যায়নি। চাইলে \"পাঠাও\" বলুন, আমি $appName-এ Send ট্যাপ করব।")
        return "মেসেজটি পাঠানো হয়েছে বলে দেখা যায়নি। ব্যবহারকারীকে পাঠানো হয়েছে বলবেন না। ব্যবহারকারী নিশ্চিত করলে ফোন কন্ট্রোল দিয়ে Send ট্যাপ করুন।"
    }

    private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val MESSENGER = setOf("com.facebook.orca", "com.facebook.mlite")
}
