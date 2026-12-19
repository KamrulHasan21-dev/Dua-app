package com.example.data.repository

import com.example.data.local.db.AgentActionLogDao
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.AiChatDao
import com.example.data.local.db.AiChatMessageEntity
import kotlinx.coroutines.flow.Flow

class AiChatRepository(
    private val aiChatDao: AiChatDao,
    private val actionLogDao: AgentActionLogDao,
) {
    val messages: Flow<List<AiChatMessageEntity>> = aiChatDao.observeAll()
    val recentActionLogs: Flow<List<AgentActionLogEntity>> = actionLogDao.observeLatest(20)

    suspend fun getLastMessagesForContext(limit: Int = 12): List<AiChatMessageEntity> =
        aiChatDao.getLatestDescending(limit).reversed()

    suspend fun appendMessage(
        role: String,
        content: String,
        appliedActionsJson: String = "[]",
    ): Long {
        val id = aiChatDao.insert(
            AiChatMessageEntity(
                role = role,
                content = content.trim(),
                appliedActionsJson = appliedActionsJson,
                createdAt = System.currentTimeMillis(),
            ),
        )
        aiChatDao.trimToLatest(MAX_STORED_MESSAGES)
        return id
    }

    suspend fun clearChat() {
        aiChatDao.clearAll()
    }

    suspend fun logAgentAction(
        actionType: String,
        summaryBn: String,
        payloadJson: String,
        undoJson: String,
    ): Long = actionLogDao.insert(
        AgentActionLogEntity(
            actionType = actionType,
            summaryBn = summaryBn,
            payloadJson = payloadJson,
            undoJson = undoJson,
            isUndone = false,
            createdAt = System.currentTimeMillis(),
        ),
    )

    suspend fun getActionLogById(id: Long): AgentActionLogEntity? = actionLogDao.getById(id)

    suspend fun getRecentActionLogs(limit: Int = 20): List<AgentActionLogEntity> =
        actionLogDao.getLatest(limit)

    suspend fun markActionUndone(id: Long) {
        actionLogDao.setUndone(id, true)
    }

    companion object {
        const val MAX_STORED_MESSAGES = 200
    }
}
