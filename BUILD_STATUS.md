# Build status — JARVIS 0.3.10

- This revision fixes Accessibility loss after a Recents swipe by keeping the sticky foreground helper visible, exposing the service to Android's system binder with the required binding permission, and removing PackageManager component toggling from recovery.
- Local Gradle tests/build are unavailable in this sandbox because no JDK is installed (`JAVA_HOME` is unset and `java` is not on `PATH`). GitHub Actions runs `:app:testGithubDebugUnitTest` and `:app:assembleGithubDebug`, gzips the APK, verifies gzip integrity and the APK SHA-256, and uploads the compressed artifact.
- CI for the current 0.3.10 revision and runtime validation on a phone are pending. Force-stop and OEM battery/autostart policies remain OS-controlled.
- The GitHub debug APK is not release-signed. Only the compressed `.apk.gz` is intended for Google Drive; do not upload the raw APK.
