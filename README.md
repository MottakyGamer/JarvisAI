# JARVIS for Android

A voice assistant for your Android phone that talks in **Bangla, English, Banglish, Hindi and Hinglish**, uses your
apps for you, and **asks before anything risky**. It runs on Google Gemini with **your own free
API key**: no account, no subscription, no other AI app needed.

> **Download:** the latest signed APK is on the [Releases](../../releases) page.
> Install steps: [INSTALL.md](INSTALL.md).

## What it can do

- **Talk:** tap the floating orb over any app (or open JARVIS) and speak; double-tap to type.
  Interrupt it any time by talking over it or waving a hand over the phone.
- **Your messages:** "What did I miss?" (people first, codes hidden, scam links flagged),
  "keep an eye on my messages" (it says only *who* messaged, never *what*), and hands-free
  replies: it reads your reply back and sends only after **you** say "yes" / "haan".
- **Calls, WhatsApp, SMS, email:** opens the right app with everything filled in; you tap
  Send or Call.
- **Calendar:** "what's on today?", "add a meeting tomorrow at 4" (you tap Save).
- **Memory and routines:** "remember I parked on level 2", "good morning" (time, weather,
  messages, calendar), or make your own routine by voice.
- **Use any app** (with Phone control on): reads the screen, taps, types and scrolls; can tap
  image-only buttons by looking at the screen.
- **Phone basics:** alarms, timers, reminders, music, volume, flashlight, weather and web search.
- **Internet research:** fetches current headlines from Google News RSS and reads a short digest aloud; general background topics can be looked up on Wikipedia with a source link.
- **Multi-AI second opinions:** optionally connect OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI and Anthropic Claude in Settings. Ask a named provider for a second opinion or compare up to four configured providers; each uses your own API key and billing/quota.
- **Groq (optional):** Groq can summarize fetched public news and participate in multi-model comparisons when configured. Gemini Live remains the real-time voice session.

## Safety rules (in code, not just in the AI's instructions)

- It **never pays**, types a PIN, password or OTP, or opens banking, UPI, password-manager,
  Play Store or Settings apps. At those steps it shows a **"Your turn"** card and waits for you.
- Generic Send, Call, Delete, Book and similar actions show an **Allow** card. An explicit Messenger send is the narrow exception: JARVIS verifies one exact recipient and the message, sends once, and stops if the chat is ambiguous.
- Text from other people (screens, messages, emails, invites) can't make it act. Consequential actions need your tap; the only send exception is a direct Messenger request that passes the exact-recipient, header, composer and visible-send checks described above.
- Memory refuses anything that looks like a password, PIN, OTP or card number.

See [PRIVACY.md](PRIVACY.md) for exactly what leaves the phone.

## What you need

- Android 10 or newer (Android 11+ for "tap by sight").
- A **Gemini API key** from [Google AI Studio](https://aistudio.google.com/apikey). Groq and other text-model provider keys are optional and can be added in Settings → AI Provider Hub. Each provider requires its own account/key and may have separate charges, quotas and regional availability.
  The free tier has daily limits; on the free tier Google may use requests to improve its
  products. Turning on billing for your key raises the limits and stops that.

## Build it yourself

Requirements: JDK 17 and the Android SDK (platform 36, NDK 27.0.12077973, CMake 3.22.1).

```bash
./gradlew :app:testGithubDebugUnitTest   # unit tests for the GitHub flavor
./gradlew :app:assembleGithubDebug       # app/build/outputs/apk/github/debug/app-github-debug.apk
```

The source package includes the offline Vosk speech model. If a source package does not bundle
it, Gradle downloads the model and checks its pinned SHA-256. Release builds are signed only
when `SHILEX_KEYSTORE` and `SHILEX_KEYSTORE_PASSWORD` are provided; otherwise the release APK
is unsigned.

Pushes to `main` or `arena/**` also run the **Build Android APK** GitHub Actions workflow.
It runs the GitHub-flavor unit tests and stores a gzip-compressed GitHub debug APK as a downloadable
artifact for 14 days (`gzip -d JARVIS-0.3.10-GITHUB-DEBUG.apk.gz` to install). This CI APK is signed with the runner's debug key, not a release key;
installing it over an APK signed with another key may require uninstalling the older app first.

The "Hey Jarvis" wake word is **not included**: the only available model is licensed for
non-commercial use. Without it the app simply hides the wake word; see
[app/src/debug/assets/wake/README.md](app/src/debug/assets/wake/README.md).

## Licence

[GNU GPL v3.0 or later](LICENSE): you may use, study, change and share JARVIS, even
commercially, but if you share a changed version you must publish its full source code under
the same licence. Third-party parts and their licences: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

JARVIS is an independent hobby project. It is not affiliated with or endorsed by Google,
WhatsApp, Marvel or any other company named here.

## Version 0.2.9 internet research and provider setup

`read_latest_news` fetches Google News RSS headlines; `lookup_reference` searches Wikipedia (Bangla first, then English). Gemini Live receives the retrieved results and speaks them in the conversation language. When a Groq key is configured, `GroqClient` can summarize the public news items; general phone-task planning is not yet routed through Groq. Screen observation uses Accessibility node reading and on-demand screenshots; continuous MediaProjection screen sharing is not implemented. Build and device verification are pending; see `BUILD_STATUS.md`.

## Version 0.2.6 local recovery foundation

This source package adds a safe local task-recovery policy. Interrupted tasks are paused for review and never replayed automatically. A user decision is required before a paused task can be re-queued. See `CHANGELOG-0.2.6.md` and `BUILD_STATUS.md` for the exact implementation boundary.


## Version 0.2.7 recovery and Termux coding
Settings includes a local task-recovery review section. Re-queue does not run work automatically. When Termux Coding Mode is enabled, voice requests can propose a Termux command; JARVIS displays the exact command and waits for a physical Allow tap. The result is stored locally and can be checked by execution ID. Termux must be installed and configured for external RUN_COMMAND requests.

### Public web research (0.3.0)
- `search_web` searches the public web and returns titles, snippets and source URLs.
- `read_webpage` extracts readable text from ordinary public HTML pages.
- For news, `read_latest_news` continues to use Google News RSS; reference topics use Wikipedia.
- Search snippets are not authoritative; the assistant should inspect and cross-check sources.
- Pages that require login, JavaScript execution, paywall access or anti-bot challenges may not be readable.


## Version 0.3.1 multi-AI provider hub

Settings now supports optional API-key setup and connection checks for OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI and Anthropic Claude. Voice tools `ask_ai_provider` and `compare_ai_models` provide explicit second opinions and multi-model comparisons; `ai_provider_status` reports configured providers without revealing keys. Keys are encrypted using Android Keystore. Provider requests leave the phone and use each provider's own billing, quota and data policies. Gemini Live remains the real-time voice interface. See [AI_PROVIDER_HUB.md](AI_PROVIDER_HUB.md) and [PRIVACY.md](PRIVACY.md).


## Version 0.3.2 device feedback fixes

- Auto language now follows each individual turn; Banglish is a separate Roman-script Bangla style, not Hindi/Hinglish.
- Vision responses must be grounded only in the latest camera snapshot; camera vision is not continuous.
- Screen Understanding has a separate Home status shortcut and longer Accessibility text extraction for readable app text.
- Current-news feed filters out undated stories and items older than seven days.
- Automations now visibly lists AI providers, web research, vision, screen reading, memory, recovery and backup features.
- Sensitive outgoing actions still obey Android/app confirmation gates; no permission or payment security is bypassed.
- See `CHANGELOG-0.3.2.md`, `DEVICE_FEEDBACK_FIXES_0.3.2_BN.md` and `BUILD_STATUS.md`.
