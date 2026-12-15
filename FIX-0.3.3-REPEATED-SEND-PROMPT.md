# JARVIS 0.3.3 — repeated Send prompt fix

- Removed the extra JARVIS Allow overlay for a Send/Reply action only when the current user explicitly asked to send the exact message and the recipient/chat is verified.
- WhatsApp, Messenger and SMS workflows now instruct the agent to inspect the destination and message, tap the visible Send button, and verify the sent message in the chat.
- Removed the generic Finish.User handover for WhatsApp, Messenger and SMS so the task runner does not automatically tell the user to finish by tapping Send.
- Destructive actions still retain a physical confirmation gate. Payments, password/OTP fields, protected apps and locked-screen restrictions remain blocked.
- This does not bypass Android runtime permissions, app-owned confirmation dialogs, recipient selection, or share-sheet choices.
- Version: 0.3.3 / versionCode 12.

Validation status: source-level checks and ZIP integrity only; no Gradle build, APK build, or device test performed in this environment.
