package com.example.data.remote

import android.util.Log
import com.example.domain.model.AiModelSpec
import com.example.domain.model.AssistantPersona
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiStreamingClient"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class GeminiStreamingClient {

    private val aiInstance by lazy { Firebase.ai }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String,
        temperature: Float
    ): GenerativeModel {
        return aiInstance.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(systemPrompt)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    fun streamChat(
        model: AiModelSpec,
        persona: AssistantPersona,
        history: List<ChatMessage>,
        temperature: Float
    ): Flow<AiStreamEvent> = flow {
        val validMessages = history.filter { it.content.isNotBlank() && !it.isError }
        val latestUserMessage = validMessages.lastOrNull { it.role == ChatRole.USER }?.content
            ?: throw AiApiException("Pesan pengguna kosong.")

        val pastMessages = validMessages.dropLast(1).takeLast(20)
        val chatHistory: List<Content> = pastMessages.map { msg ->
            val role = if (msg.role == ChatRole.USER) "user" else "model"
            content(role) { text(msg.content) }
        }

        val isFlashLitePrimary = model.id == "gemini-3.5-flash-lite"
        val primaryLevel = if (isFlashLitePrimary) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        val primaryModel = createModel(
            modelName = model.id,
            level = primaryLevel,
            systemPrompt = persona.systemPrompt,
            temperature = temperature
        )

        if (isFlashLitePrimary) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamWithModel(primaryModel, chatHistory, latestUserMessage) { chunk ->
                    emit(chunk)
                }
            }
            emit(AiStreamEvent.Completed(isPlaceholderNotice = false))
            return@flow
        }

        val fallbackModel = createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemPrompt = persona.systemPrompt,
            temperature = temperature
        )

        var emittedAnyText = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                streamWithModel(primaryModel, chatHistory, latestUserMessage) { delta ->
                    emittedAnyText = true
                    emit(delta)
                }
            }
            emit(AiStreamEvent.Completed(isPlaceholderNotice = false))
            return@flow
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyText) {
                throw AiApiException("Waktu tunggu Gemini habis di tengah respons. Silakan coba lagi.")
            }
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || emittedAnyText) {
                Log.e(TAG, "Gemini non-transient failure", e)
                throw AiApiException(
                    e.localizedMessage ?: "Gagal menghubungi Gemini melalui Firebase AI Logic."
                )
            }
            Log.w(TAG, "Primary Gemini model hit transient failure; failing over to gemini-3.5-flash-lite", e)
        }

        try {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                streamWithModel(fallbackModel, chatHistory, latestUserMessage) { delta ->
                    emit(delta)
                }
            }
            emit(AiStreamEvent.Completed(isPlaceholderNotice = false))
        } catch (e: TimeoutCancellationException) {
            throw AiApiException("Permintaan Gemini kehabisan waktu (timeout). Silakan coba lagi.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini fallback model failed", e)
            throw AiApiException(
                e.localizedMessage ?: "Gagal mendapatkan respons dari Gemini."
            )
        }
    }

    private suspend fun streamWithModel(
        model: GenerativeModel,
        chatHistory: List<Content>,
        userPrompt: String,
        onDelta: suspend (AiStreamEvent.Delta) -> Unit
    ) {
        val chat = model.startChat(history = chatHistory)
        chat.sendMessageStream(userPrompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                onDelta(
                    AiStreamEvent.Delta(
                        contentDelta = delta,
                        isPlaceholderNotice = false
                    )
                )
            }
        }
    }
}
