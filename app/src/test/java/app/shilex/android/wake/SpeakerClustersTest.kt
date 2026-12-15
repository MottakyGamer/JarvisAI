package app.shilex.android.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerClustersTest {
    @Test
    fun groupsCloseVectorsAndSeparatesDifferentVoices() {
        val clusters = SpeakerClusters(threshold = 0.62f)
        val first = clusters.identify(floatArrayOf(1f, 0f, 0f, 0f))
        val same = clusters.identify(floatArrayOf(0.98f, 0.02f, 0f, 0f))
        val other = clusters.identify(floatArrayOf(0f, 0f, 1f, 0f))
        assertEquals(1, first)
        assertEquals(first, same)
        assertEquals(2, other)
        assertEquals(2, clusters.size())
    }

    @Test
    fun invalidVectorsDoNotCreateSpeakers() {
        val clusters = SpeakerClusters()
        assertNull(clusters.identify(floatArrayOf(0f, 0f, 0f)))
        assertNull(clusters.identify(floatArrayOf(Float.NaN, 1f, 2f)))
        assertEquals(0, clusters.size())
    }

    @Test
    fun speakerCountIsBoundedAndAmbiguousNewVoiceRemainsUnknown() {
        val clusters = SpeakerClusters(threshold = 0.99f, maxSpeakers = 2)
        assertEquals(1, clusters.identify(floatArrayOf(1f, 0f, 0f)))
        assertEquals(2, clusters.identify(floatArrayOf(0f, 1f, 0f)))
        assertNull(clusters.identify(floatArrayOf(0f, 0f, 1f)))
    }
}
