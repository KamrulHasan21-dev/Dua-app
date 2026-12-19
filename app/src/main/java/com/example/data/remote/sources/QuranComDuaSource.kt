package com.example.data.remote.sources

import com.example.data.local.db.DuaSourceType
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

@JsonClass(generateAdapter = true)
internal data class QuranComVerseEnvelope(
    @Json(name = "verse") val verse: QuranComVerseDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComVerseDto(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "verse_key") val verseKey: String? = null,
    @Json(name = "text_uthmani") val textUthmani: String? = null,
    @Json(name = "translations") val translations: List<QuranComTranslationDto>? = null,
    @Json(name = "audio") val audio: QuranComAudioDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComTranslationDto(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "resource_id") val resourceId: Int? = null,
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComAudioDto(
    @Json(name = "url") val url: String? = null,
)

/**
 * Second source / fallback for Quranic verses using Quran.com API v4.
 * Endpoint shape: /verses/by_key/{surah}:{ayah}?fields=text_uthmani&translations=161,20&audio=7
 *   - 161: Taisirul Quran (Bengali)
 *   - 20: Saheeh International (English)
 *   - audio=7: Mishary Rashid Alafasy
 */
class QuranComDuaSource(
    private val quranRefs: List<QuranDuaRefItem>,
    private val baseUrl: String = BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.createClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : DuaSource {

    override val sourceKey: String = SOURCE_KEY
    override val sourceDisplayName: String = DISPLAY_NAME

    private val envelopeAdapter = moshi.adapter(QuranComVerseEnvelope::class.java)

    override suspend fun fetch(): List<DuaDto> = fetchRefs(quranRefs)

    suspend fun fetchRefs(refs: List<QuranDuaRefItem>): List<DuaDto> = withContext(Dispatchers.IO) {
        if (refs.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<DuaDto>()
        var lastError: Exception? = null
        var consecutiveFailures = 0

        for (item in refs) {
            try {
                val dto = fetchOne(item)
                if (dto != null) {
                    results.add(dto)
                    consecutiveFailures = 0
                }
            } catch (e: Exception) {
                lastError = e
                consecutiveFailures++
                if (results.isEmpty() && consecutiveFailures >= MAX_INITIAL_FAILURES) {
                    throw lastError
                }
            }
        }
        if (results.isEmpty() && lastError != null) {
            throw lastError
        }
        results
    }

    suspend fun fetchOne(item: QuranDuaRefItem): DuaDto? = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/verses/by_key/${item.ref}" +
            "?fields=text_uthmani&translations=$TRANSLATION_BN_ID,$TRANSLATION_EN_ID&audio=$RECITER_ALAFASY_ID"
        val raw = SourceHttpHelper.getStringWithRetry(client, url)
        parseVerseResponse(raw, item)
    }

    internal fun parseVerseResponse(rawJson: String, item: QuranDuaRefItem): DuaDto? {
        val envelope = runCatching { envelopeAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return null
        val verse = envelope.verse ?: return null
        val arabic = verse.textUthmani?.trim().orEmpty()
        if (arabic.isBlank()) return null

        var bengali = ""
        var english = ""
        for (tr in verse.translations.orEmpty()) {
            val cleaned = cleanHtml(tr.text.orEmpty())
            when (tr.resourceId) {
                TRANSLATION_BN_ID -> if (cleaned.isNotBlank()) bengali = cleaned
                TRANSLATION_EN_ID -> if (cleaned.isNotBlank()) english = cleaned
                else -> if (english.isBlank() && cleaned.isNotBlank()) english = cleaned
            }
        }

        val audioUrl = normalizeAudioUrl(verse.audio?.url)
        val refKey = verse.verseKey?.trim()?.takeIf { it.isNotBlank() } ?: item.ref

        return DuaDto(
            stableKey = refKey,
            quranRef = refKey,
            titleBn = item.titleBn.ifBlank { "কুরআনের দোয়া ($refKey)" },
            titleEn = item.titleEn.ifBlank { "Quranic Supplication $refKey" },
            arabicText = arabic,
            bengaliMeaning = bengali,
            englishTranslation = english,
            sourceReference = "Quran $refKey",
            category = item.category.ifBlank { "Quranic Duas" },
            contextTags = item.tags.ifBlank { "quranic" },
            audioUrl = audioUrl,
            audioSource = if (audioUrl.isNotBlank()) "Quran.com v4 (Alafasy)" else "",
            sourceName = DISPLAY_NAME,
            sourceType = DuaSourceType.QURAN_COM,
            remoteId = verse.id?.toString() ?: refKey,
            isArabicFromVerifiedApi = true,
        )
    }

    internal fun normalizeAudioUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> "$AUDIO_CDN_PREFIX${trimmed.trimStart('/')}"
        }
    }

    private fun cleanHtml(raw: String): String = raw
        .replace(SUP_TAG_REGEX, "")
        .replace(ANY_HTML_TAG_REGEX, "")
        .replace(WHITESPACE_REGEX, " ")
        .trim()

    companion object {
        const val SOURCE_KEY = "https://api.quran.com/api/v4"
        const val BASE_URL = "https://api.quran.com/api/v4"
        const val DISPLAY_NAME = "Quran.com API v4"
        const val AUDIO_CDN_PREFIX = "https://verses.quran.com/"
        const val TRANSLATION_BN_ID = 161
        const val TRANSLATION_EN_ID = 20
        const val RECITER_ALAFASY_ID = 7
        private const val MAX_INITIAL_FAILURES = 4

        private val SUP_TAG_REGEX = Regex("<sup[^>]*>.*?</sup>", RegexOption.IGNORE_CASE)
        private val ANY_HTML_TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
