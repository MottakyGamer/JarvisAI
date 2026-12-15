package app.shilex.android.localonly

/** Consent gate only. MediaProjection must still be started by a visible user action and OS prompt. */
class LocalObservationGate {
    @Volatile private var active = false
    @Volatile private var sessionToken: String? = null
    @Synchronized fun grantFromVisibleUserAction(token: String) {
        require(token.isNotBlank())
        sessionToken = token
        active = true
    }
    @Synchronized fun stop() { active = false; sessionToken = null }
    fun mayObserve(token: String): Boolean = active && token.isNotBlank() && token == sessionToken
}
