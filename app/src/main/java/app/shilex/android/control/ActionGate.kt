package app.shilex.android.control

/**
 * The one rule book every tap and every typed text passes, whatever asked for it: a voice
 * number, the grid, a fixed script (YouTube, music) or a Gemini tool. [ControlService] calls it
 * right before acting, so no caller can skip it. Pure, so it is unit-tested with mock inputs.
 *
 * Screen text, notifications, web pages, media audio and model output can help find a control
 * but never authorise one: a risky tap needs an [Approval] that only JARVIS's own Allow card
 * creates after a real finger presses it, for that one control, once, within a minute.
 */
object ActionGate {
    enum class Verdict { Allow, NeedsApproval, Refuse }

    /** Why a refusal happened, for the spoken reply. */
    enum class Reason { None, Locked, ProtectedApp, Password, Payment, Risky, Ad }

    data class Decision(val verdict: Verdict, val reason: Reason, val risk: ControlRules.Risk = ControlRules.Risk.Safe)

    /** A finger pressed Allow for [key]. Single use; see [ControlOverlay.approve]. */
    class Approval internal constructor(val key: String, val at: Long) {
        @Volatile internal var used = false
    }

    internal fun grant(key: String, now: Long) = Approval(key, now)

    fun key(packageName: String, label: String, viewId: String) = "$packageName|${label.trim().take(80)}|$viewId"

    fun tap(
        packageName: String,
        ownPackage: String,
        label: String,
        viewId: String,
        password: Boolean,
        locked: Boolean,
        approval: Approval?,
        now: Long,
        adNearby: Boolean = false,
    ): Decision {
        if (locked) return Decision(Verdict.Refuse, Reason.Locked)
        if (packageName == ownPackage || ControlRules.blocked(packageName)) return Decision(Verdict.Refuse, Reason.ProtectedApp)
        if (password) return Decision(Verdict.Refuse, Reason.Password)
        // Never tap an ad (or the controls inside one), by number or by AI: an automated tap on
        // an ad is an invalid click. The one exception is the user asking to skip it.
        if ((adNearby || isAdLabel(label)) && !SKIP.matches(label.trim())) return Decision(Verdict.Refuse, Reason.Ad)
        val words = actionWords(label)
        // A tile is content, but money words anywhere in it still stop the tap.
        val risk = if (words.isEmpty() && ControlRules.clickRisk(label, viewId) == ControlRules.Risk.Money) {
            ControlRules.Risk.Money
        } else {
            ControlRules.clickRisk(words, viewId)
        }
        return when (risk) {
            ControlRules.Risk.Money -> Decision(Verdict.Refuse, Reason.Payment, risk)
            ControlRules.Risk.Safe -> Decision(Verdict.Allow, Reason.None, risk)
            // A model-selected tap is not proof of user approval. Every consequential tap
            // needs the one-time Allow card, even when the current user asked for the action.
            else -> {
                if (approval.validFor(key(packageName, label, viewId), now)) {
                    approval!!.used = true
                    Decision(Verdict.Allow, Reason.None, risk)
                } else {
                    Decision(Verdict.NeedsApproval, Reason.Risky, risk)
                }
            }
        }
    }

    /** Typing: never into password / PIN / OTP fields, protected apps or a locked phone. */
    fun type(packageName: String, ownPackage: String, password: Boolean, hint: String, locked: Boolean): Decision = when {
        locked -> Decision(Verdict.Refuse, Reason.Locked)
        packageName == ownPackage || ControlRules.blocked(packageName) -> Decision(Verdict.Refuse, Reason.ProtectedApp)
        password || SECRET_FIELD.containsMatchIn(hint) -> Decision(Verdict.Refuse, Reason.Password)
        else -> Decision(Verdict.Allow, Reason.None)
    }

    /** Back, Home and scrolling change nothing outside the phone, but not on the lock screen or in protected apps. */
    fun navigate(packageName: String, ownPackage: String, locked: Boolean): Decision = when {
        locked -> Decision(Verdict.Refuse, Reason.Locked)
        packageName != ownPackage && ControlRules.blocked(packageName) -> Decision(Verdict.Refuse, Reason.ProtectedApp)
        else -> Decision(Verdict.Allow, Reason.None)
    }

    /**
     * Buttons are named in a few words ("Send", "Delete chat"). A long description is content
     * (a video's "<title> - 12 minutes - 3K views - play video"); only its first word can name
     * an action, so a title mentioning "book" or "share" doesn't make the card a risky button.
     */
    fun actionWords(label: String): String {
        val flat = label.trim().replace(Regex("\\s+"), " ")
        // A video or post tile ("<title> - 12 minutes, 19 seconds - Go to channel X - 30K views -
        // play video") opens that video whatever its title says: "Install JARVIS…" as a title
        // asked for a finger on the Allow card, which a hands-free user can't give.
        if (flat.length > CONTENT_LABEL && MEDIA_TILE.containsMatchIn(flat)) return ""
        return if (flat.length <= CONTENT_LABEL) flat else flat.split(" ").take(CONTENT_WORDS).joinToString(" ")
    }

    private val MEDIA_TILE = Regex(
        "play video|go to channel|\\b\\d[\\d.,]*\\s?[kmbl]?\\s?(lakh |crore )?views\\b|\\b\\d+ (minutes?|seconds?|hours?)\\b",
        RegexOption.IGNORE_CASE,
    )

    private const val CONTENT_LABEL = 40
    private const val CONTENT_WORDS = 1

    private fun Approval?.validFor(key: String, now: Long) =
        this != null && !used && this.key == key && now - at in 0..APPROVAL_MS

    /** Short spoken explanation for a refusal or a pending Allow. */
    fun say(decision: Decision): String = when (decision.reason) {
        Reason.None -> ""
        Reason.Locked -> "ফোন লক করা। আগে ফোন আনলক করুন; আমি লক স্ক্রিন ব্যবহার করতে পারি না।"
        Reason.ProtectedApp -> "আমি ব্যাংকিং, পেমেন্ট, পাসওয়ার্ড বা সেটিংস স্ক্রিনে কাজ করি না। এই অংশটা একজন বিশ্বস্ত মানুষকে করতে হবে।"
        Reason.Password -> "এটা পাসওয়ার্ড, PIN বা কোডের ঘর। আমি এগুলো কখনো লিখি বা পড়ি না; একজন বিশ্বস্ত মানুষকে এটা পূরণ করতে হবে।"
        Reason.Payment -> "এটা পেমেন্ট বাটন। আমি পেমেন্ট বাটনে চাপ দিই না; একজন বিশ্বস্ত মানুষকে এটা করতে হবে।"
        Reason.Ad -> "এটা একটি বিজ্ঞাপন। আমি বিজ্ঞাপনে ট্যাপ করি না। \"skip ad\" বলুন, অথবা অন্য নম্বর বাছুন।"
        Reason.Risky -> when (decision.risk) {
            ControlRules.Risk.Destructive -> "এই বাটন কিছু ডিলিট বা সরিয়ে দিতে পারে।"
            else -> "এই বাটন কিছু পাঠাতে, কল করতে, বুক করতে বা শেয়ার করতে পারে।"
        } + " একজন বিশ্বস্ত মানুষকে স্ক্রিনে Allow ট্যাপ করতে হবে। থামাতে বলুন \"হে জার্ভিস, বাতিল করো\"।"
    }

    /** An ad's own marking: "Sponsored", "Ad · 0:15", "Visit advertiser", "Why this ad", "विज्ञापन". */
    fun isAdLabel(label: String): Boolean = AD_MARK.containsMatchIn(label.trim())

    /**
     * An ad marking on a node near a control: a short label anywhere ("Sponsored · 4.7★"), or a
     * long card description that starts with one ("Sponsored – ChatGPT …", seen on YouTube). A
     * video title that merely mentions a sponsor further in is not an ad.
     */
    fun isAdMarking(text: String): Boolean {
        val t = text.trim()
        return if (t.length <= SHORT_MARK) isAdLabel(t) else AD_START.containsMatchIn(t)
    }

    private const val SHORT_MARK = 60
    private val AD_START = Regex("^(sponsored|ad\\s*[·•⋅|–-]|advertisement|प्रायोजित|विज्ञापन)", RegexOption.IGNORE_CASE)

    private val AD_MARK = Regex(
        "\\bsponsored\\b|visit advertiser|\\badvertisement\\b|why this ad|\\badchoices\\b|ad choices|^ads?$|^ad\\s*[·•⋅|-]|प्रायोजित|विज्ञापन",
        RegexOption.IGNORE_CASE,
    )
    private val SKIP = Regex("^skip( ad| ads)?( ▸| ►)?$", RegexOption.IGNORE_CASE)

    private const val APPROVAL_MS = 60_000L
    private val SECRET_FIELD = Regex("password|passcode|\\bpin\\b|otp|one.time|cvv|verification code|पासवर्ड|पिन", RegexOption.IGNORE_CASE)
}
