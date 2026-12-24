package com.wzyplay.store.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

data class VirusTotalReport(
    val harmless: Int,
    val malicious: Int,
    val suspicious: Int,
    val undetected: Int,
    val statusText: String,
)

object VirusTotalClient {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun lookupSha256(
        client: OkHttpClient,
        apiKey: String,
        sha256: String,
    ): Result<VirusTotalReport> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) throw IllegalArgumentException("Configure sua chave da API do VirusTotal na aba Perfil.")
            val req = Request.Builder()
                .url("https://www.virustotal.com/api/v3/files/${sha256.lowercase()}")
                .header("x-apikey", cleanKey)
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { res ->
                when (res.code) {
                    404 -> return@withContext Result.success(
                        VirusTotalReport(0, 0, 0, 0, "Hash ainda não analisado no VirusTotal.")
                    )
                    401 -> throw IllegalStateException("Chave VirusTotal inválida.")
                    429 -> throw IllegalStateException("Limite de consultas atingido. Tente mais tarde.")
                }
                if (!res.isSuccessful) throw IllegalStateException("Erro HTTP ${res.code} no VirusTotal.")
                val root = json.parseToJsonElement(res.body.string()).jsonObject
                val stats = root["data"]?.jsonObject
                    ?.get("attributes")?.jsonObject
                    ?.get("last_analysis_stats")?.jsonObject
                    ?: throw IllegalStateException("Resposta inesperada do VirusTotal.")

                val harmless = stats["harmless"]?.jsonPrimitive?.intOrNull ?: 0
                val malicious = stats["malicious"]?.jsonPrimitive?.intOrNull ?: 0
                val suspicious = stats["suspicious"]?.jsonPrimitive?.intOrNull ?: 0
                val undetected = stats["undetected"]?.jsonPrimitive?.intOrNull ?: 0
                val total = harmless + malicious + suspicious + undetected
                val summary = if (malicious == 0 && suspicious == 0) {
                    "Limpo: 0 detecções em $total mecanismos"
                } else {
                    "Atenção: $malicious malicioso(s), $suspicious suspeito(s) de $total"
                }
                VirusTotalReport(harmless, malicious, suspicious, undetected, summary)
            }
        }
    }
}
