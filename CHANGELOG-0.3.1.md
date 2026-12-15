# JARVIS 0.3.1 — Multi-AI Provider Hub

## Added
- Optional API-key setup for OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI and Anthropic Claude.
- Keys are encrypted at rest through the existing Android Keystore-backed KeyVault; no provider key is bundled in the source.
- Provider-specific HTTP adapter supports OpenAI-compatible Chat Completions APIs and Anthropic Messages API.
- Connection check before saving a provider key.
- Voice-callable `ask_ai_provider`, `compare_ai_models` and `ai_provider_status` tools.
- Multi-model comparison asks up to four configured providers in parallel and reports failures individually.
- Explicit provider disclosure and data-minimization guidance: only the user-requested prompt is sent; private screen content and unrelated memory must not be forwarded silently.
- Provider adapter tests for HTTPS endpoints, unique key slots and Anthropic protocol selection.

## Important behavior
- Gemini Live remains the live voice session; this release adds optional second-opinion and model-comparison calls, not a replacement for Gemini Live.
- Providers require separate user accounts, API keys, network access, billing/quota and model availability. No paid AI service is bundled or unlimited.
- This does not grant universal access to every AI model or every website.
