package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

object UserMemoryType {
    const val LIKE = "like"
    const val DISLIKE = "dislike"
    const val TOPIC = "topic"
    const val ROUTINE = "routine"
    const val STYLE = "style"

    val ALL = setOf(LIKE, DISLIKE, TOPIC, ROUTINE, STYLE)

    fun normalize(raw: String?): String? {
        val clean = raw?.trim()?.lowercase().orEmpty()
        return if (clean in ALL) clean else null
    }
}

object UserMemorySource {
    const val CHAT = "chat"
    const val FEEDBACK = "feedback"
    const val MANUAL = "manual"
}

@Entity(tableName = "ai_search_cache")
data class AiSearchCacheEntity(
    @PrimaryKey val queryKey: String,
    val resultsJson: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "user_memory",
    indices = [Index(value = ["type"]), Index(value = ["createdAt"])],
)
data class UserMemoryEntity(
    @PrimaryKey val id: String,
    val type: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val source: String = UserMemorySource.CHAT,
)

@Entity(
    tableName = "ai_chat_messages",
    indices = [Index(value = ["createdAt"])],
)
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" | "assistant"
    val content: String,
    val appliedActionsJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "agent_action_log",
    indices = [Index(value = ["createdAt"])],
)
data class AgentActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actionType: String,
    val summaryBn: String,
    val payloadJson: String,
    val undoJson: String,
    val isUndone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Dao
interface AiSearchCacheDao {
    @Query("SELECT * FROM ai_search_cache WHERE queryKey = :queryKey LIMIT 1")
    suspend fun getByQueryKey(queryKey: String): AiSearchCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: AiSearchCacheEntity)

    @Query("DELETE FROM ai_search_cache WHERE createdAt < :minCreatedAt")
    suspend fun deleteOlderThan(minCreatedAt: Long)

    @Transaction
    suspend fun upsertAndPrune(entry: AiSearchCacheEntity, minCreatedAt: Long) {
        upsert(entry)
        deleteOlderThan(minCreatedAt)
    }

    @Query("DELETE FROM ai_search_cache")
    suspend fun clearAll()
}

@Dao
interface UserMemoryDao {
    @Query("SELECT * FROM user_memory ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<UserMemoryEntity>>

    @Query("SELECT * FROM user_memory ORDER BY createdAt DESC")
    suspend fun getAll(): List<UserMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: UserMemoryEntity)

    @Query("UPDATE user_memory SET type = :type, text = :text WHERE id = :id")
    suspend fun update(id: String, type: String, text: String)

    @Query("DELETE FROM user_memory WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM user_memory WHERE LOWER(text) = LOWER(:text) AND (:type IS NULL OR type = :type)")
    suspend fun deleteByText(text: String, type: String? = null)

    @Query("DELETE FROM user_memory")
    suspend fun clearAll()
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages ORDER BY id DESC LIMIT :limit")
    suspend fun getLatestDescending(limit: Int): List<AiChatMessageEntity>

    @Insert
    suspend fun insert(message: AiChatMessageEntity): Long

    @Query(
        """
        DELETE FROM ai_chat_messages
        WHERE id NOT IN (
            SELECT id FROM ai_chat_messages ORDER BY id DESC LIMIT :keepCount
        )
        """,
    )
    suspend fun trimToLatest(keepCount: Int = 200)

    @Transaction
    suspend fun insertAndTrim(message: AiChatMessageEntity, keepCount: Int = 200): Long {
        val id = insert(message)
        trimToLatest(keepCount)
        return id
    }

    @Query("DELETE FROM ai_chat_messages")
    suspend fun clearAll()
}

@Dao
interface AgentActionLogDao {
    @Query("SELECT * FROM agent_action_log ORDER BY id DESC LIMIT :limit")
    fun observeLatest(limit: Int = 20): Flow<List<AgentActionLogEntity>>

    @Query("SELECT * FROM agent_action_log ORDER BY id DESC LIMIT :limit")
    suspend fun getLatest(limit: Int = 20): List<AgentActionLogEntity>

    @Query("SELECT * FROM agent_action_log WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AgentActionLogEntity?

    @Insert
    suspend fun insert(entry: AgentActionLogEntity): Long

    @Query("UPDATE agent_action_log SET isUndone = :isUndone WHERE id = :id")
    suspend fun setUndone(id: Long, isUndone: Boolean)

    @Query("DELETE FROM agent_action_log")
    suspend fun clearAll()
}
