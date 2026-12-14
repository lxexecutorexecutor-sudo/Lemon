package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query(
        "SELECT * FROM conversations WHERE deviceAccountId = :deviceAccountId ORDER BY updatedAt DESC"
    )
    fun observeConversations(deviceAccountId: String): Flow<List<ConversationEntity>>

    @Query(
        "SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC"
    )
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Query("UPDATE messages SET content = :content WHERE id = :messageId")
    suspend fun updateMessageContent(messageId: String, content: String)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("DELETE FROM conversations WHERE deviceAccountId = :deviceAccountId")
    suspend fun deleteAllConversations(deviceAccountId: String)

    @Query("SELECT COUNT(*) FROM conversations WHERE deviceAccountId = :deviceAccountId")
    fun countConversations(deviceAccountId: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM messages m INNER JOIN conversations c ON m.conversationId = c.id WHERE c.deviceAccountId = :deviceAccountId"
    )
    fun countMessages(deviceAccountId: String): Flow<Int>
}
