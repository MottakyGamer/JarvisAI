package app.shilex.android.memory

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import app.shilex.android.localonly.LocalMemoryStore

/** Notes and routines stay in private on-device storage. Long-term notes use the encrypted local DB. */
class MemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("memory", Context.MODE_PRIVATE)
    private val localDb = LocalMemoryStore(context.applicationContext)

    fun notes(): List<Note> {
        val legacy = legacyNotes()
        val durable = localDb.list("memory_note", Int.MAX_VALUE).mapNotNull { record -> runCatching {
            val item = JSONObject(record.value)
            Note(item.optString("text"), item.optLong("at"))
        }.getOrNull() }
        return (legacy + durable).distinctBy { it.text to it.atMillis }.sortedByDescending { it.atMillis }
    }

    /** Stores notes in the encrypted local database; it is no longer limited to 200 entries. */
    fun addNote(text: String) {
        val clean = text.trim()
        require(clean.isNotEmpty() && clean.length <= 3000)
        val now = System.currentTimeMillis()
        localDb.put("memory_note", JSONObject().put("text", clean).put("at", now).toString())
    }

    /** Removes matching notes (or all notes for "all") from both legacy and durable local stores. */
    fun forget(query: String): Int {
        val all = notes()
        val removeAll = query.trim().equals("all", ignoreCase = true)
        val gone = if (removeAll) all else MemoryRules.find(query, all, limit = 1)
        if (gone.isEmpty()) return 0
        val legacyLeft = legacyNotes().filterNot { old -> gone.any { it.text == old.text && it.atMillis == old.atMillis } }
        saveNotes(legacyLeft)
        localDb.list("memory_note", Int.MAX_VALUE).forEach { record ->
            val note = runCatching {
                val item = JSONObject(record.value); Note(item.optString("text"), item.optLong("at"))
            }.getOrNull()
            if (removeAll || (note != null && gone.any { it.text == note.text && it.atMillis == note.atMillis })) localDb.delete(record.id)
        }
        return gone.size
    }

    fun routines(): List<Routine> {
        val a = array(ROUTINES)
        val saved = (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { o ->
                val steps = o.optJSONArray("steps") ?: JSONArray()
                Routine(o.optString("name"), (0 until steps.length()).map { steps.optString(it) })
            }
        }
        val builtIn = MemoryRules.GOOD_MORNING.takeUnless { gm -> saved.any { MemoryRules.key(it.name) == MemoryRules.key(gm.name) } }
        return listOfNotNull(builtIn) + saved
    }

    fun saveRoutine(routine: Routine) {
        val others = savedRoutines().filter { MemoryRules.key(it.name) != MemoryRules.key(routine.name) }
        writeRoutines((others + routine).takeLast(MemoryRules.MAX_ROUTINES))
    }

    fun deleteRoutine(name: String) = writeRoutines(savedRoutines().filter { MemoryRules.key(it.name) != MemoryRules.key(name) })

    fun clearNotes() {
        saveNotes(emptyList())
        localDb.list("memory_note", Int.MAX_VALUE).forEach { localDb.delete(it.id) }
    }

    private fun legacyNotes(): List<Note> = array(NOTES).let { a ->
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Note(it.optString("t"), it.optLong("at")) } }
    }

    private fun savedRoutines() = routines().filter { it !== MemoryRules.GOOD_MORNING }
    private fun saveNotes(notes: List<Note>) = prefs.edit().putString(
        NOTES, JSONArray(notes.map { JSONObject().put("t", it.text).put("at", it.atMillis) }).toString(),
    ).apply()
    private fun writeRoutines(routines: List<Routine>) = prefs.edit().putString(
        ROUTINES, JSONArray(routines.map { JSONObject().put("name", it.name).put("steps", JSONArray(it.steps)) }).toString(),
    ).apply()
    private fun array(key: String) = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())

    private companion object {
        const val NOTES = "notes"
        const val ROUTINES = "routines"
    }
}
