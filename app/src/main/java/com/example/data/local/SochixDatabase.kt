package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.AiMode
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.MessageRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modeName: String,
    val updatedAtMs: Long
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val roleName: String,
    val text: String,
    val imagePath: String? = null,
    val timestampMs: Long
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAtMs DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestampMs ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestampMs ASC, id ASC")
    suspend fun getMessages(sessionId: Long): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun updateSessionTitleAndTime(sessionId: Long, title: String, updatedAtMs: Long)

    @Query("UPDATE chat_sessions SET modeName = :modeName, updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun updateSessionMode(sessionId: Long, modeName: String, updatedAtMs: Long)

    @Query("UPDATE chat_sessions SET updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun touchSession(sessionId: Long, updatedAtMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)
}

@Database(
    entities = [ChatSessionEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SochixDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: SochixDatabase? = null

        fun getInstance(context: Context): SochixDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SochixDatabase::class.java,
                    "sochix_ai.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class ChatRepository(private val chatDao: ChatDao) {
    fun observeSessions(): Flow<List<ChatSession>> =
        chatDao.observeSessions().map { list ->
            list.map { entity ->
                ChatSession(
                    id = entity.id,
                    title = entity.title,
                    mode = runCatching { AiMode.valueOf(entity.modeName) }.getOrDefault(AiMode.ASSISTANT),
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessage>> =
        chatDao.observeMessages(sessionId).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun getMessages(sessionId: Long): List<ChatMessage> =
        chatDao.getMessages(sessionId).map { it.toDomain() }

    suspend fun createSession(title: String, mode: AiMode): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertSession(
            ChatSessionEntity(
                title = title,
                modeName = mode.name,
                updatedAtMs = now
            )
        )
    }

    suspend fun updateSessionTitle(sessionId: Long, title: String) {
        chatDao.updateSessionTitleAndTime(sessionId, title, System.currentTimeMillis())
    }

    suspend fun updateSessionMode(sessionId: Long, mode: AiMode) {
        chatDao.updateSessionMode(sessionId, mode.name, System.currentTimeMillis())
    }

    suspend fun addMessage(
        sessionId: Long,
        role: MessageRole,
        text: String,
        imagePath: String? = null
    ): Long {
        val now = System.currentTimeMillis()
        val id = chatDao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                roleName = role.name,
                text = text,
                imagePath = imagePath,
                timestampMs = now
            )
        )
        chatDao.touchSession(sessionId, now)
        return id
    }

    suspend fun deleteMessage(messageId: Long) {
        chatDao.deleteMessage(messageId)
    }

    suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSession(sessionId)
    }

    private fun ChatMessageEntity.toDomain() = ChatMessage(
        id = id,
        sessionId = sessionId,
        role = runCatching { MessageRole.valueOf(roleName) }.getOrDefault(MessageRole.USER),
        text = text,
        imagePath = imagePath,
        timestampMs = timestampMs
    )
}
