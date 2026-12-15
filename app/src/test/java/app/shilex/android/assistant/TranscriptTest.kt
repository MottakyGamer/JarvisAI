package app.shilex.android.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptTest {
    @Test
    fun joinsPiecesFromTheSameSide() {
        val t = Transcript()
        t.add(fromUser = true, "Mausam ")
        val lines = t.add(fromUser = true, " kaisa hai?")
        assertEquals(1, lines.size)
        assertEquals("Mausam kaisa hai?", lines[0].text)
    }

    @Test
    fun switchesSidesAndEndsTurns() {
        val t = Transcript()
        t.add(fromUser = true, "Hi")
        t.add(fromUser = false, "Hello")
        t.endTurn()
        val lines = t.add(fromUser = false, "Anything else?")
        assertEquals(listOf("Hi", "Hello", "Anything else?"), lines.map { it.text })
        assertEquals(listOf(true, false, false), lines.map { it.fromUser })
    }

    @Test
    fun neverMergesDifferentSpeakersOrLanguagesIntoOneLine() {
        val transcript = Transcript()
        transcript.add(fromUser = true, piece = "Good morning", speaker = "Speaker 1", language = "en")
        transcript.add(fromUser = true, piece = "সুপ্রভাত", speaker = "Speaker 2", language = "bn")
        transcript.add(fromUser = true, piece = "How are you?", speaker = "Speaker 1", language = "en")
        assertEquals(3, transcript.snapshot().size)
        assertEquals(listOf("Speaker 1", "Speaker 2", "Speaker 1"), transcript.snapshot().map { it.speaker })
        assertEquals(listOf("en", "bn", "en"), transcript.snapshot().map { it.language })
    }

    @Test
    fun lateSpeakerAttributionUpdatesTheExactLineAndPersistedCopy() {
        val saved = mutableListOf<Line>()
        val transcript = Transcript(onPersist = { saved += it })
        val line = transcript.add(fromUser = true, piece = "hello").last()
        transcript.endTurn()
        val updated = transcript.attribute(line.id, "Speaker 2", "en")
        assertEquals("Speaker 2", updated.single().speaker)
        assertEquals("en", updated.single().language)
        assertEquals("Speaker 2", saved.last().speaker)
    }

    @Test
    fun keepsOnlyTheNewestLines() {
        val t = Transcript(limit = 2)
        t.add(fromUser = true, "a")
        t.add(fromUser = false, "b")
        val lines = t.add(fromUser = true, "c")
        assertEquals(listOf("b", "c"), lines.map { it.text })
    }
}

class TranscriptPersistenceTest {
    @Test
    fun persistsOnlyWhenTurnEnds() {
        val saved = mutableListOf<Line>()
        val transcript = Transcript(onPersist = saved::add)
        transcript.add(true, "hello")
        assertEquals(0, saved.size)
        transcript.endTurn()
        assertEquals("hello", saved.single().text)
    }
}
