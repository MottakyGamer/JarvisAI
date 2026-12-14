package app.shilex.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Public, user-keyed model providers. Keys are stored only by KeyVault (Android Keystore). */
enum class AiProvider(
    val title: String,
    val keySlot: String,
    val endpoint: String,
    val defaultModel: String,
    val keyUrl: String,
    val anthropic: Boolean = false,
) {
    OPENAI("OpenAI", KeyVault.OPENAI_KEY, "https://api.openai.com/v1/chat/completions", "gpt-4.1-mini", "https://platform.openai.com/api-keys"),
    OPENROUTER("OpenRouter", KeyVault.OPENROUTER_KEY, "https://openrouter.ai/api/v1/chat/completions", "openai/gpt-4.1-mini", "https://openrouter.ai/keys"),
    DEEPSEEK("DeepSeek", KeyVault.DEEPSEEK_KEY, "https://api.deepseek.com/chat/completions", "deepseek-chat", "https://platform.deepseek.com/api_keys"),
    MISTRAL("Mistral", KeyVault.MISTRAL_KEY, "https://api.mistral.ai/v1/chat/completions", "mistral-small-latest", "https://console.mistral.ai/api-keys"),
    TOGETHER("Together AI", KeyVault.TOGETHER_KEY, "https://api.together.xyz/v1/chat/completions", "meta-llama/Llama-3.3-70B-Instruct-Turbo", "https://api.together.ai/settings/api-keys"),
    CEREBRAS("Cerebras", KeyVault.CEREBRAS_KEY, "https://api.cerebras.ai/v1/chat/completions", "llama-3.3-70b", "https://cloud.cerebras.ai/"),
    FIREWORKS("Fireworks AI", KeyVault.FIREWORKS_KEY, "https://api.fireworks.ai/inference/v1/chat/completions", "accounts/fireworks/models/llama-v3p3-70b-instruct", "https://fireworks.ai/account/api-keys"),
    ANTHROPIC("Anthropic Claude", KeyVault.ANTHROPIC_KEY, "https://api.anthropic.com/v1/messages", "claude-3-5-haiku-latest", "https://console.anthropic.com/settings/keys", true),
    NVIDIA_NIM("NVIDIA NIM", KeyVault.NVIDIA_NIM_KEY, "https://integrate.api.nvidia.com/v1/chat/completions", "meta/llama-3.1-8b-instruct", "https://build.nvidia.com/"),
}

/** A single adapter for OpenAI-compatible APIs plus Anthropic's Messages API. */
class AiProviderClient(private val http: OkHttpClient) {
    sealed interface Result {
        data class Answer(val text: String, val provider: AiProvider, val model: String) : Result
        data class Failure(val provider: AiProvider, val message: String) : Result
    }

    suspend fun complete(
        provider: AiProvider,
        apiKey: String,
        prompt: String,
        model: String = provider.defaultModel,
        system: String = "You are JARVIS, a precise and helpful assistant. Reply in the user's language. Never invent sources or claim an action succeeded unless verified.",
    ): Result = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.Failure(provider, "${provider.title} API key is missing.")
        if (prompt.isBlank()) return@withContext Result.Failure(provider, "The request is empty.")
        val payload = if (provider.anthropic) {
            JSONObject().put("model", model).put("max_tokens", 1200)
                .put("system", system)
                .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        } else {
            JSONObject().put("model", model).put("temperature", 0.25).put("max_tokens", 1200)
                .put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", prompt)))
        }
        val requestBody = payload.toString().toRequestBody(JSON)
        val builder = Request.Builder().url(provider.endpoint).header("Content-Type", "application/json")
            .header("Authorization", "Bearer $apiKey").post(requestBody)
        if (provider.anthropic) {
            builder.removeHeader("Authorization")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
        }
        try {
            http.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty().take(1_000_000)
                if (!response.isSuccessful) {
                    val reason = when (response.code) {
                        401, 403 -> "API key rejected. Check the key in JARVIS Settings."
                        402, 429 -> "Quota, billing or rate limit reached. Try another configured provider or retry later."
                        404 -> "Model or endpoint not found. Check the selected model name."
                        400 -> "The provider rejected the request or model settings."
                        else -> "Provider request failed (HTTP ${response.code})."
                    }
                    return@withContext Result.Failure(provider, reason)
                }
                val json = JSONObject(raw)
                val answer = if (provider.anthropic) {
                    val content = json.optJSONArray("content") ?: JSONArray()
                    (0 until content.length()).mapNotNull { content.optJSONObject(it)?.takeIf { b -> b.optString("type") == "text" }?.optString("text") }
                        .joinToString("\n").trim()
                } else {
                    json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim().orEmpty()
                }
                if (answer.isBlank()) Result.Failure(provider, "${provider.title} returned an empty answer.")
                else Result.Answer(answer, provider, model)
            }
        } catch (_: IOException) {
            Result.Failure(provider, "Cannot reach ${provider.title}. Check internet access.")
        } catch (_: Exception) {
            Result.Failure(provider, "${provider.title} returned an unreadable response.")
        }
    }

    companion object { private val JSON = "application/json; charset=utf-8".toMediaType() }
}

/** Deterministic provider fallback order. It never silently changes the user's chosen primary. */
object AiProviderFallback {
    fun configured(vault: KeyVault, preferred: AiProvider? = null): List<Pair<AiProvider, String>> {
        val ordered = listOfNotNull(preferred) + AiProvider.entries.filter { it != preferred }
        return ordered.distinct().mapNotNull { provider -> vault.read(provider.keySlot)?.takeIf(String::isNotBlank)?.let { provider to it } }
    }
}
