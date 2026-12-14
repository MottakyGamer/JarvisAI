# JARVIS 0.2.6 — Local feature foundations

## Added
- Safe local task-recovery policy for persistent agent tasks.
- On app restart, interrupted QUEUED / PLANNING / RUNNING tasks are paused for review instead of replayed.
- Tasks waiting for approval remain behind the approval gate.
- A paused or approval-gated task can only be re-queued or cancelled after an explicit user decision.
- Startup hook reconciles the persistent journal when the app process starts.
- Unit tests for restart and user-decision transitions.

## Existing capabilities retained
- Local encrypted memory and transcript/task journal.
- Existing accessibility-based phone control and screen-reading tools.
- Existing multi-tool task tracking and confirmation flow.
- Existing permission settings and local diagnostics.
- Existing Bangla/English language handling and voice session.
- Existing Termux Coding Mode switch and exact-command bridge safeguards.

## Protected integrations
- Gemini Live client/protocol and existing key handling were not edited.
- No Groq implementation was present in the supplied source archive; none was invented or added.
- No cloud memory, remote agent backend, or remote phone-control service was added.

## Verification boundary
- ZIP integrity and source-diff checks are performed for this package.
- Android Gradle build, emulator tests, and physical-device tests are not claimed unless run in a configured Android SDK/NDK environment.
- Restart reconciliation is wired into `App.onCreate`; it only pauses interrupted work and logs a local diagnostic. A user-facing task-review/resume screen is not included yet.
