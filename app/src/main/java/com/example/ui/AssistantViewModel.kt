package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ChatRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.remote.AiApiException
import com.example.data.remote.AiRepository
import com.example.data.remote.AiRepositoryImpl
import com.example.data.remote.AiStreamEvent
import com.example.data.voice.VoiceEngine
import com.example.data.voice.VoiceListeningState
import com.example.domain.model.AiCatalog
import com.example.domain.model.AiModelSpec
import com.example.domain.model.AiProvider
import com.example.domain.model.AppThemeMode
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.ConversationSummary
import com.example.domain.model.PersonaCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AssistantViewModel"

data class AssistantUiState(
    val conversations: List<ConversationSummary> = emptyList(),
    val activeConversationId: Long? = null,
    val messages: List<ChatMessage> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val inputText: String = "",
    val searchQuery: String = "",
    val isGenerating: Boolean = false,
    val streamingMessageId: Long? = null,
    val voiceState: VoiceListeningState = VoiceListeningState.Idle,
    val speakingMessageId: Long? = null,
    val handsFreeVoiceSend: Boolean = true,
    val isGroqConfigured: Boolean = false
) {
    val activeModel: AiModelSpec
        get() = AiCatalog.findById(preferences.selectedModelId)

    val filteredConversations: List<ConversationSummary>
        get() = if (searchQuery.isBlank()) {
            conversations
        } else {
            val q = searchQuery.trim().lowercase()
            conversations.filter { it.title.lowercase().contains(q) }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val chatRepository = ChatRepository(database.chatDao())
    private val prefsRepository = PreferencesRepository(application)
    private val aiRepository: AiRepository = AiRepositoryImpl()
    private val voiceEngine = VoiceEngine(application)

    private val activeConversationId = MutableStateFlow<Long?>(null)
    private val inputText = MutableStateFlow("")
    private val searchQuery = MutableStateFlow("")
    private val isGenerating = MutableStateFlow(false)
    private val streamingMessageId = MutableStateFlow<Long?>(null)
    private val handsFreeVoiceSend = MutableStateFlow(true)

    private var generationJob: Job? = null

    private val messagesFlow = activeConversationId.flatMapLatest { convId ->
        if (convId == null) flowOf(emptyList()) else chatRepository.observeMessages(convId)
    }

    private val coreBundleFlow = combine(
        chatRepository.observeConversations(),
        activeConversationId,
        messagesFlow,
        prefsRepository.preferencesFlow,
        inputText
    ) { conversations, activeId, messages, prefs, input ->
        CoreBundle(conversations, activeId, messages, prefs, input)
    }

    private val statusBundleFlow = combine(
        searchQuery,
        isGenerating,
        streamingMessageId,
        voiceEngine.listeningState,
        voiceEngine.speakingMessageId,
        handsFreeVoiceSend
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        StatusBundle(
            searchQuery = values[0] as String,
            isGenerating = values[1] as Boolean,
            streamingMessageId = values[2] as Long?,
            voiceState = values[3] as VoiceListeningState,
            speakingMessageId = values[4] as Long?,
            handsFreeVoiceSend = values[5] as Boolean
        )
    }

    val uiState: StateFlow<AssistantUiState> = combine(coreBundleFlow, statusBundleFlow) { core, status ->
        AssistantUiState(
            conversations = core.conversations,
            activeConversationId = core.activeId,
            messages = core.messages,
            preferences = core.prefs,
            inputText = core.input,
            searchQuery = status.searchQuery,
            isGenerating = status.isGenerating,
            streamingMessageId = status.streamingMessageId,
            voiceState = status.voiceState,
            speakingMessageId = status.speakingMessageId,
            handsFreeVoiceSend = status.handsFreeVoiceSend,
            isGroqConfigured = aiRepository.isProviderConfigured(AiProvider.GROQ)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AssistantUiState(
            isGroqConfigured = aiRepository.isProviderConfigured(AiProvider.GROQ)
        )
    )

    fun onInputChanged(value: String) {
        inputText.value = value
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun setHandsFreeVoiceSend(enabled: Boolean) {
        handsFreeVoiceSend.value = enabled
    }

    fun selectConversation(conversationId: Long) {
        if (isGenerating.value) stopGeneration()
        voiceEngine.stopSpeaking()
        activeConversationId.value = conversationId
        val conv = uiState.value.conversations.firstOrNull { it.id == conversationId }
        if (conv != null) {
            viewModelScope.launch {
                prefsRepository.setSelectedModel(conv.modelId)
            }
        }
    }

    fun createNewConversation() {
        if (isGenerating.value) stopGeneration()
        voiceEngine.stopSpeaking()
        activeConversationId.value = null
        inputText.value = ""
    }

    fun togglePinConversation(conversation: ConversationSummary) {
        viewModelScope.launch {
            chatRepository.togglePinConversation(conversation.id, !conversation.isPinned)
        }
    }

    fun renameConversation(conversationId: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            chatRepository.renameConversation(conversationId, cleaned.take(60))
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            if (activeConversationId.value == conversationId) {
                if (isGenerating.value) stopGeneration()
                activeConversationId.value = null
            }
            chatRepository.deleteConversation(conversationId)
        }
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            if (isGenerating.value) stopGeneration()
            activeConversationId.value = null
            chatRepository.deleteAllConversations()
        }
    }

    fun selectModel(model: AiModelSpec) {
        viewModelScope.launch {
            prefsRepository.setSelectedModel(model.id)
            activeConversationId.value?.let { convId ->
                chatRepository.updateConversationModel(convId, model.id)
            }
        }
    }

    fun selectPersona(personaId: String) {
        viewModelScope.launch { prefsRepository.setSelectedPersona(personaId) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoSpeak(enabled) }
        if (!enabled) voiceEngine.stopSpeaking()
    }

    fun setVoiceLanguage(languageTag: String) {
        viewModelScope.launch { prefsRepository.setVoiceLanguage(languageTag) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setTemperature(temp: Float) {
        viewModelScope.launch { prefsRepository.setTemperature(temp) }
    }

    fun sendMessage(overrideText: String? = null) {
        val prompt = (overrideText ?: inputText.value).trim()
        if (prompt.isEmpty() || isGenerating.value) return

        if (overrideText == null) {
            inputText.value = ""
        }
        voiceEngine.stopSpeaking()

        val prefs = uiState.value.preferences
        val model = AiCatalog.findById(prefs.selectedModelId)
        val persona = PersonaCatalog.findById(prefs.selectedPersonaId)

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            isGenerating.value = true
            var assistantMessageId: Long? = null
            var targetConversationId: Long? = activeConversationId.value
            val startTime = System.currentTimeMillis()
            val contentBuffer = StringBuilder()
            val reasoningBuffer = StringBuilder()
            var isPlaceholder = false

            try {
                if (targetConversationId == null) {
                    val autoTitle = prompt.replace("\n", " ").take(44).let {
                        if (prompt.length > 44) "$it…" else it
                    }
                    targetConversationId = chatRepository.createConversation(
                        title = autoTitle,
                        modelId = model.id
                    )
                    activeConversationId.value = targetConversationId
                }

                chatRepository.addUserMessage(
                    conversationId = targetConversationId,
                    content = prompt,
                    modelId = model.id,
                    provider = model.provider
                )

                val historySnapshot = chatRepository.getMessagesOnce(targetConversationId)

                assistantMessageId = chatRepository.insertAssistantPlaceholder(
                    conversationId = targetConversationId,
                    modelId = model.id,
                    provider = model.provider
                )
                streamingMessageId.value = assistantMessageId

                var lastFlushTime = 0L
                aiRepository.streamCompletion(
                    history = historySnapshot,
                    model = model,
                    persona = persona,
                    temperature = prefs.temperature
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Delta -> {
                            contentBuffer.append(event.contentDelta)
                            reasoningBuffer.append(event.reasoningDelta)
                            if (event.isPlaceholderNotice) isPlaceholder = true
                            val now = System.currentTimeMillis()
                            if (now - lastFlushTime >= 45L) {
                                lastFlushTime = now
                                chatRepository.updateAssistantMessage(
                                    messageId = assistantMessageId,
                                    conversationId = targetConversationId,
                                    content = contentBuffer.toString(),
                                    reasoning = reasoningBuffer.toString(),
                                    latencyMs = null,
                                    isError = false,
                                    isPlaceholderNotice = isPlaceholder
                                )
                            }
                        }
                        is AiStreamEvent.Completed -> {
                            if (event.isPlaceholderNotice) isPlaceholder = true
                        }
                    }
                }

                val elapsed = System.currentTimeMillis() - startTime
                val finalContent = contentBuffer.toString().ifBlank {
                    "Model tidak mengembalikan teks respons."
                }
                chatRepository.updateAssistantMessage(
                    messageId = assistantMessageId,
                    conversationId = targetConversationId,
                    content = finalContent,
                    reasoning = reasoningBuffer.toString(),
                    latencyMs = elapsed,
                    isError = contentBuffer.isBlank(),
                    isPlaceholderNotice = isPlaceholder
                )

                if (prefs.autoSpeakEnabled && contentBuffer.isNotBlank()) {
                    voiceEngine.speak(assistantMessageId, finalContent, prefs.voiceLanguageTag)
                }
            } catch (e: CancellationException) {
                val convId = targetConversationId
                val msgId = assistantMessageId
                if (convId != null && msgId != null) {
                    val partial = contentBuffer.toString()
                    if (partial.isBlank()) {
                        chatRepository.deleteMessage(msgId)
                    } else {
                        chatRepository.updateAssistantMessage(
                            messageId = msgId,
                            conversationId = convId,
                            content = "$partial\n\n*(dihentikan)*",
                            reasoning = reasoningBuffer.toString(),
                            latencyMs = System.currentTimeMillis() - startTime,
                            isError = false,
                            isPlaceholderNotice = isPlaceholder
                        )
                    }
                }
                throw e
            } catch (e: AiApiException) {
                Log.w(TAG, "AI API error: ${e.message}")
                val convId = targetConversationId
                val msgId = assistantMessageId
                if (convId != null && msgId != null) {
                    val errText = e.localizedMessage ?: "Terjadi kesalahan saat menghubungi ${model.provider.displayName}."
                    chatRepository.updateAssistantMessage(
                        messageId = msgId,
                        conversationId = convId,
                        content = errText,
                        reasoning = "",
                        latencyMs = System.currentTimeMillis() - startTime,
                        isError = true,
                        isPlaceholderNotice = false
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected AI streaming error", e)
                val convId = targetConversationId
                val msgId = assistantMessageId
                if (convId != null && msgId != null) {
                    val errText = e.localizedMessage ?: "Terjadi kesalahan saat menghubungi ${model.provider.displayName}."
                    chatRepository.updateAssistantMessage(
                        messageId = msgId,
                        conversationId = convId,
                        content = errText,
                        reasoning = "",
                        latencyMs = System.currentTimeMillis() - startTime,
                        isError = true,
                        isPlaceholderNotice = false
                    )
                }
            } finally {
                isGenerating.value = false
                streamingMessageId.value = null
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        isGenerating.value = false
        streamingMessageId.value = null
    }

    fun switchToGroqAndRegenerate(assistantMessage: ChatMessage) {
        val groqModel = AiCatalog.models.first { it.provider == AiProvider.GROQ }
        viewModelScope.launch {
            prefsRepository.setSelectedModel(groqModel.id)
            chatRepository.updateConversationModel(assistantMessage.conversationId, groqModel.id)
            regenerateLastResponse(assistantMessage, overrideModel = groqModel)
        }
    }

    fun regenerateLastResponse(
        assistantMessage: ChatMessage,
        overrideModel: AiModelSpec? = null
    ) {
        if (isGenerating.value) return
        val convId = assistantMessage.conversationId
        viewModelScope.launch {
            val allMessages = chatRepository.getMessagesOnce(convId)
            val idx = allMessages.indexOfFirst { it.id == assistantMessage.id }
            if (idx <= 0) return@launch
            val lastUser = allMessages.subList(0, idx).lastOrNull { it.role == ChatRole.USER } ?: return@launch
            chatRepository.deleteMessage(assistantMessage.id)

            // Re-run stream against existing history without duplicating the user message
            val prefs = uiState.value.preferences
            val model = overrideModel ?: AiCatalog.findById(prefs.selectedModelId)
            val persona = PersonaCatalog.findById(prefs.selectedPersonaId)
            val historySnapshot = chatRepository.getMessagesOnce(convId)

            generationJob?.cancel()
            generationJob = viewModelScope.launch {
                isGenerating.value = true
                val startTime = System.currentTimeMillis()
                val contentBuffer = StringBuilder()
                val reasoningBuffer = StringBuilder()
                var isPlaceholder = false
                val newMsgId = chatRepository.insertAssistantPlaceholder(convId, model.id, model.provider)
                streamingMessageId.value = newMsgId
                try {
                    var lastFlushTime = 0L
                    aiRepository.streamCompletion(
                        history = historySnapshot,
                        model = model,
                        persona = persona,
                        temperature = prefs.temperature
                    ).collect { event ->
                        when (event) {
                            is AiStreamEvent.Delta -> {
                                contentBuffer.append(event.contentDelta)
                                reasoningBuffer.append(event.reasoningDelta)
                                if (event.isPlaceholderNotice) isPlaceholder = true
                                val now = System.currentTimeMillis()
                                if (now - lastFlushTime >= 45L) {
                                    lastFlushTime = now
                                    chatRepository.updateAssistantMessage(
                                        messageId = newMsgId,
                                        conversationId = convId,
                                        content = contentBuffer.toString(),
                                        reasoning = reasoningBuffer.toString(),
                                        latencyMs = null,
                                        isError = false,
                                        isPlaceholderNotice = isPlaceholder
                                    )
                                }
                            }
                            is AiStreamEvent.Completed -> {
                                if (event.isPlaceholderNotice) isPlaceholder = true
                            }
                        }
                    }
                    val elapsed = System.currentTimeMillis() - startTime
                    val finalContent = contentBuffer.toString().ifBlank { "Respons kosong untuk \"$lastUser\"." }
                    chatRepository.updateAssistantMessage(
                        messageId = newMsgId,
                        conversationId = convId,
                        content = finalContent,
                        reasoning = reasoningBuffer.toString(),
                        latencyMs = elapsed,
                        isError = contentBuffer.isBlank(),
                        isPlaceholderNotice = isPlaceholder
                    )
                    if (prefs.autoSpeakEnabled && contentBuffer.isNotBlank()) {
                        voiceEngine.speak(newMsgId, finalContent, prefs.voiceLanguageTag)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    chatRepository.updateAssistantMessage(
                        messageId = newMsgId,
                        conversationId = convId,
                        content = e.localizedMessage ?: "Gagal memuat ulang respons.",
                        reasoning = "",
                        latencyMs = System.currentTimeMillis() - startTime,
                        isError = true,
                        isPlaceholderNotice = false
                    )
                } finally {
                    isGenerating.value = false
                    streamingMessageId.value = null
                }
            }
        }
    }

    fun deleteMessage(messageId: Long) {
        viewModelScope.launch {
            chatRepository.deleteMessage(messageId)
        }
    }

    fun startVoiceRecognition() {
        voiceEngine.stopSpeaking()
        val lang = uiState.value.preferences.voiceLanguageTag
        voiceEngine.startListening(languageTag = lang) { recognizedText ->
            if (handsFreeVoiceSend.value) {
                sendMessage(overrideText = recognizedText)
            } else {
                val existing = inputText.value.trim()
                inputText.value = if (existing.isEmpty()) recognizedText else "$existing $recognizedText"
            }
        }
    }

    fun stopVoiceRecognition() {
        voiceEngine.stopListening()
    }

    fun cancelVoiceRecognition() {
        voiceEngine.cancelListening()
    }

    fun clearVoiceError() {
        voiceEngine.clearVoiceError()
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        if (voiceEngine.speakingMessageId.value == message.id) {
            voiceEngine.stopSpeaking()
        } else {
            voiceEngine.speak(message.id, message.content, uiState.value.preferences.voiceLanguageTag)
        }
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        voiceEngine.release()
    }

    private data class CoreBundle(
        val conversations: List<ConversationSummary>,
        val activeId: Long?,
        val messages: List<ChatMessage>,
        val prefs: UserPreferences,
        val input: String
    )

    private data class StatusBundle(
        val searchQuery: String,
        val isGenerating: Boolean,
        val streamingMessageId: Long?,
        val voiceState: VoiceListeningState,
        val speakingMessageId: Long?,
        val handsFreeVoiceSend: Boolean
    )
}
