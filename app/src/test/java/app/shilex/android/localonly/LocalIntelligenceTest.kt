package app.shilex.android.localonly

import org.junit.Assert.*
import org.junit.Test

class LocalIntelligenceTest {
    @Test fun codingRequestAssignsDeveloperAndSafetyRoles() {
        val roles = LocalIntelligence.assignments("Build an Android APK from this code").map { it.role }
        assertTrue(LocalIntelligence.Role.DEVELOPER in roles)
        assertTrue(LocalIntelligence.Role.QUALITY_CHECKER in roles)
        assertTrue(LocalIntelligence.Role.SECURITY_REVIEWER in roles)
    }
    @Test fun emergencyStopIsStickyUntilUserReset() {
        val stop = LocalEmergencyStop()
        stop.stop()
        assertTrue(stop.isStopped())
        stop.resetByUser()
        assertFalse(stop.isStopped())
    }
}
