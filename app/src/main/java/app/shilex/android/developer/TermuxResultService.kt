package app.shilex.android.developer

import android.app.IntentService
import android.content.Intent
import app.shilex.android.localonly.LocalMemoryStore
import org.json.JSONObject

/** Receives Termux stdout/stderr/exit code and stores the result locally. */
class TermuxResultService : IntentService("JARVISTermuxResult") {
    override fun onHandleIntent(intent: Intent?) {
        if (intent == null) return
        val id = intent.getIntExtra(EXTRA_EXECUTION_ID, -1)
        if (id < 0) return
        val bundle = intent.getBundleExtra(TERMUX_RESULT_BUNDLE) ?: return
        val result = JSONObject()
            .put("stdout", bundle.getString(TERMUX_STDOUT).orEmpty().take(MAX_OUTPUT))
            .put("stderr", bundle.getString(TERMUX_STDERR).orEmpty().take(MAX_OUTPUT))
            .put("exitCode", bundle.getInt(TERMUX_EXIT_CODE, -1))
            .put("internalError", bundle.getString(TERMUX_ERROR_MESSAGE).orEmpty().take(4000))
            .put("receivedAt", System.currentTimeMillis())
        runCatching { LocalMemoryStore(applicationContext).use { it.put("termux_result", result.toString(), "termux-result:$id") } }
    }

    companion object {
        const val EXTRA_EXECUTION_ID = "jarvis_execution_id"
        private const val MAX_OUTPUT = 48_000
        private const val TERMUX_RESULT_BUNDLE = "result"
        private const val TERMUX_STDOUT = "stdout"
        private const val TERMUX_STDERR = "stderr"
        private const val TERMUX_EXIT_CODE = "exitCode"
        private const val TERMUX_ERROR_MESSAGE = "errmsg"
    }
}
