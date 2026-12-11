package com.example.domain.model

enum class ChatRole {
    USER,
    ASSISTANT
}

enum class AppThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap")
}

data class ConversationSummary(
    val id: Long,
    val title: String,
    val modelId: String,
    val isPinned: Boolean,
    val updatedAt: Long
)

data class ChatMessage(
    val id: Long,
    val conversationId: Long,
    val role: ChatRole,
    val content: String,
    val reasoning: String = "",
    val modelId: String,
    val provider: AiProvider,
    val latencyMs: Long? = null,
    val timestamp: Long,
    val isError: Boolean = false,
    val isPlaceholderNotice: Boolean = false
)
