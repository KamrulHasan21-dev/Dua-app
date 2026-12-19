package com.example.data.remote.sources

import com.example.data.local.db.DuaSourceType
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

@JsonClass(generateAdapter = true)
internal data class HisnChapterDto(
    @Json(name = "ID") val id: Int? = null,
    @Json(name = "TITLE") val title: String? = null,
    @Json(name = "AUDIO_URL") val audioUrlAlt: String? = null,
    @Json(name = "AUDIO") val audioUrl: String? = null,
    @Json(name = "TEXT") val textUrl: String? = null,
    @Json(name = "URL") val url: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class HisnItemDto(
    @Json(name = "ID") val id: Int? = null,
    @Json(name = "ARABIC_TEXT") val arabicText: String? = null,
    @Json(name = "Text") val textAlt: String? = null,
    @Json(name = "AUDIO") val audio: String? = null,
    @Json(name = "AUDIO_URL") val audioAlt: String? = null,
    @Json(name = "REPEAT") val repeat: Int? = null,
    @Json(name = "TRANSLATED_TEXT") val translatedText: String? = null,
    @Json(name = "LANGUAGE_ARABIC_TRANSLATED_TEXT") val transliteration: String? = null,
)

/**
 * Fetches Hisn al-Muslim supplications and audio URLs from https://www.hisnmuslim.com/api/.
 * Uses English ("en") as primary index + chapter files, optionally enriches with Arabic ("ar")
 * and Bengali ("bn") if reachable. Gracefully skips missing language feeds.
 */
class HisnAlMuslimDuaSource(
    private val baseUrl: String = BASE_URL,
    private val maxChapters: Int = DEFAULT_MAX_CHAPTERS,
    private val client: OkHttpClient = SourceHttpHelper.createClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : DuaSource {

    override val sourceKey: String = SOURCE_KEY
    override val sourceDisplayName: String = DISPLAY_NAME

    private val chapterMapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        Types.newParameterizedType(List::class.java, HisnChapterDto::class.java),
    )
    private val itemMapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        Types.newParameterizedType(List::class.java, HisnItemDto::class.java),
    )
    private val chapterMapAdapter = moshi.adapter<Map<String, List<HisnChapterDto>>>(chapterMapType)
    private val itemMapAdapter = moshi.adapter<Map<String, List<HisnItemDto>>>(itemMapType)

    override suspend fun fetch(): List<DuaDto> = withContext(Dispatchers.IO) {
        val enChaptersRaw = SourceHttpHelper.getStringWithRetry(
            client,
            "${baseUrl.trimEnd('/')}/en/husn_en.json",
        )
        val enChapters = parseChapters(enChaptersRaw).take(maxChapters)
        if (enChapters.isEmpty()) return@withContext emptyList()

        // Optional Bengali index — gracefully skip if unavailable (404 / format change)
        val bnChapterIds = runCatching {
            val bnRaw = SourceHttpHelper.getStringWithRetry(
                client,
                "${baseUrl.trimEnd('/')}/bn/husn_bn.json",
                maxAttempts = 1,
            )
            parseChapters(bnRaw).mapNotNull { it.id }.toSet()
        }.getOrDefault(emptySet())

        val collected = mutableListOf<DuaDto>()
        var lastError: Exception? = null

        for (chapter in enChapters) {
            val chId = chapter.id ?: continue
            val chTitle = chapter.title?.trim().orEmpty().ifBlank { "Hisn al-Muslim #$chId" }
            val chapterFallbackAudio = normalizeUrl(chapter.audioUrl ?: chapter.audioUrlAlt)

            val enItems = try {
                val rawEn = SourceHttpHelper.getStringWithRetry(
                    client,
                    "${baseUrl.trimEnd('/')}/en/$chId.json",
                )
                parseItems(rawEn)
            } catch (e: Exception) {
                lastError = e
                emptyList()
            }

            if (enItems.isEmpty()) continue

            val bnItems = if (chId in bnChapterIds) {
                runCatching {
                    val rawBn = SourceHttpHelper.getStringWithRetry(
                        client,
                        "${baseUrl.trimEnd('/')}/bn/$chId.json",
                        maxAttempts = 1,
                    )
                    parseItems(rawBn)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            enItems.forEachIndexed { idx, item ->
                val dto = mapItemToDto(
                    chapterId = chId,
                    chapterTitle = chTitle,
                    chapterFallbackAudio = chapterFallbackAudio,
                    index = idx + 1,
                    enItem = item,
                    bnItem = bnItems.getOrNull(idx),
                )
                if (dto != null) collected.add(dto)
            }
        }

        if (collected.isEmpty() && lastError != null) {
            throw lastError
        }
        collected
    }

    internal fun parseChapters(rawJson: String): List<HisnChapterDto> {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()
        val map = runCatching { chapterMapAdapter.fromJson(cleaned) }.getOrNull() ?: return emptyList()
        return map.values.firstOrNull().orEmpty()
    }

    internal fun parseItems(rawJson: String): List<HisnItemDto> {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()
        val map = runCatching { itemMapAdapter.fromJson(cleaned) }.getOrNull() ?: return emptyList()
        return map.values.firstOrNull().orEmpty()
    }

    internal fun mapItemToDto(
        chapterId: Int,
        chapterTitle: String,
        chapterFallbackAudio: String,
        index: Int,
        enItem: HisnItemDto,
        bnItem: HisnItemDto? = null,
    ): DuaDto? {
        val arabic = (enItem.arabicText ?: enItem.textAlt ?: bnItem?.arabicText ?: bnItem?.textAlt)
            ?.trim().orEmpty()
        if (arabic.isBlank()) return null

        val itemAudio = normalizeUrl(enItem.audio ?: enItem.audioAlt ?: bnItem?.audio ?: bnItem?.audioAlt)
            .ifBlank { chapterFallbackAudio }
        val stableKey = "hisn:$chapterId:$index"

        return DuaDto(
            stableKey = stableKey,
            quranRef = "",
            titleBn = bnItem?.translatedText?.trim()?.take(48).orEmpty().ifBlank { chapterTitle },
            titleEn = chapterTitle,
            arabicText = arabic,
            transliteration = enItem.transliteration?.trim().orEmpty(),
            bengaliMeaning = bnItem?.translatedText?.trim().orEmpty(),
            englishTranslation = enItem.translatedText?.trim().orEmpty(),
            sourceReference = "Hisn al-Muslim #$chapterId ($index)",
            category = inferCategory(chapterTitle),
            contextTags = inferTags(chapterTitle),
            audioUrl = itemAudio,
            audioSource = if (itemAudio.isNotBlank()) DISPLAY_NAME else "",
            sourceName = DISPLAY_NAME,
            sourceType = DuaSourceType.HISN_AL_MUSLIM,
            remoteId = stableKey,
            isArabicFromVerifiedApi = true,
        )
    }

    private fun normalizeUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> ""
        }
    }

    private fun inferCategory(title: String): String {
        val low = title.lowercase()
        return when {
            low.contains("morning") || low.contains("waking") -> "Morning"
            low.contains("evening") -> "Evening & Dhikr"
            low.contains("sleep") || low.contains("night") -> "Sleep & Night"
            low.contains("travel") || low.contains("journey") || low.contains("leaving") -> "Travel & Routine"
            low.contains("eat") || low.contains("food") || low.contains("fast") -> "Daily Routine"
            else -> "Hisn al-Muslim"
        }
    }

    private fun inferTags(title: String): String {
        val low = title.lowercase()
        val tags = linkedSetOf("hisn")
        if (low.contains("morning") || low.contains("waking")) tags.add("morning")
        if (low.contains("evening")) tags.add("evening")
        if (low.contains("sleep") || low.contains("night")) tags.addAll(listOf("sleep", "night"))
        if (low.contains("travel") || low.contains("journey")) tags.add("travel")
        if (low.contains("eat") || low.contains("food")) tags.add("meal")
        if (low.contains("forgiv") || low.contains("istighfar")) tags.add("forgiveness")
        if (low.contains("protect") || low.contains("fear") || low.contains("anxiety")) tags.add("protection")
        return tags.joinToString(",")
    }

    companion object {
        const val SOURCE_KEY = "https://www.hisnmuslim.com/api"
        const val BASE_URL = "https://www.hisnmuslim.com/api"
        const val DISPLAY_NAME = "Hisn al-Muslim"
        const val DEFAULT_MAX_CHAPTERS = 132
    }
}
