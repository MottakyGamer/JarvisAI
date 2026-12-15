package app.shilex.android.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shilex.android.Branding
import app.shilex.android.control.ControlKeepAlive
import app.shilex.android.control.ControlRecovery
import app.shilex.android.control.ControlService
import kotlinx.coroutines.delay

/**
 * Asks the user to switch on phone control (Accessibility), with the prominent disclosure
 * Google requires and the "restricted settings" step sideloaded apps need on Android 13+.
 */
@Composable
fun ControlCard(modifier: Modifier = Modifier, showWhenOn: Boolean = false) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(controlEnabled(context)) }
    // Enabled in Settings, but Android hasn't bound it to this process (after a swipe-close or
    // process kill the system may drop the binding until the user toggles it once).
    var lost by remember { mutableStateOf(controlLost(context)) }
    fun refresh() {
        enabled = controlEnabled(context)
        lost = controlLost(context)
    }
    LifecycleResumeEffect(Unit) {
        refresh()
        if (lost) {
            ControlKeepAlive.allowRestart()
            ControlRecovery.nudge(context)
        }
        onPauseOrDispose { }
    }
    // While disconnected, keep checking: the system may rebind on its own a moment later.
    LaunchedEffect(lost, enabled) {
        if (enabled && lost) {
            repeat(20) {
                delay(1_500)
                refresh()
                if (!lost) return@LaunchedEffect
                ControlRecovery.nudge(context)
            }
        }
    }
    if (enabled) {
        if (showWhenOn) {
            when {
                lost -> InfoRow(
                    "Phone control",
                    "Accessibility ON আছে, কিন্তু Android service-টি disconnect করেছে। JARVIS background service চালু রাখার চেষ্টা করছে; Android নিজে bind না করলে এখানে JARVIS switch off/on করুন। Redmi/MIUI-তে Autostart এবং Battery: Unrestricted দিন।",
                ) {
                    TextButton(onClick = { ControlRecovery.openServiceSettings(context) }) { Text("Open settings") }
                }
                !controlLive() -> InfoRow("Phone control", "On, but Android has not connected the Accessibility service.") {
                    TextButton(onClick = { ControlRecovery.openServiceSettings(context) }) { Text("Open") }
                }
                else -> InfoRow("Phone control", "On. Explicit Messenger sends are verified and sent once; other Send, Call, Delete, Book and payment actions still wait for Allow.") {
                    TextButton(onClick = {
                        ControlRecovery.openServiceSettings(context)
                    }) { Text("Open") }
                }
            }
        }
        return
    }

    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        Text("Phone control is off", color = Accent, fontSize = 15.sp)
        Text(
            if (app.shilex.android.BuildConfig.AI_SCREEN_CONTROL) {
                "Turn it on so ${Branding.ASSISTANT_NAME} can read your screen and tap, type and scroll " +
                    "when you ask, e.g. play a song or reply in WhatsApp. Other Send, call, delete, book and payment actions wait for Allow. An explicit Messenger send is performed only after the exact unique profile, matching chat and exact message are verified, with no extra Allow tap. Banking, UPI, password and Settings apps are never read."
            } else {
                // Play build: the prominent disclosure for the Accessibility service, exactly what it does.
                "${Branding.ASSISTANT_NAME} uses Android's Accessibility service so you can use your phone by voice: " +
                    "go back, go home, scroll, and tap a control by saying its number. To place the numbers it reads " +
                    "which buttons are on screen, on this phone only; that is never stored or sent anywhere, and Gemini " +
                    "never sees or operates your screen. It also presses Play after you ask for a song or video. Send, " +
                    "call, delete and book always wait for a person to tap Allow; payments, passwords and banking apps " +
                    "are never touched. Tap Turn on to agree and open Accessibility settings."
            },
            color = Muted,
            fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        Row {
            Button(onClick = {
                ControlRecovery.openServiceSettings(context)
            }) { Text("Turn on") }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Sideloaded apps: Android greys the switch out until "Allow restricted settings".
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Switch greyed out?", color = Muted) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Text(
                "If the switch is grey: App info → ⋮ (top right) → Allow restricted settings, then try again.",
                color = Muted,
                fontSize = 12.sp,
            )
        }
    }
}

/** True only while the accessibility service is actually connected in this process. */
private fun controlLive(): Boolean = ControlService.instance != null

/**
 * Enabled in system Settings but not bound in this process: Android normally rebinds a moment
 * after the app opens; a long delay means the framework lost it and needs a nudge.
 */
private fun controlLost(context: Context): Boolean =
    ControlService.instance == null && ControlRecovery.enabledInSystem(context)

private fun controlEnabled(context: Context): Boolean {
    if (ControlService.instance != null) return true
    return ControlRecovery.enabledInSystem(context)
}
