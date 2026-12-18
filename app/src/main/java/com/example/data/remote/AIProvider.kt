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
    data class Selected(
        val duaId: String,
        val reason: String,
        val shouldKeepCurrent: Boolean = false,
    ) : AiSelectionResponse()

    data class Failed(val userSafeMessage: String) : AiSelectionResponse()
}

sealed class AiConnectionTestResult {
    data class Success(val message: String) : AiConnectionTestResult()
    data class Failure(val userSafeMessage: String) : AiConnectionTestResult()
}

enum class TranslationTargetLanguage(val code: String, val displayNameEn: String) {
    BENGALI("bn", "Bengali"),
    ENGLISH("en", "English"),
}

sealed class AiTranslationResponse {
    data class Success(val translatedText: String, val modelName: String) : AiTranslationResponse()
    data class Failure(val userSafeMessage: String) : AiTranslationResponse()
}

/**
 * Modular AI provider contract. Providers may ONLY select existing verified Dua IDs
 * (or decide to keep the current relevant verified Dua) and generate clearly-marked
 * fallback translations when a user-selected language is missing—never altering
 * source Arabic text, references, or approved human translations.
 */
interface AIProvider {
    val protocolName: String

    suspend fun selectVerifiedDuaId(
        config: AiApiConfig,
        context: RecommendationContext,
        candidates: List<DuaEntity>,
        topPreferredCategory: String?,
        currentDuaId: String? = null,
    ): AiSelectionResponse

    suspend fun translateDua(
        config: AiApiConfig,
        dua: DuaEntity,
        targetLanguage: TranslationTargetLanguage,
    ): AiTranslationResponse

    suspend fun testConnection(config: AiApiConfig): AiConnectionTestResult
}
