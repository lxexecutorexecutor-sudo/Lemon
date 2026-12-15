package com.example.data

import com.example.data.gguf.OfflineLlamaEngine
import com.example.data.local.MessageEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface AiStreamEvent {
    data class Chunk(val delta: String) : AiStreamEvent
    data class Completed(val fullText: String) : AiStreamEvent
}

interface AiRepository {
    val isLiveOfflineModelLoaded: Boolean
    fun streamReply(
        prompt: String,
        priorMessages: List<MessageEntity>,
        systemPrompt: String
    ): Flow<AiStreamEvent>
    fun stopActiveReply()
}

class HybridOfflineAiRepository(
    private val offlineEngine: OfflineLlamaEngine
) : AiRepository {

    override val isLiveOfflineModelLoaded: Boolean
        get() = offlineEngine.isModelLoaded

    override fun streamReply(
        prompt: String,
        priorMessages: List<MessageEntity>,
        systemPrompt: String
    ): Flow<AiStreamEvent> {
        return if (offlineEngine.isModelLoaded) {
            offlineEngine.streamChat(prompt, priorMessages, systemPrompt)
        } else {
            streamBuiltInKnowledgeReply(prompt, priorMessages)
        }
    }

    override fun stopActiveReply() {
        offlineEngine.stopPrediction()
    }

    private fun streamBuiltInKnowledgeReply(
        prompt: String,
        priorMessages: List<MessageEntity>
    ): Flow<AiStreamEvent> = flow {
        val answer = InternalKnowledgeBase.generateSmartAnswer(
            rawPrompt = prompt,
            priorMessages = priorMessages
        ).responseText
        val tokens = answer.split(Regex("(?<=\\s)"))
        val accumulated = StringBuilder()

        delay(160L)
        for (token in tokens) {
            accumulated.append(token)
            emit(AiStreamEvent.Chunk(token))
            delay(14L)
        }
        emit(AiStreamEvent.Completed(accumulated.toString()))
    }
}
