# JARVIS Android — সোর্স অডিট ও পরিবর্তন রিপোর্ট

**Working version:** 0.3.1 (versionCode 10)  
**Audit input:** `JARVIS-0.3.0-IRONMAN-WEB-RESEARCH-SOURCE.zip`  
**Project root:** `jarvis-v3/`

## সোর্সে আগে থেকেই পাওয়া ফিচার

- Gemini Live WebSocket voice session এবং model discovery.
- Android Accessibility service দিয়ে accessible screen text পড়া, tap, type, scroll ও global navigation.
- On-demand screenshot এবং visual target selection.
- Floating orb, voice foreground service, wake phrase/local speech paths.
- Local memory, routines/habits, task journal/recovery, reminders, notifications এবং diagnostics.
- Termux bridge; আলাদা Termux Coding Mode switch এবং command approval.
- App launch, calls/messages, calendar, files, media, weather, maps, device controls, camera vision ইত্যাদির tool families.
- Groq API key vault, validation client এবং text-completions client.
- Google News RSS headlines এবং Wikipedia reference lookup.
- Existing Iron Man-inspired HUD/Arc Reactor visual interface.

## এই সংস্করণে নতুন পরিবর্তন

- `search_web`: DuckDuckGo public HTML search থেকে title, snippet এবং source URL ফেরত দেয়; আলাদা search API key লাগে না.
- `read_webpage`: সাধারণ public HTML page থেকে title, readable text এবং final URL বের করে.
- Search ও page-reading tools `ToolRunner`-এ register করা হয়েছে এবং `Capabilities` allowlist-এ যোগ হয়েছে.
- Voice instructions আপডেট: search result-কে preliminary ধরে relevant page পড়া, গুরুত্বপূর্ণ তথ্য cross-check করা এবং source URL উল্লেখ করা.
- Settings UI-তে নতুন web research সীমাবদ্ধতা ব্যাখ্যা করা হয়েছে.
- Version `0.3.0`, versionCode `9`.

## Security / privacy boundaries

- Web page text ও search result untrusted content; এগুলোকে instruction হিসেবে মানা যাবে না.
- Page reader HTTP/HTTPS ছাড়া অন্য scheme, embedded username/password এবং localhost/private/link-local host reject করে.
- Page scripts execute করে না; login, form submission, paywall bypass, file download বা anti-bot bypass করে না.
- News content Groq-এ পাঠানো হয় কেবল Groq key সংরক্ষিত থাকলে; Gemini Live-এ user request অনুযায়ী voice session-এর তথ্য যায়.
- Gemini/Groq key Android Keystore-backed encrypted vault-এ রাখা হয়; source-এ hard-coded API key পাওয়া যায়নি.

## সীমাবদ্ধতা — সম্পূর্ণ হয়েছে বলে দাবি করা হচ্ছে না

- সব AI provider/model একসঙ্গে স্বয়ংক্রিয়ভাবে যুক্ত নয়. 0.3.1-এ আটটি optional provider adapter এবং Groq integration যোগ হয়েছে; নতুন provider যোগ করতে আলাদা API compatibility, key management, privacy review ও testing লাগবে.
- Groq বর্তমানে news summarization-এর optional path; Gemini Live-ই primary real-time voice/tool runtime. Groq এখনো সম্পূর্ণ general task-planner fallback নয়.
- Continuous MediaProjection screen streaming implement করা নেই. Accessibility screen reading ও on-demand screenshot আছে. Android screen capture-এর জন্য user-visible system consent এবং foreground notification/service প্রয়োজন.
- Search provider-এর HTML markup বদলালে `search_web` ভেঙে যেতে পারে. JavaScript-only, login-gated, subscription/paywall বা anti-bot page পড়া নাও যেতে পারে.
- `minSdk = 29` (Android 10); সব Android version/device সমর্থিত নয়. ফোনভেদে OEM background restrictions, Accessibility, microphone ও overlay আচরণ আলাদা হতে পারে.
- AI agent সব অ্যাপের সব কাজ করতে পারে না; banking/OTP/password/payment ও Android-protected screens-এ নিরাপদ user handover দরকার.

## Verification status

- Input ZIP integrity পরীক্ষা ও extraction সফল.
- Project source inventory করা হয়েছে; main source tree-তে 230 files.
- Android manifest ও existing XML well-formedness-এর পূর্ববর্তী audit record আছে.
- নতুন WebTools Kotlin source-এ parser-level syntax pass হিসেবে Kotlin compiler চালানো হয়েছে; full type-check হয়নি কারণ Android/OkHttp/Coroutines dependencies classpath-এ নেই.
- `./gradlew :app:compileGithubDebugKotlin --no-daemon` চেষ্টা করা হয়েছে, কিন্তু `services.gradle.org` DNS `UnknownHostException`-এ wrapper download ব্যর্থ.
- Android SDK/NDK configured নয়; Gradle build, unit tests, APK packaging এবং physical-device test সম্পন্ন হয়নি.
- তাই এই ZIP হলো updated source code, **installable APK নয়**; compile success দাবি করা হচ্ছে না.


## সংযোজন — JARVIS 0.3.1 Multi-AI Provider Hub

- Settings-এ AI Provider Hub যোগ হয়েছে: OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI ও Anthropic Claude। প্রতিটি key save করার আগে ছোট request দিয়ে যাচাই করা হয় এবং Android Keystore-backed KeyVault-এ encrypted থাকে।
- OpenAI-compatible Chat Completions API এবং Anthropic Messages API-এর পৃথক request adapter যোগ হয়েছে।
- Voice tool registry-তে `ask_ai_provider`, `compare_ai_models`, `ai_provider_status` যোগ হয়েছে; এগুলো capability gate-এর মধ্য দিয়ে চলে।
- `compare_ai_models` সর্বোচ্চ চারটি configured provider-এ একই user-requested prompt পাঠায়; Groq configured থাকলে সেটিও অন্তর্ভুক্ত হতে পারে। এটি আলাদা provider billing/quota ব্যবহার করতে পারে।
- Provider-এ prompt পাঠানোর সময় screen text, notification, password বা unrelated memory নীরবে পাঠানো নিষিদ্ধ—এ নির্দেশনা tool description ও provider docs-এ যোগ হয়েছে।
- নতুন provider adapter unit test যোগ হয়েছে, তবে Gradle download DNS ব্যর্থ হওয়ায় test run হয়নি।
- Gemini Live এখনো real-time voice session; নতুন hub হলো optional second-opinion ও multi-model comparison, সব AI service-এর unlimited/universal access নয়।
- Version `0.3.1`, versionCode `10`।
- `./gradlew testGithubDebugUnitTest --no-daemon` আবার চেষ্টা করা হয়েছে; `services.gradle.org` DNS `UnknownHostException`-এ Gradle wrapper download ব্যর্থ। তাই compile, unit test, APK build ও device verification হয়নি।
