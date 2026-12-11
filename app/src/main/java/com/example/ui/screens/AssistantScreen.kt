package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.voice.VoiceListeningState
import com.example.domain.model.AiModelSpec
import com.example.domain.model.AiProvider
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatRole
import com.example.domain.model.PersonaCatalog
import com.example.ui.AssistantUiState
import com.example.ui.AssistantViewModel
import com.example.ui.components.ConversationSidebarContent
import com.example.ui.components.MarkdownText
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.components.SettingsAndPersonaSheet
import com.example.ui.components.VoiceStudioOverlay
import com.example.ui.theme.LocalAetherColors
import kotlinx.coroutines.launch

private data class StarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String
)

private val STARTER_PROMPTS = listOf(
    StarterPrompt(
        title = "Rancang Arsitektur",
        subtitle = "Clean code & skalabilitas aplikasi",
        prompt = "Bantu saya merancang arsitektur aplikasi Android modern yang modular dan cepat."
    ),
    StarterPrompt(
        title = "Ringkas & Analisis",
        subtitle = "Ubah catatan panjang jadi poin aksi",
        prompt = "Jelaskan perbedaan arsitektur Groq LPU dan Gemini secara ringkas dalam poin."
    ),
    StarterPrompt(
        title = "Asisten Menulis",
        subtitle = "Email profesional & copywriting",
        prompt = "Buatkan draf email profesional berbahasa Indonesia untuk mempresentasikan produk AI baru."
    ),
    StarterPrompt(
        title = "Brainstorm Ide",
        subtitle = "Eksplorasi konsep kreatif harian",
        prompt = "Berikan 5 ide fitur produktivitas unik berbasis voice recognition untuk asisten virtual."
    )
)

@Composable
fun AssistantScreen(
    uiState: AssistantUiState,
    viewModel: AssistantViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var showModelSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecognition()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin mikrofon diperlukan untuk mengaktifkan voice recognition.")
            }
        }
    }

    fun requestVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceRecognition()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(uiState.voiceState) {
        val err = uiState.voiceState as? VoiceListeningState.Error
        if (err != null) {
            snackbarHostState.showSnackbar(err.message)
            viewModel.clearVoiceError()
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            Row(modifier = Modifier.fillMaxSize()) {
                ConversationSidebarContent(
                    conversations = uiState.filteredConversations,
                    activeConversationId = uiState.activeConversationId,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onNewChat = viewModel::createNewConversation,
                    onSelectConversation = viewModel::selectConversation,
                    onTogglePin = viewModel::togglePinConversation,
                    onDeleteConversation = viewModel::deleteConversation,
                    onClearAll = viewModel::clearAllConversations,
                    modifier = Modifier.width(290.dp)
                )
                VerticalDivider(color = LocalAetherColors.current.hairline)
                ChatWorkspace(
                    uiState = uiState,
                    isExpanded = true,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = {},
                    onOpenModelSheet = { showModelSheet = true },
                    onOpenSettingsSheet = { showSettingsSheet = true },
                    onNewChat = viewModel::createNewConversation,
                    onInputChanged = viewModel::onInputChanged,
                    onSendMessage = { viewModel.sendMessage() },
                    onPromptPicked = { prompt -> viewModel.sendMessage(overrideText = prompt) },
                    onStopGeneration = viewModel::stopGeneration,
                    onStartVoice = ::requestVoiceInput,
                    onStopVoice = viewModel::stopVoiceRecognition,
                    onCancelVoice = viewModel::cancelVoiceRecognition,
                    onToggleHandsFree = viewModel::setHandsFreeVoiceSend,
                    onSelectVoiceLanguage = viewModel::setVoiceLanguage,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onSwitchToGroqRetry = viewModel::switchToGroqAndRegenerate,
                    onToggleSpeak = viewModel::toggleSpeakMessage,
                    onShowCopied = {
                        scope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.label_copied))
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        ConversationSidebarContent(
                            conversations = uiState.filteredConversations,
                            activeConversationId = uiState.activeConversationId,
                            searchQuery = uiState.searchQuery,
                            onSearchQueryChanged = viewModel::onSearchQueryChanged,
                            onNewChat = {
                                viewModel.createNewConversation()
                                scope.launch { drawerState.close() }
                            },
                            onSelectConversation = { id ->
                                viewModel.selectConversation(id)
                                scope.launch { drawerState.close() }
                            },
                            onTogglePin = viewModel::togglePinConversation,
                            onDeleteConversation = viewModel::deleteConversation,
                            onClearAll = viewModel::clearAllConversations
                        )
                    }
                }
            ) {
                ChatWorkspace(
                    uiState = uiState,
                    isExpanded = false,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onOpenModelSheet = { showModelSheet = true },
                    onOpenSettingsSheet = { showSettingsSheet = true },
                    onNewChat = viewModel::createNewConversation,
                    onInputChanged = viewModel::onInputChanged,
                    onSendMessage = { viewModel.sendMessage() },
                    onPromptPicked = { prompt -> viewModel.sendMessage(overrideText = prompt) },
                    onStopGeneration = viewModel::stopGeneration,
                    onStartVoice = ::requestVoiceInput,
                    onStopVoice = viewModel::stopVoiceRecognition,
                    onCancelVoice = viewModel::cancelVoiceRecognition,
                    onToggleHandsFree = viewModel::setHandsFreeVoiceSend,
                    onSelectVoiceLanguage = viewModel::setVoiceLanguage,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onSwitchToGroqRetry = viewModel::switchToGroqAndRegenerate,
                    onToggleSpeak = viewModel::toggleSpeakMessage,
                    onShowCopied = {
                        scope.launch {
                            snackbarHostState.showSnackbar(context.getString(R.string.label_copied))
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showModelSheet) {
        ModelSelectorSheet(
            selectedModelId = uiState.activeModel.id,
            isGroqConfigured = uiState.isGroqConfigured,
            onSelectModel = viewModel::selectModel,
            onDismiss = { showModelSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsAndPersonaSheet(
            preferences = uiState.preferences,
            onSelectPersona = viewModel::selectPersona,
            onToggleAutoSpeak = viewModel::setAutoSpeak,
            onSelectVoiceLanguage = viewModel::setVoiceLanguage,
            onSelectThemeMode = viewModel::setThemeMode,
            onTemperatureChanged = viewModel::setTemperature,
            onDismiss = { showSettingsSheet = false }
        )
    }
}

@Composable
private fun ChatWorkspace(
    uiState: AssistantUiState,
    isExpanded: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onOpenModelSheet: () -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onNewChat: () -> Unit,
    onInputChanged: (String) -> Unit,
    onSendMessage: () -> Unit,
    onPromptPicked: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onSelectVoiceLanguage: (String) -> Unit,
    onRegenerate: (ChatMessage) -> Unit,
    onSwitchToGroqRetry: (ChatMessage) -> Unit,
    onToggleSpeak: (ChatMessage) -> Unit,
    onShowCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val aetherColors = LocalAetherColors.current

    LaunchedEffect(uiState.messages.size, uiState.messages.lastOrNull()?.content?.length) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        topBar = {
            AssistantTopBar(
                activeModel = uiState.activeModel,
                showDrawerButton = !isExpanded,
                onOpenDrawer = onOpenDrawer,
                onSelectModelClick = onOpenModelSheet,
                onNewChatClick = onNewChat,
                onSettingsClick = onOpenSettingsSheet
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProviderNoticeBanner(
                activeModel = uiState.activeModel,
                isGroqConfigured = uiState.isGroqConfigured,
                onSwitchModel = onOpenModelSheet,
                modifier = Modifier.widthIn(max = 760.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                if (uiState.messages.isEmpty()) {
                    EmptyAssistantWelcome(
                        activeModel = uiState.activeModel,
                        personaTitle = PersonaCatalog.findById(uiState.preferences.selectedPersonaId).title,
                        onPromptPicked = onPromptPicked,
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    ) {
                        items(uiState.messages, key = { it.id }) { msg ->
                            val isStreamingThis = msg.id == uiState.streamingMessageId && uiState.isGenerating
                            ChatMessageRow(
                                message = msg,
                                isStreaming = isStreamingThis,
                                isSpeaking = uiState.speakingMessageId == msg.id,
                                canRegenerate = !uiState.isGenerating && msg.role == ChatRole.ASSISTANT,
                                canSwitchToGroq = !uiState.isGenerating && msg.isError && msg.provider != AiProvider.GROQ && uiState.isGroqConfigured,
                                onToggleSpeak = { onToggleSpeak(msg) },
                                onRegenerate = { onRegenerate(msg) },
                                onSwitchToGroqRetry = { onSwitchToGroqRetry(msg) },
                                onCopied = onShowCopied
                            )
                        }
                    }
                }
            }

            VoiceStudioOverlay(
                voiceState = uiState.voiceState,
                voiceLanguageTag = uiState.preferences.voiceLanguageTag,
                handsFreeSend = uiState.handsFreeVoiceSend,
                onToggleHandsFree = onToggleHandsFree,
                onSelectLanguage = onSelectVoiceLanguage,
                onStopAndSend = onStopVoice,
                onCancel = onCancelVoice,
                modifier = Modifier.widthIn(max = 760.dp)
            )

            ComposerDock(
                inputText = uiState.inputText,
                isGenerating = uiState.isGenerating,
                isListening = uiState.voiceState is VoiceListeningState.Listening,
                onInputChanged = onInputChanged,
                onSend = onSendMessage,
                onStop = onStopGeneration,
                onMicClick = onStartVoice,
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun AssistantTopBar(
    activeModel: AiModelSpec,
    showDrawerButton: Boolean,
    onOpenDrawer: () -> Unit,
    onSelectModelClick: () -> Unit,
    onNewChatClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val aetherColors = LocalAetherColors.current
    val providerAccent = when (activeModel.provider) {
        AiProvider.GROQ -> aetherColors.groqAccent
        AiProvider.GEMINI -> aetherColors.geminiAccent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showDrawerButton) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Menu,
                            contentDescription = stringResource(R.string.cd_open_drawer),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSelectModelClick)
                    .minimumInteractiveComponentSize()
                    .testTag("model_selector_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(providerAccent, CircleShape)
                    )
                    Text(
                        text = activeModel.shortLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.cd_select_model),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onNewChatClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = stringResource(R.string.cd_new_chat),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderNoticeBanner(
    activeModel: AiModelSpec,
    isGroqConfigured: Boolean,
    onSwitchModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val noticeText: String? = when (activeModel.provider) {
        AiProvider.GEMINI -> null
        AiProvider.GROQ -> if (!isGroqConfigured) {
            stringResource(R.string.notice_missing_secret, "Groq", "GROQ_API_KEY")
        } else null
    }

    AnimatedVisibility(visible = noticeText != null, modifier = modifier) {
        if (noticeText != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onSwitchModel)
                    .testTag("provider_notice_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = noticeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyAssistantWelcome(
    activeModel: AiModelSpec,
    personaTitle: String,
    onPromptPicked: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val aetherColors = LocalAetherColors.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp)
    ) {
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = stringResource(R.string.welcome_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.welcome_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "$personaTitle, ${activeModel.displayName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(36.dp))

        STARTER_PROMPTS.forEach { starter ->
            HorizontalDivider(color = aetherColors.hairline)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPromptPicked(starter.prompt) }
                    .padding(vertical = 14.dp)
                    .testTag("starter_prompt_${starter.title.lowercase().replace(" ", "_")}"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = starter.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = starter.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    canSwitchToGroq: Boolean,
    onToggleSpeak: () -> Unit,
    onRegenerate: () -> Unit,
    onSwitchToGroqRetry: () -> Unit,
    onCopied: () -> Unit
) {
    val aetherColors = LocalAetherColors.current
    val clipboard = LocalClipboardManager.current

    if (message.role == ChatRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = aetherColors.userBubble,
                modifier = Modifier.widthIn(max = 560.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = aetherColors.onUserBubble,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    } else {
        val accent = when (message.provider) {
            AiProvider.GROQ -> aetherColors.groqAccent
            AiProvider.GEMINI -> aetherColors.geminiAccent
        }
        var showReasoning by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(accent, CircleShape)
                )
                Text(
                    text = AiModelLabel(message.modelId, message.provider),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (message.latencyMs != null && !isStreaming) {
                    Text(
                        text = "• ${message.latencyMs} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                if (isStreaming) {
                    StreamingPulseDot()
                }
            }

            if (message.reasoning.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, aetherColors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showReasoning = !showReasoning }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.label_thinking_process),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (showReasoning) {
                                    Icons.Outlined.KeyboardArrowUp
                                } else {
                                    Icons.Outlined.KeyboardArrowDown
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        AnimatedVisibility(visible = showReasoning) {
                            Text(
                                text = message.reasoning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
            }

            if (message.isError) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.18f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (canSwitchToGroq) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onSwitchToGroqRetry)
                                    .testTag("switch_to_groq_retry_button")
                            ) {
                                Text(
                                    text = "Beralih ke Groq & Coba Ulang",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            } else if (message.content.isBlank() && isStreaming) {
                Text(
                    text = "Menyusun respons…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                MarkdownText(markdown = message.content)
            }

            if (message.isPlaceholderNotice && !isStreaming) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, aetherColors.hairline)
                ) {
                    Text(
                        text = stringResource(R.string.notice_gemini_firebase),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            if (!isStreaming && message.content.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(message.content))
                            onCopied()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("copy_msg_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_message),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    if (!message.isError) {
                        IconButton(
                            onClick = onToggleSpeak,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("speak_msg_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) {
                                    Icons.Outlined.StopCircle
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = if (isSpeaking) {
                                    stringResource(R.string.cd_stop_speaking)
                                } else {
                                    stringResource(R.string.cd_speak_message)
                                },
                                tint = if (isSpeaking) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (canRegenerate) {
                        IconButton(
                            onClick = onRegenerate,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("regen_msg_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.cd_regenerate),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingPulseDot() {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .alpha(alpha)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
    )
}

@Composable
private fun ComposerDock(
    inputText: String,
    isGenerating: Boolean,
    isListening: Boolean,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val aetherColors = LocalAetherColors.current

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, aetherColors.hairline),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = stringResource(R.string.hint_ask_anything),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !isGenerating) onSend()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_input_field")
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onMicClick,
                enabled = !isGenerating && !isListening,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("voice_mic_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Mic,
                    contentDescription = stringResource(R.string.cd_voice_input),
                    tint = if (isListening) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (isGenerating) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onStop)
                        .testTag("stop_generation_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_generation),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else {
                val canSend = inputText.isNotBlank()
                Surface(
                    shape = CircleShape,
                    color = if (canSend) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSend, onClick = onSend)
                        .testTag("send_message_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_message),
                            tint = if (canSend) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun AiModelLabel(modelId: String, provider: AiProvider): String {
    return when (provider) {
        AiProvider.GROQ -> when {
            modelId.contains("8b") -> "Groq • Llama 3.1 8B"
            modelId.contains("120b") -> "Groq • GPT-OSS 120B"
            else -> "Groq • Llama 3.3 70B"
        }
        AiProvider.GEMINI -> when {
            modelId.contains("flash-lite") -> "Gemini 3.5 Flash-Lite"
            else -> "Gemini 4 Hydrogen"
        }
    }
}
