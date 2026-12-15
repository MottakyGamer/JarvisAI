package app.shilex.android.local

/** A spoken yes or no to a question JARVIS asked, in English, Hindi/Hinglish and Bangla/Banglish. Pure; unit-tested. */
object YesNo {
    fun yes(said: String): Boolean {
        val raw = said.trim()
        return YES_LATIN.matches(clean(said)) || YES_BN.matches(raw)
    }

    fun no(said: String): Boolean {
        val raw = said.trim()
        return NO_LATIN.matches(clean(said)) || NO_BN.matches(raw)
    }

    private fun clean(said: String) =
        HindiWords.latin(said).lowercase().replace("हाँ", "haan").replace("हां", "haan").replace("नहीं", "nahi")
            .replace(Regex("[^a-z ]"), " ").replace(Regex("\\s+"), " ").trim()

    private val YES_LATIN = Regex(
        "^(yes|yeah|yep|yup|ya|haan|han|haa|ha|haanji|haan ji|ji|ji haan|ok|okay|sure|please|yes please|do it|" +
            "turn it on|switch it on|on karo|chalu karo|kar do|karo|haan karo|haan kar do|theek hai|thik hai|" +
            "hmm|hum|achha|accha|thik ache|thik ase|pathao|pathiye dao|patao|send koro|send karo|koro|kore dao|" +
            "call koro|call karo|haan pathao|ha pathao|post koro|confirm koro|book koro)$",
    )
    private val NO_LATIN = Regex("^(no|nope|nah|nahi|nahin|na|mat karo|rehne do|rahne do|no thanks|cancel|don t|dont|" +
        "thamo|bandho koro|bondho koro|batil koro|batil|darao|lagbe na|dorkar nei|cancel koro)$")

    private val YES_BN = Regex(
        "^(হ্যাঁ|হ্যা|জি|জি হ্যাঁ|ঠিক আছে|আচ্ছা|ওকে|পাঠাও|পাঠিয়ে দাও|পাঠান|কল করো|করো|করে দাও|সেন্ড করো|হ্যাঁ করো|হ্যাঁ পাঠাও|পোস্ট করো|কনফার্ম করো|বুক করো|সেভ করো)$",
    )
    private val NO_BN = Regex(
        "^(না|না না|থামো|থামাও|বন্ধ করো|বাতিল করো|বাতিল|দাঁড়াও|দরকার নেই|লাগবে না|ক্যানসেল|ক্যানসেল করো)$",
    )
}
