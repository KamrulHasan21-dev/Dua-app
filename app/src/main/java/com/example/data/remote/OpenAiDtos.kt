package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ChatCompletionRequest(
    @Json(name = "model") val model: String,
    @Json(name = "messages") val messages: List<ChatMessageDto>,
    @Json(name = "max_tokens") val maxTokens: Int = 110,
    @Json(name = "temperature") val temperature: Double = 0.2,
)

@JsonClass(generateAdapter = true)
data class ChatMessageDto(
    @Json(name = "role") val role: String,
    @Json(name = "content") val content: String,
)

@JsonClass(generateAdapter = true)
data class ChatCompletionResponse(
    @Json(name = "choices") val choices: List<ChatChoiceDto>? = null,
)

@JsonClass(generateAdapter = true)
data class ChatChoiceDto(
    @Json(name = "message") val message: ChatCompletionMessageDto? = null,
    @Json(name = "finish_reason") val finishReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class ChatCompletionMessageDto(
    @Json(name = "role") val role: String? = null,
    @Json(name = "content") val content: String? = null,
    @Json(name = "reasoning_content") val reasoningContent: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiSelectionPayload(
    @Json(name = "action") val action: String? = null,
    @Json(name = "selectedDuaId") val selectedDuaId: String? = null,
    @Json(name = "reason") val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiTranslationPayload(
    @Json(name = "translation") val translation: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiSearchPayload(
    @Json(name = "results") val results: List<AiSearchItemDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AiSearchItemDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "reason") val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiChatAgentPayload(
    @Json(name = "reply") val reply: String? = null,
    @Json(name = "memory_updates") val memoryUpdates: List<AiMemoryUpdateDto>? = null,
    @Json(name = "actions") val actions: List<AiAgentActionDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AiMemoryUpdateDto(
    @Json(name = "op") val op: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiAgentActionDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "minutes") val minutes: Int? = null,
    @Json(name = "enabled") val enabled: Boolean? = null,
    @Json(name = "startHHmm") val startHHmm: String? = null,
    @Json(name = "endHHmm") val endHHmm: String? = null,
    @Json(name = "arabic") val arabic: Boolean? = null,
    @Json(name = "pronunciation") val pronunciation: Boolean? = null,
    @Json(name = "bengali") val bengali: Boolean? = null,
    @Json(name = "english") val english: Boolean? = null,
    @Json(name = "mode") val mode: String? = null,
    @Json(name = "id") val id: String? = null,
    @Json(name = "visible") val visible: Boolean? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiTimeScenePayload(
    @Json(name = "scene") val scene: String? = null,
    @Json(name = "headlineBn") val headlineBn: String? = null,
    @Json(name = "summaryBn") val summaryBn: String? = null,
    @Json(name = "suggestions") val suggestions: List<AiTimeSceneSuggestionDto>? = null,
)

@JsonClass(generateAdapter = true)
data class AiTimeSceneSuggestionDto(
    @Json(name = "titleBn") val titleBn: String? = null,
    @Json(name = "subtitleBn") val subtitleBn: String? = null,
    @Json(name = "actionType") val actionType: String? = null,
    @Json(name = "duaId") val duaId: String? = null,
    @Json(name = "iconKey") val iconKey: String? = null,
)

// --- Native Gemini REST generateContent DTOs (for Google Search Grounding) ---

@JsonClass(generateAdapter = true)
data class GeminiGenerateContentRequest(
    @Json(name = "systemInstruction") val systemInstruction: GeminiContentDto? = null,
    @Json(name = "contents") val contents: List<GeminiContentDto>,
    @Json(name = "tools") val tools: List<GeminiToolDto>? = null,
    @Json(name = "generationConfig") val generationConfig: GeminiGenerationConfigDto? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiContentDto(
    @Json(name = "role") val role: String? = null,
    @Json(name = "parts") val parts: List<GeminiPartDto>,
)

@JsonClass(generateAdapter = true)
data class GeminiPartDto(
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiToolDto(
    @Json(name = "google_search") val googleSearch: GeminiGoogleSearchDto? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGoogleSearchDto(
    @Json(name = "timeRangeFilter") val timeRangeFilter: String? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfigDto(
    @Json(name = "temperature") val temperature: Double = 0.3,
    @Json(name = "maxOutputTokens") val maxOutputTokens: Int = 2048,
)

@JsonClass(generateAdapter = true)
data class GeminiGenerateContentResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidateDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiCandidateDto(
    @Json(name = "content") val content: GeminiContentDto? = null,
    @Json(name = "groundingMetadata") val groundingMetadata: GeminiGroundingMetadataDto? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGroundingMetadataDto(
    @Json(name = "webSearchQueries") val webSearchQueries: List<String>? = null,
    @Json(name = "groundingChunks") val groundingChunks: List<GeminiGroundingChunkDto>? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGroundingChunkDto(
    @Json(name = "web") val web: GeminiGroundingWebDto? = null,
)

@JsonClass(generateAdapter = true)
data class GeminiGroundingWebDto(
    @Json(name = "uri") val uri: String? = null,
    @Json(name = "title") val title: String? = null,
)
