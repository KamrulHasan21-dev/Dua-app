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
    @Json(name = "message") val message: ChatMessageDto? = null,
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
