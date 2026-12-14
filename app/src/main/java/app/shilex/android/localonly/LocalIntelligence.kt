package app.shilex.android.localonly

/** Specialist roles run as local orchestration policies; they do not create remote agents. */
object LocalIntelligence {
    enum class Role { PLANNER, PHONE_OPERATOR, DEVELOPER, RESEARCH_NOTES, MEMORY_CURATOR, QUALITY_CHECKER, SECURITY_REVIEWER }
    data class Assignment(val role: Role, val objective: String, val requiresApproval: Boolean)

    fun assignments(objective: String): List<Assignment> {
        require(objective.isNotBlank() && objective.length <= 2000)
        val s = objective.lowercase()
        val roles = mutableListOf(Role.PLANNER)
        if (listOf("termux", "code", "coding", "apk", "app", "build", "কোড", "অ্যাপ").any(s::contains)) roles += Role.DEVELOPER
        if (listOf("open", "tap", "screen", "phone", "স্ক্রিন", "খোলো").any(s::contains)) roles += Role.PHONE_OPERATOR
        roles += listOf(Role.MEMORY_CURATOR, Role.QUALITY_CHECKER, Role.SECURITY_REVIEWER)
        return roles.distinct().map { Assignment(it, objective, it in setOf(Role.DEVELOPER, Role.PHONE_OPERATOR)) }
    }
}

/** Central stop switch checked by executors before each side-effecting operation. */
class LocalEmergencyStop {
    @Volatile private var stopped = false
    fun stop() { stopped = true }
    fun resetByUser() { stopped = false }
    fun check() { check(!stopped) { "JARVIS emergency stop is active." } }
    fun isStopped(): Boolean = stopped
}
