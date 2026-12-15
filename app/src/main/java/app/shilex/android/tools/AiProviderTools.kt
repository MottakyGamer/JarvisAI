package app.shilex.android.tools

import app.shilex.android.data.AiProvider
import app.shilex.android.data.AiProviderClient
import app.shilex.android.data.AiProviderFallback
import app.shilex.android.data.KeyVault
import app.shilex.android.data.GroqClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import org.json.JSONObject

/** Explicitly requested second-opinion and multi-model tools. Prompts are sent only to selected providers. */
object AiProviderTools {
    fun all(): List<PhoneTool> = listOf(AskProvider, CompareModels, ProviderStatus)

    private object AskProvider : PhoneTool {
        override val name = "ask_ai_provider"
        override fun declaration() = Schema.function(
            name,
            "Send a user-requested question to another configured AI provider (OpenAI, OpenRouter, DeepSeek, Mistral, Together, Cerebras, Fireworks, Anthropic or Groq). Use when the user asks for a second opinion, a named model, or a specialist model answer. Tell the user which provider answered. Only send the prompt needed for the request; never silently forward private screen contents, notifications, passwords or unrelated memory.",
            Schema.string("provider", "Provider ID.", required = true, choices = listOf("openai", "openrouter", "deepseek", "mistral", "together", "cerebras", "fireworks", "anthropic", "groq")),
            Schema.string("prompt", "The question or task to send to that provider.", required = true),
            Schema.string("model", "Optional model identifier supported by the provider."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val providerId = args.text("provider").lowercase()
            val prompt = args.text("prompt").take(12_000)
            if (prompt.isBlank()) return Results.failed("empty_prompt", "কী জিজ্ঞেস করব বলুন।")
            if (providerId == "groq") {
                val key = KeyVault(host.context).read(KeyVault.GROQ_KEY)
                    ?: return Results.failed("provider_not_configured", "Groq API key is not configured in Settings.")
                return when (val result = GroqClient(host.http).complete(key, prompt, args.text("model").ifBlank { GroqClient.DEFAULT_MODEL })) {
                    is GroqClient.Result.Answer -> Results.done("Second opinion from Groq: \n${result.text}")
                    is GroqClient.Result.Failure -> Results.failed("provider_error", "Groq: ${result.message}")
                }
            }
            val provider = parseProvider(providerId) ?: return Results.failed("unknown_provider", "That AI provider is not supported.")
            val key = KeyVault(host.context).read(keySlot(provider))
                ?: return Results.failed("provider_not_configured", "${provider.title} API key is not configured. Add it in Settings → AI Provider Hub.")
            val model = args.text("model").ifBlank { provider.defaultModel }.take(160)
            return when (val result = AiProviderClient(host.http).complete(provider, key, prompt, model)) {
                is AiProviderClient.Result.Answer -> Results.done("Second opinion from ${result.provider.title} (${result.model}):\n${result.text}")
                is AiProviderClient.Result.Failure -> Results.failed("provider_error", "${result.provider.title}: ${result.message}")
            }
        }
    }

    private object CompareModels : PhoneTool {
        override val name = "compare_ai_models"
        override fun declaration() = Schema.function(
            name,
            "Ask all configured supported AI providers the same user-requested question and compare their answers. Use only when the user asks to compare models or get multiple AI opinions. The prompt is transmitted to each configured provider; do not include private data unless the user explicitly asks.",
            Schema.string("prompt", "Question to send to configured AI providers.", required = true),
            Schema.integer("max_providers", "Maximum providers to query, 2 to 4; default 3."),
        )

        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val prompt = args.text("prompt").take(8_000)
            if (prompt.isBlank()) return Results.failed("empty_prompt", "কী তুলনা করব বলুন।")
            val limit = args.optInt("max_providers", 3).coerceIn(2, 4)
            val vault = KeyVault(host.context)
            val configured = AiProviderFallback.configured(vault).take(limit)
            val groqKey = vault.read(KeyVault.GROQ_KEY)
            if (configured.size + (if (groqKey.isNullOrBlank()) 0 else 1) < 2) {
                return Results.failed("not_enough_providers", "তুলনা করতে অন্তত দুটি AI Provider-এর API key Settings → AI Provider Hub-এ যোগ করতে হবে।")
            }
            data class ModelReply(val name: String, val answer: String)
            val answers = coroutineScope {
                val jobs = configured.map { (provider, key) -> async {
                    val result = AiProviderClient(host.http).complete(provider, key, prompt)
                    ModelReply(provider.title, when (result) {
                        is AiProviderClient.Result.Answer -> result.text.take(5000)
                        is AiProviderClient.Result.Failure -> "Unavailable: ${result.message}"
                    })
                } }.toMutableList()
                if (!groqKey.isNullOrBlank() && jobs.size < limit) jobs += async {
                    val result = GroqClient(host.http).complete(groqKey, prompt)
                    ModelReply("Groq", when (result) {
                        is GroqClient.Result.Answer -> result.text.take(5000)
                        is GroqClient.Result.Failure -> "Unavailable: ${result.message}"
                    })
                }
                jobs.awaitAll()
            }
            val report = buildString {
                append("Multi-model comparison. Same user-requested prompt sent to ").append(answers.size).append(" providers.\n")
                answers.forEach { item -> append("\n--- ").append(item.name).append(" ---\n").append(item.answer).append('\n') }
                append("Compare agreement, evidence, uncertainty and possible errors; do not treat majority vote as proof.")
            }
            return Results.done(report)
        }
    }

    private object ProviderStatus : PhoneTool {
        override val name = "ai_provider_status"
        override fun declaration() = Schema.function(name, "List which optional AI provider keys are configured on this phone, without revealing any key. Use when the user asks which AI models are connected.")
        override suspend fun run(args: JSONObject, host: ToolHost): JSONObject {
            val vault = KeyVault(host.context)
            val configured = AiProviderFallback.configured(vault).map { it.first.title }
            val groq = !vault.read(KeyVault.GROQ_KEY).isNullOrBlank()
            val names = configured + if (groq && configured.none { it == "Groq" }) listOf("Groq") else emptyList()
            return Results.done(if (names.isEmpty()) "No optional text-model providers are configured. Gemini Live is managed separately." else "Configured text-model providers: ${names.joinToString(", ")}. API keys are not displayed.")
        }
    }

    private fun parseProvider(id: String): AiProvider? = when (id.lowercase()) {
        "openai" -> AiProvider.OPENAI
        "openrouter" -> AiProvider.OPENROUTER
        "deepseek" -> AiProvider.DEEPSEEK
        "mistral" -> AiProvider.MISTRAL
        "together" -> AiProvider.TOGETHER
        "cerebras" -> AiProvider.CEREBRAS
        "fireworks" -> AiProvider.FIREWORKS
        "anthropic" -> AiProvider.ANTHROPIC
        else -> null
    }

    private fun keySlot(provider: AiProvider): String = provider.keySlot
}
