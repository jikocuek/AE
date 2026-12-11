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
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiStreamingClient"
private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

class GeminiStreamingClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    fun streamChat(
        apiKey: String,
        model: AiModelSpec,
        persona: AssistantPersona,
        history: List<ChatMessage>,
        temperature: Float
    ): Flow<AiStreamEvent> = flow {
        val key = apiKey.trim()
        if (key.isBlank() || key.startsWith("YOUR_")) {
            throw AiApiException("Gemini API key belum dikonfigurasi. Isi GEMINI_API_KEY pada file .env atau GitHub Secrets.")
        }

        val validHistory = history.filter { it.content.isNotBlank() && !it.isError }.takeLast(30)
        if (validHistory.isEmpty() || validHistory.last().role != ChatRole.USER) {
            throw AiApiException("Pesan pengguna kosong atau riwayat percakapan tidak valid.")
        }

        val contents = JSONArray().apply {
            validHistory.forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.role == ChatRole.USER) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                })
            }
        }
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", persona.systemPrompt))))
            put("contents", contents)
            put("generationConfig", JSONObject().put("temperature", temperature.toDouble()))
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${model.id}:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", key)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorText = response.body?.string().orEmpty()
                    val detail = try {
                        JSONObject(errorText).optJSONObject("error")?.optString("message").orEmpty()
                    } catch (_: Exception) { "" }
                    val message = when (response.code) {
                        400 -> "Permintaan Gemini tidak valid: ${detail.ifBlank { response.message }}"
                        401, 403 -> "Gemini API key ditolak (${response.code}). Periksa key dan izin API."
                        404 -> "Model Gemini '${model.id}' tidak ditemukan atau tidak tersedia."
                        429 -> "Kuota atau rate limit Gemini tercapai. Coba lagi nanti."
                        else -> "Gemini API error (${response.code}): ${detail.ifBlank { response.message }}"
                    }
                    throw AiApiException(message, response.code)
                }

                val source = response.body?.source() ?: throw AiApiException("Respons kosong dari Gemini.")
                var emitted = false
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    val data = line.trim().takeIf { it.startsWith("data:") }?.removePrefix("data:")?.trim().orEmpty()
                    if (data.isBlank() || data == "[DONE]") continue
                    val json = try { JSONObject(data) } catch (e: Exception) {
                        Log.w(TAG, "Mengabaikan potongan SSE Gemini yang tidak valid", e)
                        continue
                    }
                    val candidates = json.optJSONArray("candidates") ?: continue
                    if (candidates.length() == 0) continue
                    val parts = candidates.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                    for (i in 0 until parts.length()) {
                        val text = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (text.isNotEmpty()) {
                            emit(AiStreamEvent.Delta(contentDelta = text))
                            emitted = true
                        }
                    }
                }
                if (!emitted) throw AiApiException("Gemini tidak mengirim teks. Periksa model, kuota, dan konfigurasi API.")
                emit(AiStreamEvent.Completed())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiApiException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini streaming request failed", e)
            throw AiApiException(e.localizedMessage ?: "Gagal menghubungi Gemini API.")
        }
    }.flowOn(Dispatchers.IO)
}
