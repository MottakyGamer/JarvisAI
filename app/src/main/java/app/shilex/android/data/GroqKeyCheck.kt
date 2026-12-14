package app.shilex.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Validates a Groq key without sending conversation content. */
suspend fun checkGroqKey(http: OkHttpClient, key: String): KeyCheckResult =
    withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/models")
            .header("Authorization", "Bearer $key")
            .get()
            .build()
        try {
            http.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> KeyCheckResult.Ok
                    response.code == 401 || response.code == 403 -> KeyCheckResult.Problem("Groq key rejected. Check the key and try again.")
                    response.code == 429 -> KeyCheckResult.Problem("Groq rate limit or quota reached. Check your Groq account and retry later.")
                    else -> KeyCheckResult.Problem("Groq did not accept the request (${response.code}). Try again.")
                }
            }
        } catch (_: IOException) {
            KeyCheckResult.Problem("Cannot reach Groq. Check your internet connection and try again.")
        }
    }
