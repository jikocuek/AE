package com.example.data.remote

import com.example.BuildConfig
import com.example.domain.model.AiModelSpec
import com.example.domain.model.AiProvider
import com.example.domain.model.AssistantPersona
import com.example.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

sealed interface AiStreamEvent {
    data class Delta(
        val contentDelta: String,
        val reasoningDelta: String = "",
        val isPlaceholderNotice: Boolean = false
    ) : AiStreamEvent

    data class Completed(val isPlaceholderNotice: Boolean = false) : AiStreamEvent
}

interface AiRepository {
    fun isProviderConfigured(provider: AiProvider): Boolean
    fun streamCompletion(
        history: List<ChatMessage>,
        model: AiModelSpec,
        persona: AssistantPersona,
        temperature: Float
    ): Flow<AiStreamEvent>
}

class AiRepositoryImpl(
    private val streamingClient: OpenAiCompatibleStreamingClient = OpenAiCompatibleStreamingClient(),
    private val geminiClient: GeminiStreamingClient = GeminiStreamingClient()
) : AiRepository {

    override fun isProviderConfigured(provider: AiProvider): Boolean = when (provider) {
        AiProvider.GROQ -> {
            val key = BuildConfig.GROQ_API_KEY.trim()
            key.isNotBlank() && !key.startsWith("YOUR_")
        }
        AiProvider.GEMINI -> {
            val key = BuildConfig.GEMINI_API_KEY.trim()
            key.isNotBlank() && !key.startsWith("YOUR_")
        }
    }

    override fun streamCompletion(
        history: List<ChatMessage>,
        model: AiModelSpec,
        persona: AssistantPersona,
        temperature: Float
    ): Flow<AiStreamEvent> {
        return when (model.provider) {
            AiProvider.GROQ -> streamingClient.streamChat(
                endpointUrl = "https://api.groq.com/openai/v1/chat/completions",
                apiKey = BuildConfig.GROQ_API_KEY,
                providerName = "Groq",
                model = model,
                persona = persona,
                history = history,
                temperature = temperature
            )
            AiProvider.GEMINI -> geminiClient.streamChat(
                apiKey = BuildConfig.GEMINI_API_KEY,
                model = model,
                persona = persona,
                history = history,
                temperature = temperature
            )
        }
    }
}
