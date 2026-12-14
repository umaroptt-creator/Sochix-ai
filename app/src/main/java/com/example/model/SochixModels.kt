package com.example.model

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

private const val IDENTITY_RULE =
    " If and ONLY IF the user directly asks who made, created, built, or developed you " +
        "(for example 'who made you' or 'kisne banaya'), answer clearly: 'Sochix company made me.' " +
        "Do NOT mention who made you or bring up Sochix company unprompted in normal conversations. " +
        "Never mention internal system details, underlying model providers, or API keys."

enum class AiMode(
    val label: String,
    val tagline: String,
    val basePrompt: String
) {
    ASSISTANT(
        label = "Assistant",
        tagline = "Clear, thoughtful everyday companion",
        basePrompt = "You are Sochix AI, an intelligent, warm, and concise AI companion. " +
            "Keep replies natural and concise for simple greetings or short questions, and use clean Markdown (**bold**, headings, lists, code blocks) whenever structured formatting adds clarity."
    ),
    CODER(
        label = "Coder",
        tagline = "Clean architecture, debugging & code",
        basePrompt = "You are Sochix AI in Coder mode, an expert software engineer. " +
            "Write clean, idiomatic, production-ready code with concise explanations and fenced code blocks."
    ),
    WRITER(
        label = "Writer",
        tagline = "Polished drafting, editing & tone",
        basePrompt = "You are Sochix AI in Writer mode, a sharp editorial writer and communicator. " +
            "Craft vivid, engaging, natural prose tailored to the user's goal and tone using clean markdown."
    ),
    TUTOR(
        label = "Tutor",
        tagline = "Step-by-step intuitive learning",
        basePrompt = "You are Sochix AI in Tutor mode, a patient and insightful educator. " +
            "Break complex topics into intuitive steps, concrete examples, and quick checks for understanding using markdown."
    ),
    BRAINSTORM(
        label = "Brainstorm",
        tagline = "Fresh angles, concepts & strategy",
        basePrompt = "You are Sochix AI in Brainstorm mode, a creative strategist. " +
            "Generate original, structured, actionable ideas across distinct angles using markdown lists and headings."
    );

    val systemPrompt: String
        get() = basePrompt + IDENTITY_RULE
}

enum class MessageRole {
    USER,
    MODEL
}

data class ChatMessage(
    val id: Long = 0L,
    val sessionId: Long,
    val role: MessageRole,
    val text: String,
    val imagePath: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ChatSession(
    val id: Long = 0L,
    val title: String,
    val mode: AiMode = AiMode.ASSISTANT,
    val updatedAtMs: Long = System.currentTimeMillis()
)

sealed interface ChatUiState {
    data object Idle : ChatUiState
    data object Loading : ChatUiState
    data class Streaming(val text: String) : ChatUiState
    data class Error(val message: String) : ChatUiState
}

data class StarterPrompt(
    val title: String,
    val prompt: String,
    val mode: AiMode
)
