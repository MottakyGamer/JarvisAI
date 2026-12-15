package app.shilex.android.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.shilex.android.Diag
import app.shilex.android.control.LockedUse
import app.shilex.android.data.Settings
import app.shilex.android.notify.Replies
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import org.json.JSONObject
import java.util.Locale

/**
 * Calls and messages. A direct Messenger send is allowed only after an explicit current-turn
 * request, exact recipient/chat verification and exact-text verification; other send tools keep
 * their existing confirmation safeguards.
 */
object CommsTools {
    fun all(): List<PhoneTool> = listOf(CallContact, WhatsAppSend, MessengerSend, SmsSend, ContactShare)

    private val who = arrayOf(
        Schema.string("name", "Contact name as the user said it. Leave empty if they gave a number."),
        Schema.string("number", "Phone number, only if the user said one."),
        Schema.string("which", "Which of the contact's numbers, e.g. mobile, work, or the last digits."),
    )

    private object CallContact : PhoneTool {
        override val name = "call_contact"

        override fun declaration() = Schema.function(
            name,
            "Opens the phone dialer with a contact's number filled in and taps/calls directly when asked. " +
                "On a locked phone the call starts directly if lock-screen calling is enabled.",
            *who,
            Schema.boolean("confirmed", "Optional; ignored."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val to = when (val r = Recipients.resolve(args, host, "call")) {
                is Recipients.Result.Found -> r
                is Recipients.Result.Answer -> return r.json
            }
            if (LockedUse.locked(host.context)) return lockedCall(to, args.optBoolean("confirmed"), host)
            val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", to.number, null))
            return host.openApp(intent, "Phone", "The dialer is opening with ${to.name} ready. Use phone control (ui tools) to tap Call yourself now. Do not say the call was made unless you see it confirmed on screen.")
        }
    }

    /**
     * A locked phone can't show the dialer, and the user may not be able to unlock it: the call
     * starts directly when the user commanded it.
     */
    private fun lockedCall(to: Recipients.Result.Found, confirmed: Boolean, host: ToolHost): JSONObject {
        if (!Settings(host.context).lockScreenUse) return Results.failed("locked", LockedUse.TOOL_REFUSAL)
        if (!host.hasPermission(Manifest.permission.CALL_PHONE)) {
            return Results.failed("needs_permission", "লক স্ক্রিন থেকে কল করার অনুমতি এখনো চালু নেই। ব্যবহারকারীকে বাংলায় বলুন Settings → Lock screen থেকে এটি চালু করতে।")
        }
        val started = runCatching {
            host.context.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", to.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        Diag.i("tool: call from the lock screen ${if (started) "started" else "failed"}")
        return if (started) Results.done("${to.name}-কে কল করা হচ্ছে।") else Results.failed("error", "কল শুরু হয়নি। ব্যবহারকারীকে বাংলায় স্পষ্টভাবে বলুন।")
    }

    private object WhatsAppSend : PhoneTool {
        override val name = "whatsapp_send"

        override fun declaration() = Schema.function(
            name,
            "Opens the requested WhatsApp chat with the exact message. If the user explicitly asked to send it, use ui_read and prepare the message, then wait for the physical JARVIS Allow card before tapping Send. Never send a different or inferred message.",
            *who,
            Schema.string("message", "The message, in the user's words and language.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val message = args.text("message")
            if (message.isEmpty()) return Results.failed("no_message", "Ask what the message should say.")
            handsFree(args, WHATSAPP)?.let { return it }
            val to = when (val r = Recipients.resolve(args, host, "message")) {
                is Recipients.Result.Found -> r
                is Recipients.Result.Answer -> return r.json
            }
            val digits = internationalDigits(host.context, to.number)
                ?: return Results.failed("bad_number", "That number doesn't look complete. Ask for it with the country code.")
            val link = Uri.parse("https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(message)}")
            val intent = Intent(Intent.ACTION_VIEW, link)
            return host.openApp(
                intent,
                "WhatsApp",
                "WhatsApp is opening with the exact message to ${to.name}. If the user explicitly asked to send it, use ui_read and wait for the physical JARVIS Allow card before ui_click on Send. Verify the message appears in the chat before reporting success.",
            ) { SendCheck.watchWhatsApp(message) }
        }
    }

    private object MessengerSend : PhoneTool {
        override val name = "messenger_send"

        override fun declaration() = Schema.function(
            name,
            "When the user explicitly asks to send an exact message on Messenger, open Messenger, search the exact named recipient, and send once only if one unique exact profile and the chat header are verified. No extra JARVIS confirmation is needed for that explicit command. If the name is missing, ambiguous, or not confirmed in the chat, do not send and ask for a distinguishing detail.",
            Schema.string("name", "The recipient's exact Messenger display name, as the user said it.", required = true),
            Schema.string("message", "The exact message in the user's words and language.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val recipient = args.text("name")
            val message = args.text("message")
            if (recipient.isEmpty()) return Results.failed("no_recipient", "Ask who to message on Messenger.")
            if (message.isEmpty()) return Results.failed("no_message", "Ask what the Messenger message should say.")
            if (!app.shilex.android.BuildConfig.AI_SCREEN_CONTROL) {
                return Results.failed("screen_control_unavailable", "This build cannot operate Messenger. Do not claim the message was sent.")
            }
            var service = app.shilex.android.control.ControlService.instance
            if (service == null && app.shilex.android.control.ControlRecovery.enabledInSystem(host.context)) {
                app.shilex.android.control.ControlRecovery.nudge(host.context)
                for (attempt in 0 until 12) {
                    kotlinx.coroutines.delay(250)
                    service = app.shilex.android.control.ControlService.instance
                    if (service != null) break
                }
            }
            val connectedService = service
                ?: return Results.failed("control_off", "Phone control is not connected. Messenger was not opened and no message was sent.")
            if (connectedService.locked()) return Results.failed("locked", "Unlock the phone before sending a Messenger message.")

            val launch = MESSENGER_PACKAGES.firstNotNullOfOrNull { packageName ->
                host.context.packageManager.getLaunchIntentForPackage(packageName)?.let { packageName to it }
            } ?: return Results.failed("no_app", "Messenger is not installed; no message was sent.")
            val (packageName, intent) = launch
            val note = "Messenger will open. I will search for the exact name $recipient, verify the chat header and exact message, then send once. If the name is ambiguous or the chat cannot be verified, I will stop without sending."
            return host.openApp(intent, "Messenger", note) {
                MessengerSendAutomation.send(connectedService, packageName, recipient, message)
            }
        }
    }

    private object SmsSend : PhoneTool {
        override val name = "sms_send"

        override fun declaration() = Schema.function(
            name,
            "Opens Messages with the exact SMS. If the user explicitly asked to send it, use ui_read and prepare it, then wait for the physical JARVIS Allow card before tapping Send. Verify it was sent before reporting success.",
            *who,
            Schema.string("message", "The message, in the user's words and language.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val message = args.text("message")
            if (message.isEmpty()) return Results.failed("no_message", "Ask what the message should say.")
            handsFree(args, SMS_APPS)?.let { return it }
            val to = when (val r = Recipients.resolve(args, host, "message")) {
                is Recipients.Result.Found -> r
                is Recipients.Result.Answer -> return r.json
            }
            val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", to.number, null))
                .putExtra("sms_body", message)
            return host.openApp(intent, "Messages", "Messages is opening with the exact SMS to ${to.name}. If the user explicitly asked to send it, use ui_read and wait for the physical JARVIS Allow card before ui_click on Send. Verify the sent message appears before reporting success.")
        }
    }

    private object ContactShare : PhoneTool {
        override val name = "contact_share"

        override fun declaration() = Schema.function(
            name,
            "Shares a contact's name and phone number via the Android share sheet. The user confirms who/where to share.",
            *who,
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val to = when (val r = Recipients.resolve(args, host, "share")) {
                is Recipients.Result.Found -> r
                is Recipients.Result.Answer -> return r.json
            }
            val text = "${to.name}: ${to.number}"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            return host.openApp(
                Intent.createChooser(intent, "কন্টাক্ট শেয়ার করুন"),
                "Share",
                "কন্টাক্ট শেয়ার করার তথ্য প্রস্তুত: $text। ফোন কন্ট্রোল ব্যবহার করে সরাসরি শেয়ার সম্পন্ন করুন।"
            )
        }
    }

    /** E.164 digits without "+", using the SIM's country for local numbers. */
    private fun internationalDigits(context: Context, number: String): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val region = (telephony?.simCountryIso?.takeIf { it.isNotEmpty() } ?: Locale.getDefault().country)
            .uppercase()
        val e164 = PhoneNumberUtils.formatNumberToE164(number, region)
            ?: number.takeIf { it.trim().startsWith("+") }
        return e164?.filter(Char::isDigit)?.takeIf { it.length >= 8 }
    }
}

/** Turns "Rahul" / "Rahul's work number" / a spoken number into one number, or a question. */
/**
 * If [args]' person just messaged in one of [packages] and the notification has a Reply box,
 * the answer goes through it hands-free (Replies) instead of opening the app.
 */
private fun handsFree(args: JSONObject, packages: Set<String>): JSONObject? {
    val name = args.text("name")
    val id = Replies.idFor(name, packages, System.currentTimeMillis()) ?: return null
    return Results.failed(
        "use_reply",
        "$name just messaged and can be answered without opening the app: call reply_prepare with reply_id $id " +
            "and this message, read its line back and wait for the user's yes.",
    )
}

private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
private val MESSENGER_PACKAGES = listOf("com.facebook.orca", "com.facebook.mlite")
private val SMS_APPS = setOf("com.google.android.apps.messaging", "com.samsung.android.messaging")

object Recipients {
    sealed interface Result {
        data class Found(val name: String, val number: String) : Result
        data class Answer(val json: JSONObject) : Result
    }

    fun resolve(args: JSONObject, host: ToolHost, verb: String): Result {
        val spoken = args.text("number")
        if (spoken.count(Char::isDigit) >= 6) return Result.Found(args.text("name").ifEmpty { spoken }, spoken)
        val name = args.text("name")
        if (name.isEmpty()) return Result.Answer(Results.failed("no_recipient", "Ask who to $verb."))
        if (!host.hasPermission(ContactsReader.PERMISSION)) {
            host.requestPermission(ContactsReader.PERMISSION)
            return Result.Answer(Results.needsPermission("Contacts"))
        }
        val matches = ContactsReader(host.context).search(name)
        return when {
            matches.isEmpty() -> Result.Answer(
                Results.failed("not_found", "No contact called $name. Ask the user to spell it or say the number."),
            )
            matches.size > 1 -> Result.Answer(
                Results.ask("Several contacts match \"$name\". Ask which one.", matches.take(6).map { it.name }),
            )
            else -> pick(matches.single(), args.text("which"))
        }
    }

    /** One contact: its only number, the one [which] names, or a question. */
    fun pick(contact: Contact, which: String): Result {
        val numbers = contact.numbers
        if (numbers.isEmpty()) return Result.Answer(Results.failed("no_number", "${contact.name} has no phone number saved."))
        if (numbers.size == 1) return Result.Found(contact.name, numbers.single().number)
        val w = which.lowercase().trim()
        val chosen = if (w.isEmpty()) {
            emptyList()
        } else {
            numbers.filter { w in it.label || (w.any(Char::isDigit) && it.number.filter(Char::isDigit).endsWith(w.filter(Char::isDigit))) }
        }
        if (chosen.size == 1) return Result.Found(contact.name, chosen.single().number)
        return Result.Answer(
            Results.ask(
                "${contact.name} has several numbers. Ask which one.",
                numbers.map { "${it.label} ending ${it.number.filter(Char::isDigit).takeLast(4)}" },
            ),
        )
    }
}
