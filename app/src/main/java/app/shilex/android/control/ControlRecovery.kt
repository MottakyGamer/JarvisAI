package app.shilex.android.control

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.shilex.android.Diag

/**
 * Keeps phone control available after the launcher task is swiped away. The accessibility
 * service is bound by Android, not by JARVIS's activity; a Recents swipe must not be treated as
 * a request to disable it. [ControlKeepAlive] remains a visible, sticky foreground service while
 * the user's Accessibility switch is on, so task removal does not stop the phone-control process.
 *
 * Android provides no public API for an app to force-bind a missing AccessibilityService. If an
 * OEM or the system disconnects it anyway, we detect that state, keep the foreground helper up,
 * and offer the user the correct Settings page. We never toggle the service component or write
 * the protected Accessibility setting to simulate an automatic rebind.
 *
 * JARVIS never writes the accessibility setting itself: changing a permission the user granted
 * by hand, silently, is not something an assistant should do.
 */
object ControlRecovery {
    private fun component(context: Context): ComponentName = ComponentName(context, ControlService::class.java)

    /** True when JARVIS's phone-control service is selected in system Accessibility settings. */
    fun enabledInSystem(context: Context): Boolean {
        val wanted = component(context)
        val wantedLong = wanted.flattenToString()
        val wantedShort = wanted.flattenToShortString()
        val enabled = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        return enabled.split(':').any {
            val v = it.trim()
            v.equals(wantedLong, ignoreCase = true) || v.equals(wantedShort, ignoreCase = true)
        }
    }

    /** True when the system's AccessibilityManager currently reports this service as enabled/running. */
    fun systemBound(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager ?: return false
        val expected = component(context)
        val running = runCatching {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }.getOrDefault(emptyList())
        return running.any {
            val si = it.resolveInfo?.serviceInfo ?: return@any false
            ComponentName(si.packageName, si.name) == expected
        }
    }

    /** The live service (this process's instance) is missing while the user still wants control. */
    fun lost(context: Context): Boolean =
        ControlService.instance == null && enabledInSystem(context)

    /**
     * Refreshes settings on an already-live AccessibilityService. Android exposes no public API
     * for a third-party app to force-bind a missing service. In particular, changing PackageManager
     * enabled state can make Android disable the user's accessibility grant, so a missing instance
     * is left alone while the foreground keep-alive waits for the system to reconnect it.
     */
    @Volatile private var lastAttemptAt = 0L

    fun refreshLiveServiceInfo(context: Context): Boolean {
        if (!enabledInSystem(context)) return false
        val service = ControlService.instance ?: return false
        val now = SystemClock.elapsedRealtime()
        if (lastAttemptAt != 0L && now - lastAttemptAt < RETRY_GAP_MS) return false
        lastAttemptAt = now
        return runCatching {
            service.setServiceInfo(service.serviceInfo)
            Diag.i("control: live accessibility service info refreshed")
            true
        }.onFailure { Diag.w("control: accessibility refresh failed (${it.javaClass.simpleName})") }
            .getOrDefault(false)
    }

    /**
     * Keeps the visible foreground helper running while the user's Settings switch is on.
     * If the system has not bound the service yet, do not toggle its component or alter the
     * protected Accessibility settings; let Android retry and expose a Settings shortcut in UI.
     */
    fun nudge(context: Context): Boolean {
        ControlKeepAlive.sync(context)
        if (ControlService.instance == null) return false
        refreshLiveServiceInfo(context)
        return ControlService.instance != null
    }

    /** Opened when the system cannot be nudged: the user flips the switch themselves, once. */
    fun openSystemSettings(context: Context) {
        openServiceSettings(context)
    }

    /**
     * Opens JARVIS's own Accessibility details page (Android 11+) so the user lands on the right
     * toggle. Falls back to the generic Accessibility list when the details screen is unavailable.
     */
    fun openServiceSettings(context: Context) {
        val generic = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val specific = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            android.content.Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
                putExtra(android.content.Intent.EXTRA_COMPONENT_NAME, component(context).flattenToString())
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            null
        }
        val opened = specific?.resolveActivity(context.packageManager)?.let {
            runCatching { context.startActivity(specific) }.isSuccess
        } ?: false
        if (!opened) {
            runCatching { context.startActivity(generic) }
        }
    }

    /** A diagnostic line for the journal, so a support report can tell the states apart. */
    fun describe(context: Context): String = when {
        ControlService.instance != null -> "running"
        !enabledInSystem(context) -> "off in system settings"
        else -> "enabled in settings, not connected in this process"
    }

    /** Minimum gap between recovery attempts (protects against a start loop). */
    private const val RETRY_GAP_MS = 10_000L
}
