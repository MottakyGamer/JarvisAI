package app.shilex.android.control

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.MainActivity
import app.shilex.android.R
import app.shilex.android.data.Settings

/**
 * Keeps JARVIS's process alive while phone control is switched on.
 *
 * Android kills the process of a backgrounded app freely, and when that process dies its
 * Accessibility service is dropped and the system marks it "crashed". The switch in Settings
 * still reads ON, but the system will not bind the service again until the user toggles it;
 * that is exactly the "I have to switch Accessibility off and on after reopening the app"
 * bug. A low-priority foreground service ("phone control is on") keeps the process alive,
 * so the binding survives closing the app, the Recents swipe and low-memory pressure.
 *
 * It holds no resources beyond the process itself and is stopped the moment the user turns
 * phone control off.
 */
class ControlKeepAlive : Service() {

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val lostCheck = object : Runnable {
        override fun run() {
            if (instance !== this@ControlKeepAlive) return
            val wanted = ControlRecovery.enabledInSystem(this@ControlKeepAlive)
            if (!wanted) {
                stoppedOnPurpose = true
                stopSelf()
                return
            }
            val connected = ControlService.instance != null
            if (!connected) {
                Diag.w("control: keep-alive sees accessibility enabled but not connected")
                // Try to recover: resync keep-alive, request rebind, and (rate-limited) kick the
                // component so the system re-evaluates the binding on MIUI/Redmi.
                ControlRecovery.nudge(this@ControlKeepAlive)
                showForeground(false)
                // The system may have dropped the binding (common on MIUI after swipe-close).
                // We can't force-rebind without a live instance, but keeping this process alive
                // gives the system a chance to reconnect, and the in-app card tells the user the
                // automatic reconnect while the UI remains honest about an unrecovered binding.
            } else {
                showForeground(true)
            }
            runCatching { app.shilex.android.assistant.ProactiveMonitor.check(this@ControlKeepAlive) }
            main.postDelayed(this, LOST_CHECK_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        startForegroundNow()
        Diag.i("control: keep-alive started")
        // The system may have lost our binding while this process was starting; this call is
        // a harmless no-op when the service is already connected.
        ControlRecovery.requestRebind(this)
        main.removeCallbacks(lostCheck)
        main.postDelayed(lostCheck, LOST_CHECK_MS)
    }

    private fun startForegroundNow() {
        showForeground(ControlService.instance != null)
    }

    private fun showForeground(connected: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL, "Phone control", NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Shown while phone control is on, so Android doesn't stop it."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val genericFixIntent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val specificFixIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
                putExtra(Intent.EXTRA_COMPONENT_NAME, android.content.ComponentName(this@ControlKeepAlive, ControlService::class.java).flattenToString())
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
        val fixIntent = specificFixIntent?.takeIf { it.resolveActivity(packageManager) != null } ?: genericFixIntent
        val fix = PendingIntent.getActivity(
            this, 1, fixIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (connected) {
            "${Branding.ASSISTANT_NAME} can act only when you ask. Tap to open."
        } else {
            "Android Accessibility binding is reconnecting. Tap Fix only if it stays disconnected."
        }
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (connected) "Phone control is on" else "Phone control needs reconnect")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (!connected) {
            builder.addAction(0, "Fix", fix)
        }
        val notification: Notification = builder.build()

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type) }
            .onFailure { Diag.w("control: keep-alive foreground failed (${it.javaClass.simpleName})") }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground recovery helper alive when the launcher removes the task.
        // This cannot re-grant Accessibility if Android/OEM settings revoke it, but it
        // immediately re-checks the system state and requests a supported rebind when enabled.
        if (ControlRecovery.enabledInSystem(this)) {
            ControlKeepAlive.allowRestart()
            ControlRecovery.nudge(this)
            startForegroundNow()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Started again by the system after a kill: make sure the foreground notice is up.
        startForegroundNow()
        if (ControlRecovery.lost(this)) {
            Diag.w("control: keep-alive restarted while accessibility is lost")
            ControlRecovery.nudge(this)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(lostCheck)
        if (instance === this) instance = null
        Diag.i("control: keep-alive stopped")
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "control_alive"
        private const val NOTIFICATION_ID = 2
        private const val LOST_CHECK_MS = 15_000L

        /** JARVIS's STOP notification action: tell the OS not to bring this back. */
        private const val ACTION_STOP = "app.shilex.android.CONTROL_ALIVE_STOP"

        @Volatile private var instance: ControlKeepAlive? = null
        @Volatile private var stoppedOnPurpose = false

        /**
         * Starts or updates the keep-alive. Called when phone control is switched on, when the
         * accessibility service connects, and when the app is opened. It stays silent when the
         * accessibility service isn't enabled in the system, so it can't leave a stray
         * notification for a permission the user removed.
         */
        fun sync(context: Context) {
            val wanted = ControlRecovery.enabledInSystem(context)
            if (!wanted) {
                stop(context)
                return
            }
            val running = instance
            if (running != null) {
                running.showForeground(ControlService.instance != null)
                return
            }
            // The service was marked stopped because accessibility was off before; the user
            // turned it back on, so allow it to start again.
            if (stoppedOnPurpose) stoppedOnPurpose = false
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, ControlKeepAlive::class.java))
            }.onFailure { Diag.w("control: keep-alive couldn't start (${it.javaClass.simpleName})") }
        }

        /** A fresh session (reboot, process started by the system) may start it again. */
        fun allowRestart() {
            stoppedOnPurpose = false
        }

        /** The user turned phone control off: drop the keep-alive and its notification. */
        fun stop(context: Context) {
            instance?.let {
                runCatching { context.stopService(Intent(context, ControlKeepAlive::class.java)) }
                stoppedOnPurpose = true
            } ?: run {
                // Not running; nothing to stop, and a deliberate stop must not be resurrected.
                if (!ControlRecovery.enabledInSystem(context)) stoppedOnPurpose = true
            }
        }
    }
}
