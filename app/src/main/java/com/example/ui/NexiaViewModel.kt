package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AiRequest
import com.example.data.AiRepository
import com.example.data.ChatRepository
import com.example.data.ConversationEntity
import com.example.data.MessageEntity
import com.example.data.NexiaMode
import com.example.data.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "NexiaViewModel"

data class NexiaUiState(
    val conversations: List<ConversationEntity> = emptyList(),
    val activeConversationId: Long? = null,
    val messages: List<MessageEntity> = emptyList(),
    val inputText: String = "",
    val attachedImageUri: String? = null,
    val selectedMode: NexiaMode = NexiaMode.BALANCED,
    val darkTheme: Boolean = true,
    val isGenerating: Boolean = false,
    val streamingMessageId: Long? = null,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val isLiveModelConnected: Boolean = true,
    val showDemoInfoDialog: Boolean = false,
    val showClearDialog: Boolean = false,
    val pendingDeleteConversation: ConversationEntity? = null,
)

class NexiaViewModel(
    private val chatRepository: ChatRepository,
    private val preferencesRepository: PreferencesRepository,
    private val aiRepository: AiRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NexiaUiState(isLiveModelConnected = aiRepository.isLiveModelConnected),
    )
    val uiState: StateFlow<NexiaUiState> = _uiState.asStateFlow()

    private var messagesJob: Job? = null
    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        darkTheme = prefs.darkTheme,
                        selectedMode = prefs.selectedMode,
                    )
                }
            }
        }

        viewModelScope.launch {
            chatRepository.conversations.collect { list ->
                _uiState.update { state ->
                    val currentActive = state.activeConversationId
                    val validActive = if (currentActive != null && list.any { it.id == currentActive }) {
                        currentActive
                    } else {
                        null
                    }
                    state.copy(
                        conversations = list,
                        activeConversationId = validActive,
                    )
                }
                val activeId = _uiState.value.activeConversationId
                if (activeId == null) {
                    messagesJob?.cancel()
                    _uiState.update { it.copy(messages = emptyList()) }
                }
            }
        }
    }

    fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun attachImage(uri: Uri?) {
        _uiState.update { it.copy(attachedImageUri = uri?.toString()) }
    }

    fun removeAttachedImage() {
        _uiState.update { it.copy(attachedImageUri = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setMode(mode: NexiaMode) {
        viewModelScope.launch {
            preferencesRepository.setSelectedMode(mode)
        }
        val activeId = _uiState.value.activeConversationId
        if (activeId != null) {
            viewModelScope.launch {
                chatRepository.touchConversation(activeId, mode)
            }
        }
    }

    fun toggleTheme() {
        val next = !_uiState.value.darkTheme
        viewModelScope.launch {
            preferencesRepository.setDarkTheme(next)
        }
    }

    fun createNewChat() {
        stopGeneration()
        messagesJob?.cancel()
        _uiState.update {
            it.copy(
                activeConversationId = null,
                messages = emptyList(),
                inputText = "",
                attachedImageUri = null,
                errorMessage = null,
            )
        }
    }

    fun selectConversation(conversationId: Long) {
        if (_uiState.value.activeConversationId == conversationId) return
        stopGeneration()
        _uiState.update {
            it.copy(
                activeConversationId = conversationId,
                attachedImageUri = null,
                errorMessage = null,
            )
        }
        observeConversationMessages(conversationId)
    }

    private fun observeConversationMessages(conversationId: Long) {
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            chatRepository.observeMessages(conversationId).collect { list ->
                _uiState.update { it.copy(messages = list) }
            }
        }
    }

    fun sendCurrentMessage() {
        val state = _uiState.value
        val prompt = state.inputText.trim()
        val imageUri = state.attachedImageUri
        if (prompt.isEmpty() && imageUri == null) return
        if (state.isGenerating) return

        val effectivePrompt = prompt.ifEmpty { "¿Qué puedes decirme sobre esta imagen?" }
        _uiState.update { it.copy(inputText = "", attachedImageUri = null, errorMessage = null) }
        sendPromptInternal(effectivePrompt, imageUri)
    }

    fun sendQuickPrompt(promptText: String) {
        if (_uiState.value.isGenerating) return
        _uiState.update { it.copy(errorMessage = null) }
        sendPromptInternal(promptText.trim(), null)
    }

    private fun sendPromptInternal(prompt: String, imageUri: String?) {
        val mode = _uiState.value.selectedMode
        val existingId = _uiState.value.activeConversationId

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            var assistantMessageId: Long? = null
            var lastEmitted = ""
            try {
                val conversationId = if (existingId == null) {
                    val title = generateConversationTitle(prompt)
                    val newId = chatRepository.createConversation(title = title, mode = mode)
                    _uiState.update { it.copy(activeConversationId = newId) }
                    observeConversationMessages(newId)
                    newId
                } else {
                    chatRepository.touchConversation(existingId, mode)
                    existingId
                }

                val historyBefore = chatRepository.getMessagesOnce(conversationId)
                chatRepository.addMessage(
                    conversationId = conversationId,
                    role = MessageEntity.ROLE_USER,
                    content = prompt,
                    imageUri = imageUri,
                    isSampleResponse = false,
                    mode = mode,
                )

                val placeholderId = chatRepository.addMessage(
                    conversationId = conversationId,
                    role = MessageEntity.ROLE_ASSISTANT,
                    content = "",
                    isSampleResponse = !aiRepository.isLiveModelConnected,
                    mode = mode,
                )
                assistantMessageId = placeholderId

                _uiState.update {
                    it.copy(
                        isGenerating = true,
                        streamingMessageId = placeholderId,
                        streamingText = "",
                        errorMessage = null,
                    )
                }

                aiRepository.streamReply(
                    AiRequest(
                        prompt = prompt,
                        history = historyBefore,
                        mode = mode,
                        imageUri = imageUri,
                    ),
                ).collect { partial ->
                    lastEmitted = partial
                    _uiState.update { it.copy(streamingText = partial) }
                }

                if (lastEmitted.isNotBlank()) {
                    chatRepository.updateMessageContent(placeholderId, lastEmitted)
                } else {
                    chatRepository.deleteMessage(placeholderId)
                    _uiState.update {
                        it.copy(errorMessage = "Nexia IA devolvió una respuesta vacía. Intenta de nuevo.")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                _uiState.update {
                    it.copy(errorMessage = "La respuesta tardó demasiado. Intenta de nuevo.")
                }
            } catch (e: CancellationException) {
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                _uiState.update {
                    it.copy(
                        errorMessage = e.localizedMessage
                            ?: "No se pudo conectar con Gemini. Verifica tu conexión e intenta de nuevo.",
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingMessageId = null,
                        streamingText = "",
                    )
                }
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
    }

    fun regenerateLastReply() {
        val state = _uiState.value
        if (state.isGenerating) return
        val conversationId = state.activeConversationId ?: return
        val lastUserMessage = state.messages.lastOrNull { it.isUser } ?: return
        val lastMessage = state.messages.lastOrNull()

        _uiState.update { it.copy(errorMessage = null) }
        viewModelScope.launch {
            if (lastMessage != null && !lastMessage.isUser) {
                chatRepository.deleteMessage(lastMessage.id)
            }
            streamAssistantReplyOnly(
                conversationId = conversationId,
                prompt = lastUserMessage.content,
                imageUri = lastUserMessage.imageUri,
                mode = state.selectedMode,
            )
        }
    }

    private fun streamAssistantReplyOnly(
        conversationId: Long,
        prompt: String,
        imageUri: String?,
        mode: NexiaMode,
    ) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            var assistantMessageId: Long? = null
            var lastEmitted = ""
            try {
                val history = chatRepository.getMessagesOnce(conversationId)
                    .dropLastWhile { it.isUser && it.content == prompt }
                val placeholderId = chatRepository.addMessage(
                    conversationId = conversationId,
                    role = MessageEntity.ROLE_ASSISTANT,
                    content = "",
                    isSampleResponse = !aiRepository.isLiveModelConnected,
                    mode = mode,
                )
                assistantMessageId = placeholderId
                _uiState.update {
                    it.copy(
                        isGenerating = true,
                        streamingMessageId = placeholderId,
                        streamingText = "",
                        errorMessage = null,
                    )
                }

                aiRepository.streamReply(
                    AiRequest(
                        prompt = prompt,
                        history = history,
                        mode = mode,
                        imageUri = imageUri,
                    ),
                ).collect { partial ->
                    lastEmitted = partial
                    _uiState.update { it.copy(streamingText = partial) }
                }

                if (lastEmitted.isNotBlank()) {
                    chatRepository.updateMessageContent(placeholderId, lastEmitted)
                } else {
                    chatRepository.deleteMessage(placeholderId)
                    _uiState.update {
                        it.copy(errorMessage = "Nexia IA devolvió una respuesta vacía. Intenta de nuevo.")
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Regeneration timed out", e)
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                _uiState.update {
                    it.copy(errorMessage = "La respuesta tardó demasiado. Intenta de nuevo.")
                }
            } catch (e: CancellationException) {
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regeneration failed", e)
                assistantMessageId?.let { id ->
                    if (lastEmitted.isNotBlank()) {
                        chatRepository.updateMessageContent(id, lastEmitted)
                    } else {
                        chatRepository.deleteMessage(id)
                    }
                }
                _uiState.update {
                    it.copy(
                        errorMessage = e.localizedMessage
                            ?: "No se pudo conectar con Gemini. Verifica tu conexión e intenta de nuevo.",
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingMessageId = null,
                        streamingText = "",
                    )
                }
            }
        }
    }

    fun requestClearChat() {
        if (_uiState.value.messages.isEmpty()) return
        _uiState.update { it.copy(showClearDialog = true) }
    }

    fun dismissClearDialog() {
        _uiState.update { it.copy(showClearDialog = false) }
    }

    fun confirmClearChat() {
        val activeId = _uiState.value.activeConversationId
        stopGeneration()
        _uiState.update { it.copy(showClearDialog = false, errorMessage = null) }
        if (activeId != null) {
            viewModelScope.launch {
                chatRepository.clearConversationMessages(activeId)
            }
        }
    }

    fun requestDeleteConversation(conversation: ConversationEntity) {
        _uiState.update { it.copy(pendingDeleteConversation = conversation) }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(pendingDeleteConversation = null) }
    }

    fun confirmDeleteConversation() {
        val target = _uiState.value.pendingDeleteConversation ?: return
        _uiState.update { it.copy(pendingDeleteConversation = null) }
        if (_uiState.value.activeConversationId == target.id) {
            stopGeneration()
            messagesJob?.cancel()
            _uiState.update {
                it.copy(
                    activeConversationId = null,
                    messages = emptyList(),
                    errorMessage = null,
                )
            }
        }
        viewModelScope.launch {
            chatRepository.deleteConversation(target.id)
        }
    }

    fun setDemoInfoDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showDemoInfoDialog = visible) }
    }

    private fun generateConversationTitle(prompt: String): String {
        val singleLine = prompt.replace('\n', ' ').trim()
        return if (singleLine.length <= 36) {
            singleLine
        } else {
            singleLine.take(36).substringBeforeLast(' ').ifBlank { singleLine.take(36) } + "…"
        }
    }

    class Factory(
        private val chatRepository: ChatRepository,
        private val preferencesRepository: PreferencesRepository,
        private val aiRepository: AiRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NexiaViewModel(chatRepository, preferencesRepository, aiRepository) as T
        }
    }
}
