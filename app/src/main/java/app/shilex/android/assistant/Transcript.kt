package app.shilex.android.assistant

data class Line(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    /** Anonymous per-session speaker label, e.g. "You" or "Speaker 2"; never a voiceprint. */
    val speaker: String? = null,
    /** Language tag when the Live transcription service supplies one. */
    val language: String? = null,
)

/** Builds conversation lines from streamed transcription pieces without merging speakers/languages. */
class Transcript(private val limit: Int = 60, private val onPersist: (Line) -> Unit = {}) {
    private val lines = ArrayList<Line>()
    private var nextId = 0L
    private var open = false

    @Synchronized
    fun add(fromUser: Boolean, piece: String, speaker: String? = null, language: String? = null): List<Line> {
        val last = lines.lastOrNull()
        if (open && last != null && last.fromUser == fromUser && last.speaker == speaker && last.language == language) {
            lines[lines.lastIndex] = last.copy(text = (last.text + piece).replace(SPACES, " ").trim())
        } else {
            lines += Line(nextId++, fromUser, piece.trim(), speaker, language)
            if (lines.size > limit) lines.removeAt(0)
            open = true
        }
        return lines.toList()
    }

    /** Adds a late local diarization result to the exact user line without rewriting its words. */
    @Synchronized
    fun attribute(id: Long, speaker: String?, language: String?): List<Line> {
        val index = lines.indexOfLast { it.id == id && it.fromUser }
        if (index < 0) return lines.toList()
        val old = lines[index]
        val updated = old.copy(speaker = old.speaker ?: speaker, language = old.language ?: language)
        lines[index] = updated
        // The active tail is persisted when its turn ends; an older line has already closed.
        if ((!open || index != lines.lastIndex) && updated != old) runCatching { onPersist(updated) }
        return lines.toList()
    }

    /** The next piece starts a new line, even from the same side. */
    @Synchronized
    fun endTurn() {
        open = false
        lines.lastOrNull()?.let { line -> runCatching { onPersist(line) } }
    }

    @Synchronized
    fun snapshot(): List<Line> = lines.toList()

    private companion object {
        val SPACES = Regex("""\s+""")
    }
}
