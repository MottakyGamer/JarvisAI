package app.shilex.android.control

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import app.shilex.android.Diag

/**
 * Keeps phone control working across process death — the fix for "after I close the app and
 * open it again, control doesn't work until I switch Accessibility off and on".
 *
 * Why it happens (Android framework behaviour): the accessibility binding lives in the system
 * server, but it is bound to JARVIS's process. When Android kills that process (low memory, a
 * Recents swipe, a battery optimiser) the system marks our service "crashed" and deliberately
 * does NOT bind it again — the switch in Settings still shows ON, yet nothing works until the
 * user toggles it by hand. Recovery therefore has two halves:
 *
 *  1. [ControlKeepAlive] keeps the process alive while phone control is on, so the binding is
 *     never dropped in the first place (the common case, no user action needed).
 *  2. When Android does unbind it, [lost] detects the missing instance and [requestRebind]
 *     makes a rate-limited, best-effort PackageManager state nudge so Android re-evaluates the
 *     already-enabled component. There is no public API for an app to force-bind this service;
 *     if the system still does not reconnect it, the user can reopen the service in Settings.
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
     * Best-effort recovery after an unbind or process restart. Android exposes no public API
     * for a third-party app to force-bind an AccessibilityService, so, while the user's system
     * accessibility grant is still enabled, toggle only this component's PackageManager state
     * (never the protected accessibility setting) to make Android re-evaluate the binding.
     * Attempts are rate-limited; if Android/OEM policy still blocks it, the UI offers Settings.
     */
    @Volatile private var lastAttemptAt = 0L

    fun requestRebind(context: Context): Boolean {
        if (!enabledInSystem(context)) return false
        val now = SystemClock.elapsedRealtime()
        if (lastAttemptAt != 0L && now - lastAttemptAt < RETRY_GAP_MS) return false
        lastAttemptAt = now
        return runCatching {
            val service = ControlService.instance
            val recovered = if (service != null) {
                service.setServiceInfo(service.serviceInfo)
                true
            } else {
                kickComponent(context)
            }
            if (recovered) Diag.i("control: accessibility recovery requested")
            recovered
        }.onFailure { Diag.w("control: rebind nudge failed (${it.javaClass.simpleName})") }
            .getOrDefault(false)
    }

    /**
     * Best-effort "kick": toggles the component's package-manager state off/on so the system
     * re-evaluates the accessibility binding. Does NOT touch the user's Accessibility setting
     * (Settings.Secure). Always restores the original enabled state.
     */
    @Volatile private var lastKickAt = 0L
    fun kickComponent(context: Context): Boolean {
        if (ControlService.instance != null) return true
        if (!enabledInSystem(context)) return false
        val now = SystemClock.elapsedRealtime()
        if (lastKickAt != 0L && now - lastKickAt < KICK_GAP_MS) return false
        lastKickAt = now
        val pm = context.packageManager
        val cn = component(context)
        val original = pm.getComponentEnabledSetting(cn)
        return runCatching {
            pm.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(cn, original, android.content.pm.PackageManager.DONT_KILL_APP)
            Diag.i("control: component kick done (was=$original)")
            true
        }.onFailure {
            runCatching { pm.setComponentEnabledSetting(cn, original, android.content.pm.PackageManager.DONT_KILL_APP) }
            Diag.w("control: component kick failed (${it.javaClass.simpleName})")
        }.getOrDefault(false)
    }

    /**
     * Best-effort recovery when the system lost the binding but the setting is still on.
     * Refreshes a live instance or nudges the component; if it remains disconnected, the UI
     * should offer the user the Accessibility settings page.
     */
    fun nudge(context: Context): Boolean {
        ControlKeepAlive.sync(context)
        val rebound = requestRebind(context)
        if (rebound) return true
        if (lost(context)) {
            // No live instance: try a safe package-manager component kick so the system
            // re-evaluates the binding (MIUI sometimes drops the binding but keeps the toggle on).
            kickComponent(context)
        }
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
    private const val KICK_GAP_MS = 30_000L
}
