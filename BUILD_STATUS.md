# Build status — JARVIS 0.3.9

- The local Gradle test command was attempted but this sandbox has no JDK (`JAVA_HOME` is unset and `java` is not on `PATH`).
- The `Build Android APK` GitHub Actions workflow runs `:app:testGithubDebugUnitTest` and `:app:assembleGithubDebug`, then gzips the APK, checks gzip integrity, and verifies that decompression reproduces the APK SHA-256.
- GitHub Actions and device verification for this source revision are pending. In particular, Accessibility rebinding, Messenger send verification, Camera2 focus/auto-flash behavior, Facebook image-only reading, and live speaker attribution need runtime/device testing.
- The GitHub debug APK is not a release-signed build. Only its compressed `.apk.gz` artifact is intended for Google Drive; do not upload the raw APK.
