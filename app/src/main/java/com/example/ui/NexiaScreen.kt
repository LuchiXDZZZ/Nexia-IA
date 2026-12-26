package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ChatComposer
import com.example.ui.components.ConfirmClearDialog
import com.example.ui.components.ConfirmDeleteConversationDialog
import com.example.ui.components.DemoInfoDialog
import com.example.ui.components.MessageBubble
import com.example.ui.components.NexiaHistoryDrawer
import com.example.ui.components.NexiaTopBar
import com.example.ui.components.PreviewNoticeCard
import com.example.ui.components.WelcomeView
import kotlinx.coroutines.launch

@Composable
fun NexiaScreen(
    viewModel: NexiaViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val copiedText = stringResource(R.string.copied_toast)
    val shareSubject = stringResource(R.string.share_subject)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(uri)
        }
    }

    // Close drawer with system Back button before exiting app
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    // Keep scrolled to latest message when new messages arrive or stream
    LaunchedEffect(uiState.messages.size, uiState.streamingText.length / 40) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            NexiaHistoryDrawer(
                conversations = uiState.conversations,
                activeConversationId = uiState.activeConversationId,
                darkTheme = uiState.darkTheme,
                onNewChat = {
                    viewModel.createNewChat()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { id ->
                    viewModel.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { conversation ->
                    viewModel.requestDeleteConversation(conversation)
                },
                onToggleTheme = viewModel::toggleTheme,
            )
        },
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                NexiaTopBar(
                    hasMessages = uiState.messages.isNotEmpty(),
                    isLiveConnected = uiState.isLiveModelConnected,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onNewChat = viewModel::createNewChat,
                    onClearChat = viewModel::requestClearChat,
                    onDemoBadgeClick = { viewModel.setDemoInfoDialogVisible(true) },
                )
            },
            bottomBar = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ChatComposer(
                        inputText = uiState.inputText,
                        attachedImageUri = uiState.attachedImageUri,
                        isGenerating = uiState.isGenerating,
                        onInputChange = viewModel::updateInputText,
                        onSend = viewModel::sendCurrentMessage,
                        onStop = viewModel::stopGeneration,
                        onPickImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onRemoveImage = viewModel::removeAttachedImage,
                        modifier = Modifier.widthIn(max = 760.dp),
                    )
                }
            },
        ) { innerPadding ->
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                AnimatedContent(
                    targetState = uiState.messages.isEmpty(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "nexia_screen_state",
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp),
                ) { isEmpty ->
                    if (isEmpty) {
                        WelcomeView(
                            selectedMode = uiState.selectedMode,
                            isLiveConnected = uiState.isLiveModelConnected,
                            onSelectMode = viewModel::setMode,
                            onQuickPromptClick = viewModel::sendQuickPrompt,
                            onDemoInfoClick = { viewModel.setDemoInfoDialogVisible(true) },
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!uiState.isLiveModelConnected) {
                                PreviewNoticeCard(
                                    onClick = { viewModel.setDemoInfoDialogVisible(true) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 12.dp,
                                    bottom = 16.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                itemsIndexed(
                                    items = uiState.messages,
                                    key = { _, msg -> msg.id },
                                ) { index, message ->
                                    val isStreamingThis =
                                        uiState.isGenerating && uiState.streamingMessageId == message.id
                                    val displayText = if (isStreamingThis) {
                                        uiState.streamingText
                                    } else {
                                        message.content
                                    }
                                    val isLastAssistant =
                                        index == uiState.messages.lastIndex && !message.isUser

                                    MessageBubble(
                                        message = message,
                                        displayText = displayText,
                                        isStreaming = isStreamingThis,
                                        showRegenerate = isLastAssistant && !uiState.isGenerating,
                                        onCopy = { text ->
                                            clipboard.setText(AnnotatedString(text))
                                            scope.launch {
                                                snackbarHostState.showSnackbar(copiedText)
                                            }
                                        },
                                        onShare = { text ->
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, shareSubject)
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(
                                                Intent.createChooser(sendIntent, shareSubject),
                                            )
                                        },
                                        onRegenerate = viewModel::regenerateLastReply,
                                    )
                                }
                            }
                            if (uiState.errorMessage != null) {
                                ErrorBannerCard(
                                    message = uiState.errorMessage.orEmpty(),
                                    onRetry = viewModel::regenerateLastReply,
                                    onDismiss = viewModel::dismissError,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showDemoInfoDialog) {
        DemoInfoDialog(onDismiss = { viewModel.setDemoInfoDialogVisible(false) })
    }

    if (uiState.showClearDialog) {
        ConfirmClearDialog(
            onConfirm = viewModel::confirmClearChat,
            onDismiss = viewModel::dismissClearDialog,
        )
    }

    val pendingDelete = uiState.pendingDeleteConversation
    if (pendingDelete != null) {
        ConfirmDeleteConversationDialog(
            conversationTitle = pendingDelete.title,
            onConfirm = viewModel::confirmDeleteConversation,
            onDismiss = viewModel::dismissDeleteDialog,
        )
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 6.dp, end = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(20.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.error_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_dismiss),
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
            ) {
                TextButton(onClick = onRetry) {
                    Text(
                        text = stringResource(R.string.action_retry),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
