package com.example.data.remote

import com.example.data.local.db.DuaEntity
import com.example.domain.model.RecommendationContext
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class OpenAiCompatibleProvider(
    private val client: OkHttpClient = defaultClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : AIProvider {

    override val protocolName: String = "OpenAI-Compatible"

    override suspend fun selectVerifiedDuaId(
        config: AiApiConfig,
        context: RecommendationContext,
        candidates: List<DuaEntity>,
        topPreferredCategory: String?,
        currentDuaId: String?,
    ): AiSelectionResponse = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) {
            return@withContext AiSelectionResponse.Failed("কোনো যাচাইকৃত দোয়া পাওয়া যায়নি।")
        }
        val endpoint = validateAndBuildChatEndpoint(config.baseUrl)
            ?: return@withContext AiSelectionResponse.Failed("সঠিক HTTPS Base URL দিন (যেমন https://api.openai.com/v1)।")
        if (config.apiKey.isBlank() || config.modelName.isBlank()) {
            return@withContext AiSelectionResponse.Failed("API Key ও Model Name পূরণ করুন।")
        }

        // Ultra-compact candidate list (ID + category + tags only) to minimize token cost
        val compactCandidates = candidates.take(28).joinToString("\n") { d ->
            "${d.id}|${d.category}|${d.contextTags}"
        }
        val userContextSnippet = buildString {
            append("time=${context.timeSlot.key};hour=${context.hourOfDay};friday=${context.isFriday}")
            if (!currentDuaId.isNullOrBlank()) {
                append(";currentDuaId=$currentDuaId")
            }
            if (context.routineNote.isNotBlank()) {
                append(";routine=${context.routineNote.take(80)}")
            }
            if (context.focusKeywords.isNotBlank()) {
                append(";keywords=${context.focusKeywords.take(50)}")
            }
            if (!topPreferredCategory.isNullOrBlank()) {
                append(";favCat=$topPreferredCategory")
            }
        }

        val requestPayload = ChatCompletionRequest(
            model = config.modelName.trim(),
            messages = listOf(
                ChatMessageDto(
                    role = "system",
                    content = "Decide whether to keep currentDuaId (action:\"keep\") or switch (action:\"switch\") to the most relevant id from Candidates. Never invent text or assume sleep without context. Reply ONLY JSON: {\"action\":\"keep\"|\"switch\",\"selectedDuaId\":\"...\",\"reason\":\"short Bengali reason\"}",
                ),
                ChatMessageDto(
                    role = "user",
                    content = "Context: $userContextSnippet\nCandidates(id|category|tags):\n$compactCandidates",
                ),
            ),
            maxTokens = 110,
            temperature = 0.2,
        )

        val requestAdapter = moshi.adapter(ChatCompletionRequest::class.java)
        val responseAdapter = moshi.adapter(ChatCompletionResponse::class.java)
        val selectionAdapter = moshi.adapter(AiSelectionPayload::class.java)

        val bodyJson = requestAdapter.toJson(requestPayload)
        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiSelectionResponse.Failed(
                        "API ত্রুটি (HTTP ${response.code})। সংযোগ বা মডেল নাম যাচাই করুন।",
                    )
                }
                val rawBody = response.body?.string().orEmpty()
                val parsed = responseAdapter.fromJson(rawBody)
                val content = parsed?.choices?.firstOrNull()?.message?.content.orEmpty()
                val cleanJson = extractJsonObject(content)
                    ?: return@withContext AiSelectionResponse.Failed("AI থেকে সঠিক JSON উত্তর পাওয়া যায়নি।")
                val selection = selectionAdapter.fromJson(cleanJson)
                val action = selection?.action?.trim()?.lowercase().orEmpty()
                val chosenId = selection?.selectedDuaId?.trim().orEmpty()
                    .ifEmpty { if (action == "keep") currentDuaId.orEmpty() else "" }

                if (chosenId.isBlank() || candidates.none { it.id == chosenId }) {
                    return@withContext AiSelectionResponse.Failed("AI নির্বাচিত ID যাচাইকৃত ডাটাবেসে পাওয়া যায়নি।")
                }
                val keepCurrent = (action == "keep" || chosenId == currentDuaId) && currentDuaId != null
                val reason = selection?.reason?.trim()?.take(90).orEmpty()
                    .ifEmpty {
                        if (keepCurrent) "বর্তমান দোয়াটি এখনো সবচেয়ে প্রাসঙ্গিক"
                        else "AI প্রসঙ্গ অনুযায়ী নির্বাচিত"
                    }
                AiSelectionResponse.Selected(
                    duaId = chosenId,
                    reason = reason,
                    shouldKeepCurrent = keepCurrent,
                )
            }
        } catch (_: Exception) {
            AiSelectionResponse.Failed("নেটওয়ার্ক বা সার্ভার সংযোগ ব্যর্থ হয়েছে। লোকাল ইঞ্জিন সচল আছে।")
        }
    }

    override suspend fun translateDua(
        config: AiApiConfig,
        dua: DuaEntity,
        targetLanguage: TranslationTargetLanguage,
    ): AiTranslationResponse = withContext(Dispatchers.IO) {
        val endpoint = validateAndBuildChatEndpoint(config.baseUrl)
            ?: return@withContext AiTranslationResponse.Failure("সঠিক HTTPS Base URL দিন।")
        if (config.apiKey.isBlank() || config.modelName.isBlank()) {
            return@withContext AiTranslationResponse.Failure("AI অনুবাদের জন্য API Key ও Model Name সেট করুন।")
        }
        val sourceMeaningHint = when (targetLanguage) {
            TranslationTargetLanguage.BENGALI -> dua.englishTranslation
            TranslationTargetLanguage.ENGLISH -> dua.bengaliMeaning
        }
        if (dua.arabicText.isBlank() && sourceMeaningHint.isBlank()) {
            return@withContext AiTranslationResponse.Failure("অনুবাদের জন্য পর্যাপ্ত উৎস টেক্সট নেই।")
        }

        val userPrompt = buildString {
            append("Target language: ${targetLanguage.displayNameEn}\n")
            if (dua.arabicText.isNotBlank()) append("Arabic: ${dua.arabicText}\n")
            if (sourceMeaningHint.isNotBlank()) append("Reference translation: $sourceMeaningHint\n")
            if (dua.sourceReference.isNotBlank()) append("Source reference: ${dua.sourceReference}")
        }

        val payload = ChatCompletionRequest(
            model = config.modelName.trim(),
            messages = listOf(
                ChatMessageDto(
                    role = "system",
                    content = "Translate the Islamic supplication faithfully into natural ${targetLanguage.displayNameEn}. Keep it concise, accurate, and free of commentary. Reply ONLY JSON: {\"translation\":\"...\"}",
                ),
                ChatMessageDto(
                    role = "user",
                    content = userPrompt,
                ),
            ),
            maxTokens = 320,
            temperature = 0.2,
        )

        val requestAdapter = moshi.adapter(ChatCompletionRequest::class.java)
        val responseAdapter = moshi.adapter(ChatCompletionResponse::class.java)
        val translationAdapter = moshi.adapter(AiTranslationPayload::class.java)

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(requestAdapter.toJson(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiTranslationResponse.Failure("AI অনুবাদ ব্যর্থ হয়েছে (HTTP ${response.code})।")
                }
                val rawBody = response.body?.string().orEmpty()
                val parsed = responseAdapter.fromJson(rawBody)
                val content = parsed?.choices?.firstOrNull()?.message?.content.orEmpty()
                val cleanJson = extractJsonObject(content)
                    ?: return@withContext AiTranslationResponse.Failure("AI অনুবাদ থেকে সঠিক JSON পাওয়া যায়নি।")
                val translated = translationAdapter.fromJson(cleanJson)?.translation?.trim().orEmpty()
                if (translated.isBlank()) {
                    return@withContext AiTranslationResponse.Failure("AI অনুবাদ খালি ছিল।")
                }
                AiTranslationResponse.Success(
                    translatedText = translated,
                    modelName = config.modelName.trim(),
                )
            }
        } catch (_: Exception) {
            AiTranslationResponse.Failure("নেটওয়ার্ক ত্রুটির কারণে AI অনুবাদ সম্পন্ন হয়নি।")
        }
    }

    override suspend fun testConnection(config: AiApiConfig): AiConnectionTestResult =
        withContext(Dispatchers.IO) {
            val endpoint = validateAndBuildChatEndpoint(config.baseUrl)
                ?: return@withContext AiConnectionTestResult.Failure(
                    "সঠিক Base URL দিন (https://... বা লোকাল টেস্টে http://localhost)।",
                )
            if (config.apiKey.isBlank()) {
                return@withContext AiConnectionTestResult.Failure("API Key খালি রাখা যাবে না।")
            }
            if (config.modelName.isBlank()) {
                return@withContext AiConnectionTestResult.Failure("Model Name খালি রাখা যাবে না।")
            }

            val payload = ChatCompletionRequest(
                model = config.modelName.trim(),
                messages = listOf(
                    ChatMessageDto(role = "user", content = "Reply with OK"),
                ),
                maxTokens = 8,
                temperature = 0.0,
            )
            val requestAdapter = moshi.adapter(ChatCompletionRequest::class.java)
            val responseAdapter = moshi.adapter(ChatCompletionResponse::class.java)

            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${config.apiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(requestAdapter.toJson(payload).toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext AiConnectionTestResult.Failure(
                            "সংযোগ ব্যর্থ (HTTP ${response.code})। Base URL, Model বা Key পরীক্ষা করুন।",
                        )
                    }
                    val rawBody = response.body?.string().orEmpty()
                    val parsed = responseAdapter.fromJson(rawBody)
                    val reply = parsed?.choices?.firstOrNull()?.message?.content
                    if (reply.isNullOrBlank()) {
                        AiConnectionTestResult.Failure("সার্ভার সাড়া দিয়েছে কিন্তু Chat Completion উত্তর খালি।")
                    } else {
                        AiConnectionTestResult.Success("সংযোগ সফল! মডেল '${config.modelName.trim()}' প্রস্তুত।")
                    }
                }
            } catch (_: Exception) {
                AiConnectionTestResult.Failure("সার্ভারে পৌঁছানো যায়নি। ইন্টারনেট বা Base URL যাচাই করুন।")
            }
        }

    fun validateAndBuildChatEndpoint(rawBaseUrl: String): String? {
        val trimmed = rawBaseUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        val isLocalHost = parsed.host == "localhost" || parsed.host == "127.0.0.1" || parsed.host == "10.0.2.2"
        if (parsed.scheme != "https" && !(parsed.scheme == "http" && isLocalHost)) {
            return null
        }
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return raw.substring(start, end + 1)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}
