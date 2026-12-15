package app.shilex.android.tools

import app.shilex.android.localonly.LocalMemoryStore
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

object ExpenseTools {
    fun all(): List<PhoneTool> = listOf(ExpenseAdd, ExpenseSummary)

    private object ExpenseAdd : PhoneTool {
        override val name = "expense_add"

        override fun declaration() = Schema.function(
            name,
            "Save a personal expense locally (encrypted). Use when the user says they spent money or wants to log an expense.",
            Schema.integer("amount", "Expense amount (whole number).", required = true),
            Schema.string("note", "What the money was spent on.", required = true),
            Schema.string("currency", "Currency code/name, default BDT."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val amount = args.optInt("amount", -1)
            val note = args.optString("note", "").trim()
            val currency = args.optString("currency", "BDT").ifBlank { "BDT" }
            if (amount <= 0) return Results.failed("bad_amount", "খরচের টাকার পরিমাণ দিন।")
            if (note.isBlank()) return Results.failed("no_note", "কিসের খরচ তা বলুন।")
            val now = System.currentTimeMillis()
            val record = JSONObject()
                .put("amount", amount)
                .put("note", note)
                .put("currency", currency)
                .put("at", now)
            return runCatching {
                LocalMemoryStore(host.context).use { db ->
                    db.put("expense", record.toString())
                }
                Results.done("খরচ সেভ করা হয়েছে: $amount $currency — $note।")
            }.getOrElse { Results.failed("save_failed", "খরচ সেভ করা যায়নি: ${it.message ?: "unknown"}") }
        }
    }

    private object ExpenseSummary : PhoneTool {
        override val name = "expense_summary"

        override fun declaration() = Schema.function(
            name,
            "Summarize saved personal expenses locally. Use for 'today/this week/this month/total expense' questions.",
            Schema.string("period", "Period: today, week, month, all.", choices = listOf("today", "week", "month", "all")),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val period = args.optString("period", "month").ifBlank { "month" }
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val wf = WeekFields.of(Locale.getDefault())
            return runCatching {
                val items = LocalMemoryStore(host.context).use { db -> db.list("expense", 5000) }
                var total = 0L
                val byNote = linkedMapOf<String, Long>()
                var count = 0
                for (r in items) {
                    val obj = runCatching { JSONObject(r.value) }.getOrNull() ?: continue
                    val at = obj.optLong("at", r.createdAt)
                    val date = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
                    val include = when (period) {
                        "today" -> date == today
                        "week" -> date.year == today.year && date.get(wf.weekOfWeekBasedYear()) == today.get(wf.weekOfWeekBasedYear())
                        "month" -> date.year == today.year && date.month == today.month
                        else -> true
                    }
                    if (!include) continue
                    val amount = obj.optInt("amount", 0).toLong()
                    val note = obj.optString("note", "অন্যান্য").ifBlank { "অন্যান্য" }
                    total += amount
                    count++
                    byNote[note] = (byNote[note] ?: 0L) + amount
                }
                val label = when (period) { "today" -> "আজকের"; "week" -> "এই সপ্তাহের"; "month" -> "এই মাসের"; else -> "সব" }
                if (count == 0) return@runCatching Results.done("$label কোনো খরচের হিসাব পাওয়া যায়নি।")
                val top = byNote.entries.sortedByDescending { it.value }.take(5)
                    .joinToString(", ") { "${it.key}: ${it.value} BDT" }
                Results.done("$label মোট খরচ: $total BDT ($count টি এন্ট্রি)। প্রধান খরচ: $top।").apply {
                    put("total", total)
                    put("count", count)
                    put("period", period)
                }
            }.getOrElse { Results.failed("read_failed", "খরচের হিসাব পড়া যায়নি: ${it.message ?: "unknown"}") }
        }
    }
}
