# JARVIS 0.2.9

## Added
- `read_latest_news`: fetches live headlines and short descriptions from Google News RSS, with optional topic and region filters.
- News digest is returned to Gemini Live for spoken delivery in the user's conversation language.
- When a Groq key is configured, Groq can produce a concise digest of the fetched public news items; raw headlines and source links remain included for traceability. If Groq is unavailable or not configured, JARVIS falls back to the fetched headlines.
- `lookup_reference`: searches Wikipedia (Bangla first, English fallback) for general background topics and returns a short extract plus source URL.
- Settings now explains live internet research and the actual Groq news-digest role; Privacy text discloses public-news content sent to Groq when configured.

## Constraints
- This is internet-backed news retrieval, not a general-purpose browser automation engine. General web search still opens browser results.
- Continuous screen capture is not enabled. Android requires a visible MediaProjection consent flow and a foreground indicator; JARVIS must not capture the screen invisibly or claim it can watch every screen continuously.
- Build and device verification remain pending until Gradle 8.14.3 and Android SDK/NDK can be provisioned.

## 0.3.0 — Public web research tools
- Added `search_web`: on-device public web search via DuckDuckGo HTML, returning result titles, snippets and source URLs without requiring a search API key.
- Added `read_webpage`: reads text from ordinary public HTML pages, reports the final source URL, rejects non-HTTP(S), credential-bearing and local/private host URLs, and does not execute scripts or interact with forms.
- Registered both tools in the capability allowlist and updated voice instructions to search, inspect sources and cross-check important claims.
- Bumped Android versionCode to 9 and versionName to 0.3.0.
- Limitations: search provider markup can change; pages requiring JavaScript, login, subscription or anti-bot verification may not be readable. This does not make every AI provider available; each provider still needs its own supported integration and user-supplied credentials.
