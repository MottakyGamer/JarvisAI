package app.shilex.android.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Small futuristic JARVIS-style SFX (no external assets).
 * Synthesized PCM tones played on a background thread.
 */
object JarvisSfx {
    private const val SAMPLE_RATE = 22050

    fun listening() = playSequence(
        listOf(
            Note(520f, 90, 0.18f),
            Note(880f, 120, 0.22f),
            Note(1320f, 140, 0.16f),
        ),
        gapMs = 18,
    )

    fun working() = playSequence(
        listOf(
            Note(740f, 60, 0.12f),
            Note(980f, 70, 0.10f),
        ),
        gapMs = 10,
    )

    fun stopped() = playSequence(
        listOf(
            Note(660f, 70, 0.14f),
            Note(440f, 110, 0.12f),
        ),
        gapMs = 16,
    )

    fun error() = playSequence(
        listOf(
            Note(220f, 120, 0.16f),
            Note(160f, 160, 0.14f),
        ),
        gapMs = 20,
    )

    private data class Note(val hz: Float, val ms: Int, val volume: Float)

    private fun playSequence(notes: List<Note>, gapMs: Int) {
        thread(name = "jarvis-sfx", isDaemon = true) {
            runCatching {
                val gap = ShortArray((SAMPLE_RATE * gapMs) / 1000)
                val chunks = notes.map { synth(it) } + listOf(gap)
                val total = chunks.sumOf { it.size }
                if (total <= 0) return@thread
                val data = ShortArray(total)
                var pos = 0
                for (chunk in chunks) {
                    chunk.copyInto(data, pos)
                    pos += chunk.size
                }
                val track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    data.size * 2,
                    AudioTrack.MODE_STATIC,
                    AudioManager.AUDIO_SESSION_ID_GENERATE,
                )
                track.write(data, 0, data.size)
                track.play()
                Thread.sleep((total * 1000L / SAMPLE_RATE) + 120L)
                runCatching { if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop() }
                runCatching { track.release() }
            }
        }
    }

    private fun synth(note: Note): ShortArray {
        val n = ((SAMPLE_RATE * note.ms) / 1000).coerceAtLeast(1)
        val out = ShortArray(n)
        val attack = min(n / 8, 120)
        val release = min(n / 3, 220)
        for (i in 0 until n) {
            val t = i.toFloat() / SAMPLE_RATE
            val env = when {
                i < attack -> i.toFloat() / attack
                i > n - release -> (n - i).toFloat() / release
                else -> 1f
            }
            // Futuristic soft chime: fundamental + light harmonics.
            val wave = (
                0.72f * sin(2f * PI.toFloat() * note.hz * t) +
                    0.18f * sin(2f * PI.toFloat() * note.hz * 2f * t) +
                    0.10f * sin(2f * PI.toFloat() * note.hz * 3f * t)
                ) * env * note.volume
            out[i] = (wave.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
