# JARVIS 0.3.6 — Camera Vision Reliability Fix

- Fixed a race where the camera instruction was sent as a completed text turn before the photo, allowing Gemini to answer without inspecting the photo. The instruction and JPEG now travel together in one Gemini Live `realtimeInput.mediaChunks` event.
- Reworked one-shot Camera2 capture: use a supported JPEG output size up to 1280x960, autofocus/auto-exposure, JPEG orientation, serialized cleanup, a bounded timeout, and retain the camera/session until the JPEG has actually arrived.
- Removed the premature camera/session close from `onCaptureCompleted`; image delivery is asynchronous and may arrive after that callback.
- Added a protocol test asserting the camera prompt and exact image are sent together and in order.
- Camera remains user-requested, one-shot, permission-gated; no covert or continuous camera operation was added.
