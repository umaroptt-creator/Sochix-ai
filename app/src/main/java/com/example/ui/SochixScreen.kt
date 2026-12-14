package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AiMode
import com.example.model.ChatMessage
import com.example.model.ChatUiState
import com.example.model.MessageRole
import com.example.model.StarterPrompt
import com.example.ui.components.ChatComposerBar
import com.example.ui.components.ChatErrorBanner
import com.example.ui.components.MessageBubble
import com.example.ui.components.SessionDrawerContent
import com.example.ui.components.SettingsModalSheet
import com.example.ui.components.SochixTopBar
import com.example.ui.components.StreamingThinkingBubble
import com.example.ui.components.WelcomeHeroSection
import kotlinx.coroutines.launch

@Composable
fun SochixScreen(
    viewModel: SochixViewModel,
    modifier: Modifier = Modifier
) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val pendingImagePath by viewModel.pendingImagePath.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val markdownEnabled by viewModel.markdownEnabled.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMessage = stringResource(R.string.copied_toast)
    val coroutineScope = rememberCoroutineScope()
    var showSettingsSheet by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    val onCopyFeedback: () -> Unit = {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    val onPickImage: () -> Unit = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    if (showSettingsSheet) {
        BackHandler { showSettingsSheet = false }
        SettingsModalSheet(
            themeMode = themeMode,
            markdownEnabled = markdownEnabled,
            onThemeModeSelected = viewModel::setThemeMode,
            onMarkdownEnabledChanged = viewModel::setMarkdownEnabled,
            onDismiss = { showSettingsSheet = false }
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 840.dp

        if (isExpandedLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                SessionDrawerContent(
                    sessions = sessions,
                    activeSessionId = activeSessionId,
                    searchQuery = searchQuery,
                    onSearchChanged = viewModel::onSearchQueryChanged,
                    onNewChat = viewModel::startNewChat,
                    onSelectSession = viewModel::selectSession,
                    onDeleteSession = viewModel::deleteSession,
                    modifier = Modifier.width(296.dp)
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SochixChatPane(
                    messages = messages,
                    selectedMode = selectedMode,
                    markdownEnabled = markdownEnabled,
                    uiState = uiState,
                    inputText = inputText,
                    pendingImagePath = pendingImagePath,
                    starterPrompts = viewModel.starterPrompts,
                    showMenuButton = false,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {},
                    onNewChat = viewModel::startNewChat,
                    onOpenSettings = { showSettingsSheet = true },
                    onModeSelected = viewModel::setAiMode,
                    onStarterClick = viewModel::sendStarterPrompt,
                    onInputChanged = viewModel::onInputTextChanged,
                    onPickImage = onPickImage,
                    onClearImage = viewModel::clearPendingImage,
                    onSend = { viewModel.sendMessage() },
                    onStop = viewModel::stopGeneration,
                    onCopyMessage = onCopyFeedback,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onDismissError = viewModel::clearError,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

            BackHandler(enabled = drawerState.isOpen) {
                coroutineScope.launch { drawerState.close() }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.width(310.dp)
                    ) {
                        SessionDrawerContent(
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            searchQuery = searchQuery,
                            onSearchChanged = viewModel::onSearchQueryChanged,
                            onNewChat = {
                                viewModel.startNewChat()
                                coroutineScope.launch { drawerState.close() }
                            },
                            onSelectSession = { session ->
                                viewModel.selectSession(session)
                                coroutineScope.launch { drawerState.close() }
                            },
                            onDeleteSession = viewModel::deleteSession
                        )
                    }
                }
            ) {
                SochixChatPane(
                    messages = messages,
                    selectedMode = selectedMode,
                    markdownEnabled = markdownEnabled,
                    uiState = uiState,
                    inputText = inputText,
                    pendingImagePath = pendingImagePath,
                    starterPrompts = viewModel.starterPrompts,
                    showMenuButton = true,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {
                        coroutineScope.launch { drawerState.open() }
                    },
                    onNewChat = viewModel::startNewChat,
                    onOpenSettings = { showSettingsSheet = true },
                    onModeSelected = viewModel::setAiMode,
                    onStarterClick = viewModel::sendStarterPrompt,
                    onInputChanged = viewModel::onInputTextChanged,
                    onPickImage = onPickImage,
                    onClearImage = viewModel::clearPendingImage,
                    onSend = { viewModel.sendMessage() },
                    onStop = viewModel::stopGeneration,
                    onCopyMessage = onCopyFeedback,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onDismissError = viewModel::clearError,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SochixChatPane(
    messages: List<ChatMessage>,
    selectedMode: AiMode,
    markdownEnabled: Boolean,
    uiState: ChatUiState,
    inputText: String,
    pendingImagePath: String?,
    starterPrompts: List<StarterPrompt>,
    showMenuButton: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onModeSelected: (AiMode) -> Unit,
    onStarterClick: (StarterPrompt) -> Unit,
    onInputChanged: (String) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onCopyMessage: () -> Unit,
    onRegenerate: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val isGenerating = uiState is ChatUiState.Loading || uiState is ChatUiState.Streaming
    val streamingText = (uiState as? ChatUiState.Streaming)?.text.orEmpty()

    LaunchedEffect(messages.size, uiState is ChatUiState.Loading, uiState is ChatUiState.Error) {
        val totalItems = messages.size + (if (isGenerating || uiState is ChatUiState.Error) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    LaunchedEffect(streamingText.length) {
        if (streamingText.isNotEmpty()) {
            val totalItems = messages.size + (if (isGenerating || uiState is ChatUiState.Error) 1 else 0)
            if (totalItems > 0) {
                listState.scrollToItem(totalItems - 1)
            }
        }
    }

    Scaffold(
        modifier = modifier.imePadding(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            SochixTopBar(
                selectedMode = selectedMode,
                showMenuButton = showMenuButton,
                onOpenDrawer = onOpenDrawer,
                onModeSelected = onModeSelected,
                onNewChat = onNewChat,
                onOpenSettings = onOpenSettings
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ChatComposerBar(
                    inputText = inputText,
                    pendingImagePath = pendingImagePath,
                    isGenerating = isGenerating,
                    onInputChanged = onInputChanged,
                    onPickImage = onPickImage,
                    onClearImage = onClearImage,
                    onSend = onSend,
                    onStop = onStop,
                    modifier = Modifier.widthIn(max = 780.dp)
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (messages.isEmpty() && !isGenerating && uiState !is ChatUiState.Error) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    WelcomeHeroSection(
                        selectedMode = selectedMode,
                        starterPrompts = starterPrompts,
                        onModeSelected = onModeSelected,
                        onStarterClick = onStarterClick
                    )
                }
            } else {
                val lastModelIndex = messages.indexOfLast { it.role == MessageRole.MODEL }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxSize()
                ) {
                    itemsIndexed(messages, key = { _, msg -> msg.id }) { index, message ->
                        MessageBubble(
                            message = message,
                            markdownEnabled = markdownEnabled,
                            isLastModelMessage = index == lastModelIndex,
                            canRegenerate = !isGenerating,
                            onCopyMessage = onCopyMessage,
                            onRegenerate = onRegenerate
                        )
                    }

                    if (isGenerating) {
                        item(key = "streaming_bubble") {
                            StreamingThinkingBubble(
                                isWaitingFirstToken = uiState is ChatUiState.Loading,
                                markdownEnabled = markdownEnabled,
                                streamingText = streamingText,
                                onCopyCode = onCopyMessage
                            )
                        }
                    }

                    if (uiState is ChatUiState.Error) {
                        item(key = "error_banner") {
                            ChatErrorBanner(
                                message = uiState.message,
                                onCopy = onCopyMessage,
                                onRetry = onRegenerate,
                                onDismiss = onDismissError
                            )
                        }
                    }
                }
            }
        }
    }
}
