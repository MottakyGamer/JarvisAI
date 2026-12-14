# Build status — JARVIS 0.3.6

- Base source: JARVIS 0.3.5 Kotlin compile-fix source.
- Camera capture lifecycle hardened: supported JPEG size, AF/AE, orientation, 9.5-second camera timeout, and cleanup after ImageReader delivery.
- Gemini Live camera prompt and JPEG now share one `realtimeInput.mediaChunks` event; this prevents the text instruction from completing a separate turn before the image arrives.
- Added a LiveProtocol unit test for atomic prompt+image payload ordering.
- Static source checks and ZIP integrity are performed for this archive.
- Full Gradle compile/tests, APK build, and physical device verification have not been run in this environment.

This is a source ZIP, not an installable APK. Build the `githubDebug` variant for Accessibility screen tools; the Play variant intentionally disables AI screen control.
