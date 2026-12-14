package app.shilex.android.task

/** How much harm a wrong action could do. Decides what needs the user's own confirmation. */
enum class Risk { Low, Medium, High, Financial }

/** Who is still needed to finish it: the phone alone, or the user by confirmation/action. */
enum class Finish { Phone, User }

/**
 * One thing the assistant may do. The model can only call tools listed here; anything else
 * is refused, so it can't invent actions or permissions.
 */
data class Capability(
    val tool: String,
    val title: String,
    val risk: Risk,
    val finish: Finish = Finish.Phone,
    /** For [Finish.User]: what the user still has to do. */
    val handover: String = "",
)

object Capabilities {
    private val all = listOf(
        Capability("open_app", "Open an app", Risk.Low),
        Capability("ask_ai_provider", "Ask another AI provider", Risk.Medium),
        Capability("compare_ai_models", "Compare AI model answers", Risk.Medium),
        Capability("ai_provider_status", "Check connected AI providers", Risk.Low),
        Capability("set_alarm", "Set an alarm", Risk.Low),
        Capability("set_timer", "Start a timer", Risk.Low),
        Capability("reminder_set", "Set a reminder", Risk.Low),
        Capability("reminders_list", "List reminders", Risk.Low),
        Capability("reminder_cancel", "Cancel a reminder", Risk.Medium),
        Capability("play_video", "Play a video on YouTube", Risk.Low),
        Capability("play_song", "Play a song", Risk.Low),
        Capability("media_control", "Control music", Risk.Low),
        Capability("device_control", "Phone controls", Risk.Low),
        Capability("termux_run_command", "Run approved Termux coding command", Risk.High),
        Capability("python_run", "Run approved Python script locally", Risk.High),
        Capability("termux_get_result", "Read Termux command result", Risk.Low),
        Capability("get_current_datetime", "Check the time", Risk.Low),
        Capability("get_weather", "Check the weather", Risk.Low),
        Capability("open_web_search", "Search the web", Risk.Low),
        Capability("read_latest_news", "Fetch and read current news", Risk.Low),
        Capability("read_facebook_feed", "Read visible Facebook news and posts", Risk.Low),
        Capability("listen_facebook_feed", "Continuously read Facebook feed aloud", Risk.Low),
        Capability("lookup_reference", "Research a reference topic online", Risk.Low),
        Capability("search_web", "Search public web pages", Risk.Low),
        Capability("read_webpage", "Read a public web page", Risk.Low),
        Capability("system_diagnostics", "System diagnostics report", Risk.Low),
        Capability("device_defense_status", "Device defense/security status", Risk.Low),
        Capability("maps_navigate", "Navigate with Google Maps", Risk.Low),
        Capability("camera_look", "Look through camera", Risk.Medium),
        Capability("expense_add", "Save expense", Risk.Low),
        Capability("expense_summary", "Expense summary", Risk.Low),
        Capability("file_search", "Search files", Risk.Low),
        Capability("note_export", "Export note/file", Risk.Low),
        Capability("backup_status", "Local backup status", Risk.Low),
        Capability("backup_export", "Local encrypted backup export", Risk.Medium),
        Capability("ui_read", "Read the screen", Risk.Medium),
        Capability("notifications_check", "Check notifications", Risk.Medium),
        Capability("watch_messages", "Watch messages", Risk.Low),
        Capability("reply_prepare", "Prepare a reply", Risk.Low),
        Capability("reply_send", "Send a reply", Risk.High),
        Capability("remember", "Remember", Risk.Low),
        Capability("recall", "Look up a note", Risk.Low),
        Capability("forget", "Forget a note", Risk.Medium),
        Capability("routine_save", "Save a routine", Risk.Low),
        Capability("routine_run", "Run a routine", Risk.Low),
        Capability("predictive_suggestions", "Predictive suggestions", Risk.Low),
        Capability("calendar_list", "Check calendar", Risk.Medium),
        Capability("calendar_add", "Add to calendar", Risk.Medium, Finish.User, "Check the event, then tap Save in Calendar."),
        Capability("calendar_change", "Change an event", Risk.Medium, Finish.User, "Check the change, then tap Save in Calendar."),
        Capability("ui_click", "Tap on screen", Risk.Medium),
        Capability("ui_tap_seen", "Tap by sight", Risk.Medium),
        Capability("ui_type", "Type on screen", Risk.Medium),
        Capability("ui_scroll", "Scroll", Risk.Low),
        Capability("ui_key", "Press a key", Risk.Low),
        Capability("hand_to_user", "Your turn", Risk.Low),
        Capability("call_contact", "Call", Risk.High, Finish.User, "Tap Call in the dialer."),
        Capability(
            "whatsapp_send", "WhatsApp message", Risk.High, Finish.User,
            "Check the recipient and exact message, then press JARVIS's physical Allow card before Send is tapped.",
        ),
        Capability(
            "messenger_send", "Messenger message", Risk.High, Finish.User,
            "Check the recipient and exact message, then press JARVIS's physical Allow card before Send is tapped.",
        ),
        Capability("email_compose", "Email", Risk.High, Finish.User, "Check the email, then tap Send in the email app."),
        Capability(
            "sms_send", "Text message", Risk.High, Finish.User,
            "Check the recipient and exact message, then press JARVIS's physical Allow card before Send is tapped.",
        ),
        Capability("contact_share", "Share contact", Risk.High, Finish.User, "Choose where to share the contact."),
        Capability(
            "book_tickets", "Book tickets", Risk.Financial, Finish.User,
            "Check the show, seats and total, then pay in the booking app yourself. Nothing is booked until it confirms.",
        ),
    ).associateBy { it.tool }

    fun of(tool: String): Capability? = all[tool]

    val tools: Set<String> get() = all.keys
}
