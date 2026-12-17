package com.example.data.remote

import com.example.data.local.db.DuaEntity
import com.example.domain.model.RecommendationContext

data class AiApiConfig(
    val protocol: String,
    val baseUrl: String,
    val apiKey: String,
    val modelName: String,
)

sealed class AiSelectionResponse {
    data class Selected(val duaId: String, val reason: String) : AiSelectionResponse()
    data class Failed(val userSafeMessage: String) : AiSelectionResponse()
}

sealed class AiConnectionTestResult {
    data class Success(val message: String) : AiConnectionTestResult()
    data class Failure(val userSafeMessage: String) : AiConnectionTestResult()
}

/**
 * Modular AI provider contract. Providers may ONLY select existing verified Dua IDs
 * and must never generate or alter religious texts, translations, or references.
 */
interface AIProvider {
    val protocolName: String

    suspend fun selectVerifiedDuaId(
        config: AiApiConfig,
        context: RecommendationContext,
        candidates: List<DuaEntity>,
        topPreferredCategory: String?,
    ): AiSelectionResponse

    suspend fun testConnection(config: AiApiConfig): AiConnectionTestResult
}
