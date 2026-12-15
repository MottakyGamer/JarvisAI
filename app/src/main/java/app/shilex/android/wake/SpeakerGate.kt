package app.shilex.android.wake

import android.util.Base64
import app.shilex.android.Diag
import org.json.JSONObject
import kotlin.math.sqrt

/**
 * "Only my voice": the owner's speaker embedding, built once from a recording the owner made
 * (a Vosk x-vector, 128 numbers) and baked into the APK. Every wake phrase is checked against
 * it; another person's voice scores lower and is ignored.
 *
 * What this is and isn't, honestly:
 *  - It runs entirely on the phone. No audio and no numbers leave it.
 *  - Vosk's speaker model is trained on real speech; the same speaker typically scores 0.75+
 *    against their own anchor, a different speaker usually below 0.55. The threshold sits in
 *    between (see [DEFAULT_THRESHOLD]) and can be relaxed in Settings.
 *  - It cannot stop a recording of the owner's own voice, or a very good AI imitation. No
 *    on-device check can; it raises the bar, it doesn't make phone control bank-grade.
 */
object SpeakerGate {
    /** Vosk x-vector(s) of the owner, unit length, baked at build time (see tools note in docs). */
    private const val OWNER_B64 =
        "36CrvOUkGb3RQ+49yaxHPcarRb3UxZC8A0b+PETomr0R9/88NQ6QPa+68T3tjn09Zd8avvnUj71c6Bw9P8nZPBLMxjwHRaQ9bOhePh2Aqr09ZwA+r496PNwMsT079hw+l8kyvIPhVDxYLRE+1KwMvjRVcj2UEEQ9f1qvO2OIe70Yqdg9qIaqPYaOiT1SsG69X3v9PdcsCD4PrkG91jJRPAE7lD0jG6E9/AQSPrVdhD00Bgc9XZAWPOE+FL4Xgae7sE5ZPXMTvj32Ste9Uup4PicBGb52MF69kWkxvSTRHr1U8yw9ZsIQPpykwD1A6C28SZaSvKCYR73lUtG93vgXvWrUC76d5bi9pDs0PDAxGz5+Uxg9NDKJPRoQjT2w5rO97vOJPXl/Tz76ZBE9hKoyPhiF7T3IuEe+4kQLPkEqVT1//Fg9jIkTvvzglL3PwzS+yC94vQ6BXj3Tldu7kTLIPed8pL3x1ea9sUe8PcivDryreR49oQlzOx9e2jgXECE9r7XqPQl38LxzZDK9vrC4PTWbDz3GAHi9zMOBvETd17x0IXs9jragvYOKWr05vjM90qaxvO8S873ZCOi8ftWvvZUWCT7Tsxy9LI32PfWW6zwYIqA8rKuVvTlWqDzKx8O8L5iMvOnJPL2Nzys+y2AkPelaeD30JN08GdGPvEj0Aj4="

    /** Cosine similarity below this is "not the owner". Tuned with real x-vectors: see the report. */
    const val DEFAULT_THRESHOLD = 0.62f

    /** Same speaker segments in the enrolment recording scored 0.83; a different speaker ~0.4-0.5. */
    private val owner: FloatArray? by lazy { decode(OWNER_B64) }

    /** False when this build has no baked owner voice (e.g. a build without a recording). */
    val baked: Boolean get() = owner != null

    /** How close [embedding] is to the owner: -1..1. Null when there is no owner vector. */
    fun similarity(embedding: FloatArray): Float? {
        val anchor = owner ?: return null
        if (embedding.size != anchor.size) return null
        var dot = 0.0
        var a = 0.0
        var b = 0.0
        for (i in anchor.indices) {
            dot += anchor[i] * embedding[i]
            a += anchor[i] * anchor[i]
            b += embedding[i] * embedding[i]
        }
        val denom = sqrt(a) * sqrt(b)
        return if (denom < 1e-9) 0f else (dot / denom).toFloat()
    }

    /**
     * Reads Vosk's speaker field from a result JSON: {"spk": [128 numbers], "text": "..."}.
     * Absent when the recognizer wasn't built with a speaker model.
     */
    fun fromJson(json: String): FloatArray? = runCatching {
        val array = JSONObject(json).optJSONArray("spk") ?: return null
        FloatArray(array.length()) { array.getDouble(it).toFloat() }
    }.getOrNull()

    /**
     * True if [json]'s speaker is the owner. [threshold] comes from Settings so the user can
     * relax it; null threshold uses [DEFAULT_THRESHOLD]. A result without a speaker embedding
     * is refused only when the check is on, keeping the promise "another voice is ignored".
     */
    fun isOwner(json: String, threshold: Float?): Boolean {
        if (owner == null) return true // nothing baked: nothing to check against
        val embedding = fromJson(json)
        val limit = threshold ?: DEFAULT_THRESHOLD
        if (embedding == null) {
            Diag.i("voice: no speaker vector in this result, refused")
            return false
        }
        val score = similarity(embedding) ?: return false
        val ok = score >= limit
        Diag.i("voice: match %.3f (need %.2f) -> %s".format(score, limit, if (ok) "owner" else "ignored"))
        return ok
    }

    private fun decode(b64: String): FloatArray? {
        if (b64.startsWith("OWNER_")) return null // placeholder: build without an owner voice
        return runCatching {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            val out = FloatArray(bytes.size / 4)
            for (i in out.indices) {
                val bits = ((bytes[i * 4].toInt() and 0xFF)) or
                    ((bytes[i * 4 + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[i * 4 + 2].toInt() and 0xFF) shl 16) or
                    ((bytes[i * 4 + 3].toInt() and 0xFF) shl 24)
                out[i] = Float.fromBits(bits)
            }
            out
        }.getOrNull()
    }
}
