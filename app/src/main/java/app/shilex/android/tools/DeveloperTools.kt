package app.shilex.android.tools

import app.shilex.android.control.ControlService
import app.shilex.android.developer.TermuxBridge
import org.json.JSONObject
import java.util.Base64

/** Voice-driven Termux actions. Every command waits for a physical Allow tap on JARVIS's card. */
object DeveloperTools {
    fun all(): List<PhoneTool> = listOf(RunTermuxCommand, RunPythonScript, ReadTermuxResult)

    private object RunTermuxCommand : PhoneTool {
        override val name = "termux_run_command"

        override fun declaration() = Schema.function(
            name,
            "Runs one proposed coding/build/test command in the user's local Termux environment. Termux Coding Mode must be ON and the user must tap Allow on the exact-command confirmation card. Never use for destructive, privileged, or unrelated commands.",
            Schema.string("command", "One exact shell command, preferably a single build/test/inspection command.", required = true),
            Schema.string("working_directory", "Absolute Termux working directory, e.g. /data/data/com.termux/files/home/project. Defaults to Termux home."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val command = args.text("command")
            if (command.isBlank() || command.length > MAX_COMMAND) {
                return Results.failed("invalid_command", "The command must be 1–1200 characters.")
            }
            val workdir = args.text("working_directory").ifBlank { TERMUX_HOME }
            if (!workdir.startsWith('/') || workdir.length > 240 || !workdir.matches(Regex("[A-Za-z0-9_./~+ -]+")) || workdir.split('/').any { it == ".." }) {
                return Results.failed("invalid_directory", "Use a valid absolute Termux folder path without '..'.")
            }
            val termuxInstalled = runCatching { host.context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0) }.isSuccess
            if (!termuxInstalled) return Results.failed("termux_missing", "Termux is not installed. Install Termux and enable its external RUN_COMMAND permission first.")
            val service = ControlService.instance
                ?: return Results.failed("confirmation_unavailable", "Phone control is not enabled. Enable JARVIS Accessibility phone control before running coding commands.")
            val allowed = service.overlay.confirm("Run this exact command in Termux?\n\n$command\n\nFolder: $workdir")
            if (!allowed) return Results.failed("not_approved", "The user did not tap Allow. Do not retry or run a different command.")
            val dispatch = TermuxBridge(host.context).dispatch(command, workdir, command)
            if (!dispatch.accepted) return Results.failed("termux_rejected", dispatch.message)
            return JSONObject()
                .put("status", "running")
                .put("message", dispatch.message)
                .put("execution_id", dispatch.executionId)
                .put("next_step", "Wait briefly, then call termux_get_result with this execution_id. Do not claim the command succeeded until exitCode is 0.")
        }
    }

    private object RunPythonScript : PhoneTool {
        override val name = "python_run"

        override fun declaration() = Schema.function(
            name,
            "Runs a Python script in the phone's local Termux Python environment. Requires Termux, Termux external RUN_COMMAND permission, Termux Coding Mode ON, and exact physical approval of the displayed script. Use for Python coding, calculations, data processing and local project scripts. Never claim completion until termux_get_result reports exit code 0.",
            Schema.string("code", "Python source code to execute locally. Maximum 12000 characters.", required = true),
            Schema.string("working_directory", "Absolute Termux project folder; defaults to Termux home."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val code = args.text("code")
            if (code.isBlank() || code.length > 12_000) return Results.failed("invalid_python", "Python code must be 1–12000 characters.")
            val workdir = args.text("working_directory").ifBlank { TERMUX_HOME }
            if (!workdir.startsWith('/') || workdir.length > 240 || !workdir.matches(Regex("[A-Za-z0-9_./~+ -]+")) || workdir.split('/').any { it == ".." }) {
                return Results.failed("invalid_directory", "Use a valid absolute Termux folder path without '..'.")
            }
            val installed = runCatching { host.context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0) }.isSuccess
            if (!installed) return Results.failed("termux_missing", "Termux is not installed. Install Termux and enable external RUN_COMMAND permission first.")
            val service = ControlService.instance
                ?: return Results.failed("confirmation_unavailable", "Enable JARVIS Accessibility phone control before running Python.")
            val encoded = Base64.getEncoder().encodeToString(code.toByteArray(Charsets.UTF_8))
            val command = "python -c \"exec(__import__('base64').b64decode('$encoded'))\""
            val allowed = service.overlay.confirm("Run this exact Python script locally in Termux?\n\n$code\n\nFolder: $workdir")
            if (!allowed) return Results.failed("not_approved", "The Python script was not approved. Do not retry without a new request.")
            val dispatch = TermuxBridge(host.context).dispatch(command, workdir, command)
            if (!dispatch.accepted) return Results.failed("termux_rejected", dispatch.message)
            return JSONObject().put("status", "running").put("execution_id", dispatch.executionId)
                .put("message", "Python script accepted by Termux. Wait for its result.")
                .put("next_step", "Call termux_get_result with this execution_id. Only exit code 0 means success.")
        }
    }

    private object ReadTermuxResult : PhoneTool {
        override val name = "termux_get_result"

        override fun declaration() = Schema.function(
            name,
            "Reads the locally stored result of a previously approved Termux command. Use the execution_id returned by termux_run_command.",
            Schema.integer("execution_id", "The execution_id returned by termux_run_command.", required = true),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val id = args.optInt("execution_id", -1)
            if (id < 0) return Results.failed("invalid_id", "A valid execution_id is required.")
            val result = TermuxBridge(host.context).result(id)
                ?: return JSONObject().put("status", "running").put("message", "No result has arrived yet. The Termux command may still be running; check again shortly.")
            return JSONObject()
                .put("status", if (result.exitCode == 0 && result.internalError.isBlank()) "done" else "failed")
                .put("execution_id", id)
                .put("exit_code", result.exitCode)
                .put("stdout", result.stdout)
                .put("stderr", result.stderr)
                .put("error", result.internalError)
                .put("message", if (result.exitCode == 0 && result.internalError.isBlank()) "Termux command completed successfully." else "Termux command did not complete successfully. Inspect stderr and error.")
        }
    }

    private const val MAX_COMMAND = 1200
    private const val TERMUX_PACKAGE = "com.termux"
    private const val TERMUX_HOME = "/data/data/com.termux/files/home"
}
