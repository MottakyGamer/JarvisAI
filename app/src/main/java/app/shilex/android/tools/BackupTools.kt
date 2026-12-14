package app.shilex.android.tools

import android.os.Environment
import app.shilex.android.localonly.LocalMemoryStore
import app.shilex.android.memory.MemoryStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.util.Base64

/**
 * Local encrypted backup/export (no cloud sync).
 * Exports selected local data to an encrypted JSON file in Downloads/JARVIS.
 */
object BackupTools {
    fun all(): List<PhoneTool> = listOf(BackupStatus, BackupExport)

    private object BackupStatus : PhoneTool {
        override val name = "backup_status"

        override fun declaration() = Schema.function(
            name,
            "Show local backup/sync status: counts of local memories, routines, and encrypted local records. No cloud sync.",
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            return runCatching {
                val mem = MemoryStore(host.context)
                val notes = mem.notes().size
                val routines = mem.routines().size
                val (conv, expense) = LocalMemoryStore(host.context).use { db ->
                    db.count("conversation") to db.count("expense")
                }
                Results.done("লোকাল ব্যাকআপ স্ট্যাটাস: notes $notes, routines $routines, conversation records $conv, expenses $expense। কোনো cloud sync চালু নেই; local encrypted export উপলব্ধ।").apply {
                    put("notes", notes)
                    put("routines", routines)
                    put("conversation_records", conv)
                    put("expenses", expense)
                    put("cloud_sync", false)
                }
            }.getOrElse { Results.failed("error", "স্ট্যাটাস নেওয়া যায়নি: ${it.message ?: "unknown"}") }
        }
    }

    private object BackupExport : PhoneTool {
        override val name = "backup_export"

        override fun declaration() = Schema.function(
            name,
            "Export local JARVIS data to an encrypted backup file in Downloads/JARVIS. Local-only, no cloud sync. Ask the user for a passphrase first; never invent one.",
            Schema.string("passphrase", "Passphrase provided by the user to encrypt the backup file.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val passphrase = args.optString("passphrase", "")
            if (passphrase.length < 4) return Results.failed("weak_passphrase", "ব্যাকআপ পাসফ্রেজ কমপক্ষে ৪ অক্ষরের দিন।")
            return runCatching {
                val mem = MemoryStore(host.context)
                val notesArr = JSONArray()
                mem.notes().forEach { notesArr.put(JSONObject().put("text", it.text).put("at", it.atMillis)) }
                val routinesArr = JSONArray()
                mem.routines().forEach { r ->
                    routinesArr.put(JSONObject().put("name", r.name).put("steps", JSONArray(r.steps)))
                }
                val expensesArr = JSONArray()
                LocalMemoryStore(host.context).use { db ->
                    db.list("expense", 5000).forEach { rec ->
                        runCatching { JSONObject(rec.value) }.getOrNull()?.let { expensesArr.put(it) }
                    }
                }
                val payload = JSONObject()
                    .put("version", 1)
                    .put("exported_at", System.currentTimeMillis())
                    .put("notes", notesArr)
                    .put("routines", routinesArr)
                    .put("expenses", expensesArr)
                val encrypted = encrypt(payload.toString().toByteArray(Charsets.UTF_8), passphrase)
                val name = "jarvis-backup-${System.currentTimeMillis()}.jbak"
                val savedPath = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                        put(android.provider.MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/JARVIS")
                    }
                    val uri = host.context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("MediaStore insert failed")
                    host.context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted.toString().toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("Output stream failed")
                    "Downloads/JARVIS/$name"
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "JARVIS")
                    dir.mkdirs()
                    val file = File(dir, name)
                    file.writeText(encrypted.toString())
                    file.absolutePath
                }
                Results.done("লোকাল encrypted ব্যাকআপ তৈরি হয়েছে: $savedPath। cloud sync করা হয়নি।").apply {
                    put("path", savedPath)
                    put("notes", notesArr.length())
                    put("routines", routinesArr.length())
                    put("expenses", expensesArr.length())
                    put("cloud_sync", false)
                }
            }.getOrElse { Results.failed("export_failed", "ব্যাকআপ export করা যায়নি: ${it.message ?: "unknown"}") }
        }
    }

    private fun encrypt(data: ByteArray, passphrase: String): JSONObject {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(data)
        return JSONObject()
            .put("v", 1)
            .put("alg", "PBKDF2WithHmacSHA256+AES-GCM")
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("ct", Base64.encodeToString(ct, Base64.NO_WRAP))
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 120_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
