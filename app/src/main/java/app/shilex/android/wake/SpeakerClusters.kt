package app.shilex.android.wake

import kotlin.math.sqrt

/**
 * Session-local clustering of Vosk x-vectors. It assigns stable, anonymous speaker numbers only;
 * no voiceprint is saved. A conservative cosine threshold prefers "unknown" over merging voices.
 */
class SpeakerClusters(
    private val threshold: Float = DEFAULT_THRESHOLD,
    private val maxSpeakers: Int = MAX_SPEAKERS,
) {
    private data class Cluster(val id: Int, var center: FloatArray, var samples: Int)
    private val clusters = mutableListOf<Cluster>()

    /** Returns a 1-based speaker number, or null for malformed vectors / an exhausted cluster set. */
    @Synchronized
    fun identify(vector: FloatArray): Int? {
        val candidate = unit(vector) ?: return null
        val best = clusters.map { it to cosine(it.center, candidate) }
            .maxByOrNull { it.second }
        if (best != null && best.second >= threshold) {
            val cluster = best.first
            // Update only a confident match, preventing a borderline new voice from shifting a
            // profile toward the wrong speaker over repeated turns.
            if (best.second >= UPDATE_THRESHOLD) {
                val count = cluster.samples.coerceAtMost(MAX_CENTROID_WEIGHT)
                val combined = FloatArray(candidate.size) { i -> cluster.center[i] * count + candidate[i] }
                cluster.center = unit(combined) ?: cluster.center
                cluster.samples++
            }
            return cluster.id
        }
        if (clusters.size >= maxSpeakers.coerceAtLeast(1)) return null
        val id = (clusters.maxOfOrNull { it.id } ?: 0) + 1
        clusters += Cluster(id, candidate, 1)
        return id
    }

    @Synchronized
    fun clear() = clusters.clear()

    @Synchronized
    fun size(): Int = clusters.size

    private fun unit(vector: FloatArray): FloatArray? {
        if (vector.size < MIN_DIMENSIONS || vector.any { !it.isFinite() }) return null
        var norm2 = 0.0
        vector.forEach { norm2 += it.toDouble() * it }
        val norm = sqrt(norm2)
        if (norm < MIN_NORM) return null
        return FloatArray(vector.size) { (vector[it] / norm).toFloat() }
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return -1f
        var dot = 0.0
        for (i in a.indices) dot += a[i].toDouble() * b[i]
        return dot.toFloat().coerceIn(-1f, 1f)
    }

    companion object {
        /** Existing owner-vector tuning separates same-voice (~0.75+) from other voices (~0.4-0.5). */
        const val DEFAULT_THRESHOLD = 0.62f
        private const val UPDATE_THRESHOLD = 0.72f
        private const val MAX_SPEAKERS = 8
        private const val MAX_CENTROID_WEIGHT = 8
        private const val MIN_DIMENSIONS = 2
        private const val MIN_NORM = 1e-7
    }
}
