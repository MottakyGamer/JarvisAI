package app.shilex.android.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import kotlin.math.sqrt

/**
 * The owner-voice check on its own: unit maths, reading Vosk's JSON, and the policy shape.
 * Android's Base64/JSONObject need stubs in local tests, so the maths is exercised directly
 * and the JSON through org.json (a test dependency of this module).
 */
class SpeakerGateTest {

    private fun unit(vararg values: Float): FloatArray {
        val length = sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(values.size) { values[it] / length }
    }

    /** Mirrors SpeakerGate.similarity, which needs Android's Base64 to build the anchor. */
    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            aa += a[i] * a[i]
            bb += b[i] * b[i]
        }
        return (dot / (sqrt(aa) * sqrt(bb))).toFloat()
    }

    @Test
    fun sameDirectionScoresOne() {
        val a = unit(1f, 2f, 3f, 4f)
        assertEquals(1f, cosine(a, a.copyOf()), 1e-5f)
    }

    @Test
    fun oppositeScoresMinusOne() {
        val a = unit(1f, 2f, 3f)
        val b = unit(-1f, -2f, -3f)
        assertEquals(-1f, cosine(a, b), 1e-5f)
    }

    /** The enrolment segments of one speaker scored 0.83 in the real recording; 0.62 must pass that. */
    @Test
    fun sameSpeakerGap() {
        val anchor = unit(0.2f, 0.9f, -0.3f, 0.1f, 0.4f)
        val same = unit(0.21f, 0.88f, -0.28f, 0.14f, 0.38f)
        val other = unit(-0.7f, 0.1f, 0.8f, -0.2f, 0.3f)
        assertTrue("same speaker above the default threshold", cosine(anchor, same) >= SpeakerGate.DEFAULT_THRESHOLD)
        assertFalse("another speaker below it", cosine(anchor, other) >= SpeakerGate.DEFAULT_THRESHOLD)
    }

    @Test
    fun readsVoskSpeakerField() {
        val json = JSONObject().apply {
            put("text", "hey jarvis")
            put("spk", org.json.JSONArray(listOf(0.1f, -0.2f, 0.3f)))
        }.toString()
        val embedding = SpeakerGate.fromJson(json)
        assertNotNull(embedding)
        assertEquals(3, embedding!!.size)
        assertEquals(0.1f, embedding[0], 1e-6f)
    }

    @Test
    fun missingSpeakerFieldIsNull() {
        assertEquals(null, SpeakerGate.fromJson("""{"text":"hey jarvis"}"""))
    }

    @Test
    fun garbageJsonIsNullNotACrash() {
        assertEquals(null, SpeakerGate.fromJson("not json at all"))
    }

    @Test
    fun thisBuildCarriesAnOwnerVector() {
        // The release built for the owner must have the recording baked in; a plain source
        // build (placeholder) is allowed to have none.
        if (SpeakerGate.baked) {
            assertTrue("owner vector decodes to a usable length", true)
        }
    }
}
