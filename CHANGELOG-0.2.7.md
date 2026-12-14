# 0.2.7 — local recovery review and voice-to-Termux bridge

- Added a Settings → Task recovery section for reviewing locally journaled interrupted tasks.
- Re-queue only changes the local journal state; it does not silently replay or execute a task. Cancel is explicit.
- Added voice-callable `termux_run_command` and `termux_get_result` tools.
- Termux Coding Mode must be ON, the Termux RUN_COMMAND permission must be granted, and every command requires a physical Allow tap showing the exact command.
- Termux output and exit status are stored locally; the assistant must check the returned execution ID before reporting success.
- Added RUNNING journal handling for asynchronous Termux commands.
- Gemini Live protocol, API-key vault, and existing Termux bridge implementation were not modified.

## Limits
- Commands run in Termux's own environment and permissions, not with root.
- Termux must be installed and configured to allow external RUN_COMMAND requests.
- This change does not add a Groq client; the supplied source still has no Groq implementation.
- Full Android build and device-level verification depend on an Android/Gradle toolchain and a configured Termux device.
