# 0.2.8 — Groq key vault and client foundation

- Added a Groq API key slot using the existing Android Keystore AES-GCM vault.
- Added a Groq key check against the official `/openai/v1/models` endpoint; only the key is sent during validation, not conversation content.
- Added an OpenAI-compatible Groq chat-completions client with explicit quota, authentication, network, and malformed-response handling.
- Added a Groq key management section to Settings, including add, replace, and remove controls.
- Kept Gemini Live as the current live voice and phone-tool runtime.
- Updated app version to 0.2.8 / versionCode 7.

## Important implementation boundary

Groq is not yet connected to the normal voice-session planner or phone-tool routing. The key can be securely stored and validated, and the Groq completion client is present, but the assistant continues to use Gemini Live for live conversations and tool execution. Do not describe Groq task routing as complete until it is integrated and tested end-to-end.

## Screen observation boundary

The app already reads accessible UI nodes and can request an Accessibility screenshot for a user-requested visual tap. This is not continuous screen sharing. Android's MediaProjection flow requires a visible system consent prompt and a foreground capture service; that streaming feature is not implemented in this source.

## Build verification

The source was statically inspected. A Gradle build/test could not be run in the current environment because the Gradle 8.14.3 distribution is not cached and network DNS access to `services.gradle.org` is unavailable; no Android SDK/NDK is configured here. Device verification is also pending.
