# 0.2.5 Local-Only Upgrade

- Added encrypted on-device SQLite memory records.
- Persisted voice transcript lines and existing tool task status locally.
- Moved allowlisted usage history to local preferences and removed the remote analytics dependency.
- Added Termux command dispatch and result return service.
- Added developer workflow plans and app-private project workspace.
- Added local agent role, emergency-stop, observation-consent, storage, diagnostics and staged self-development primitives.
- Preserved Gemini Live source and API key vault.

This is a source upgrade, not a verified release APK. See `LOCAL_ONLY_UPGRADE.md` for remaining integration and device-test requirements.


### Termux Coding Mode master switch
- Added Settings → Developer tools → Termux Coding Mode (default OFF).
- When OFF, TermuxBridge rejects new command dispatches and ProjectWorkspace blocks project creation and file writes.
- When ON, commands still require exact user approval and Termux's own RUN_COMMAND permission.
- Turning OFF does not forcibly terminate a command already running inside Termux.
