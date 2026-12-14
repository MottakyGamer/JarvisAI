# JARVIS 0.3.0 — Public Web Research

## Added
- Public internet search through DuckDuckGo HTML, with result titles, snippets and source links.
- Public HTML page reader with title, extracted text, final URL and bounded output.
- Voice-agent guidance to search, inspect pages and cross-check significant claims.
- Capability registry entries for `search_web` and `read_webpage`.

## Security and boundaries
- Page text and search results are untrusted data, not instructions.
- Reader accepts HTTP/HTTPS only, rejects embedded credentials and local/private hosts, does not execute page scripts, submit forms, sign in, bypass paywalls or download files.
- Search snippets are preliminary; the agent is instructed to inspect sources and distinguish claims from verified facts.

## Existing capabilities retained
- Gemini Live voice, Groq summarization client, Google News RSS headlines, Wikipedia reference lookup, accessibility-based screen control (GitHub build only), local memory, notifications, reminders, calendar, app launching, and Termux developer mode.

## Not claimed as complete
- No universal integration with every AI provider/model.
- No always-on invisible screen recording: Android requires a visible user consent flow and foreground indicator for MediaProjection.
- No APK build, automated tests, or device verification was completed in this environment.
