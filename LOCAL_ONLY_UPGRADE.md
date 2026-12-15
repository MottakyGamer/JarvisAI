# JARVIS 0.2.5 — Local-Only Upgrade Notes

## Non-negotiable architecture

- Chat transcript history, long-term notes, task journal, coding workspace, Termux results and diagnostics are stored on this Android device.
- The new local memory database encrypts each record with AES-GCM using a key held by Android Keystore.
- No remote memory, external agent database, remote phone-control service or background sync module is included.
- Existing Gemini Live source and API-key handling are preserved. Gemini Live is still the pre-existing network AI connection; this local-only upgrade does not rewrite it or claim that its provider request is processed offline.
- Existing Groq source/configuration, if present in a downstream branch, must be preserved byte-for-byte during merge. The supplied 0.2.1 source did not contain a Groq client implementation.

## Added / changed in this package

### Local data
- `localonly/LocalCrypto.kt`: AES-GCM record encryption backed by Android Keystore.
- `localonly/LocalMemoryStore.kt`: local SQLite record store for conversation, memory, task and tool-result data; no remote sync methods.
- `localonly/LocalAgentJournal.kt`: persistent task state and restart recovery query.
- `localonly/LocalStorageMonitor.kt` and `StorageBudget`: free-space monitoring; preserves at least 512 MiB or 5% of the data partition, whichever is larger.
- `assistant/Transcript.kt` and `assistant/VoiceSession.kt`: streamed transcript lines are persisted locally under a per-session identifier.
- `memory/MemoryStore.kt`: long-term notes use the encrypted local database; routines remain in private app preferences.
- `assistant/ToolRunner.kt`: records tool names and result states in the local task journal. It does not persist raw tool arguments or transcripts in this journal.
- `data/UsageStats.kt`: allowlisted usage events are stored locally only, and only when the existing local-history setting is enabled. The remote analytics integration was removed.

### Phone / developer agent foundations
- `developer/TermuxBridge.kt`: Termux RUN_COMMAND dispatch with exact-command approval matching, conservative command guardrails and a result PendingIntent.
- `developer/TermuxResultService.kt`: receives Termux stdout/stderr/exit code and stores a bounded result locally.
- `developer/DeveloperAgent.kt`: Android, Python and Node.js project build/test plan templates.
- `developer/ProjectWorkspace.kt`: app-private project file workspace with path traversal checks and per-file size limits.
- `localonly/LocalIntelligence.kt`: local specialist-role assignment primitives and emergency stop.
- `localonly/LocalObservationGate.kt`: consent gate primitive; it does not itself start MediaProjection.
- `localonly/LocalSelfDevelopment.kt`: staged file-edit helper; does not modify installed app code or commit changes automatically.
- `localonly/LocalDiagnostics.kt`: device-local RAM, battery and storage snapshot.

## Termux setup required on the phone

1. Install a current Termux build. Returning stdout/stderr/exit code requires Termux 0.109 or later.
2. In Termux, set `allow-external-apps = true` in `~/.termux/termux.properties` and restart Termux.
3. In Android Settings → Apps → JARVIS → Permissions, grant the additional “Run commands in Termux environment” permission.
4. The app manifest requests `com.termux.permission.RUN_COMMAND` and declares Termux package visibility.
5. Use only commands shown to and explicitly approved by the user. A successful dispatch is not success; wait for the result and verify the exit code/output.

Official Termux interface documentation: https://github.com/termux/termux-app/wiki/RUN_COMMAND-Intent

## Important limits / not yet complete

- The Termux bridge is implemented as a callable module but is not yet exposed as a voice tool in the model tool registry. This is intentional until a visible exact-command confirmation UI is connected; the model must never self-approve its own command.
- The local transcript is persisted, but a full searchable History screen/export UI has not yet been wired.
- The local journal persists tasks initiated through the existing tool runner, but it is not a general-purpose autonomous scheduler or an always-running worker.
- The observation gate is not a MediaProjection implementation. The existing screen-control service remains the only active screen-control path.
- Multi-agent roles are local orchestration primitives, not independent self-running agents.
- Self-development only stages candidate files. Review, tests, backup and a user-confirmed apply/rollback UI remain required before automatic source changes can be enabled.
- The app still uses its existing Gemini Live network API and existing ads/store components. This upgrade adds no remote memory or agent backend. The Gemini Live implementation was not changed.
- No APK build, emulator run or physical-device test is claimed in this package. These require a configured Android SDK/NDK and a connected test device.

## Release verification checklist

- [ ] Build `assembleGithubDebug` and `testGithubDebugUnitTest` with the project wrapper.
- [ ] Test encrypted database create/read/update/delete and key invalidation behavior on Android 10+.
- [ ] Verify transcript records survive force-stop and reboot.
- [ ] Verify old notes/routines migrate and remain readable.
- [ ] Test Termux missing, permission denied, `allow-external-apps=false`, accepted command, non-zero exit, stderr and large output.
- [ ] Test exact-command mismatch and destructive command blocks.
- [ ] Test app storage reserve at low disk space.
- [ ] Verify no usage event is transmitted and no remote analytics SDK is present in app dependencies.
- [ ] Regression-test existing voice, API-key vault, accessibility, notification and reminder features.
- [ ] Add a user-facing approval screen before exposing Termux command execution to voice tool calls.
