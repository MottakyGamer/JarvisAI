# JARVIS 0.3.7 — Facebook Feed & Accessibility Recovery

- Added `read_facebook_feed`: reads only currently visible Facebook/Facebook Lite feed or post content using the user's enabled Android Accessibility service; can attach a fresh screenshot to the active Gemini session for visual interpretation.
- Added voice instructions to summarize visible Facebook posts, scroll and read subsequent visible items, preserve visible dates, and cross-check claims against independent news sources. Facebook posts are treated as unverified user-generated content.
- Improved ControlKeepAlive task-removal handling: when the user has already enabled Accessibility, JARVIS rechecks service state, requests supported recovery, and refreshes its foreground notification.
- Kept Android's consent model: the app cannot silently enable or re-grant Accessibility if the user or OS turns it off. OEM Autostart/background restrictions may still require the user to allow JARVIS to run in the background.
- Version bumped to 0.3.7 (versionCode 16).

## Validation

- ZIP integrity and source inventory checks are run on the delivered archive.
- Full Android Gradle compilation, APK build, and device verification require a configured Android SDK and a working Gradle distribution download; they must not be inferred from source-level checks.
