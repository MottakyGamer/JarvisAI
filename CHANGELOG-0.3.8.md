# JARVIS 0.3.8 — Facebook Visual + Hands-free Feed Reader

- Added `listen_facebook_feed`: reads visible Facebook/Facebook Lite feed pages aloud using JARVIS voice, scrolls to subsequent visible pages, and stops at a configurable limit (1–8 pages) or when the user stops the control session.
- Existing `read_facebook_feed` continues to attach a fresh screenshot to Gemini when supported, so image-only visible content can be interpreted together with Accessibility text.
- Feed reading is limited to content actually visible while Facebook is foregrounded. It does not scrape hidden/background/private content or bypass login, app restrictions, or Android permissions. To work hands-free while the user does other tasks, Facebook must remain foregrounded; switching to another app pauses/ends reading.
- Registered the new tool in the capability allowlist.
- Consequential Accessibility taps require the one-time physical JARVIS Allow card; a spoken request authorizes preparation, not bypassing the final tap.
- Version 0.3.8 / versionCode 17.

## Validation
- Source-level checks and ZIP integrity only. A successful Gradle compile/APK build or device test must not be inferred unless run in a configured Android SDK/Gradle environment.
