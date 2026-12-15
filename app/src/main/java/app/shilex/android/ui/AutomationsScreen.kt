package app.shilex.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.shilex.android.memory.MemoryRules
import app.shilex.android.memory.MemoryStore
import app.shilex.android.wake.WakePhrase
import app.shilex.android.wake.WakeWordModel

private class Command(val title: String, val examples: String)

private val LOCAL = listOf(
    Command("Volume", "\"ভলিউম ৩০ পার্সেন্ট করো\" · \"ভলিউম বাড়াও\" · \"ফোন মিউট করো\""),
    Command("Music", "\"মিউজিক পজ করো\" · \"পরের গান\" · \"চালু করো\""),
    Command("Flashlight", "\"ফ্ল্যাশলাইট চালু করো\" · \"টর্চ বন্ধ করো\""),
    Command("Open apps", "\"YouTube খোলো\" · \"Calendar খোলো\" · \"Camera চালু করো\""),
    Command("Time, date, battery", "\"এখন কয়টা বাজে?\" · \"আজকের তারিখ কত?\" · \"ব্যাটারি কত?\""),
    Command("Timers and alarms", "\"৫ মিনিটের টাইমার দাও\" · \"সকাল ৬:৩০ এর অ্যালার্ম দাও\""),
    Command("Stop", "\"থামো\" · \"বন্ধ করো\" · \"বাতিল করো\""),
)

private val TASKS = listOf(
    Command("WhatsApp মেসেজ", "\"WhatsApp-এ রাহুলকে বলো, আমি ৭টায় আসব\"। কন্টাক্ট খুঁজে চ্যাট খুলবে ও মেসেজ প্রস্তুত করবে; Android/app confirmation এলে সেটি অনুমোদন করতে হবে।"),
    Command("Messenger মেসেজ", "\"Messenger-এ রাহুলকে বলো, আমি ৭টায় আসব\"। চ্যাট খুলবে, মেসেজ প্রস্তুত করবে; Android/app confirmation এলে অনুমোদন লাগতে পারে।"),
    Command("SMS", "\"রাহুলকে SMS করো, আমি পৌঁছে গেছি\"। মেসেজ প্রস্তুত করবে; Send-এর আগে প্রযোজ্য confirmation থাকবে।"),
    Command("ইমেইল", "\"রাহুলকে ইমেইল করো\"। ইমেইল প্রস্তুত করবে; পাঠানোর আগে প্রযোজ্য confirmation থাকবে।"),
    Command("কন্টাক্ট শেয়ার", "\"রাহুলের নম্বর মামুনকে পাঠাও\"। কন্টাক্ট খুঁজে শেয়ার প্রস্তুত করবে; প্রযোজ্য confirmation লাগবে।"),
    Command("কল", "\"মাকে ফোন করো\"। নম্বর খুঁজে কল প্রস্তুত করবে; কলের permission ও confirmation লাগতে পারে।"),
)

private val SOCIAL = listOf(
    Command("Facebook পোস্ট", "\"Facebook-এ পোস্ট করো: আজকের আপডেট...\"। পোস্ট প্রস্তুত করবে; প্রকাশের আগে প্রযোজ্য confirmation থাকবে।"),
    Command("Instagram পোস্ট", "\"Instagram-এ এই ছবিটা পোস্ট করো\"। অ্যাপ/শেয়ার স্ক্রিন খুলে পোস্ট প্রস্তুত করবে; চূড়ান্ত confirmation লাগতে পারে।"),
    Command("TikTok ভিডিও আপলোড", "\"TikTok-এ এই ভিডিও আপলোড করো\"। TikTok খুলে আপলোড প্রস্তুত করবে; অ্যাপের confirmation লাগতে পারে।"),
    Command("YouTube কমেন্ট", "\"এই ভিডিওতে কমেন্ট করো...\"। কমেন্ট প্রস্তুত করবে; পাঠানোর আগে প্রযোজ্য confirmation থাকবে।"),
    Command("কমেন্টের উত্তর", "\"এই কমেন্টের উত্তর দাও...\"। উত্তর প্রস্তুত করবে; পাঠানোর আগে প্রযোজ্য confirmation থাকবে।"),
)

private val SHOPPING_TRAVEL = listOf(
    Command("Daraz-এ পণ্য খোঁজা", "\"Daraz-এ হেডফোন খুঁজো\"। Daraz/ব্রাউজার খুলে সার্চ করবে; পছন্দ বললে JARVIS ট্যাপ করবে।"),
    Command("দাম তুলনা", "\"এই দুইটা পণ্যের দাম তুলনা করো\"। স্ক্রিন থেকে দাম পড়ে দেখাবে।"),
    Command("Cart-এ যোগ", "\"এটা কার্টে যোগ করো\"। Add to cart ট্যাপ করবে। অর্ডার/পেমেন্ট নিজে করবেন।"),
    Command("বাস/ট্রেন/বিমান টিকিট", "\"ঢাকা থেকে রংপুরের বাস টিকিট খুঁজো\"। অ্যাপ/ওয়েব খুলে খুঁজবে; পেমেন্ট স্ক্রিনে থামবে, পেমেন্ট আপনি নিজে করবেন।"),
    Command("হোটেল বুকিং", "\"কক্সবাজারে হোটেল খুঁজো\"। অপশন দেখাবে; বুকিং/পেমেন্ট আপনি নিজে নিশ্চিত করবেন।"),
    Command("Ride Booking", "\"Uber-এ রাইড খুঁজো\"। রাইড অ্যাপ খুলে এগোবে; পেমেন্ট স্ক্রিনে থামবে।"),
    Command("Google Maps", "\"Google Maps-এ নীলফামারী যাও\"। গন্তব্য খুলে দেবে।"),
)

private val PHONE_FILES_FINANCE = listOf(
    Command("ফোন কন্ট্রোল", "\"Wi-Fi চালু করো\", \"Bluetooth বন্ধ করো\", \"ভলিউম কমাও\", \"ব্রাইটনেস বাড়াও\"।"),
    Command("স্ক্রিনশট", "\"স্ক্রিনশট নাও\"। সরাসরি স্ক্রিনশট নেবে।"),
    Command("ফাইল/ডকুমেন্ট", "\"PDF বানাও\", \"ফাইল খুঁজো\", \"ফাইলের নাম বদলাও\"। বললেই করবে।"),
    Command("খরচ/বাজেট", "\"আজকের খরচ লিখে রাখো\", \"মাসিক বাজেট বানাও\"। হিসাব প্রস্তুত করবে।"),
    Command("বিকাশ/নগদ/পেমেন্ট", "\"বিকাশ খোলো\", \"নগদ খোলো\"। অ্যাপ খুলবে/তথ্য প্রস্তুত করবে; টাকা পাঠানো/পেমেন্ট আপনি নিজে করবেন।"),
)

private val GEMINI_FEATURES = listOf(
    Command("গান/মিউজিক", "\"YouTube Music-এ কেশরিয়া চালাও\""),
    Command("স্ক্রিন বোঝা", "\"আমার স্ক্রিনে কী আছে?\" · \"এটার উত্তর দাও\" — Accessibility চালু থাকতে হবে; কেবল foreground app-এর পড়তে-পারা লেখা দেখবে।"),
    Command("ক্যামেরা Vision", "\"আমার সামনে কী আছে দেখো\" — প্রতিবার নতুন একটি ছবি; সবসময় ভিডিও দেখা নয়।"),
    Command("প্রশ্ন/তথ্য", "আবহাওয়া, তথ্য, ব্যাখ্যা, যেকোনো প্রশ্ন"),
    Command("রিমাইন্ডার", "\"বিকেল ৫টায় ব্যাংকে কল করতে মনে করিয়ে দিও\""),
)

private val AI_FEATURES = listOf(
    Command("AI Provider Hub", "Settings → AI Provider Hub-এ OpenAI, OpenRouter, DeepSeek, Mistral, Together AI, Cerebras, Fireworks AI ও Claude-এর API Key যোগ/পরীক্ষা করুন।"),
    Command("Groq", "Settings → Groq API-তে Key যোগ করুন; Groq Text Client ও Research Summary-র জন্য।"),
    Command("Gemini Live", "মূল Live Voice session; Gemini API Key ও ইন্টারনেট প্রয়োজন।"),
    Command("Ask another AI", "\"OpenAI-কে জিজ্ঞেস করো...\" / \"DeepSeek-কে জিজ্ঞেস করো...\" — Provider Key ও model integration থাকতে হবে।"),
    Command("Compare AI", "\"চারটি AI-এর উত্তর তুলনা করো\" — সর্বোচ্চ চারটি configured provider।"),
)

private val RESEARCH_FEATURES = listOf(
    Command("সাম্প্রতিক খবর", "\"আজকের বাংলাদেশের খবর শোনাও\" — গত ৭ দিনের প্রকাশ-তারিখ যাচাই করা RSS headline; তারিখ না থাকলে current বলে না।"),
    Command("Web Search", "\"ইন্টারনেটে খুঁজে দাও...\" — Public search result ও source link।"),
    Command("Web Reader", "\"এই ওয়েবসাইটের লেখা পড়ে বলো\" — সাধারণ public HTML page; login/paywall/JS-only page নাও পড়তে পারে।"),
    Command("Research", "\"একাধিক উৎসে যাচাই করে বলো\" — উৎসের তারিখ, নাম ও অনিশ্চয়তা উল্লেখ করবে।"),
    Command("Reference", "\"Wikipedia-তে খুঁজে বলো...\" — Reference extract ও source URL।"),
)

private val MEMORY_FEATURES = listOf(
    Command("Local Memory", "\"মনে রাখো...\" · \"আগে কী বলেছিলাম?\" · \"এটা ভুলে যাও\" — এই ফোনের লোকাল স্টোরেজ।"),
    Command("Routine", "\"Good Morning নামে রুটিন বানাও...\" · \"Good Morning চালাও\""),
    Command("Task Recovery", "বন্ধ হয়ে যাওয়া কাজের স্থানীয় recovery তথ্য ও activity log।"),
    Command("Backup", "Encrypted local backup export/import; cloud sync নয়।"),
)

/** What can be done: on the phone, with the user's OK, or with Gemini. */
@Composable
fun AutomationsScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(Modifier.padding(top = 12.dp)) {
            Text("Automations", style = MaterialTheme.typography.headlineSmall)
            Text(
                "\"${WakePhrase.PHRASE}\" বলুন, তারপর কমান্ড দিন। Auto mode-এ প্রতিটি কথার ভাষা আলাদাভাবে শনাক্ত হবে; Banglish-ও Settings থেকে বেছে নিতে পারবেন।",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Routines()
        Group("AI ও ChatGPT-style Assistant", "AI Provider Hub এবং Voice AI-র সেটআপ Settings-এ। প্রতিটি Provider-এর নিজের API Key/limit প্রয়োজন।", Accent, "AI HUB", AI_FEATURES)
        Group("ইন্টারনেট ও Research", "সাম্প্রতিক খবর, ওয়েব সার্চ, পাবলিক ওয়েবপেজ পড়া এবং Reference lookup। তারিখ/উৎস যাচাই ছাড়া পুরোনো খবরকে নতুন বলা হবে না।", Accent, "WEB", RESEARCH_FEATURES)
        Group("Vision ও Screen Understanding", "Camera Vision একবারের snapshot; Screen Reading Android Accessibility-তে যে লেখা দেয় শুধু সেটুকু। অদৃশ্য/অস্পষ্ট জিনিস অনুমান করা যাবে না।", Warning, "VISION", listOf(
            Command("Camera Vision", "\"আমার সামনে কী আছে দেখো\" — ক্যামেরা permission ও Live session লাগবে।"),
            Command("Read other app", "অন্য অ্যাপ সামনে খুলে বলুন: \"আমার স্ক্রিনে কী লেখা আছে?\" — Accessibility চালু থাকতে হবে।"),
            Command("Image-only text", "যে লেখা Accessibility দেয় না, সেটি এই সংস্করণে নিশ্চিতভাবে পড়া যায় না; JARVIS অনুমান করবে না।"),
            Command("Continuous Screen Share", "এখনো Android MediaProjection-এর আলাদা consent flow যুক্ত হয়নি; গোপনে স্ক্রিন দেখা হবে না।"),
        ))
        Group("Memory ও Personal Assistant", "লোকাল মেমরি, রুটিন, টাস্ক জার্নাল ও এনক্রিপ্টেড ব্যাকআপ।", Accent, "LOCAL", MEMORY_FEATURES)
        Group("এই ফোনে", "ইন্টারনেট ছাড়াই কাজ করে এবং আপনার Gemini key ব্যবহার করে না।", Accent, "লোকাল", LOCAL)
        Group("যোগাযোগ", "JARVIS অ্যাপ খুলে মেসেজ প্রস্তুত করতে পারে। Android/app confirmation বা নিরাপত্তা gate এলে সেটি সম্পন্ন করতে ব্যবহারকারীর অনুমতি লাগবে।", Accent, "CONTROLLED", TASKS)
        Group("সোশ্যাল মিডিয়া", "সমর্থিত অ্যাপে UI workflow চেষ্টা করবে; পোস্ট/কমেন্টের আগে প্রয়োজনীয় confirmation থাকবে।", Accent, "CONTROLLED", SOCIAL)
        Group("শপিং ও ভ্রমণ", "আপনি বললেই খুঁজবে ও এগোবে; পেমেন্টের চূড়ান্ত ধাপ আপনি নিজে করবেন।", Warning, "পেমেন্ট আপনি", SHOPPING_TRAVEL)
        Group("ফোন, ফাইল ও পেমেন্ট", "আপনি বললেই ফোন/ফাইল কাজ করবে; টাকা পাঠানো/পেমেন্ট JARVIS নিজে করবে না।", Warning, "পেমেন্ট আপনি", PHONE_FILES_FINANCE)
        Group("Gemini ও Vision দিয়ে", "ইন্টারনেট ও প্রযোজ্য permission লাগবে। Camera snapshot এবং Accessibility screen reading আলাদা সুবিধা।", Warning, "GEMINI", GEMINI_FEATURES)
        Spacer(Modifier.height(8.dp))
    }
}

/** The user's routines: say the name to run them; made by voice ("make a routine called …"). */
@Composable
private fun Routines() {
    val context = LocalContext.current
    val store = remember { MemoryStore(context) }
    var routines by remember { mutableStateOf(store.routines()) }
    LifecycleResumeEffect(Unit) {
        routines = store.routines()
        onPauseOrDispose { }
    }
    Section(null) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("রুটিন", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Text(
            "রুটিনের নাম বললেই ধাপগুলো চলবে। ভয়েসে তৈরি করুন: \"গুড নাইট নামে একটা রুটিন বানাও: সকাল ৬:৩০ এর অ্যালার্ম, আগামিকাল কী আছে বলো\"।",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
        )
        routines.forEach { r ->
            InfoRow(r.name, r.steps.joinToString(" · ")) {
                if (r !== MemoryRules.GOOD_MORNING) {
                    TextButton(onClick = { store.deleteRoutine(r.name).also { routines = store.routines() } }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun Group(title: String, detail: String, color: Color, badge: String, commands: List<Command>) {
    Section(null) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Pill(badge, color)
        }
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
        commands.forEach { InfoRow(it.title, it.examples) }
    }
}
