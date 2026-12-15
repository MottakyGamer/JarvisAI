package app.shilex.android.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.shilex.android.Branding
import app.shilex.android.assistant.AssistantViewModel
import app.shilex.android.wake.WakePhrase

/** Settings → Voice control: hands-free mode, practice, how to pause or turn the mic off, the wake word, the lock screen. */
@Composable
fun HandsFreeSection(assistant: AssistantViewModel, wakeOn: Boolean) {
    val context = LocalContext.current
    Section("Voice control") {
        if (!assistant.wakeWordAvailable) {
            InfoRow("Not in this build", "The wake word needs the offline speech model, which this build doesn't have.")
            return@Section
        }
        var handsFree by remember { mutableStateOf(assistant.handsFree) }
        SwitchRow(
            "Hands-free mode",
            "For people who can't touch the phone. \"${WakePhrase.PHRASE}\" works in every app, then say: open YouTube, " +
                "show numbers, tap five, tap Subscribe, scroll down, go back, go home, hide numbers, help, cancel. Bangla/English/Banglish works " +
                "too: নম্বর দেখাও, পাঁচে ট্যাপ করো, নিচে স্ক্রল করো, পিছনে যাও। These run on the phone, without Gemini. Needs phone " +
                "control (Permissions, below; a caregiver turns it on once in Android's Accessibility settings) and the " +
                "microphone. The wake phrase only starts listening; it doesn't prove who is speaking.",
            handsFree,
        ) {
            handsFree = it
            assistant.handsFree = it
        }
        ListenTimeRow()
        InfoRow("Practice", "Try show numbers, tap, back and cancel on real buttons before using another app.") {
            TextButton(onClick = { context.startActivity(Intent(context, PracticeActivity::class.java)) }) { Text("Practise") }
        }
        InfoRow(
            "Pausing and turning off",
            "\"Stop listening\" closes listening; \"${WakePhrase.PHRASE}\" opens it again. \"Turn off Jarvis\" or \"Jarvis band " +
                "karo\" also ends screen control, so the screen times out normally again. \"Microphone off\" (\"mic poora band " +
                "karo\") stops all listening, even for \"${WakePhrase.PHRASE}\": then someone must tap \"Turn listening on\" on " +
                "the Home screen. To remove phone control: Android " +
                "Settings → Accessibility → ${Branding.ASSISTANT_NAME} → off. The Home screen shows whether the wake word is " +
                "really listening right now.",
        )
        SwitchRow(
            "Wake word only",
            "Say \"${WakePhrase.PHRASE}\" to talk, without voice navigation. Heard on this phone only; nothing is sent until you say it.",
            wakeOn,
        ) { assistant.setWakeWord(it) }
        if (assistant.voiceSamplesAvailable) {
            VoiceSetupRow(
                saved = assistant.voiceSaved,
                record = assistant::recordVoiceSample,
                onSave = assistant::saveVoice,
                onForget = assistant::forgetVoice,
            )
        }
        if (app.shilex.android.wake.SpeakerGate.baked) {
            OwnerVoiceRows()
        }
        InfoRow(
            "Locked phone",
            "With lock-screen use on (Settings → Lock screen), safe requests and voice-confirmed calls work while the phone " +
                "is locked; otherwise \"${WakePhrase.PHRASE}\" opens the phone's own unlock. ${Branding.ASSISTANT_NAME} never " +
                "unlocks the phone, and never reads, says or types a PIN, password or code. To unlock by voice, a caregiver " +
                "can set up Google's Voice Access once.",
        ) {
            TextButton(onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$VOICE_ACCESS")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }) { Text("Voice Access") }
        }
    }
}

private const val VOICE_ACCESS = "com.google.android.apps.accessibility.voiceaccess"

/**
 * "Only my voice": the owner's voice was recorded into this build (wake/SpeakerGate), so the
 * wake phrase can require it. For a voice-lock build (baked owner voice present) this is forced ON.
 */
@Composable
private fun OwnerVoiceRows() {
    val context = LocalContext.current
    val settings = remember { app.shilex.android.data.Settings(context) }
    val forcedOn = app.shilex.android.wake.SpeakerGate.baked
    var on by remember { mutableStateOf(settings.ownerVoiceOnly) }
    var threshold by remember { mutableStateOf(settings.ownerThreshold) }
    val effectiveOn = if (forcedOn) true else on
    SwitchRow(
        "Only my voice",
        if (forcedOn) {
            "VOICE LOCK: ON (forced for this build). Only the owner's voice can trigger JARVIS. " +
                "Another person, TV/radio/recording, or any outside voice is ignored and the phone keeps listening. " +
                "Checked on this phone; no sound leaves it. It can't stop a recording of your own voice, or a very good imitation."
        } else {
            "The wake phrase is acted on only when the voice matches the one recorded for this phone. " +
                "Another person, or a voice from the TV, is ignored, and the phone keeps listening. " +
                "Checked on this phone; the recording is not in the app and no sound leaves it. " +
                "It can't stop a recording of your own voice, or a very good imitation."
        },
        effectiveOn,
    ) {
        if (forcedOn) return@SwitchRow
        on = it
        settings.ownerVoiceOnly = it
    }
    if (effectiveOn) {
        InfoRow(
            "Strictness",
            when {
                threshold >= 0.70f -> "Very strict (%.2f). Best against other voices; a cold or a different tone may lock you out.".format(threshold)
                threshold >= 0.60f -> "Balanced (%.2f). Matches your normal voice; a raised or unusual voice may need a second try.".format(threshold)
                else -> "Relaxed (%.2f). Easier when your voice is tired; a similar voice may get through.".format(threshold)
            },
        ) {
            TextButton(onClick = {
                threshold = when {
                    threshold >= 0.70f -> 0.55f
                    threshold >= 0.60f -> 0.70f
                    else -> 0.62f
                }
                settings.ownerThreshold = threshold
            }) { Text("Change") }
        }
    }
}
