package com.example.data

import kotlinx.coroutines.flow.Flow

class ChatRepository(private val chatDao: ChatDao) {
    val conversations: Flow<List<ConversationEntity>> = chatDao.observeConversations()

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity> =
        chatDao.getMessagesOnce(conversationId)

    suspend fun createConversation(title: String, mode: NexiaMode): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertConversation(
            ConversationEntity(
                title = title,
                modeName = mode.name,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun renameConversation(id: Long, title: String) {
        chatDao.updateConversationTitle(id, title, System.currentTimeMillis())
    }

    suspend fun touchConversation(id: Long, mode: NexiaMode) {
        chatDao.touchConversation(id, mode.name, System.currentTimeMillis())
    }

    suspend fun deleteConversation(id: Long) {
        chatDao.deleteConversation(id)
    }

    suspend fun addMessage(
        conversationId: Long,
        role: String,
        content: String,
        imageUri: String? = null,
        isSampleResponse: Boolean = false,
        mode: NexiaMode = NexiaMode.BALANCED,
    ): Long = chatDao.insertMessage(
        MessageEntity(
            conversationId = conversationId,
            role = role,
            content = content,
            imageUri = imageUri,
            isSampleResponse = isSampleResponse,
            modeName = mode.name,
            timestamp = System.currentTimeMillis(),
        ),
    )

    suspend fun updateMessageContent(messageId: Long, content: String) {
        chatDao.updateMessageContent(messageId, content)
    }

    suspend fun clearConversationMessages(conversationId: Long) {
        chatDao.clearMessages(conversationId)
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.deleteMessage(messageId)
    }
}
