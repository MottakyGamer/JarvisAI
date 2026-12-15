# JARVIS 0.3.4

- Voice-only interface is enabled by default; the optional text composer can be restored in Settings. Spoken transcript remains visible for review.
- Microphone capture now prefers Android `VOICE_RECOGNITION`, uses a larger buffer, and falls back to `VOICE_COMMUNICATION` when needed.
- Gemini Live voice activity detection uses longer prefix padding and silence duration to reduce clipped first words and early turn endings.
- Speaker drops exact repeated PCM chunks arriving within a short window to reduce accidental repeated playback.
- Explicit `ui_read` and post-action inspection attach a fresh downscaled foreground screenshot to the active Gemini Live session alongside Accessibility text, helping with image-only controls and text. Protected apps remain blocked; screenshot sharing is not continuous.
- Added `python_run` to execute exact-approved Python scripts in the user's local Termux environment. Requires Termux, external RUN_COMMAND permission, Termux Coding Mode ON, and physical approval; results are verified with `termux_get_result`.
- Added NVIDIA NIM to the encrypted AI Provider Hub for developer evaluation/prototyping access, subject to account and model limits.
- Added tests for the Python command wrapper and NVIDIA NIM provider registration.
- Version: `0.3.4`, versionCode `13`.

Build status: Gradle 8.14.3 download failed because `services.gradle.org` DNS was unavailable; Android SDK/NDK are not configured here. Gradle tests, full compilation, APK build and device verification were not completed.
