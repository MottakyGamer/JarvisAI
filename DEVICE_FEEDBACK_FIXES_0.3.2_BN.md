# JARVIS 0.3.2 — ডিভাইস টেস্টের সংশোধন

## ব্যবহারকারীর রিপোর্ট থেকে পাওয়া সমস্যা
1. ইংরেজিতে বললেও বাংলা উত্তর; Banglish সঠিকভাবে বোঝা/উত্তর না দেওয়া।
2. অন্য অ্যাপের স্ক্রিন/ChatGPT-এর লেখা সম্পূর্ণ পড়তে না পারা।
3. Vision Mode-এ সামনে নেই এমন বস্তু/বই আছে বলে ভুল বর্ণনা।
4. Messenger/অন্যান্য Send action-এ পুনরাবৃত্ত confirmation/tap।
5. News-এ ২০২৩ সালের মতো পুরোনো খবরকে নতুন হিসেবে বলা।
6. Automation ও AI Provider ফিচার UI-তে সহজে দেখা যায় না।

## এই সোর্সে করা পরিবর্তন
- Auto language default নতুন ইনস্টলে `auto`; প্রতিটি turn-এ ভাষা বদলালে সঙ্গে সঙ্গে উত্তর-ভাষা বদলাতে system instruction যোগ।
- Banglish-কে Hindi/Hinglish থেকে আলাদা `banglish` reply style হিসেবে Settings list-এ যোগ। Banglish মানে Roman letters-এ Bangla + natural English mix।
- Camera vision request context image-এর ঠিক আগে live session-এ পাঠানো হয়; one-shot snapshot এবং strict visual grounding বাধ্যতামূলক: ছবিতে দেখা যায় না এমন বস্তু/লেখা অনুমান করা যাবে না। Camera Vision toggle OFF হলে camera tool capture করবে না।
- Screen Reading-এর Home UI status row যোগ; Accessibility settings-এ সরাসরি যাওয়ার বোতাম। Camera Vision ও Screen Understanding-কে আলাদা দেখানো হয়েছে।
- Accessibility screen reader-এর text limit 70 থেকে 420 characters এবং element count 60 থেকে 100 করা হয়েছে, যাতে দীর্ঘ ChatGPT/অন্যান্য অ্যাপের লেখা বেশি অংশে পড়া যায়। Password field-এর content গোপন থাকবে।
- News RSS থেকে শুধু parseable publication date-যুক্ত, গত ৭ দিনের মধ্যে প্রকাশিত, ভবিষ্যৎ-তারিখে ভুল নয় এমন খবর রাখা হয়; newest-first sort। পুরোনো/তারিখহীন খবরকে বর্তমান হিসেবে দেখায় না।
- Automations screen-এ AI Provider Hub, Groq, Gemini Live, Ask AI, Compare AI, Web Search, Web Reader, News, Research, Reference, Vision, Screen Reading, Memory, Recovery ও Backup-এর আলাদা visible group যোগ।
- Messenger/social/send UI copy সংশোধন: Android/app confirmation বা safety gate থাকলে তা এড়িয়ে যাওয়া হবে না।
- Version 0.3.2 / versionCode 11।

## নিরাপত্তা
- Android Accessibility/Camera permission নিজে থেকে grant করা যায় না।
- Message/post/send-এর sensitive confirmation bypass করা হয়নি। Android app/system confirmation লাগলে user approval প্রয়োজন।
- Camera vision continuously record করে না; প্রতিবার command-এ একবার snapshot নেয়।
- Screen Reading শুধু foreground app-এর Accessibility node-এ প্রকাশিত text পড়তে পারে; image-only বা protected content নিশ্চিতভাবে পড়তে পারে না।

## যাচাইয়ের অবস্থা
- Languages.kt standalone Kotlin compilation: PASS.
- Main XML resources parse: PASS (10 files).
- Changed Kotlin files coarse delimiter check: PASS (10 files; ControlRules excluded due pre-existing regex false positive).
- Gradle tests/build: NOT RUN — wrapper could not download Gradle 8.14.3 because `services.gradle.org` DNS returned `UnknownHostException`.
- Android SDK/NDK not configured in this environment; no APK built and no device verification performed for 0.3.2.
