# JARVIS 0.3.9 — Reliable Vision, Messenger and Speaker Handling

- Accessibility recovery now uses Android's supported `requestRebind` API after an unbind/process restart, clears stale service instances, and retries automatically before showing a manual fallback.
- Camera Vision now meters and focuses on a short preview before taking a still, uses supported camera modes, and uses auto-flash when the camera supports it.
- Camera and foreground screenshots are reported as attached only when the Live WebSocket accepts the image frame. Facebook feed reading now processes image-only posts and attaches fresh screenshots of visible photos as well as accessible post text.
- An explicit Messenger send request now opens Messenger directly, searches the exact display name, requires one stable exact result and a matching chat header, enters only the requested text, and taps one uniquely identified Send control without a redundant JARVIS Allow card. Ambiguous/unverified chats stop without sending; a sent result is reported only after the message appears in the chat.
- Live voice sessions now use a bounded, local Vosk speaker diarizer to add anonymous per-session voice labels to transcript lines. The x-vectors stay in memory; the assistant is instructed to keep each speaker and language separate and protect owner-only information from unknown speakers.
- Version 0.3.9 / versionCode 18.
