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
