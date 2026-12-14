package app.shilex.android.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shilex.android.Branding
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.data.Settings as AppSettings
import app.shilex.android.memory.MemoryStore
import app.shilex.android.notify.NotificationWatch
import app.shilex.android.orb.FloatingOrb
import app.shilex.android.wake.WakePhrase
import app.shilex.android.wake.WakeWordModel
import app.shilex.android.localonly.LocalAgentJournal
import app.shilex.android.localonly.LocalAgentRecovery
import app.shilex.android.localonly.LocalMemoryStore
import app.shilex.android.data.KeyVault
import app.shilex.android.data.AiProvider
import app.shilex.android.data.AiProviderClient
import app.shilex.android.data.KeyCheckResult
import app.shilex.android.data.checkGroqKey
import okhttp3.OkHttpClient

@Composable
fun SettingsScreen(assistant: AssistantViewModel) {
    val context = LocalContext.current
    val wakeOn by assistant.wakeWord.collectAsStateWithLifecycle()
    var localOn by remember { mutableStateOf(assistant.localCommands) }
    var networkOn by remember { mutableStateOf(assistant.networkSpeech) }
    var engine by remember { mutableStateOf(assistant.speechEngine) }
    var batteryExempt by remember { mutableStateOf(assistant.batteryExempt) }
    LifecycleResumeEffect(Unit) {
        batteryExempt = assistant.batteryExempt
        engine = assistant.speechEngine
        onPauseOrDispose { }
    }
    val open = { action: String -> context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))

        Section("Gemini") {
            val state by assistant.state.collectAsStateWithLifecycle()
            if (state.hasKey) {
                InfoRow("API key", "Your own key, encrypted with Android Keystore on this phone. Used only for requests the phone can't handle. Gemini usage counts against your key's limits.") {
                    TextButton(onClick = {
                        assistant.forgetKey()
                        assistant.addingKey = true
                    }) { Text("Replace") }
                }
            } else {
                InfoRow("API key", "Not added. Hands-free, voice navigation and phone commands work without it; questions and messages need your own Gemini key.") {
                    TextButton(onClick = { assistant.addingKey = true }) { Text("Add") }
                }
            }
            InfoRow("Live internet research", "Say ‘বাংলাদেশের খবর শোনাও’ for Google News RSS headlines, ask a background question for a Wikipedia reference, or say ‘ইন্টারনেটে খুঁজে দেখো…’ to search the public web. JARVIS can read ordinary public web pages and speak a summary with source links. Pages needing login, JavaScript, subscriptions or anti-bot checks may not be readable.")
            InfoRow("Default assistant", "Long-press Home or swipe from a corner to talk.") {
                TextButton(onClick = { open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }) { Text("Open") }
            }
        }

        Section("Groq API (optional setup)") {
            val vault = remember { KeyVault(context) }
            var groqPresent by remember { mutableStateOf(vault.read(KeyVault.GROQ_KEY) != null) }
            var addingGroq by remember { mutableStateOf(false) }
            LifecycleResumeEffect(Unit) {
                groqPresent = vault.read(KeyVault.GROQ_KEY) != null
                onPauseOrDispose { }
            }
            if (groqPresent) {
                InfoRow("Groq API key", "Saved encrypted on this phone. Groq currently provides optional text summarization for news research; Gemini Live remains the real-time voice interface and phone-action model. Other AI providers are not automatically included.") {
                    TextButton(onClick = { vault.remove(KeyVault.GROQ_KEY); groqPresent = false; addingGroq = true }) { Text("Replace") }
                }
            } else {
                InfoRow("Groq API key", "Not added. News and web research still work without Groq; adding this key enables Groq-powered news summaries. Gemini Live remains the voice interface.") {
                    TextButton(onClick = { addingGroq = true }) { Text("Add") }
                }
            }
            if (addingGroq) {
                GroqKeyForm { key ->
                    when (val result = checkGroqKey(OkHttpClient(), key.trim())) {
                        KeyCheckResult.Ok -> {
                            vault.write(KeyVault.GROQ_KEY, key.trim())
                            groqPresent = true
                            addingGroq = false
                            null
                        }
                        is KeyCheckResult.Problem -> result.message
                    }
                }
                TextButton(onClick = { addingGroq = false }) { Text("Cancel") }
            }
        }

        Section("AI Provider Hub") {
            Text("NVIDIA NIM offers a no-cost developer evaluation for prototyping; availability and per-model rate limits are account-controlled, and production use may require a separate license. Gemini and Groq also have limited free tiers. Never assume a provider is unlimited or permanently free.", style = MaterialTheme.typography.bodySmall, color = Muted)
            Text("Optional model providers. Add your own API keys; JARVIS does not include paid accounts or bypass provider limits. Gemini Live remains the live voice connection. Groq and Gemini may offer limited free tiers; NVIDIA NIM provides limited developer evaluation access. Other providers can require payment or credits. Free quotas and model access change by account and region—check each provider's current pricing before use. When you explicitly ask JARVIS to read the current app screen, a fresh screenshot may be sent to Gemini Live for visual understanding.", style = MaterialTheme.typography.bodyMedium, color = Muted)
            AiProvider.entries.forEach { provider ->
                val vault = remember { KeyVault(context) }
                var configured by remember(provider) { mutableStateOf(!vault.read(provider.keySlot).isNullOrBlank()) }
                var editing by remember(provider) { mutableStateOf(false) }
                LifecycleResumeEffect(provider) {
                    configured = !vault.read(provider.keySlot).isNullOrBlank()
                    onPauseOrDispose { }
                }
                InfoRow(provider.title, if (configured) "API key encrypted on this phone. Default model: ${provider.defaultModel}." else "Not configured. Add a key only if you have an account with this provider.") {
                    TextButton(onClick = { editing = true }) { Text(if (configured) "Replace" else "Add") }
                    if (configured) TextButton(onClick = { vault.remove(provider.keySlot); configured = false; editing = false }) { Text("Remove") }
                }
                if (editing) {
                    AiProviderKeyForm(provider) { key ->
                        when (val result = AiProviderClient(OkHttpClient()).complete(provider, key, "Reply with exactly: JARVIS_OK")) {
                            is AiProviderClient.Result.Answer -> { vault.write(provider.keySlot, key); configured = true; editing = false; null }
                            is AiProviderClient.Result.Failure -> result.message
                        }
                    }
                    TextButton(onClick = { editing = false }) { Text("Cancel") }
                }
            }
        }

        Section("Conversation") {
            LanguageRow(assistant.replyLanguage) { assistant.replyLanguage = it }
            val conversationSettings = remember { AppSettings(context) }
            var voiceOnly by remember { mutableStateOf(conversationSettings.voiceOnly) }
            SwitchRow(
                "Voice-only interface",
                "On: hides the text composer; speak to JARVIS. Conversation transcript remains available for review. Turn off to show the optional text input.",
                voiceOnly,
            ) { enabled -> conversationSettings.voiceOnly = enabled; voiceOnly = enabled }
            var talkOn by remember { mutableStateOf(assistant.talkOver) }
            SwitchRow(
                "Talk over ${Branding.ASSISTANT_NAME}",
                "Speak while it answers to cut it off, also on the loudspeaker. An echo canceller on this phone removes its own voice first. Turn off if it cuts itself off.",
                talkOn,
            ) {
                talkOn = it
                assistant.talkOver = it
            }
            var waveOn by remember { mutableStateOf(assistant.waveToStop) }
            SwitchRow(
                "Wave to interrupt",
                "Wave a hand over the top of the phone while ${Branding.ASSISTANT_NAME} speaks to cut it off. With headphones you can also just talk over it.",
                waveOn,
            ) {
                waveOn = it
                assistant.waveToStop = it
            }
        }

        LockScreenSection()

        Section("Floating orb") {
            val prefs = remember { AppSettings(context) }
            var orbOn by remember { mutableStateOf(prefs.floatingOrb && FloatingOrb.allowed(context)) }
            LifecycleResumeEffect(Unit) {
                orbOn = prefs.floatingOrb && FloatingOrb.allowed(context)
                onPauseOrDispose { }
            }
            SwitchRow(
                "Use ${Branding.ASSISTANT_NAME} over any app",
                "A small orb floats over your apps. Tap to talk, double-tap to type, drag to move. " +
                    "Needs \"Display over other apps\"; it hides while ${Branding.ASSISTANT_NAME} is open.",
                orbOn,
            ) { on ->
                prefs.floatingOrb = on
                orbOn = on && FloatingOrb.allowed(context)
                if (on && !FloatingOrb.allowed(context)) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                FloatingOrb.sync(context)
            }
        }

        Section("Notifications") {
            var notifyOn by remember { mutableStateOf(NotificationWatch.allowed(context)) }
            LifecycleResumeEffect(Unit) {
                notifyOn = NotificationWatch.allowed(context)
                onPauseOrDispose { }
            }
            InfoRow(
                "What did I miss?",
                (if (notifyOn) "On. " else "Off. ") +
                    "Ask \"what did I miss?\" and hear messages from people first. Notifications stay in memory on this " +
                    "phone; Gemini gets a short summary only when you ask, with codes hidden.",
            ) {
                TextButton(onClick = { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text(if (notifyOn) "Change" else "Turn on") }
            }
        }

        HandsFreeSection(assistant, wakeOn)

        Section("Local commands") {
            SwitchRow(
                "Handle simple commands on the phone",
                "Volume, music, flashlight, apps, time, timers and alarms run here, without Gemini.",
                localOn,
            ) {
                localOn = it
                assistant.localCommands = it
            }
            SwitchRow(
                "Use the phone's speech service",
                "Better Hinglish, but sends what you say after the wake word to that service (usually Google) and needs internet. Off: speech stays on this phone.",
                networkOn,
                enabled = localOn,
            ) {
                networkOn = it
                assistant.networkSpeech = it
                engine = assistant.speechEngine
            }
            InfoRow("Speech heard by", engineText(engine))
        }

        BriefingSection()

        Section("Developer tools") {
            val prefs = remember { AppSettings(context) }
            var termuxCodingOn by remember { mutableStateOf(prefs.termuxCodingEnabled) }
            LifecycleResumeEffect(Unit) {
                termuxCodingOn = prefs.termuxCodingEnabled
                onPauseOrDispose { }
            }
            SwitchRow(
                "Termux Coding Mode",
                if (termuxCodingOn)
                    "On. JARVIS may use the approved Termux bridge and its local coding workspace. Each command still needs your exact approval."
                else
                    "Off. JARVIS cannot send commands to Termux or create/edit files through its coding workspace. Other phone controls continue to work.",
                termuxCodingOn,
            ) { enabled ->
                prefs.termuxCodingEnabled = enabled
                termuxCodingOn = enabled
            }
            InfoRow(
                "Termux permission",
                "This switch is separate from Android/Termux permissions. Termux must also allow external RUN_COMMAND requests. Turning this off blocks new JARVIS coding actions; it does not forcibly terminate a command already running in Termux."
            )
        }

        Section("Task recovery") {
            val journal = remember { LocalAgentJournal(LocalMemoryStore(context)) }
            val recovery = remember(journal) { LocalAgentRecovery(journal) }
            var tasks by remember { mutableStateOf(journal.recoverable()) }
            var notice by remember { mutableStateOf("") }
            LifecycleResumeEffect(Unit) {
                tasks = journal.recoverable()
                onPauseOrDispose { }
            }
            if (tasks.isEmpty()) {
                InfoRow("Interrupted tasks", "No paused or approval-pending tasks are waiting for review.")
            } else {
                Text("Interrupted tasks are never replayed automatically. Re-queue only marks a task ready; ask JARVIS to perform it again after reviewing the details.", style = MaterialTheme.typography.bodySmall)
                tasks.forEach { task ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleSmall)
                            Text("${task.state.name} · ${task.progress}%", style = MaterialTheme.typography.labelMedium)
                            Text(task.details, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (task.state == LocalAgentJournal.State.PAUSED) {
                                    TextButton(onClick = {
                                        recovery.decide(task.id, true)
                                        tasks = journal.recoverable()
                                        notice = "Task re-queued locally. It has not been executed; ask JARVIS to start it again."
                                    }) { Text("Re-queue") }
                                    TextButton(onClick = {
                                        recovery.decide(task.id, false)
                                        tasks = journal.recoverable()
                                        notice = "Task cancelled."
                                    }) { Text("Cancel") }
                                } else if (task.state == LocalAgentJournal.State.NEEDS_APPROVAL) {
                                    Text("Approval is still required. This screen cannot approve an unknown action.", style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = {
                                        recovery.decide(task.id, false)
                                        tasks = journal.recoverable()
                                        notice = "Approval-pending task cancelled."
                                    }) { Text("Cancel") }
                                }
                            }
                        }
                    }
                }
            }
            if (notice.isNotBlank()) Text(notice, style = MaterialTheme.typography.bodySmall)
        }

        Section("Personalization") {
            RoutinesRows()
            var learnOn by remember { mutableStateOf(assistant.learning) }
            var learned by remember { mutableStateOf(assistant.learnedSummary()) }
            SwitchRow(
                "Learn from how I use ${Branding.ASSISTANT_NAME}",
                "Kept only on this phone: which commands you use and when, and your own phrases once Gemini has understood them. Never contacts.",
                learnOn,
            ) {
                learnOn = it
                assistant.learning = it
            }
            InfoRow("What it knows", learned) {
                TextButton(onClick = {
                    assistant.forgetLearned()
                    learned = assistant.learnedSummary()
                }) { Text("Forget") }
            }
        }

        Section("Permissions") {
            ControlCard(Modifier.padding(vertical = 8.dp), showWhenOn = true)
            InfoRow(
                "Screen observation",
                "With Phone control enabled, JARVIS can read accessible screen text and request an on-demand screenshot for a visual tap. Continuous screen sharing is not available in this version; Android would show a separate screen-capture consent prompt for that feature."
            )
            InfoRow("Background running", if (batteryExempt) "Allowed. The phone won't stop the wake word." else "The phone may stop the wake word to save battery. Allow ${Branding.ASSISTANT_NAME} under Battery → Unrestricted.") {
                TextButton(onClick = { open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }) { Text("Open") }
            }
        }

        Section("Privacy") {
            InfoRow(
                "What leaves the phone",
                "The wake word, local commands and voice navigation stay on this phone. Gemini gets only requests the phone can't handle: " +
                    "then your voice (or typed words), and the screen only when you ask about it, go to Google's Gemini API with your own key. " +
                    "If you add a Groq key, public news headlines fetched for a news request may also be sent to Groq for summarization; personal phone data is not included in that digest request. " +
                    "Nothing is recorded. The diagnostic log keeps timings and states, never your words.",
            )
            InfoRow("Standby", "Between requests only the wake word runs; Gemini is disconnected.")
            val memory = remember { MemoryStore(context) }
            var notes by remember { mutableStateOf(memory.notes().size) }
            LifecycleResumeEffect(Unit) {
                notes = memory.notes().size
                onPauseOrDispose { }
            }
            InfoRow(
                "What ${Branding.ASSISTANT_NAME} remembers",
                "$notes note(s) you asked it to remember, kept on this phone only. Gemini sees one only when you ask about it.",
            ) {
                if (notes > 0) TextButton(onClick = { memory.clearNotes().also { notes = 0 } }) { Text("Forget all") }
            }
        }

        PassSection(assistant)

        Section("About") {
            InfoRow(Branding.ASSISTANT_NAME, "Version ${versionName(context)}")
        }
        SupportSection()
        Spacer(Modifier.height(8.dp))
    }
}

private fun engineText(engine: String?) = when (engine) {
    "on-device" -> "The phone's on-device recogniser. No internet needed."
    "offline" -> "Offline model on this phone (Vosk). No internet needed; best with English words."
    "network" -> "The phone's speech service (usually Google). Needs internet."
    else -> "Nothing local is available, so Gemini hears every request."
}

private fun versionName(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
