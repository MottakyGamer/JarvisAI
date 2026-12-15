package app.shilex.android.ui

import android.Manifest
import android.content.Intent
import android.content.Context
import android.provider.Settings as AndroidSettings
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.shilex.android.Branding
import app.shilex.android.assistant.Line
import app.shilex.android.assistant.Phase
import app.shilex.android.assistant.UiState
import app.shilex.android.learn.HabitKeys
import app.shilex.android.local.ActivityLog
import app.shilex.android.local.LocalCommand
import app.shilex.android.local.LocalPhase
import app.shilex.android.local.MediaKey
import app.shilex.android.task.Task
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shilex.android.assistant.VoiceService
import app.shilex.android.wake.WakePhrase
import app.shilex.android.wake.WakeState
import app.shilex.android.wake.WakeWordModel

/** What the assistant is doing, in words and a colour, from the session and the local turn. */
private data class Status(val title: String, val hint: String, val badge: String, val orb: Phase, val live: Boolean)

@Composable
private fun HologramHudCard() {
    val context = LocalContext.current
    val time = remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            time.value = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"))
            kotlinx.coroutines.delay(1000)
        }
    }
    val battery = remember {
        val i = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        val l = i?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val s = i?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (l >= 0 && s > 0) "${l * 100 / s}%" else "--"
    }
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
    val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val net = when {
        caps == null -> "OFFLINE"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE"
        else -> "ONLINE"
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HudChip("SYS", "ONLINE")
        HudChip("NET", net)
        HudChip("PWR", battery)
        HudChip("TIME", time.value.ifBlank { "--:--:--" })
    }
}

@Composable
private fun HudChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Muted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = Accent)
    }
}

@Composable
private fun ProactiveAlertsRow() {
    val context = LocalContext.current
    val settings = remember { app.shilex.android.data.Settings(context) }
    var on by remember { mutableStateOf(settings.proactiveAlerts) }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Proactive Alerts", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (on) "Low battery / full charge / internet back এ JARVIS জানাবে"
                else "ব্যাটারি/ইন্টারনেট স্ট্যাটাস স্বয়ংক্রিয়ভাবে জানাবে",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        TextButton(onClick = {
            on = !on
            settings.proactiveAlerts = on
        }) { Text(if (on) "ON" else "OFF", color = if (on) Accent else Muted) }
    }
}


@Composable
private fun ScreenUnderstandingRow() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(app.shilex.android.control.ControlRecovery.enabledInSystem(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        enabled = app.shilex.android.control.ControlRecovery.enabledInSystem(context)
        onPauseOrDispose { }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Screen Understanding (Other Apps)", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (enabled) "Accessibility ON — সামনে খোলা অ্যাপের লেখা পড়বে; তুমি স্ক্রিন পড়তে/কাজ করতে বললে একটি fresh screenshot Gemini-তে পাঠিয়ে image-only অংশও বুঝতে চেষ্টা করবে।"
                else "Accessibility OFF — অন্য অ্যাপের স্ক্রিন পড়া/নিয়ন্ত্রণ চালু করতে Phone Control permission দিন।",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        TextButton(onClick = {
            context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text(if (enabled) "Manage" else "Enable") }
    }
}

@Composable
private fun VisionModeRow() {
    val context = LocalContext.current
    val settings = remember { app.shilex.android.data.Settings(context) }
    var on by remember { mutableStateOf(settings.cameraVision) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        on = granted
        settings.cameraVision = granted
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Vision Mode (Camera)", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (on) "ক্যামেরা প্রস্তুত। বলুন: \"আমার সামনে কী আছে দেখো\""
                else "ক্যামেরা দিয়ে একবারের ছবি নেবে; continuous video নয়।",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }
        TextButton(onClick = {
            if (on) {
                on = false
                settings.cameraVision = false
            } else {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    on = true
                    settings.cameraVision = true
                } else {
                    askCamera.launch(Manifest.permission.CAMERA)
                }
            }
        }) { Text(if (on) "ON" else "OFF", color = if (on) Accent else Muted) }
    }
}

private fun status(state: UiState, local: LocalPhase, wake: WakeState, session: Boolean): Status = when {
    local == LocalPhase.Listening -> Status("Listening", "Say a command. Simple ones run on this phone.", "On phone", Phase.Listening, true)
    local == LocalPhase.Doing -> Status("Working", "Doing it on this phone.", "On phone", Phase.Connecting, true)
    local == LocalPhase.Speaking -> Status("Speaking", "Answered on this phone.", "On phone", Phase.Speaking, true)
    state.phase == Phase.Connecting -> Status("Thinking", "Connecting to Gemini…", "Gemini", Phase.Connecting, true)
    state.phase == Phase.Listening -> Status("Listening", "Talk any time, in your language.", "Gemini", Phase.Listening, true)
    state.phase == Phase.Speaking -> Status("Speaking", "Tap the orb to cut in.", "Gemini", Phase.Speaking, true)
    session && state.problem == null -> Status(
        "Active",
        "The screen stays on. Say \"${WakePhrase.PHRASE}\" for the next command, or \"Jarvis off\" to finish.",
        "${Branding.ASSISTANT_NAME} active",
        Phase.Off,
        false,
    )
    else -> Status(
        "Standby",
        // The real listener state, not the setting: the user must be able to trust "on".
        state.problem ?: when (wake) {
            WakeState.Listening -> "Say \"${WakePhrase.PHRASE}\", or tap the mic."
            WakeState.MicBusy -> "Another app is using the microphone, so \"${WakePhrase.PHRASE}\" can't be heard right now."
            WakeState.Starting -> "Starting to listen for \"${WakePhrase.PHRASE}\"…"
            WakeState.Off -> "Tap the mic to talk."
        },
        when (wake) {
            WakeState.Listening -> "Listening for \"${WakePhrase.PHRASE}\""
            WakeState.MicBusy -> "Mic busy"
            WakeState.Starting -> "Starting"
            WakeState.Off -> "Mic off"
        },
        Phase.Off,
        false,
    )
}

@Composable
fun HomeScreen(
    state: UiState,
    localPhase: LocalPhase,
    level: Float,
    task: Task?,
    activity: List<ActivityLog.Entry>,
    wakeOn: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onInterrupt: () -> Unit,
    onMicDenied: () -> Unit,
    onPermissionAnswered: (Boolean) -> Unit,
    onQuick: (LocalCommand) -> String,
    onSeeActivity: () -> Unit,
    favourites: List<LocalCommand> = emptyList(),
) {
    val context = LocalContext.current
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStart() else onMicDenied()
    }
    // A tool needs Contacts or notifications: show Android's own Allow dialog.
    val askForTool = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onPermissionAnswered)
    LaunchedEffect(state.permissionNeeded) {
        state.permissionNeeded?.let(askForTool::launch)
    }
    val startListening = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) onStart() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }
    val wake by VoiceService.wakeState.collectAsStateWithLifecycle()
    val session by app.shilex.android.control.ControlSession.active.collectAsStateWithLifecycle()
    val now = status(state, localPhase, wake, session)
    val problem = state.problem != null && !now.live

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Branding.ASSISTANT_NAME, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Pill(now.badge, if (now.live) Accent else Muted)
        }

        if (wake == WakeState.Off && !session) MicOffCard()

        HologramHudCard()

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Orb(
                phase = now.orb,
                level = level,
                modifier = Modifier
                    .size(220.dp)
                    .semantics { contentDescription = "${Branding.ASSISTANT_NAME}: ${now.title}" }
                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                        when (state.phase) {
                            Phase.Off -> if (localPhase == LocalPhase.Idle) startListening()
                            Phase.Speaking -> onInterrupt()
                            else -> Unit
                        }
                    },
            )
        }

        AnimatedContent(now.title, label = "status") { title ->
            Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.fillMaxWidth())
        }
        Text(
            now.hint,
            style = MaterialTheme.typography.bodyMedium,
            color = if (problem) Warning else Muted,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
        )

        VisionModeRow()
        ScreenUnderstandingRow()
        ProactiveAlertsRow()

        // The task in progress, or one that just finished (2 minutes).
        val recentTask = task?.takeIf { now.live || System.currentTimeMillis() - it.at < TASK_SHOWN_MS }
        recentTask?.let { TaskCard(it, Modifier.padding(bottom = 12.dp)) }

        if (state.phase != Phase.Off && state.lines.isNotEmpty()) {
            Conversation(state.lines, Modifier.fillMaxWidth().weight(1f))
        } else {
            QuickActions(onQuick, favourites)
            Spacer(Modifier.height(16.dp))
            Recent(activity.take(2), onSeeActivity)
        }

        val homeSettings = remember { app.shilex.android.data.Settings(context) }
        var voiceOnly by remember { mutableStateOf(homeSettings.voiceOnly) }
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            voiceOnly = homeSettings.voiceOnly
            onPauseOrDispose { }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val live = now.live
            if (!voiceOnly) TypeField(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            FilledIconButton(
                onClick = { if (live) onStop() else startListening() },
                modifier = Modifier.size(64.dp),
                colors = if (live) {
                    IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface)
                } else {
                    IconButtonDefaults.filledIconButtonColors()
                },
            ) {
                Icon(if (live) Icons.Filled.Close else MicIcon, contentDescription = if (live) "Stop" else "Talk", modifier = Modifier.size(30.dp))
            }
            if (voiceOnly) Spacer(Modifier.weight(1f))
        }
    }
}

/** One-tap phone actions; they run here, with no network. */
@Composable
private fun QuickActions(onQuick: (LocalCommand) -> String, favourites: List<LocalCommand>) {
    var torchOn by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<String?>(null) }
    // Learned favourites first, topped up with the defaults.
    val learned = favourites.mapNotNull { command -> HabitKeys.key(command)?.let { HabitKeys.describe(it).replaceFirstChar(Char::uppercase) to { command } } }
    val defaults = listOf(
        (if (torchOn) "Torch off" else "Torch") to {
            torchOn = !torchOn
            LocalCommand.Torch(torchOn)
        },
        "Battery" to { LocalCommand.Battery },
        "Time" to { LocalCommand.Time },
        "Pause" to { LocalCommand.Media(MediaKey.Pause) },
    )
    val actions = (learned + defaults.filter { d -> learned.none { it.first.startsWith(d.first, ignoreCase = true) } }).take(4)
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            actions.forEach { (label, command) ->
                Box(
                    Modifier
                        .weight(1f)
                        .background(Surface, MaterialTheme.shapes.small)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                        .clickable { answer = onQuick(command()) }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        answer?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 8.dp, start = 4.dp)) }
    }
}

@Composable
private fun Recent(entries: List<ActivityLog.Entry>, onSeeAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("RECENT", style = MaterialTheme.typography.titleSmall, color = Muted, modifier = Modifier.weight(1f).padding(start = 4.dp))
        TextButton(onClick = onSeeAll) { Text("See all") }
    }
    if (entries.isEmpty()) {
        Text("Nothing yet. What you ask shows up here.", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(start = 4.dp))
    }
    entries.forEach { ActivityRow(it) }
}

@Composable
private fun Conversation(lines: List<Line>, modifier: Modifier) {
    val list = rememberLazyListState()
    LaunchedEffect(lines.size, lines.lastOrNull()?.text) {
        if (lines.isNotEmpty()) list.animateScrollToItem(lines.lastIndex)
    }
    LazyColumn(modifier, state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(lines, key = { it.id }) { line ->
            Box(Modifier.fillMaxWidth(), contentAlignment = if (line.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
                Text(
                    (listOfNotNull(line.speaker?.takeIf { it.isNotBlank() }, line.language?.takeIf { it.isNotBlank() })
                        .joinToString(" · ").takeIf { it.isNotEmpty() }?.let { "[$it] " } ?: "") + line.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (line.fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(if (line.fromUser) Accent else Surface, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
    }
}

private const val TASK_SHOWN_MS = 2 * 60_000L
