package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SochixAiService
import com.example.data.local.ChatRepository
import com.example.data.local.SochixDatabase
import com.example.data.preferences.ThemePreferencesRepository
import com.example.model.AiMode
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.ChatUiState
import com.example.model.MessageRole
import com.example.model.StarterPrompt
import com.example.model.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SochixViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class SochixViewModel(application: Application) : AndroidViewModel(application) {

    private val aiService = SochixAiService(application.applicationContext)
    private val chatRepository = ChatRepository(
        SochixDatabase.getInstance(application.applicationContext).chatDao()
    )
    private val themePreferences = ThemePreferencesRepository(application.applicationContext)

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), ThemeMode.SYSTEM)

    val markdownEnabled: StateFlow<Boolean> = themePreferences.markdownEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    val sessions: StateFlow<List<ChatSession>> = chatRepository.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    val messages: StateFlow<List<ChatMessage>> = _activeSessionId
        .flatMapLatest { sessionId ->
            if (sessionId == null) flowOf(emptyList())
            else chatRepository.observeMessages(sessionId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedMode = MutableStateFlow(AiMode.ASSISTANT)
    val selectedMode: StateFlow<AiMode> = _selectedMode.asStateFlow()

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Idle)
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _pendingImagePath = MutableStateFlow<String?>(null)
    val pendingImagePath: StateFlow<String?> = _pendingImagePath.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val starterPrompts: List<StarterPrompt> = listOf(
        StarterPrompt(
            title = "Explain Simply",
            prompt = "Explain how quantum entanglement works using a clear everyday analogy.",
            mode = AiMode.TUTOR
        ),
        StarterPrompt(
            title = "Markdown Guide",
            prompt = "Summarize 5 clean architecture principles using headings, bullet points, a blockquote, and a Kotlin snippet.",
            mode = AiMode.CODER
        ),
        StarterPrompt(
            title = "Creative Draft",
            prompt = "Write a crisp, inspiring 3-paragraph launch post for a minimalist focus app.",
            mode = AiMode.WRITER
        ),
        StarterPrompt(
            title = "Weekend Brainstorm",
            prompt = "Give me 5 unique weekend micro-project ideas I can build in 48 hours.",
            mode = AiMode.BRAINSTORM
        )
    )

    private var activeGenerationJob: Job? = null

    fun onInputTextChanged(text: String) {
        _inputText.value = text
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun setMarkdownEnabled(enabled: Boolean) {
        viewModelScope.launch {
            themePreferences.setMarkdownEnabled(enabled)
        }
    }

    fun setAiMode(mode: AiMode) {
        _selectedMode.value = mode
        val currentSessionId = _activeSessionId.value
        if (currentSessionId != null) {
            viewModelScope.launch {
                chatRepository.updateSessionMode(currentSessionId, mode)
            }
        }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = aiService.copyPickedImageToInternalStorage(uri)
            if (savedPath != null) {
                _pendingImagePath.value = savedPath
            } else {
                _uiState.value = ChatUiState.Error("Unable to load the selected image.")
            }
        }
    }

    fun clearPendingImage() {
        _pendingImagePath.value = null
    }

    fun clearError() {
        if (_uiState.value is ChatUiState.Error) {
            _uiState.value = ChatUiState.Idle
        }
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        _activeSessionId.value = null
        _uiState.value = ChatUiState.Idle
        _pendingImagePath.value = null
    }

    fun selectSession(session: ChatSession) {
        activeGenerationJob?.cancel()
        _activeSessionId.value = session.id
        _selectedMode.value = session.mode
        _uiState.value = ChatUiState.Idle
        _pendingImagePath.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                activeGenerationJob?.cancel()
                _activeSessionId.value = null
                _uiState.value = ChatUiState.Idle
            }
            chatRepository.deleteSession(sessionId)
        }
    }

    fun stopGeneration() {
        val currentState = _uiState.value
        val sessionId = _activeSessionId.value
        activeGenerationJob?.cancel()
        activeGenerationJob = null

        if (currentState is ChatUiState.Streaming && currentState.text.isNotBlank() && sessionId != null) {
            viewModelScope.launch {
                chatRepository.addMessage(
                    sessionId = sessionId,
                    role = MessageRole.MODEL,
                    text = currentState.text
                )
            }
        }
        _uiState.value = ChatUiState.Idle
    }

    fun sendStarterPrompt(starter: StarterPrompt) {
        setAiMode(starter.mode)
        sendMessage(overridePrompt = starter.prompt)
    }

    fun sendMessage(overridePrompt: String? = null) {
        val promptText = (overridePrompt ?: _inputText.value).trim()
        val imagePath = _pendingImagePath.value
        if (promptText.isEmpty() && imagePath == null) return
        if (_uiState.value is ChatUiState.Loading || _uiState.value is ChatUiState.Streaming) return

        if (overridePrompt == null) {
            _inputText.value = ""
        }
        _pendingImagePath.value = null

        activeGenerationJob = viewModelScope.launch {
            val mode = _selectedMode.value
            val sessionId = _activeSessionId.value ?: run {
                val title = buildSessionTitle(promptText, hasImage = imagePath != null)
                val newId = chatRepository.createSession(title = title, mode = mode)
                _activeSessionId.value = newId
                newId
            }

            val historyBeforeSend = chatRepository.getMessages(sessionId)
            chatRepository.addMessage(
                sessionId = sessionId,
                role = MessageRole.USER,
                text = promptText,
                imagePath = imagePath
            )

            generateModelReply(
                sessionId = sessionId,
                mode = mode,
                historyMessages = historyBeforeSend,
                userPrompt = promptText,
                imagePath = imagePath
            )
        }
    }

    fun regenerateLastResponse() {
        if (_uiState.value is ChatUiState.Loading || _uiState.value is ChatUiState.Streaming) return
        val sessionId = _activeSessionId.value ?: return

        activeGenerationJob = viewModelScope.launch {
            val currentMessages = chatRepository.getMessages(sessionId)
            if (currentMessages.isEmpty()) return@launch

            val lastMessage = currentMessages.last()
            val messagesWithoutLastModel = if (lastMessage.role == MessageRole.MODEL) {
                chatRepository.deleteMessage(lastMessage.id)
                currentMessages.dropLast(1)
            } else {
                currentMessages
            }

            val lastUserMessage = messagesWithoutLastModel.lastOrNull { it.role == MessageRole.USER }
                ?: return@launch
            val historyBeforeLastUser = messagesWithoutLastModel.dropLast(1)

            generateModelReply(
                sessionId = sessionId,
                mode = _selectedMode.value,
                historyMessages = historyBeforeLastUser,
                userPrompt = lastUserMessage.text,
                imagePath = lastUserMessage.imagePath
            )
        }
    }

    private suspend fun generateModelReply(
        sessionId: Long,
        mode: AiMode,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        imagePath: String?
    ) {
        _uiState.value = ChatUiState.Loading
        try {
            var lastUiEmitMs = 0L
            val replyText = aiService.streamReply(
                mode = mode,
                historyMessages = historyMessages,
                userPrompt = userPrompt,
                imagePath = imagePath,
                onFirstToken = {
                    lastUiEmitMs = android.os.SystemClock.uptimeMillis()
                    _uiState.value = ChatUiState.Streaming("")
                },
                onPartialText = { accumulated ->
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastUiEmitMs >= 45L) {
                        lastUiEmitMs = now
                        _uiState.value = ChatUiState.Streaming(accumulated)
                    }
                }
            )

            if (replyText.isNotBlank()) {
                chatRepository.addMessage(
                    sessionId = sessionId,
                    role = MessageRole.MODEL,
                    text = replyText
                )
                _uiState.value = ChatUiState.Idle
            } else {
                _uiState.value = ChatUiState.Error("Sochix AI returned an empty response.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out after fallback attempt", e)
            _uiState.value = ChatUiState.Error("Request timed out. Please check your connection and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI generation failed", e)
            _uiState.value = ChatUiState.Error(formatFriendlyError(e, "Unable to reach Sochix AI right now."))
        }
    }

    private fun formatFriendlyError(e: Exception, fallback: String): String {
        val raw = e.localizedMessage?.trim().orEmpty()
        if (raw.isEmpty()) return fallback
        val firstLine = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val withoutUrls = firstLine.substringBefore("https://").trim().trimEnd('.', ':')
        val candidate = withoutUrls.ifBlank { firstLine }
        return if (candidate.length <= 180) candidate else "${candidate.take(177).trimEnd()}…"
    }

    private fun buildSessionTitle(prompt: String, hasImage: Boolean): String {
        if (prompt.isBlank() && hasImage) return "Image Analysis"
        val cleaned = prompt.replace("\n", " ").trim()
        return if (cleaned.length <= 36) cleaned else "${cleaned.take(35).trimEnd()}…"
    }
}
