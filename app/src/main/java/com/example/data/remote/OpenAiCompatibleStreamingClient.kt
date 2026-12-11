package com.example.data.remote

import android.util.Log
import com.example.domain.model.AiModelSpec
import com.example.domain.model.AssistantPersona
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "AiStreamingClient"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

class AiApiException(message: String, val httpCode: Int? = null) : Exception(message)

class OpenAiCompatibleStreamingClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val discoveredModelsCache = ConcurrentHashMap<String, List<String>>()

    fun streamChat(
        endpointUrl: String,
        apiKey: String,
        providerName: String,
        model: AiModelSpec,
        persona: AssistantPersona,
        history: List<ChatMessage>,
        temperature: Float
    ): Flow<AiStreamEvent> = flow {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank() || trimmedKey.startsWith("YOUR_")) {
            throw AiApiException(
                "$providerName API key belum dikonfigurasi. Silakan tambahkan kunci di panel Secrets AI Studio."
            )
        }

        val messagesArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", persona.systemPrompt)
                }
            )
            history.takeLast(20).forEach { msg ->
                if (msg.content.isNotBlank() && !msg.isError) {
                    put(
                        JSONObject().apply {
                            put("role", if (msg.role == ChatRole.USER) "user" else "assistant")
                            put("content", msg.content)
                        }
                    )
                }
            }
        }

        val triedModels = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(model.id)

        var fallbacksLoaded = false
        var lastError: AiApiException? = null
        var succeeded = false

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val candidateModelId = queue.removeFirst()
            if (!triedModels.add(candidateModelId)) continue

            val payload = buildPayload(
                modelId = candidateModelId,
                endpointUrl = endpointUrl,
                messagesArray = messagesArray,
                supportsReasoning = model.supportsReasoning,
                temperature = temperature
            )

            val request = Request.Builder()
                .url(endpointUrl)
                .addHeader("Authorization", "Bearer $trimmedKey")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val call = httpClient.newCall(request)
            try {
                val response = call.execute()
                var shouldRetryNext = false

                response.use { res ->
                    if (!res.isSuccessful) {
                        val errorBody = res.body?.string().orEmpty()
                        val parsedMsg = extractErrorMessage(errorBody)
                        if (res.code == 404) {
                            Log.w(TAG, "$providerName model $candidateModelId returned 404 ($parsedMsg)")
                            lastError = AiApiException("$providerName error (404): $parsedMsg", 404)
                            if (!fallbacksLoaded) {
                                fallbacksLoaded = true
                                val fallbacks = resolveFallbackModels(endpointUrl, trimmedKey)
                                fallbacks.filterNot { it in triedModels }.forEach { queue.addLast(it) }
                            }
                            if (queue.isNotEmpty()) {
                                shouldRetryNext = true
                                return@use
                            }
                        }
                        val friendly = when (res.code) {
                            401, 403 -> "$providerName API key tidak valid atau ditolak (${res.code}). Periksa kembali key di panel Secrets."
                            402 -> "Saldo akun $providerName habis (402 Insufficient Balance). Isi ulang saldo di dashboard $providerName atau beralih ke Groq."
                            404 -> "$providerName model tidak tersedia (404): ${parsedMsg.ifBlank { res.message }}"
                            429 -> "$providerName sedang mencapai batas kuota / rate limit (429). Coba lagi sebentar atau beralih model."
                            else -> "$providerName error (${res.code}): ${parsedMsg.ifBlank { res.message }}"
                        }
                        throw AiApiException(friendly, res.code)
                    }

                    val source = res.body?.source()
                        ?: throw AiApiException("Respons kosong dari server $providerName.")

                    while (!source.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        val trimmedLine = line.trim()
                        if (trimmedLine.isEmpty() || trimmedLine.startsWith(":")) continue
                        if (!trimmedLine.startsWith("data:")) continue

                        val data = trimmedLine.removePrefix("data:").trim()
                        if (data == "[DONE]") break

                        try {
                            val json = JSONObject(data)
                            val choices = json.optJSONArray("choices") ?: continue
                            if (choices.length() == 0) continue
                            val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                            val contentDelta = delta.optString("content", "")
                            val reasoningDelta = delta.optString("reasoning_content", "")
                            if (contentDelta.isNotEmpty() || reasoningDelta.isNotEmpty()) {
                                emit(
                                    AiStreamEvent.Delta(
                                        contentDelta = contentDelta,
                                        reasoningDelta = reasoningDelta,
                                        isPlaceholderNotice = false
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping malformed SSE chunk from $providerName", e)
                        }
                    }
                    succeeded = true
                }

                if (succeeded) {
                    emit(AiStreamEvent.Completed(isPlaceholderNotice = false))
                    return@flow
                }
                if (!shouldRetryNext) break
            } catch (e: CancellationException) {
                call.cancel()
                throw e
            } catch (e: AiApiException) {
                throw e
            } catch (e: IOException) {
                throw AiApiException("Koneksi ke $providerName terputus: ${e.localizedMessage ?: "periksa internet Anda"}")
            }
        }

        if (!succeeded) {
            throw (lastError ?: AiApiException("Tidak ada model aktif yang dapat diakses pada $providerName."))
        }
    }.flowOn(Dispatchers.IO)

    private fun buildPayload(
        modelId: String,
        endpointUrl: String,
        messagesArray: JSONArray,
        supportsReasoning: Boolean,
        temperature: Float
    ): JSONObject = JSONObject().apply {
        put("model", modelId)
        put("messages", messagesArray)
        put("stream", true)
        if (!supportsReasoning) {
            put("temperature", temperature.toDouble())
        }
    }

    private fun resolveFallbackModels(endpointUrl: String, apiKey: String): List<String> {
        val cached = discoveredModelsCache[endpointUrl]
        if (!cached.isNullOrEmpty()) return cached

        val discovered = fetchAccessibleChatModels(endpointUrl, apiKey)
        if (discovered.isNotEmpty()) {
            discoveredModelsCache[endpointUrl] = discovered
            return discovered
        }

        return when {
            endpointUrl.contains("groq.com") -> listOf(
                "llama-3.1-8b-instant",
                "openai/gpt-oss-20b",
                "openai/gpt-oss-120b",
                "llama-3.3-70b-versatile"
            )
            else -> emptyList()
        }
    }

    private fun fetchAccessibleChatModels(endpointUrl: String, apiKey: String): List<String> {
        val modelsUrl = endpointUrl.replace("/chat/completions", "/models")
        if (modelsUrl == endpointUrl) return emptyList()
        return try {
            val req = Request.Builder()
                .url(modelsUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val body = res.body?.string().orEmpty()
                val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
                val rawIds = (0 until data.length()).mapNotNull { idx ->
                    data.optJSONObject(idx)?.optString("id")?.takeIf { it.isNotBlank() }
                }
                val chatIds = rawIds.filterNot { id ->
                    val low = id.lowercase()
                    low.contains("whisper") ||
                        low.contains("tts") ||
                        low.contains("guard") ||
                        low.contains("embed") ||
                        low.contains("moderation") ||
                        low.contains("audio")
                }
                val preferredOrder = listOf(
                    "llama-3.1-8b-instant",
                    "openai/gpt-oss-120b",
                    "openai/gpt-oss-20b",
                    "llama-3.3-70b-versatile"
                )
                val ordered = preferredOrder.filter { it in chatIds }
                (ordered + chatIds).distinct()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query /models from $modelsUrl", e)
            emptyList()
        }
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val obj = JSONObject(raw)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message", "").orEmpty().ifBlank { obj.optString("message", "") }
        } catch (_: Exception) {
            raw.take(180)
        }
    }
}
