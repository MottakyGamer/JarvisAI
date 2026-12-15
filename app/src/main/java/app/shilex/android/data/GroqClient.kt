package app.shilex.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

/** OpenAI-compatible Groq chat-completions client. No key or prompt is persisted here. */
class GroqClient(private val http: OkHttpClient) {
    sealed interface Result {
        data class Answer(val text: String) : Result
        data class Failure(val message: String) : Result
    }

    suspend fun complete(apiKey: String, prompt: String, model: String = DEFAULT_MODEL): Result =
        withContext(Dispatchers.IO) {
            val body = JSONObject()
                .put("model", model)
                .put("messages", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                .put("temperature", 0.3)
                .put("max_tokens", 700)
                .toString()
                .toRequestBody(JSON)
            val request = Request.Builder()
                .url(ENDPOINT)
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(body)
                .build()
            try {
                http.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val message = when (response.code) {
                            401, 403 -> "Groq key rejected. Check the key in Settings."
                            429 -> "Groq quota or rate limit reached. Try again later."
                            else -> "Groq request failed (${response.code})."
                        }
                        return@withContext Result.Failure(message)
                    }
                    val text = runCatching {
                        JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                            .getJSONObject("message").optString("content").trim()
                    }.getOrDefault("")
                    if (text.isBlank()) Result.Failure("Groq returned an empty answer.") else Result.Answer(text)
                }
            } catch (_: IOException) {
                Result.Failure("Cannot reach Groq. Check your internet connection.")
            } catch (_: Exception) {
                Result.Failure("Groq returned an unreadable response.")
            }
        }

    companion object {
        const val DEFAULT_MODEL = "llama-3.3-70b-versatile"
        private const val ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
