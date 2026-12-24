package com.wzyplay.store.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Tradutor automático silencioso para Português (PT-BR).
 * Traduz em segundo plano qualquer descrição de app que ainda esteja em inglês/outro idioma
 * (por exemplo, resultados ao vivo da busca no GitHub) sem precisar de botão manual.
 */
object AutoTranslator {
    private val cache = ConcurrentHashMap<String, String>()

    private val ptRegex = Regex(
        """[áàâãéêíóôõúç]|\b(para|aplicativo|código|aberto|grátis|gratuito|leitor|reprodutor|gerenciador|navegador|ferramenta|privacidade|personalizável|rápido|simples|seguro|permite|suporte|sem anúncios|oficial|versão|sistema|arquivos|música|vídeo|jogos|portátil)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun looksPortuguese(text: String): Boolean {
        val clean = text.trim()
        if (clean.length < 6) return true
        return ptRegex.containsMatchIn(clean)
    }

    suspend fun ensurePortuguese(client: OkHttpClient, text: String): String {
        val clean = text.trim()
        if (clean.isBlank() || looksPortuguese(clean)) return clean
        cache[clean]?.let { return it }

        val translated = withContext(Dispatchers.IO) {
            runCatching {
                val encoded = URLEncoder.encode(clean.take(800), "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=pt&dt=t&q=$encoded"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val body = res.body?.string().orEmpty()
                    val root = JSONArray(body)
                    val chunks = root.optJSONArray(0) ?: return@runCatching null
                    val sb = StringBuilder()
                    for (i in 0 until chunks.length()) {
                        val part = chunks.optJSONArray(i)?.optString(0).orEmpty()
                        sb.append(part)
                    }
                    sb.toString().trim().ifBlank { null }
                }
            }.getOrNull()
        }

        val finalText = translated ?: clean
        cache[clean] = finalText
        return finalText
    }
}
