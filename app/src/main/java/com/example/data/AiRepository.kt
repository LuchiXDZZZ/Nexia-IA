package com.example.data

import kotlinx.coroutines.flow.Flow

data class AiRequest(
    val prompt: String,
    val history: List<MessageEntity>,
    val mode: NexiaMode,
    val imageUri: String? = null,
)

/**
 * Single gateway for all AI calls in Nexia IA.
 */
interface AiRepository {
    val isLiveModelConnected: Boolean
    fun streamReply(request: AiRequest): Flow<String>
}
