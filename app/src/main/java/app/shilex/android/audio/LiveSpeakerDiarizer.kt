package app.shilex.android.audio

import android.content.Context
import android.os.SystemClock
import app.shilex.android.Diag
import app.shilex.android.data.Settings
import app.shilex.android.local.OfflineSpeech
import app.shilex.android.wake.SpeakerClusters
import app.shilex.android.wake.SpeakerGate
import kotlinx.coroutines.delay
import org.vosk.Recognizer
import java.io.Closeable
import java.util.ArrayDeque
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Best-effort local diarization for an active Gemini voice session. Audio is only held in a small
 * in-memory queue; Vosk x-vectors become session-only labels and are never uploaded or persisted.
 * The original PCM continues to Gemini through the existing live-session path.
 */
class LiveSpeakerDiarizer(context: Context) : Closeable {
    private val app = context.applicationContext
    private val chunks = ArrayBlockingQueue<ByteArray>(MAX_QUEUED_CHUNKS)
    private val clusters = SpeakerClusters()
    private val labels = ArrayDeque<Attribution>()
    private val labelLock = Any()
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "jarvis-speaker-diarizer").apply { isDaemon = true }
    }
    @Volatile private var active = true
    @Volatile private var started = false

    private data class Attribution(val label: String, val at: Long)

    /** Called for each mic chunk; never blocks audio capture on model loading or inference. */
    fun offer(pcm16: ByteArray) {
        if (!active || pcm16.isEmpty()) return
        if (!started) synchronized(this) {
            if (!started && active) {
                started = true
                executor.execute(::runWorker)
            }
        }
        val copy = pcm16.copyOf()
        if (!chunks.offer(copy)) {
            chunks.poll()
            chunks.offer(copy)
        }
    }

    /** Returns an attribution already computed for a recently completed speech segment. */
    fun takeRecentSpeaker(): String? = takeRecent()

    /** Drop labels from a completed/abandoned turn so they cannot leak into the next speaker. */
    fun clearPending() = synchronized(labelLock) { labels.clear() }

    /** Wait briefly for Vosk's endpoint embedding to arrive for the just-finished spoken turn. */
    suspend fun speakerForRecentTurn(waitMs: Long = RESULT_WAIT_MS): String? {
        val until = SystemClock.elapsedRealtime() + waitMs
        while (active && SystemClock.elapsedRealtime() <= until) {
            takeRecent()?.let { return it }
            delay(POLL_MS)
        }
        return takeRecent()
    }

    private fun runWorker() {
        var recognizer: Recognizer? = null
        try {
            val speech = OfflineSpeech.get(app)
            val speakerModel = speech.speakerModel()
            if (!active) return
            if (speakerModel == null) {
                Diag.w("voice: live speaker labels unavailable (Vosk speaker model missing)")
                return
            }
            recognizer = Recognizer(speech.model(), SAMPLE_RATE.toFloat(), speakerModel)
            val settings = Settings(app)
            Diag.i("voice: local multi-speaker tracking started")
            while (active) {
                val pcm = chunks.poll(POLL_CHUNK_MS, TimeUnit.MILLISECONDS) ?: continue
                if (!recognizer.acceptWaveForm(pcm, pcm.size)) continue
                val vector = SpeakerGate.fromJson(recognizer.result) ?: continue
                val id = clusters.identify(vector) ?: continue
                val owner = settings.ownerVoiceOnly && SpeakerGate.baked &&
                    (SpeakerGate.similarity(vector) ?: -1f) >= settings.ownerThreshold
                publish(if (owner) "You" else "Speaker $id")
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (e: Exception) {
            Diag.w("voice: live speaker tracking stopped (${e.javaClass.simpleName})")
        } finally {
            runCatching { recognizer?.close() }
        }
    }

    private fun publish(label: String) {
        if (!active) return
        synchronized(labelLock) {
            while (labels.size >= MAX_PENDING_LABELS) labels.removeFirst()
            labels.addLast(Attribution(label, SystemClock.elapsedRealtime()))
        }
    }

    private fun takeRecent(): String? = synchronized(labelLock) {
        val now = SystemClock.elapsedRealtime()
        while (labels.peekFirst()?.let { now - it.at > MAX_LABEL_AGE_MS } == true) labels.removeFirst()
        if (labels.isEmpty()) return@synchronized null
        val recent = labels.toList()
        labels.clear()
        // If several distinct voices completed before the transcript event, the timing is
        // ambiguous; return unknown instead of assigning the majority voice by guess.
        recent.map { it.label }.distinct().singleOrNull()
    }

    override fun close() {
        if (!active) return
        active = false
        chunks.clear()
        synchronized(labelLock) { labels.clear() }
        clusters.clear()
        executor.shutdownNow()
    }

    private companion object {
        private const val SAMPLE_RATE = 16_000
        private const val MAX_QUEUED_CHUNKS = 32 // 3.2 seconds of mic audio, bounded in RAM
        private const val MAX_PENDING_LABELS = 12
        private const val MAX_LABEL_AGE_MS = 4_000L
        private const val RESULT_WAIT_MS = 1_200L
        private const val POLL_MS = 35L
        private const val POLL_CHUNK_MS = 500L
    }
}
