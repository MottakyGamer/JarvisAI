package app.shilex.android.tools

import android.view.accessibility.AccessibilityNodeInfo
import app.shilex.android.control.ControlRules
import app.shilex.android.control.ControlService
import app.shilex.android.task.TaskTracker
import kotlinx.coroutines.delay

/**
 * Sends one explicitly requested Messenger message through the visible app UI. It fails closed:
 * the target must be one exact, unique search result, the opened chat header must match that
 * name, the exact requested text must be in the composer, and a uniquely identified Send button
 * must be present before the one-shot user-authorized action is attempted.
 */
object MessengerSendAutomation {
    private val packages = setOf("com.facebook.orca", "com.facebook.mlite")

    suspend fun send(service: ControlService, packageName: String, recipient: String, message: String): String {
        fun stop(reason: String): String {
            TaskTracker.verified(false, "No Messenger message sent: $reason")
            return "No message was sent. $reason"
        }

        if (packageName !in packages || recipient.isBlank() || message.isEmpty()) {
            return stop("The recipient or message was incomplete.")
        }
        if (!serviceAvailable(service)) return stop("Phone control disconnected before Messenger opened.")
        if (service.locked()) return stop("Unlock the phone before using Messenger.")
        if (!service.waitFor(packageName, APP_OPEN_TIMEOUT_MS)) return stop("Messenger did not open in the foreground.")
        delay(OPEN_SETTLE_MS)

        var searchField = findSearchField(service)
        if (searchField == null) {
            val searchButton = findSearchButton(service)
                ?: return stop("Messenger's recipient search was not available; I did not choose a contact.")
            if (!service.click(searchButton)) return stop("Messenger's search control could not be opened safely.")
            delay(SEARCH_OPEN_SETTLE_MS)
            searchField = findSearchField(service)
        }
        if (searchField == null) return stop("Messenger did not expose a safe recipient search field.")
        if (!service.type(searchField, recipient)) return stop("The recipient name could not be entered into Messenger search.")

        // Let results settle, then require the exact unique result to remain stable across two reads.
        delay(SEARCH_SETTLE_MS)
        val first = exactTargets(service, packageName, recipient)
        delay(RESULT_STABILITY_MS)
        val second = exactTargets(service, packageName, recipient)
        if (first.keys != second.keys) return stop("Messenger's recipient results changed while loading; I did not send anything.")
        if (second.isEmpty()) return stop("I could not find an exact Messenger match for $recipient.")
        if (second.size != 1) return stop("I found multiple Messenger profiles named $recipient. Please give a distinguishing detail; nothing was sent.")

        if (!serviceAvailable(service) || service.foregroundPackage() != packageName) {
            return stop("Messenger left the foreground before I could verify the recipient.")
        }
        val result = second.values.single()
        if (!service.click(result)) return stop("The exact Messenger result could not be opened safely.")

        val headerVerified = waitUntil(CHAT_OPEN_TIMEOUT_MS) {
            serviceAvailable(service) && service.foregroundPackage() == packageName && hasChatHeader(service, recipient)
        }
        if (!headerVerified) return stop("The open Messenger chat did not confirm the exact name $recipient.")

        val composer = findComposer(service)
            ?: return stop("The verified chat did not expose one unambiguous message field.")
        if (!service.type(composer, message)) return stop("The exact message could not be entered in the verified chat.")
        delay(TYPE_SETTLE_MS)
        val typed = findComposer(service)
        if (typed == null || typed.text?.toString() != message) {
            return stop("Messenger did not retain the exact requested message; I did not tap Send.")
        }

        val before = service.snapshot()?.takeIf { it.packageName == packageName }?.elements.orEmpty()
        val previousMatches = SendCheck.visibleMatchCount(before, message)
        val sendButtons = findSendButtons(service, packageName)
        if (sendButtons.size != 1) {
            return stop(if (sendButtons.isEmpty()) "No exact Messenger Send button was available; nothing was sent."
            else "Messenger showed more than one possible Send button; nothing was sent.")
        }
        if (!service.clickExplicitMessengerSend(sendButtons.single(), recipient, message)) {
            return stop("The verified chat, message, or Send control changed before the send action; nothing was sent.")
        }

        val verified = waitUntil(SEND_VERIFY_TIMEOUT_MS) {
            val snap = service.snapshot()
            snap != null && snap.packageName == packageName &&
                SendCheck.sent(snap.elements, message) &&
                SendCheck.visibleMatchCount(snap.elements, message) > previousMatches
        }
        return if (verified) {
            TaskTracker.verified(true, "Messenger shows the message sent to $recipient.")
            "The message to $recipient was sent and is visible in the Messenger chat."
        } else {
            TaskTracker.verified(false, "Messenger did not show reliable confirmation that the message was sent.")
            "I tapped the verified Messenger Send control once, but the chat did not confirm delivery. Do not say it was sent; check the Messenger chat before retrying."
        }
    }

    private fun serviceAvailable(service: ControlService) = ControlService.instance === service

    private fun findSearchField(service: ControlService): AccessibilityNodeInfo? {
        val height = service.screenHeightPx().coerceAtLeast(1)
        val editable = service.findAll { node ->
            if (!node.isEditable || node.isPassword || node.packageName?.toString().orEmpty() !in packages) return@findAll false
            val rect = service.boundsOnScreen(node)
            rect.top < height * SEARCH_AREA_FRACTION && MessengerMatch.isSearchLabel(
                service.labelOf(node), node.hintText?.toString().orEmpty(), node.viewIdResourceName.orEmpty(),
            )
        }
        if (editable.size == 1) return editable.single()
        if (editable.size > 1) return null

        // Some Messenger builds expose the top search box as an unlabeled EditText. Accept it
        // only if it is the sole editable control in the top part of the screen.
        val topFields = service.findAll { node ->
            if (!node.isEditable || node.isPassword || node.packageName?.toString().orEmpty() !in packages) return@findAll false
            service.boundsOnScreen(node).top < height * SEARCH_AREA_FRACTION
        }
        return topFields.singleOrNull()
    }

    private fun findSearchButton(service: ControlService): AccessibilityNodeInfo? {
        val candidates = service.findAll { node ->
            node.isClickable && node.packageName?.toString().orEmpty() in packages &&
                MessengerMatch.isSearchButton(service.labelOf(node), node.viewIdResourceName.orEmpty())
        }
        return candidates.singleOrNull()
    }

    private fun exactTargets(service: ControlService, packageName: String, recipient: String): Map<String, AccessibilityNodeInfo> {
        val targets = LinkedHashMap<String, AccessibilityNodeInfo>()
        service.findAll { node -> node.packageName?.toString() == packageName }.forEach { node ->
            val labelMatches = MessengerMatch.isExactRecipient(service.labelOf(node), recipient)
            val target = clickableAncestor(node) ?: return@forEach
            if (!labelMatches && !MessengerMatch.isExactRecipient(service.labelOf(target), recipient)) return@forEach
            val bounds = service.boundsOnScreen(target)
            if (bounds.width() <= 0 || bounds.height() <= 0) return@forEach
            val key = listOf(
                bounds.left, bounds.top, bounds.right, bounds.bottom,
                target.viewIdResourceName.orEmpty(), MessengerMatch.normalize(MessengerMatch.primaryName(service.labelOf(target))),
            ).joinToString("|")
            targets.putIfAbsent(key, target)
        }
        return targets
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        repeat(MAX_ANCESTORS) {
            if (current?.isClickable == true) return current
            current = current?.parent
        }
        return null
    }

    private fun hasChatHeader(service: ControlService, recipient: String): Boolean {
        val height = service.screenHeightPx().coerceAtLeast(1)
        return service.findAll { node ->
            if (node.packageName?.toString().orEmpty() !in packages) return@findAll false
            val bounds = service.boundsOnScreen(node)
            bounds.height() > 0 && bounds.bottom <= height * CHAT_HEADER_FRACTION &&
                MessengerMatch.isExactRecipient(service.labelOf(node), recipient)
        }.isNotEmpty()
    }

    private fun findComposer(service: ControlService): AccessibilityNodeInfo? {
        val height = service.screenHeightPx().coerceAtLeast(1)
        val fields = service.findAll { node ->
            if (!node.isEditable || node.isPassword || node.packageName?.toString().orEmpty() !in packages) return@findAll false
            service.boundsOnScreen(node).top >= height * COMPOSER_TOP_FRACTION
        }
        if (fields.isEmpty()) return null
        val named = fields.filter { node ->
            val clues = "${node.hintText ?: ""} ${node.contentDescription ?: ""} ${node.viewIdResourceName ?: ""}"
                .lowercase()
            "composer" in clues || "message" in clues || "type a message" in clues
        }
        val pool = named.ifEmpty { fields }
        val lowest = pool.maxByOrNull { service.boundsOnScreen(it).bottom } ?: return null
        val lowestBottom = service.boundsOnScreen(lowest).bottom
        val tied = pool.filter { kotlin.math.abs(service.boundsOnScreen(it).bottom - lowestBottom) <= AMBIGUOUS_FIELD_PX }
        return tied.singleOrNull()
    }

    private fun findSendButtons(service: ControlService, packageName: String): List<AccessibilityNodeInfo> {
        val targets = LinkedHashMap<String, AccessibilityNodeInfo>()
        service.findAll { it.packageName?.toString() == packageName }.forEach { node ->
            val target = clickableAncestor(node) ?: return@forEach
            val label = service.labelOf(target)
            val viewId = target.viewIdResourceName.orEmpty()
            if (!ControlRules.isMessengerSendControl(label, viewId)) return@forEach
            val bounds = service.boundsOnScreen(target)
            val key = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom, viewId, label).joinToString("|")
            targets.putIfAbsent(key, target)
        }
        return targets.values.toList()
    }

    private suspend fun waitUntil(timeoutMs: Long, test: () -> Boolean): Boolean {
        val end = android.os.SystemClock.elapsedRealtime() + timeoutMs
        while (android.os.SystemClock.elapsedRealtime() < end) {
            if (test()) return true
            delay(POLL_MS)
        }
        return test()
    }

    private const val APP_OPEN_TIMEOUT_MS = 12_000L
    private const val OPEN_SETTLE_MS = 700L
    private const val SEARCH_OPEN_SETTLE_MS = 350L
    private const val SEARCH_SETTLE_MS = 1_300L
    private const val RESULT_STABILITY_MS = 450L
    private const val CHAT_OPEN_TIMEOUT_MS = 8_000L
    private const val TYPE_SETTLE_MS = 350L
    private const val SEND_VERIFY_TIMEOUT_MS = 8_000L
    private const val POLL_MS = 250L
    private const val SEARCH_AREA_FRACTION = 0.42f
    private const val CHAT_HEADER_FRACTION = 0.30f
    private const val COMPOSER_TOP_FRACTION = 0.52f
    private const val AMBIGUOUS_FIELD_PX = 20
    private const val MAX_ANCESTORS = 10
}
