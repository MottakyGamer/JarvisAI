package app.shilex.android

import android.app.Application
import app.shilex.android.orb.FloatingOrb
import app.shilex.android.localonly.LocalAgentJournal
import app.shilex.android.localonly.LocalAgentRecovery
import app.shilex.android.localonly.LocalMemoryStore

/**
 * Starts the diagnostic log file before any screen, service or receiver runs, and brings the
 * floating orb back whenever the process starts (after an update, a kill or a reboot, Android
 * restarts phone control and notification access, which starts the process).
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Diag.start(DiagFile(filesDir))
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { Diag.e("crash: uncaught on ${thread.name}", error) }
            previousHandler?.uncaughtException(thread, error)
        }
        FloatingOrb.sync(this)
        // A fresh process may bring phone control back (it survives an app close now); this
        // also clears a previous deliberate stop.
        app.shilex.android.control.ControlKeepAlive.allowRestart()
        app.shilex.android.control.ControlKeepAlive.sync(this)
        runCatching { app.shilex.android.control.ControlRecovery.nudge(this) }
        // Bring the wake-word / hands-free listener back after a process restart (e.g. system
        // restarted the service, accessibility reconnected, or the app was swiped away).
        // VoiceService.start() is a no-op when nothing is wanted and catches background-start
        // restrictions, so this is safe to call from every process start.
        runCatching {
            if (app.shilex.android.assistant.VoiceService.wakeWordWanted(this)) {
                app.shilex.android.assistant.VoiceService.start(this)
            }
        }
        // Interrupted agent work is paused locally on restart; never replay phone actions silently.
        runCatching {
            LocalMemoryStore(this).use { memory ->
                val report = LocalAgentRecovery(LocalAgentJournal(memory)).reconcileAfterRestart()
                if (report.pausedAfterInterruption > 0 || report.awaitingApproval > 0) {
                    Diag.i("task recovery: paused=${report.pausedAfterInterruption}, awaiting approval=${report.awaitingApproval}")
                }
            }
        }.onFailure { Diag.w("task recovery unavailable: ${it.javaClass.simpleName}") }
        // Ads and billing (Play build) and statistics: failures here never stop anything else.
        runCatching { app.shilex.android.store.Store.start(this) }
        runCatching { app.shilex.android.data.UsageStats.applyConsent(this) }
    }
}
