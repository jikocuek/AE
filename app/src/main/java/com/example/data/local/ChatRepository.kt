package com.example.data.local

import com.example.domain.model.AiProvider
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.ConversationSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChatRepository(private val dao: ChatDao) {

    fun observeConversations(): Flow<List<ConversationSummary>> =
        dao.observeConversations().map { entities ->
            entities.map { entity ->
                ConversationSummary(
                    id = entity.id,
                    title = entity.title,
                    modelId = entity.modelId,
                    isPinned = entity.isPinned,
                    updatedAt = entity.updatedAt
                )
            }
        }

    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun getMessagesOnce(conversationId: Long): List<ChatMessage> =
        dao.getMessagesOnce(conversationId).map { it.toDomain() }

    suspend fun createConversation(title: String, modelId: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ConversationEntity(
                title = title,
                modelId = modelId,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun renameConversation(id: Long, title: String) {
        dao.updateConversationTitle(id, title, System.currentTimeMillis())
    }

    suspend fun updateConversationModel(id: Long, modelId: String) {
        dao.updateConversationModel(id, modelId, System.currentTimeMillis())
    }

    suspend fun togglePinConversation(id: Long, pinned: Boolean) {
        dao.updateConversationPin(id, pinned)
    }

    suspend fun deleteConversation(id: Long) {
        dao.deleteConversation(id)
    }

    suspend fun deleteAllConversations() {
        dao.deleteAllConversations()
    }

    suspend fun addUserMessage(
        conversationId: Long,
        content: String,
        modelId: String,
        provider: AiProvider
    ): Long {
        val now = System.currentTimeMillis()
        dao.touchConversation(conversationId, now)
        return dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = ChatRole.USER.name,
                content = content,
                modelId = modelId,
                provider = provider.name,
                timestamp = now
            )
        )
    }

    suspend fun insertAssistantPlaceholder(
        conversationId: Long,
        modelId: String,
        provider: AiProvider
    ): Long {
        val now = System.currentTimeMillis()
        return dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = ChatRole.ASSISTANT.name,
                content = "",
                modelId = modelId,
                provider = provider.name,
                timestamp = now
            )
        )
    }

    suspend fun updateAssistantMessage(
        messageId: Long,
        conversationId: Long,
        content: String,
        reasoning: String,
        latencyMs: Long?,
        isError: Boolean,
        isPlaceholderNotice: Boolean
    ) {
        dao.updateAssistantMessage(
            messageId = messageId,
            content = content,
            reasoning = reasoning,
            latencyMs = latencyMs,
            isError = isError,
            isPlaceholderNotice = isPlaceholderNotice
        )
        dao.touchConversation(conversationId, System.currentTimeMillis())
    }

    suspend fun deleteMessage(messageId: Long) {
        dao.deleteMessage(messageId)
    }

    private fun MessageEntity.toDomain(): ChatMessage {
        val parsedRole = ChatRole.entries.firstOrNull { it.name == role } ?: ChatRole.ASSISTANT
        val parsedProvider = AiProvider.entries.firstOrNull { it.name == provider } ?: AiProvider.GROQ
        return ChatMessage(
            id = id,
            conversationId = conversationId,
            role = parsedRole,
            content = content,
            reasoning = reasoning,
            modelId = modelId,
            provider = parsedProvider,
            latencyMs = latencyMs,
            timestamp = timestamp,
            isError = isError,
            isPlaceholderNotice = isPlaceholderNotice
        )
    }
}
