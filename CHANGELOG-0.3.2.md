# JARVIS 0.3.2 — Device feedback fixes

## User-reported device issues addressed in source
- Language switching: Auto mode now explicitly follows the language used in each individual turn; Bengali preference no longer instructs the model to answer every English utterance in Bengali. Added a distinct Banglish output style (Bangla written in Latin letters), separate from Hindi/Hinglish.
- Vision grounding: camera context is sent immediately before its matching image; camera tool and system instructions require answers to be grounded only in the latest captured image. The assistant must say when a subject/text is absent, blurred, dark, occluded or unreadable, and must not invent objects. Camera vision is explicitly a one-shot snapshot, not continuous video.
- Camera Vision now checks the Home-screen Vision Mode toggle before capturing.
- News freshness: RSS stories without a parseable publication date, older than seven days, or implausibly future-dated are excluded; remaining stories are sorted newest-first. If no recent dated stories remain, JARVIS reports that instead of presenting old stories as current.
- Automations screen now exposes AI Provider Hub, Groq, Gemini Live, AI compare, web research, news, camera vision, screen understanding, local memory, recovery and backup features with accurate setup/permission limits.
- Home screen now has a separate Screen Understanding status row that links to Android Accessibility settings, distinct from Camera Vision.
- Corrected automation copy so it does not promise that every message/post is sent without any confirmation. Android/app safety gates remain in place.

## Version
- versionName: 0.3.2
- versionCode: 11

## Validation
- Source-level checks and ZIP integrity only. Full Gradle compilation, unit tests, APK build and real-device verification must be run in an Android SDK/Gradle environment. This package is source, not an APK.
