package app.shilex.android.tools

import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FileTools {
    fun all(): List<PhoneTool> = listOf(FileSearch, NoteExport)

    private object FileSearch : PhoneTool {
        override val name = "file_search"

        override fun declaration() = Schema.function(
            name,
            "Search for files by name in Downloads/Documents (and common folders).",
            Schema.string("query", "File name or keyword to search for.", required = true),
            Schema.integer("limit", "Max results (default 10)."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val q = args.optString("query", "").trim().lowercase(Locale.getDefault())
            if (q.isBlank()) return Results.failed("no_query", "ফাইলের নাম বা কীওয়ার্ড বলুন।")
            val limit = args.optInt("limit", 10).coerceIn(1, 30)
            val roots = listOfNotNull(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                Environment.getExternalStorageDirectory(),
            ).filter { it.exists() && it.canRead() }
            val matches = mutableListOf<File>()
            fun walk(dir: File, depth: Int) {
                if (depth > 3 || matches.size >= limit) return
                val children = runCatching { dir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
                for (f in children) {
                    if (matches.size >= limit) return
                    val name = f.name.lowercase(Locale.getDefault())
                    if (name.contains(q)) matches += f
                    if (f.isDirectory && depth < 3) walk(f, depth + 1)
                }
            }
            for (root in roots) walk(root, 0)
            val arr = JSONArray()
            matches.forEach { f ->
                arr.put(JSONObject().put("name", f.name).put("path", f.absolutePath).put("is_dir", f.isDirectory).put("size", f.length()))
            }
            val msg = if (matches.isEmpty()) "\"$q\" নামে কোনো ফাইল পাওয়া যায়নি।" else "${matches.size}টি ফাইল পাওয়া গেছে।"
            return Results.done(msg).apply { put("files", arr) }
        }
    }

    private object NoteExport : PhoneTool {
        override val name = "note_export"

        override fun declaration() = Schema.function(
            name,
            "Save a note/text summary as a .txt file in Downloads.",
            Schema.string("title", "File title/name.", required = true),
            Schema.string("content", "Text content to save.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val title = args.optString("title", "").trim().ifBlank { "JARVIS-note" }
            val content = args.optString("content", "")
            if (content.isBlank()) return Results.failed("no_content", "সেভ করার জন্য টেক্সট দিন।")
            val safeName = title.replace(Regex("[^a-zA-Z0-9._\\- া-৿অ-হ]"), "_").take(60).ifBlank { "JARVIS-note" }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val fileName = "$safeName-$stamp.txt"
            return runCatching {
                val path = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/JARVIS")
                    }
                    val uri = host.context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("MediaStore insert failed")
                    host.context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("Output stream failed")
                    "Downloads/JARVIS/$fileName"
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "JARVIS")
                    dir.mkdirs()
                    val file = File(dir, fileName)
                    file.writeText(content, Charsets.UTF_8)
                    file.absolutePath
                }
                Results.done("নোট সেভ করা হয়েছে: $path").apply { put("path", path) }
            }.getOrElse { Results.failed("save_failed", "নোট সেভ করা যায়নি: ${it.message ?: "unknown"}") }
        }
    }
}
