package app.shilex.android.wake

import android.content.Context
import android.os.SystemClock
import app.shilex.android.Diag
import app.shilex.android.local.OfflineSpeech
import org.json.JSONObject
import org.vosk.Recognizer

/**
 * Something that hears the wake phrase in 80 ms chunks of 16 kHz audio, on the phone only.
 * Two exist: openWakeWord ([OpenWakeEngine], debug builds with the non-commercial model) and a
 * Vosk grammar recogniser ([VoskWakeEngine], every build: Apache-2.0 model already in the APK).
 */
interface WakeEngine {
    val name: String

    fun reset()

    /** Feeds one chunk; true when the phrase ends in it. [music]: media is playing (log only). */
    fun heard(chunk: ShortArray, music: Boolean): Boolean

    /** A new or forgotten voice sample applies (openWakeWord only). */
    fun reload() = Unit

    /** False: feed every chunk (the engine finds speech itself); true: only when the room gets loud. */
    val gated: Boolean get() = true

    /** The sound stopped: decide on what was heard so far (true if it was the phrase). */
    fun flush(music: Boolean): Boolean = false

    companion object {
        /** True if some engine can run in this build. */
        fun available(context: Context): Boolean = WakeWordModel.available(context) || OfflineSpeech.get(context).available()

        /** The best engine this build has, or null. Loading can take a second; call off the main thread or accept it. */
        fun create(context: Context): WakeEngine? {
            val settings = app.shilex.android.data.Settings(context)
            val offline = OfflineSpeech.get(context)
            val voskAvailable = offline.available()
            val speakerModel = if (voskAvailable) offline.speakerModel() else null
            val ownerLockRequired = settings.ownerVoiceOnly && SpeakerGate.baked
            val openAvailable = WakeWordModel.available(context)

            // Voice-lock build: when "only my voice" is required, use ONLY an engine that can
            // verify speaker identity (Vosk + speaker model). Never fall back to openWakeWord,
            // because it cannot tell the owner from another person.
            if (ownerLockRequired) {
                if (voskAvailable && speakerModel != null) {
                    runCatching { return VoskWakeEngine(context, offline.model()) }
                        .onFailure { Diag.w("wake: offline voice-lock engine failed to load (${it.javaClass.simpleName})") }
                }
                Diag.w("wake: owner-voice lock is ON but a speaker-verifying engine is unavailable (vosk=$voskAvailable, speakerModel=${speakerModel != null}); refusing to start an unverified wake engine")
                return null
            }

            // No owner lock required: prefer openWakeWord when present, else Vosk.
            if (openAvailable) {
                runCatching { return OpenWakeEngine(context, WakeWordModel(context)) }
                    .onFailure { Diag.w("wake: openWakeWord failed to load (${it.javaClass.simpleName})") }
            }
            if (!voskAvailable) return null
            return runCatching { VoskWakeEngine(context, offline.model()) }
                .onFailure { Diag.w("wake: offline engine failed to load (${it.javaClass.simpleName})") }
                .getOrNull()
        }
    }
}

/** openWakeWord plus the user's own voice samples (see [VoiceProfile]). */
class OpenWakeEngine(private val context: Context, private val detector: WakeWordModel) : WakeEngine {
    override val name = "openWakeWord"
    @Volatile private var profile: VoiceProfile? = VoiceProfile.load(context)
    private var lastNearMiss = 0L

    override fun reset() = detector.reset()

    override fun reload() {
        profile = VoiceProfile.load(context)
    }

    override fun heard(chunk: ShortArray, music: Boolean): Boolean {
        val score = runCatching { detector.score(chunk) }.getOrDefault(0f)
        // The user's own samples rescue a weak model score when the phrase matches them.
        val voice = profile?.takeIf { score >= VOICE_GATE }?.let { it to it.similarity(detector.window()) }
        val matched = voice != null && voice.second >= voice.first.threshold
        val note = if (music) ", music" else ""
        if (score >= THRESHOLD || matched) {
            Diag.i("wake: heard (score %.2f, voice %s%s)".format(score, voice?.second?.let { "%.3f".format(it) } ?: "-", note))
            return true
        }
        val now = SystemClock.elapsedRealtime()
        if (score >= VOICE_GATE && now - lastNearMiss > 1_000) {
            lastNearMiss = now // numbers only, to tune thresholds for real voices
            Diag.i("wake: near miss (score %.2f%s)".format(score, note))
        }
        return false
    }

    private companion object {
        // openWakeWord's default is 0.5; real voices on the test phone scored 0.52-0.63 when heard.
        const val THRESHOLD = 0.4f
        const val VOICE_GATE = 0.1f
    }
}

/**
 * Vosk restricted to "hey jarvis" or "[unk]". A grammar recogniser is eager to fit sound to the
 * phrase, so a hit needs both words with high confidence ([WakePhrase.matches]); partial
 * results only trigger the check, never the wake itself.
 */
class VoskWakeEngine(private val context: Context, model: org.vosk.Model) : WakeEngine {
    override val name = "offline"
    // Vosk needs the quiet before and after the phrase to place it; gating it cut words in tests.
    override val gated = false
    // A small grammar: the phrase, the name alone (the "hey" is often swallowed), or anything
    // else. The full vocabulary recognised the name far less often in tests (2 of 8).
    // With a speaker model attached, every result also carries the speaker's x-vector ("spk"),
    // which is what "only my voice" checks.
    private val speaker = OfflineSpeech.get(context).speakerModel()
    private val recognizer = (
        if (speaker != null) Recognizer(model, 16_000f, speaker) else Recognizer(model, 16_000f, WakePhrase.grammar())
        ).apply {
            setWords(true)
            // The grammar keeps the wake check tight; the speaker model only adds its embedding.
            if (speaker != null) setGrammar(WakePhrase.grammar())
        }
    private var streak = 0
    private var lastNearMiss = 0L

    // No recognizer.reset(): it throws away the sound-level adaptation, and the first phrase
    // in the next ~6 s was missed in tests. Each utterance already ends with a final result.
    override fun reset() {
        streak = 0
    }

    override fun flush(music: Boolean): Boolean {
        streak = 0
        return judge(recognizer.finalResult, music)
    }

    override fun heard(chunk: ShortArray, music: Boolean): Boolean {
        val ended = recognizer.acceptWaveForm(chunk, chunk.size)
        if (ended) {
            streak = 0
            return judge(recognizer.result, music)
        }
        // In a quiet room the utterance ends by itself (or flush() ends it), so the whole word is
        // scored. Under a video there is no silence to end it: once the phrase has stayed in the
        // partial result for half a second (the word is complete), score it then.
        if (!music) return false
        val partial = runCatching { JSONObject(recognizer.partialResult).optString("partial") }.getOrDefault("")
        if (WakePhrase.inPartial(partial)) {
            streak++
        } else {
            if (streak > 0) shortStreak(streak)
            streak = 0
        }
        if (streak < MUSIC_STREAK) return false
        streak = 0
        return judge(recognizer.finalResult, music)
    }

    /** Numbers only: how long the phrase stayed in the guess under media before it dropped out. */
    private fun shortStreak(length: Int) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNearMiss < 1_000) return
        lastNearMiss = now
        Diag.i("wake: near miss (offline, partial held $length of $MUSIC_STREAK, music)")
    }

    private fun judge(json: String, music: Boolean): Boolean {
        // Under a video, "Jarvis" without "hey" must be near-certain; with "hey", the usual cut-off.
        val withOpener = WakePhrase.confidence(json, needOpener = true)
        val conf = when {
            withOpener != null -> withOpener
            music -> {
                val name = WakePhrase.confidence(json) ?: return false
                if (name < MUSIC_NAME_ONLY) return false.also { Diag.i("wake: name alone under media, conf %.2f, not enough".format(name)) }
                name
            }
            else -> WakePhrase.confidence(json) ?: return false
        }
        val note = if (music) ", music" else ""
        if (conf >= MIN_CONF) {
            // "Only my voice": the phrase counts only when the speaker matches the owner.
            if (!ownedVoice(json)) return false.also { Diag.i("wake: phrase heard but another voice, ignored") }
            Diag.i("wake: heard (offline, conf %.2f%s)".format(conf, note))
            return true
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastNearMiss > 1_000) {
            lastNearMiss = now // numbers only, to tune the cut-off on real voices
            Diag.i("wake: near miss (offline, conf %.2f%s)".format(conf, note))
        }
        return false
    }

    /**
     * True when the setting is off, when this build has no owner voice, or when the speaker
     * embedding in [json] matches it. One place for the policy, so every path (final result,
     * music streak, flush) is covered.
     *
     * Voice-lock build: when an owner voice is baked and "only my voice" is on, fail closed.
     * If the speaker model isn't available or the result has no speaker embedding, refuse the
     * wake — never let an unverified voice through.
     */
    private fun ownedVoice(json: String): Boolean {
        val settings = app.shilex.android.data.Settings(context)
        if (!SpeakerGate.baked) return true // no owner voice baked in this build
        if (!settings.ownerVoiceOnly) return true // user explicitly turned the lock off
        if (speaker == null) {
            Diag.w("voice: owner-voice lock ON but speaker model missing; refusing unverified wake")
            return false
        }
        return SpeakerGate.isOwner(json, settings.ownerThreshold)
    }

    private companion object {
        // The "hey" is often lost under a video; 0.9 rejected real calls on the test phone.
        const val MUSIC_NAME_ONLY = 0.7
        // 240 ms of the phrase in the partial result. 6 (480 ms) rejected real "Hey Jarvis" over videos
        // on the test phone (held 3 of 6); the confidence check in judge() is the real gate.
        const val MUSIC_STREAK = 3
        const val MIN_CONF = 0.50 // test phone: clear speech scored 0.51-1.00; video speech never matched in tests
    }
}
