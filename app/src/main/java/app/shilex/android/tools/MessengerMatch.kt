package app.shilex.android.tools

import java.text.Normalizer
import java.util.Locale

/** Conservative string rules for matching a named Messenger result to the user's exact name. */
object MessengerMatch {
    /** A search row may append an online status or username; use only its leading display name. */
    fun primaryName(label: String): String = label.trim()
        .lineSequence().firstOrNull().orEmpty()
        .substringBefore(" · ").substringBefore(" • ").substringBefore(" — ")
        .substringBefore(" | ").trim()

    /** Exact normalized match only: "Alex Smith" must not select "Alex Smith Jr". */
    fun isExactRecipient(label: String, requested: String): Boolean {
        val expected = normalize(requested)
        return expected.isNotEmpty() && normalize(primaryName(label)) == expected
    }

    fun normalize(value: String): String = Normalizer.normalize(value.trim(), Normalizer.Form.NFKD)
        .lowercase(Locale.ROOT)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[\\p{Punct}\\s]+"), " ")
        .trim()

    fun isSearchLabel(label: String, hint: String, viewId: String): Boolean {
        val text = "$label $hint $viewId".lowercase(Locale.ROOT)
        return "search" in text || "খুঁজ" in text || "खोज" in text
    }

    fun isSearchButton(label: String, viewId: String): Boolean {
        val normalized = normalize(label)
        val id = viewId.substringAfterLast('/').lowercase(Locale.ROOT).replace('_', ' ')
        return normalized in setOf("search", "search messenger", "search people", "খুঁজুন", "खोजें") ||
            id in setOf("search", "search button", "search icon")
    }
}
