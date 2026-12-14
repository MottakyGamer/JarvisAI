package app.shilex.android.developer

/** Conservative guardrails; never a substitute for exact user approval. */
object TermuxCommandPolicy {
    private val denied = listOf(
        Regex("(?i)(^|[;&|\\s])rm\\s+(-[^\\s]*r|--recursive)"),
        Regex("(?i)(^|[;&|\\s])(mkfs|fdisk|parted|dd|su|sudo)\\b"),
        Regex("(?i)(curl|wget)[^\\n]*\\|\\s*(sh|bash)\\b"),
        Regex("(?i)>\\s*/dev/"),
        Regex("(?i)(^|[;&|\\s])(reboot|shutdown)\\b"),
        Regex("(?i)\\b(chmod\\s+777|chown\\s+-R)\\b"),
    )

    fun blockedReason(command: String): String? {
        if (isApprovedPythonWrapper(command)) return null
        return when {
        command.contains('\u0000') -> "Null bytes are not allowed."
        command.any { it !in SAFE_COMMAND_CHARS } ->
            "Only one simple command is allowed per approval. Shell operators, substitutions, wildcards, pipes and redirection are blocked."
        denied.any { it.containsMatchIn(command) } -> "Blocked as destructive or privileged."
        else -> null
        }
    }

    /** Python source is base64-wrapped so shell metacharacters in code are never interpreted.
     * The exact decoded script is shown for explicit approval before dispatch. */
    private fun isApprovedPythonWrapper(command: String): Boolean {
        val match = Regex("""^python -c "exec\(__import__\('base64'\)\.b64decode\('([A-Za-z0-9+/=]+)'\)\)"$""").matchEntire(command) ?: return false
        val encoded = match.groupValues[1]
        if (encoded.length > 24_000) return false
        val decoded = runCatching { java.util.Base64.getDecoder().decode(encoded) }.getOrNull() ?: return false
        return decoded.isNotEmpty() && decoded.size <= 16_000 && decoded.none { it == 0.toByte() }
    }

    private val SAFE_COMMAND_CHARS = ("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_./~:@%+=,' -").toSet()
}
