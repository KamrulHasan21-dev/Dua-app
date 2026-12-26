package com.example.data.remote

import com.example.data.local.db.DuaEntity
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.model.TimeSceneSuggestion
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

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

data class AiCatalogIndexItem(
    val id: String,
    val titleBn: String,
    val titleEn: String,
    val category: String,
    val keywords: List<String>,
) {
    fun toCompactLine(): String =
        "$id|$titleBn|$titleEn|$category|${keywords.joinToString(",")}"
}

data class AiSearchMatch(
    val id: String,
    val reason: String,
)

sealed class AiSearchResponse {
    data class Success(val matches: List<AiSearchMatch>) : AiSearchResponse()
    data class Failure(val userSafeMessage: String) : AiSearchResponse()
}

data class AiChatHistoryMessage(
    val role: String, // "user" | "assistant"
    val content: String,
)

data class AiMemoryUpdateCommand(
    val op: String, // "add" | "remove"
    val type: String, // like | dislike | topic | routine | style
    val text: String,
)

@JsonClass(generateAdapter = true)
data class AiWebSource(
    @Json(name = "title") val title: String,
    @Json(name = "url") val url: String,
)

sealed class AiChatAgentResponse {
    data class Success(
        val reply: String,
        val memoryUpdates: List<AiMemoryUpdateCommand>,
        val actions: List<AiAgentActionDto>,
        val webSources: List<AiWebSource> = emptyList(),
        val usedWebSearch: Boolean = false,
    ) : AiChatAgentResponse()

    data class Failure(val userSafeMessage: String) : AiChatAgentResponse()
}

sealed class AiTimeSceneResponse {
    data class Success(
        val scene: ContextTimeSlot,
        val headlineBn: String,
        val summaryBn: String,
        val suggestions: List<TimeSceneSuggestion>,
    ) : AiTimeSceneResponse()

    data class Failure(val userSafeMessage: String) : AiTimeSceneResponse()
}

/**
 * Modular AI provider contract. Providers may ONLY select existing verified Dua IDs,
 * generate clearly-marked fallback translations, return structured search suggestions,
 * or emit strictly validated chat/settings agent JSON.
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

    suspend fun searchDuasWithAi(
        config: AiApiConfig,
        query: String,
        catalogIndex: List<AiCatalogIndexItem>,
        userMemoryLines: List<String> = emptyList(),
    ): AiSearchResponse = AiSearchResponse.Failure("এই প্রোভাইডার AI সার্চ সমর্থন করে না।")

    suspend fun chatWithAgent(
        config: AiApiConfig,
        historyLast12: List<AiChatHistoryMessage>,
        userMemoryLines: List<String>,
        settingsSnapshot: String,
        catalogSummaryLines: List<String> = emptyList(),
        enableWebSearch: Boolean = true,
        currentTimeContext: String = "",
    ): AiChatAgentResponse = AiChatAgentResponse.Failure("এই প্রোভাইডার AI চ্যাট সমর্থন করে না।")

    suspend fun determineTimeScene(
        config: AiApiConfig,
        context: RecommendationContext,
        minuteOfHour: Int,
        candidates: List<DuaEntity>,
        userMemoryLines: List<String> = emptyList(),
    ): AiTimeSceneResponse = AiTimeSceneResponse.Failure("এই প্রোভাইডার AI সময় দৃশ্য সমর্থন করে না।")

    suspend fun testConnection(config: AiApiConfig): AiConnectionTestResult
}
