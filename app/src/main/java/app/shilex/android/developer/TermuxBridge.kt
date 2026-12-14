package app.shilex.android.developer

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import app.shilex.android.localonly.LocalMemoryStore
import app.shilex.android.data.Settings
import java.util.concurrent.atomic.AtomicInteger

/** Termux RUN_COMMAND client with a result PendingIntent. Requires explicit exact-command approval. */
class TermuxBridge(private val context: Context) {
    data class Dispatch(val accepted: Boolean, val executionId: Int, val message: String)
    data class Result(val executionId: Int, val stdout: String, val stderr: String, val exitCode: Int, val internalError: String)

    fun dispatch(command: String, workingDirectory: String, approvedExactCommand: String): Dispatch {
        if (!Settings(context).termuxCodingEnabled) {
            return Dispatch(false, -1, "Termux Coding Mode is OFF. Turn it on in Settings → Developer tools to allow coding commands.")
        }
        val exact = command.trim()
        if (exact.isBlank() || exact.length > 16_000) return Dispatch(false, -1, "Command is empty or too long.")
        if (exact != approvedExactCommand) return Dispatch(false, -1, "Command differs from the exact command approved by the user.")
        TermuxCommandPolicy.blockedReason(exact)?.let { return Dispatch(false, -1, it) }
        if (!validDirectory(workingDirectory)) return Dispatch(false, -1, "Working directory is invalid.")
        val id = nextId()
        val callback = Intent(context, TermuxResultService::class.java).putExtra(TermuxResultService.EXTRA_EXECUTION_ID, id)
        val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val resultIntent = PendingIntent.getService(context, id, callback, flags)
        val run = Intent(ACTION_RUN_COMMAND).apply {
            component = ComponentName(TERMUX_PACKAGE, RUN_SERVICE)
            putExtra(EXTRA_PATH, BASH)
            putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", exact))
            putExtra(EXTRA_WORKDIR, workingDirectory)
            putExtra(EXTRA_BACKGROUND, true)
            putExtra(EXTRA_LABEL, "JARVIS approved command")
            putExtra(EXTRA_DESCRIPTION, "Command explicitly approved by the phone owner.")
            putExtra(EXTRA_PENDING_INTENT, resultIntent)
        }
        return try {
            context.startService(run)
            Dispatch(true, id, "Termux accepted the command request. Wait for its result before treating it as complete.")
        } catch (e: SecurityException) {
            Dispatch(false, id, "Termux permission denied. Grant RUN_COMMAND permission and enable allow-external-apps.")
        } catch (e: Exception) {
            Dispatch(false, id, e.message ?: e.javaClass.simpleName)
        }
    }

    fun result(executionId: Int): Result? {
        val record = LocalMemoryStore(context).use { it.get("termux-result:$executionId") } ?: return null
        val j = runCatching { org.json.JSONObject(record.value) }.getOrNull() ?: return null
        return Result(executionId, j.optString("stdout"), j.optString("stderr"), j.optInt("exitCode", -1), j.optString("internalError"))
    }

    private fun validDirectory(path: String): Boolean = path.length in 1..240 &&
        path.matches(Regex("[A-Za-z0-9_./~+ -]+")) && path.split('/').none { it == ".." }

    companion object {
        private const val TERMUX_PACKAGE = "com.termux"
        private const val RUN_SERVICE = "com.termux.app.RunCommandService"
        private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
        private const val BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
        private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
        private const val EXTRA_LABEL = "com.termux.RUN_COMMAND_COMMAND_LABEL"
        private const val EXTRA_DESCRIPTION = "com.termux.RUN_COMMAND_COMMAND_DESCRIPTION"
        private const val EXTRA_PENDING_INTENT = "com.termux.RUN_COMMAND_PENDING_INTENT"
        private val ids = AtomicInteger((System.currentTimeMillis() and 0x3fffffff).toInt())
        private fun nextId(): Int = ids.incrementAndGet()
    }
}

