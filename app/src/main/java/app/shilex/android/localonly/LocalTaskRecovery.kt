package app.shilex.android.localonly

/**
 * Safe restart recovery for the persistent local task journal.
 * Recovery never replays an action. Interrupted work is paused for review; tasks that were
 * waiting for explicit approval stay in that state. A user must explicitly choose whether
 * a paused/approval task should be re-queued or cancelled.
 */
class LocalAgentRecovery(private val journal: LocalAgentJournal) {
    data class Report(
        val pausedAfterInterruption: Int,
        val awaitingApproval: Int,
        val alreadyPaused: Int,
        val terminal: Int,
    )

    /** Call when the app starts. This is idempotent and never executes a task. */
    @Synchronized
    fun reconcileAfterRestart(): Report {
        var paused = 0
        var awaiting = 0
        var alreadyPaused = 0
        var terminal = 0
        journal.recoverable().forEach { task ->
            when (RecoveryPolicy.afterRestart(task.state)) {
                RecoveryPolicy.RestartAction.PAUSE_FOR_REVIEW -> {
                    journal.update(
                        task.id,
                        LocalAgentJournal.State.PAUSED,
                        details = appendNotice(task.details, "App restarted before this task was verified. Review before continuing.")
                    )
                    paused++
                }
                RecoveryPolicy.RestartAction.KEEP_APPROVAL_GATE -> awaiting++
                RecoveryPolicy.RestartAction.KEEP_PAUSED -> alreadyPaused++
                RecoveryPolicy.RestartAction.NOT_RECOVERABLE -> terminal++
            }
        }
        return Report(paused, awaiting, alreadyPaused, terminal)
    }

    /** Explicit user decision. This only changes journal state; it does not execute anything. */
    @Synchronized
    fun decide(taskId: String, continueTask: Boolean): LocalAgentJournal.Task? {
        val task = journal.get(taskId) ?: return null
        val next = RecoveryPolicy.afterUserDecision(task.state, continueTask) ?: return null
        return journal.update(
            taskId,
            next,
            details = if (continueTask) task.details else appendNotice(task.details, "User cancelled recovery.")
        )
    }

    private fun appendNotice(original: String, notice: String): String {
        val combined = if (notice in original) original else listOf(original, notice).filter { it.isNotBlank() }.joinToString("\n")
        return combined.take(4000)
    }
}

/** Pure transition policy, separated so restart safety can be unit-tested without Android. */
object RecoveryPolicy {
    enum class RestartAction { PAUSE_FOR_REVIEW, KEEP_APPROVAL_GATE, KEEP_PAUSED, NOT_RECOVERABLE }

    fun afterRestart(state: LocalAgentJournal.State): RestartAction = when (state) {
        LocalAgentJournal.State.QUEUED,
        LocalAgentJournal.State.PLANNING,
        LocalAgentJournal.State.RUNNING -> RestartAction.PAUSE_FOR_REVIEW
        LocalAgentJournal.State.NEEDS_APPROVAL -> RestartAction.KEEP_APPROVAL_GATE
        LocalAgentJournal.State.PAUSED -> RestartAction.KEEP_PAUSED
        LocalAgentJournal.State.SUCCEEDED,
        LocalAgentJournal.State.FAILED,
        LocalAgentJournal.State.CANCELLED -> RestartAction.NOT_RECOVERABLE
    }

    fun afterUserDecision(state: LocalAgentJournal.State, continueTask: Boolean): LocalAgentJournal.State? {
        if (state !in setOf(LocalAgentJournal.State.PAUSED, LocalAgentJournal.State.NEEDS_APPROVAL)) return null
        return if (continueTask) LocalAgentJournal.State.QUEUED else LocalAgentJournal.State.CANCELLED
    }
}
