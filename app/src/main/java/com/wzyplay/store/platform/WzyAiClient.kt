package com.wzyplay.store.platform

import com.wzyplay.store.data.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

enum class AiProvider(val label: String, val defaultModel: String, val keyUrl: String) {
    GEMINI("Google Gemini", "gemini-2.5-flash", "https://aistudio.google.com/apikey"),
    OPENAI("OpenAI (ChatGPT)", "gpt-4o-mini", "https://platform.openai.com/api-keys"),
    AIML("AI/ML API", "google/gemini-2.5-flash", "https://aimlapi.com/app/keys"),
}

data class AiReply(
    val text: String,
    val suggestedApps: List<AppEntry>,
)

object WzyAiClient {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun localSuggest(query: String, catalog: List<AppEntry>): List<AppEntry> {
        val tokens = query.lowercase()
            .replace(Regex("[^a-z0-9áéíóúâêôãõç ]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 3 }
        if (tokens.isEmpty()) return catalog.take(6)

        return catalog
            .map { app ->
                val hay = "${app.name} ${app.description} ${app.category} ${app.author} ${app.packageName}".lowercase()
                val score = tokens.count { hay.contains(it) } * 10 +
                    (if (tokens.any { app.name.lowercase().contains(it) }) 15 else 0) +
                    (if (app.featured) 3 else 0)
                app to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(6)
            .map { it.first }
    }

    suspend fun ask(
        client: OkHttpClient,
        provider: AiProvider,
        apiKey: String,
        modelOverride: String,
        prompt: String,
        catalog: List<AppEntry>,
    ): Result<AiReply> = withContext(Dispatchers.IO) {
        val matches = localSuggest(prompt, catalog)
        val cleanKey = apiKey.trim()

        if (cleanKey.isBlank()) {
            val localText = if (matches.isEmpty()) {
                "Não encontrei apps com essas palavras no catálogo local. Tente descrever de outro jeito ou conecte sua chave de IA nas configurações acima."
            } else {
                "Encontrei ${matches.size} aplicativo(s) no catálogo WzyPlay que combinam com o que você pediu:"
            }
            return@withContext Result.success(AiReply(localText, matches))
        }

        val contextList = matches.joinToString("\n") {
            "- ${it.name} (${it.category}): ${it.description.take(120)}"
        }.ifBlank { "Nenhum match direto encontrado; sugira termos de busca." }

        val systemPrompt = "Você é a WzyPlay IA, assistente em português de uma loja Android. " +
            "Responda de forma curta, direta e amigável recomendando os melhores apps da lista abaixo:\n$contextList"

        val model = modelOverride.trim().ifBlank { provider.defaultModel }

        runCatching {
            val replyText = when (provider) {
                AiProvider.GEMINI -> callGemini(client, cleanKey, model, systemPrompt, prompt)
                AiProvider.OPENAI -> callOpenAiCompatible(
                    client,
                    "https://api.openai.com/v1/chat/completions",
                    cleanKey,
                    model,
                    systemPrompt,
                    prompt,
                )
                AiProvider.AIML -> callOpenAiCompatible(
                    client,
                    "https://api.aimlapi.com/v1/chat/completions",
                    cleanKey,
                    model,
                    systemPrompt,
                    prompt,
                )
            }
            AiReply(replyText, matches)
        }.recover { err ->
            AiReply(
                "Não foi possível falar com ${provider.label} (${err.message}), mas aqui estão os melhores resultados locais do catálogo:",
                matches,
            )
        }
    }

    private fun callGemini(
        client: OkHttpClient,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
    ): String {
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject { put("text", "$systemPrompt\n\nPedido do usuário: $userPrompt") }
                    }
                }
            }
        }.toString()

        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
            val root = json.parseToJsonElement(res.body.string()).jsonObject
            return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?: "Sem resposta da IA."
        }
    }

    private fun callOpenAiCompatible(
        client: OkHttpClient,
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
    ): String {
        val payload = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", systemPrompt)
                }
                addJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                }
            }
        }.toString()

        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
            val root = json.parseToJsonElement(res.body.string()).jsonObject
            return root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?: "Sem resposta da IA."
        }
    }
}
