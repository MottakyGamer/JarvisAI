# JARVIS 0.3.10 — Keep Phone Control Connected

- The Accessibility service is explicitly available for Android's system binder and remains protected by `BIND_ACCESSIBILITY_SERVICE`.
- Removed the PackageManager disable/restore "kick" from recovery. A disconnected service is never toggled behind the user's back, preserving Android's Accessibility grant.
- The sticky foreground phone-control helper remains visible with a low-priority notification while Accessibility is enabled and the app task is swiped away. The notification and in-app state link to the correct Accessibility settings if Android or an OEM still stops the binding.
- Version 0.3.10 / versionCode 19.

The foreground helper reduces service loss on Recents swipes; Android force-stop actions and device-specific battery/autostart policies remain controlled by the OS and may require user settings. Device-level validation is still required.
