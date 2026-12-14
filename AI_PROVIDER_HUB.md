# AI Provider Hub

JARVIS can store optional text-model API keys on-device using Android Keystore encryption.

Supported providers in this source:
- OpenAI
- OpenRouter
- DeepSeek
- Mistral
- Together AI
- Cerebras
- Fireworks AI
- Anthropic Claude (Messages API)
- NVIDIA NIM (OpenAI-compatible API; free developer evaluation/prototyping access is subject to NVIDIA account/model limits and is not a promise of unlimited production use)
- Groq (existing separate integration)

The Settings screen tests a key with a short request before saving. The voice tools `ask_ai_provider`, `compare_ai_models`, and `ai_provider_status` are registered through the same capability gate as other phone tools.

## Privacy and cost

- API keys remain encrypted in app-private storage and are not written into source code or logs.
- Provider requests leave the phone and are subject to that provider's terms, retention policy, billing and rate limits.
- The assistant should send only the prompt needed for the explicit request. It must not silently include screen contents, notifications, passwords, files or unrelated memory.
- `compare_ai_models` sends the same prompt to each configured provider and can incur separate charges at each provider.
- Gemini Live remains the primary live voice transport. The provider hub is for explicit text-model second opinions and comparisons.
- NVIDIA NIM hosted API catalog access is intended for evaluation/prototyping; check current NVIDIA terms and per-model availability before relying on it.

## Limitations

API compatibility and default model availability can change. Users can override model names in the `ask_ai_provider` tool when supported. A configured key does not guarantee quota, access to a particular model, or availability in the user's country.
