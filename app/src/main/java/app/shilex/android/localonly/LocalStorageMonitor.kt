package app.shilex.android.localonly

import android.content.Context
import android.os.StatFs
import java.io.File

class LocalStorageMonitor(context: Context) {
    private val root = context.applicationContext.filesDir
    data class Status(val totalBytes: Long, val freeBytes: Long, val safeReserveBytes: Long, val jarvisDbBytes: Long)
    fun status(): Status {
        val stat = StatFs(root.absolutePath)
        val db = File(root.parentFile, "databases/jarvis_local_memory.db")
        return Status(stat.totalBytes, stat.availableBytes, maxOf(512L * 1024 * 1024, stat.totalBytes / 20), db.takeIf { it.exists() }?.length() ?: 0L)
    }
}
