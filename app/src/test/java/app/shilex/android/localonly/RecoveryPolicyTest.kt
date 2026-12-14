package app.shilex.android.localonly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryPolicyTest {
    @Test fun interruptedWorkIsPausedRatherThanReplayed() {
        assertEquals(RecoveryPolicy.RestartAction.PAUSE_FOR_REVIEW, RecoveryPolicy.afterRestart(LocalAgentJournal.State.RUNNING))
        assertEquals(RecoveryPolicy.RestartAction.PAUSE_FOR_REVIEW, RecoveryPolicy.afterRestart(LocalAgentJournal.State.PLANNING))
        assertEquals(RecoveryPolicy.RestartAction.PAUSE_FOR_REVIEW, RecoveryPolicy.afterRestart(LocalAgentJournal.State.QUEUED))
    }

    @Test fun approvalGateSurvivesRestart() {
        assertEquals(RecoveryPolicy.RestartAction.KEEP_APPROVAL_GATE, RecoveryPolicy.afterRestart(LocalAgentJournal.State.NEEDS_APPROVAL))
    }

    @Test fun pausedTaskNeedsAnExplicitDecision() {
        assertEquals(LocalAgentJournal.State.QUEUED, RecoveryPolicy.afterUserDecision(LocalAgentJournal.State.PAUSED, true))
        assertEquals(LocalAgentJournal.State.CANCELLED, RecoveryPolicy.afterUserDecision(LocalAgentJournal.State.PAUSED, false))
    }

    @Test fun terminalTaskCannotBeResumed() {
        assertNull(RecoveryPolicy.afterUserDecision(LocalAgentJournal.State.SUCCEEDED, true))
        assertNull(RecoveryPolicy.afterUserDecision(LocalAgentJournal.State.FAILED, true))
    }
}
