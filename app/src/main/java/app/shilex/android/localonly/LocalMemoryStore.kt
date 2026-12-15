package app.shilex.android.localonly

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.StatFs
import java.io.File
import java.util.UUID

/**
 * Device-only encrypted record store for conversations, memories, projects and task history.
 * Records are stored in the app's private database; no sync or network code exists here.
 */
class LocalMemoryStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext, DB_NAME, null, DB_VERSION,
) {
    private val appContext = context.applicationContext
    data class Record(val id: String, val kind: String, val createdAt: Long, val updatedAt: Long, val value: String)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE records (id TEXT PRIMARY KEY NOT NULL, kind TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, nonce BLOB NOT NULL, payload BLOB NOT NULL)")
        db.execSQL("CREATE INDEX records_kind_updated ON records(kind, updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned migrations must preserve user records. No destructive migration is used.
    }

    @Synchronized fun put(kind: String, value: String, id: String = UUID.randomUUID().toString()): String {
        require(kind.matches(Regex("[a-zA-Z0-9_.-]{1,40}")))
        require(value.length <= MAX_RECORD_CHARS) { "Record is too large; split it into smaller records." }
        check(StorageBudget.canAllocate(contextDir(), value.toByteArray().size.toLong() + 4096L)) {
            "JARVIS is preserving free device storage; there is not enough safe space for this record."
        }
        val now = System.currentTimeMillis()
        val sealed = LocalCrypto.seal(value.toByteArray(Charsets.UTF_8))
        val values = ContentValues().apply {
            put("id", id); put("kind", kind)
            put("created_at", now); put("updated_at", now)
            put("nonce", sealed.nonce); put("payload", sealed.ciphertext)
        }
        writableDatabase.insertWithOnConflict("records", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        return id
    }

    @Synchronized fun get(id: String): Record? = readableDatabase.query(
        "records", arrayOf("id", "kind", "created_at", "updated_at", "nonce", "payload"),
        "id=?", arrayOf(id), null, null, null,
    ).use { c -> if (!c.moveToFirst()) null else decode(c) }

    @Synchronized fun list(kind: String? = null, limit: Int = 500): List<Record> {
        val safeLimit = limit.coerceAtLeast(1)
        val sql = if (kind == null) "SELECT id,kind,created_at,updated_at,nonce,payload FROM records ORDER BY updated_at DESC LIMIT ?"
                  else "SELECT id,kind,created_at,updated_at,nonce,payload FROM records WHERE kind=? ORDER BY updated_at DESC LIMIT ?"
        val args = if (kind == null) arrayOf(safeLimit.toString()) else arrayOf(kind, safeLimit.toString())
        return readableDatabase.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) runCatching { decode(c) }.getOrNull()?.let(::add) }
        }
    }

    /** Case-insensitive local search. Decryption and matching happen entirely on this device. */
    @Synchronized fun search(query: String, kind: String? = null, limit: Int = 100): List<Record> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        return list(kind, 5000).asSequence().filter { it.value.lowercase().contains(needle) }
            .take(limit.coerceIn(1, 500)).toList()
    }

    @Synchronized fun delete(id: String): Boolean = writableDatabase.delete("records", "id=?", arrayOf(id)) > 0
    @Synchronized fun count(kind: String? = null): Long {
        val sql = if (kind == null) "SELECT COUNT(*) FROM records" else "SELECT COUNT(*) FROM records WHERE kind=?"
        return readableDatabase.rawQuery(sql, if (kind == null) null else arrayOf(kind)).use { if (it.moveToFirst()) it.getLong(0) else 0L }
    }

    private fun decode(c: android.database.Cursor): Record {
        val plain = LocalCrypto.open(c.getBlob(4), c.getBlob(5)).toString(Charsets.UTF_8)
        return Record(c.getString(0), c.getString(1), c.getLong(2), c.getLong(3), plain)
    }

    private fun contextDir(): File = appContext.filesDir

    companion object {
        private const val DB_NAME = "jarvis_local_memory.db"
        private const val DB_VERSION = 1
        private const val MAX_RECORD_CHARS = 1_000_000
    }
}

/** Grows on demand while preserving an OS/app safety reserve; never claims all free space. */
object StorageBudget {
    data class Snapshot(val availableBytes: Long, val totalBytes: Long, val reserveBytes: Long, val usableBytes: Long)

    fun snapshot(path: File): Snapshot {
        val stat = StatFs(path.absolutePath)
        val available = stat.availableBytes
        val total = stat.totalBytes
        val reserve = maxOf(512L * 1024 * 1024, total / 20) // at least 512 MiB or 5%
        return Snapshot(available, total, reserve, (available - reserve).coerceAtLeast(0))
    }

    fun canAllocate(path: File, requestedBytes: Long): Boolean = requestedBytes >= 0 && requestedBytes <= snapshot(path).usableBytes
}
