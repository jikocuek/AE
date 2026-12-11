package com.example.domain.model

enum class AiProvider(val displayName: String) {
    GROQ("Groq"),
    GEMINI("Gemini")
}

data class AiModelSpec(
    val id: String,
    val displayName: String,
    val provider: AiProvider,
    val shortLabel: String,
    val description: String,
    val supportsReasoning: Boolean = false
)

object AiCatalog {
    val models: List<AiModelSpec> = listOf(
        AiModelSpec(
            id = "llama-3.1-8b-instant",
            displayName = "Llama 3.1 8B Instant",
            provider = AiProvider.GROQ,
            shortLabel = "Groq • Instant",
            description = "Latensi sub-detik & tersedia luas via Groq LPU"
        ),
        AiModelSpec(
            id = "openai/gpt-oss-120b",
            displayName = "GPT-OSS 120B",
            provider = AiProvider.GROQ,
            shortLabel = "Groq • 120B",
            description = "Model open-weight flagship untuk penalaran & kode di Groq",
            supportsReasoning = true
        ),
        AiModelSpec(
            id = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B",
            provider = AiProvider.GROQ,
            shortLabel = "Groq • 70B",
            description = "Model serbaguna 70B via Groq"
        ),
        AiModelSpec(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            provider = AiProvider.GEMINI,
            shortLabel = "Gemini • 4 Hydrogen",
            description = "Model flagship Google Gemini multimodal & cerdas"
        ),
        AiModelSpec(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            provider = AiProvider.GEMINI,
            shortLabel = "Gemini • Flash-Lite",
            description = "Respons ultra-cepat untuk percakapan interaktif harian"
        )
    )

    fun findById(id: String): AiModelSpec =
        models.firstOrNull { it.id == id } ?: models.first()
}

data class AssistantPersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val systemPrompt: String
)

object PersonaCatalog {
    val personas: List<AssistantPersona> = listOf(
        AssistantPersona(
            id = "general",
            title = "Asisten Cerdas",
            subtitle = "Seimbang, ringkas, dan responsif",
            systemPrompt = "Anda adalah Aether, asisten virtual pribadi yang cerdas, ringkas, akurat, dan membantu. Jawab dalam bahasa yang digunakan pengguna secara jelas dan terstruktur."
        ),
        AssistantPersona(
            id = "coder",
            title = "Arsitek Kode",
            subtitle = "Fokus kode bersih, arsitektur & debugging",
            systemPrompt = "Anda adalah engineer perangkat lunak senior. Berikan solusi kode yang bersih, modern, aman, dan jelaskan trade-off secara ringkas."
        ),
        AssistantPersona(
            id = "writer",
            title = "Editor Kreatif",
            subtitle = "Penulisan elegan, copywriting & ringkasan",
            systemPrompt = "Anda adalah editor dan penulis profesional. Susun kalimat yang jernih, alami, bebas klise, dan memikat sesuai konteks pengguna."
        ),
        AssistantPersona(
            id = "analyst",
            title = "Analis Strategis",
            subtitle = "Riset terstruktur, pro-kontra & keputusan",
            systemPrompt = "Anda adalah analis strategis. Pecah masalah kompleks menjadi poin terstruktur, bandingkan opsi secara objektif, dan beri rekomendasi praktis."
        )
    )

    fun findById(id: String): AssistantPersona =
        personas.firstOrNull { it.id == id } ?: personas.first()
}
