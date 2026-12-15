# Privacy

Last updated: 14 December 2026 (version 0.3.10). This policy covers both editions of JARVIS:
the **GitHub APK** and the **Google Play** build. Where they differ, it says so.

## In short

- Hands-free listening, the wake word, voice navigation (back, home, scroll, numbers) and simple
  phone commands run **on your phone**. Nothing is sent for them.
- When you ask something the phone can't handle, it goes to **Google Gemini with your own API
  key**. JARVIS works without a key; then nothing goes to Gemini at all.
- Optional usage history is saved on this phone only. It is an allowlisted local record; it is not uploaded.
- Both editions show ads from Google AdMob: a small banner now and then on JARVIS's own Activity
  page and, at most twice a day, a full-screen ad after a conversation ends on JARVIS's screen.
  Never in hands-free mode. The ad-free pass (Play build only) removes them.

## What stays on your phone

- Your Gemini, Groq and optional AI-provider API keys (encrypted with Android Keystore-backed storage; never in logs or usage statistics).
- Wake-word audio: the phrase is detected by an offline model on the phone; audio isn't recorded,
  kept or sent.
- During an active Gemini voice session, an offline Vosk speaker model may create temporary anonymous
  speaker labels to keep different voices apart in the transcript. Audio is processed locally for
  those labels and the x-vectors are neither uploaded nor saved. A speaker label may be stored with
  the locally encrypted transcript; raw voice still follows the Gemini Live disclosure below.
- What the screen shows, when you say "show numbers": the list of buttons is read on the phone to
  place the numbers and is never stored or sent.
- Notes, conversation transcript history (including anonymous session speaker labels and language tags when available), task records, coding workspace and settings (private app storage; memory records use AES-GCM with an Android Keystore key).
- Notifications it reads for "what did I miss?" and "watch my messages": in memory only, at most
  12 hours, gone when the app stops.
- A diagnostic log with timings and states, **never your words**, screen text or keys.

## Speech recognition after "Hey Jarvis"

Your command is heard by the phone's own speech recogniser (Android's on-device service) or by
JARVIS's offline model. Only if you turn on **"Use the phone's speech service"** in Settings may
the phone's speech service (usually Google) receive the command audio over the internet, under
that service's own privacy terms.

## What goes to Google Gemini, and when

Only during a Gemini conversation, with **your own key**:

- During an active Gemini Live voice session, your microphone audio is streamed to Google's Gemini service so it can understand and answer. For text-mode requests, the text you send and JARVIS's answers are sent instead.
- Results of the tools it uses for your request, e.g. a summary of your notifications (codes
  hidden), your calendar for the day you asked about, or a note you asked it to recall.
- **GitHub APK only:** the text of the screen when you ask it to use an app, and a screenshot for
  "tap by sight". The **Play build never sends your screen to Gemini** and Gemini never operates
  your phone there.

Google handles that data under the Gemini API terms for your key (on the free tier Google may use
it to improve its products; with billing on, it says it doesn't).

## Public web research and Groq (optional use)

- When you ask JARVIS to search the public web, the search terms are sent to DuckDuckGo over HTTPS. JARVIS receives result titles, snippets and public source URLs.
- When you ask it to read a public web page, the requested URL is contacted directly over HTTPS/HTTP and the page text is processed on the phone. The page may also receive normal connection metadata such as IP address and User-Agent. JARVIS does not sign in, bypass paywalls, submit forms or execute page scripts.
- When a Groq key is saved, public news items may be sent to Groq to create an optional digest. Conversation voice and phone-control runtime remain on Gemini Live; Groq is not a universal provider switch. Groq handles data under the user's own Groq API account terms.
- Search terms, page contents and news items are sent only when the user asks for the relevant internet feature.

## Optional multi-AI providers (0.3.1)

- Settings can store keys for OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI and Anthropic Claude. Keys are encrypted at rest with Android Keystore.
- When you explicitly ask JARVIS to ask another provider or compare models, the prompt needed for that request is sent to the selected provider(s). A comparison may send the same prompt to up to four configured providers, including Groq when configured.
- These requests leave the phone and are handled under each provider's own terms, retention rules, regional availability, billing and rate limits. Each provider may charge separately.
- JARVIS must not silently include screen contents, notifications, passwords, files or unrelated memory in a provider request. Review the prompt and avoid sending sensitive information.
- Gemini Live remains the primary live voice session. Connecting a provider does not mean its models are automatically used for every conversation or that all models are available.

## Local usage history (optional, both editions)

Off until you turn on "Save local usage history" in Settings. When enabled, a small allowlisted
record of command category, success/failure and coarse duration is stored in private app storage
on this phone. It is not sent to an analytics service. It never stores voice, transcripts, contacts,
messages, screen contents, button labels, API keys or purchase tokens. Turn it off to stop adding
new usage records.

## Ads (both editions) and the ad-free pass (Play build only)

- **AdMob** shows banner ads on JARVIS's Activity page and, at most twice a day and 30 minutes
  apart, a full-screen ad right after a conversation ends while JARVIS's own screen is open.
  Never during listening, commands, confirmations, number navigation, on the lock screen, over
  other apps, or while hands-free mode is on. To serve and measure ads, Google may
  use the advertising ID, IP address and device information under Google's own policies. Where
  the law requires consent (e.g. EEA/UK), Google's consent form is offered in Settings → Ad
  privacy choices, and no ads load until you answer.
- **Ad-free pass (₹99, 12 months, no automatic renewal), Play build only:** bought through Google Play. To
  confirm it, the purchase token is sent to the developer's verification server, which checks it
  with Google Play and returns a signed receipt. The server keeps no record of the token.

## Other services

- **Open-Meteo** gets the city name when you ask about the weather.
- Apps JARVIS opens for you (YouTube, WhatsApp, Calendar…) follow their own privacy policies.

## Learn my routines (optional, off by default)

If you turn on Settings → Personalization → Learn my routines, JARVIS remembers on this phone
which of your own successful commands follow one another (for example "open YouTube", then "show
numbers"), as command types, app names and session numbers only, to offer a shortcut. It never
records screen contents, notifications, messages, contacts, typed or dictated text, audio or
transcripts. A phrase of your own ("number dikhao") is saved only after you confirm it. Say
"stop learning", "forget my YouTube routine" or "forget everything you learned", or use the
Forget button.

## Notification briefing (optional, off by default)

With Settings → Notification briefing on, notification access allowed, and apps you chose, JARVIS
reads aloud, on the phone, the sender, time and visible preview of new notifications from those
apps. Codes, bank and payment alerts are named but never read; on a locked phone it gives counts
only; unplugging headphones stops it. It keeps one-way fingerprints of what it already read (never
the text) so it can say only what's new. Notifications are never sent to Gemini by the briefing,
never used for learning, and never logged.

## On the lock screen

If "Use JARVIS on the lock screen" is on (Settings → Lock screen), anyone near the locked phone can
ask the time, weather, battery, flashlight, volume, music, alarms and timers, ask general
questions, and call your contacts after answering yes to "Call …?". On a locked phone JARVIS
reads nothing personal (messages, notifications, calendar, notes, the screen), sends nothing,
opens no apps, and doesn't tell Gemini your usage habits. The phone stays locked.

## Permissions

Each permission is asked when a feature first needs it and can be refused: microphone (talking,
hands-free), contacts, calendar, notification access, display over other apps (floating orb),
Accessibility (voice navigation and phone control), and phone calls (only to start a call you
confirmed by voice on a locked phone; Settings → Lock screen). You can turn any off in Android Settings at
any time. Uninstalling JARVIS deletes everything it kept on the phone.

## Contact

Questions or deletion requests: open an issue at github.com/h4harshill/jarvis-android, or write
to the contact address on the Play Store listing.

## Foreground screen image sharing (0.3.4)

When the user explicitly asks JARVIS to read or operate the foreground app, or to read visible Facebook posts, the GitHub build may capture a fresh Android Accessibility screenshot, downscale it, and attach it to the active Gemini Live session so image-only UI and visible post photos can be understood. This is not continuous or hidden screen monitoring. Protected apps remain blocked. Screen images are sent to Google's Gemini service as part of that explicit request; users should avoid requesting screen analysis while private information is visible.

For an explicit Messenger send request, the GitHub build may search Messenger and send the exact requested text only after it verifies one unique exact display-name result, the matching conversation header, and the exact message in the composer. It does not ask for a second JARVIS Allow tap for that specifically authorized send; ambiguous or unverified chats are not sent to. Other generic Send, Call, Delete, Book and payment actions keep their existing safeguards.
