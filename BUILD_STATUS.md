# Build status — JARVIS 0.3.10

- Accessibility recovery now preserves the user's system grant, makes the accessibility component available to Android's system binder behind `BIND_ACCESSIBILITY_SERVICE`, and keeps a visible sticky foreground helper after a Recents swipe.
- GitHub Actions run `49507650465` passed on commit `993bf25`: `:app:testGithubDebugUnitTest`, `:app:assembleGithubDebug`, gzip integrity/SHA-256 verification, and compressed artifact upload.
- The local environment has no JDK/Android SDK; runtime validation on the affected phone/OEM is still needed. Explicit Force stop and OEM battery/autostart policies remain controlled by Android/device settings.
- The GitHub debug APK is not release-signed. Only the compressed `.apk.gz` is intended for Google Drive; do not upload the raw APK.
