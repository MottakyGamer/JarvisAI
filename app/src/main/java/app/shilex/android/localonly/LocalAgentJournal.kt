package app.shilex.android.localonly

import java.util.UUID

/** Durable local journal. It stores task metadata/results, never API keys or raw credentials. */
class LocalAgentJournal(private val memory: LocalMemoryStore) {
    data class Task(val id: String, val title: String, val details: String, val state: State, val progress: Int, val updatedAt: Long)
    enum class State { QUEUED, PLANNING, NEEDS_APPROVAL, RUNNING, PAUSED, SUCCEEDED, FAILED, CANCELLED }

    @Synchronized fun create(title: String, details: String): Task {
        require(title.isNotBlank() && title.length <= 160)
        require(details.isNotBlank() && details.length <= 4000)
        val task = Task(UUID.randomUUID().toString(), title.trim(), details.trim(), State.QUEUED, 0, System.currentTimeMillis())
        save(task); return task
    }

    @Synchronized fun update(id: String, state: State, progress: Int? = null, details: String? = null): Task? {
        val old = get(id) ?: return null
        val next = old.copy(state = state, progress = (progress ?: old.progress).coerceIn(0, 100), details = details ?: old.details, updatedAt = System.currentTimeMillis())
        save(next); return next
    }

    @Synchronized fun get(id: String): Task? = memory.get("task:$id")?.let(::parse)
    @Synchronized fun recoverable(): List<Task> = memory.list("task", Int.MAX_VALUE).mapNotNull { parse(it) }
        .filter { it.state in setOf(State.QUEUED, State.PLANNING, State.RUNNING, State.PAUSED, State.NEEDS_APPROVAL) }

    private fun save(task: Task) {
        val json = org.json.JSONObject().put("id", task.id).put("title", task.title).put("details", task.details)
            .put("state", task.state.name).put("progress", task.progress).put("updatedAt", task.updatedAt).toString()
        memory.put("task", json, "task:${task.id}")
    }
    private fun parse(record: LocalMemoryStore.Record): Task? = runCatching {
        val j = org.json.JSONObject(record.value)
        Task(j.getString("id"), j.getString("title"), j.getString("details"), State.valueOf(j.getString("state")), j.optInt("progress"), j.optLong("updatedAt"))
    }.getOrNull()
}
