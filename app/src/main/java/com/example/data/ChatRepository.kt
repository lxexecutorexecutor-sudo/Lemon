package com.example.data

import com.example.data.local.ChatDao
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(
    private val chatDao: ChatDao,
    private val accountManager: DeviceAccountManager
) {
    val accountFlow: Flow<DeviceAccount> = accountManager.accountFlow

    suspend fun ensureAccountInitialized(): DeviceAccount = accountManager.ensureAccountInitialized()

    suspend fun completeWelcome(displayName: String?, notificationsEnabled: Boolean) {
        accountManager.completeWelcome(displayName, notificationsEnabled)
    }

    suspend fun updateDisplayName(name: String) = accountManager.updateDisplayName(name)

    suspend fun setNotificationsEnabled(enabled: Boolean) =
        accountManager.setNotificationsEnabled(enabled)

    suspend fun setNotifyOnResponseReady(enabled: Boolean) =
        accountManager.setNotifyOnResponseReady(enabled)

    suspend fun setActiveGgufFileName(fileName: String?) =
        accountManager.setActiveGgufFileName(fileName)

    suspend fun setCustomSystemPrompt(prompt: String) =
        accountManager.setCustomSystemPrompt(prompt)

    suspend fun resetWelcomeForPreview() = accountManager.resetWelcomeForPreview()

    fun observeConversations(deviceAccountId: String): Flow<List<ConversationEntity>> =
        chatDao.observeConversations(deviceAccountId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    fun countConversations(deviceAccountId: String): Flow<Int> =
        chatDao.countConversations(deviceAccountId)

    fun countMessages(deviceAccountId: String): Flow<Int> =
        chatDao.countMessages(deviceAccountId)

    suspend fun createConversation(deviceAccountId: String, firstPrompt: String): ConversationEntity {
        val now = System.currentTimeMillis()
        val title = firstPrompt.trim()
            .replace("\n", " ")
            .take(42)
            .let { if (firstPrompt.trim().length > 42) "$it…" else it }
            .ifBlank { "Nueva conversación" }

        val entity = ConversationEntity(
            id = UUID.randomUUID().toString(),
            deviceAccountId = deviceAccountId,
            title = title,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertConversation(entity)
        return entity
    }

    suspend fun touchConversation(conversation: ConversationEntity) {
        chatDao.upsertConversation(conversation.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        attachments: List<ChatAttachment> = emptyList(),
        isSampleNotice: Boolean = false
    ): MessageEntity {
        val entity = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = role,
            content = content,
            attachmentsJson = AttachmentHelper.encodeList(attachments),
            isSampleNotice = isSampleNotice,
            createdAt = System.currentTimeMillis()
        )
        chatDao.insertMessage(entity)
        return entity
    }

    suspend fun updateMessageContent(messageId: String, content: String) {
        chatDao.updateMessageContent(messageId, content)
    }

    suspend fun deleteConversation(conversationId: String) {
        chatDao.deleteConversation(conversationId)
    }

    suspend fun deleteAllConversations(deviceAccountId: String) {
        chatDao.deleteAllConversations(deviceAccountId)
    }
}
