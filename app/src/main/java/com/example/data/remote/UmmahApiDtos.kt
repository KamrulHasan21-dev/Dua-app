package com.example.data.remote

import com.example.data.local.db.DuaCategoryEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaTranslationStatus
import com.example.data.local.db.DuaVerificationStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

data class UmmahDuaDto(
    val id: String,
    val title: String,
    val category: String,
    val arabic: String,
    val transliteration: String,
    val translation: String,
    val reference: String,
)

data class UmmahCategoryDto(
    val slug: String,
    val name: String,
    val duaCount: Int = 0,
)

data class UmmahApiDuasPage(
    val duas: List<UmmahDuaDto>,
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val nextPage: Int? = null,
)

object UmmahApiParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseDuasListResponse(rawJson: String): UmmahApiDuasPage {
        if (rawJson.isBlank()) return UmmahApiDuasPage(emptyList())
        val root = json.parseToJsonElement(rawJson)
        val rootObj = root as? JsonObject
        val dataElem: JsonElement = rootObj?.get("data") ?: root

        val itemsArray: JsonArray? = when (dataElem) {
            is JsonArray -> dataElem
            is JsonObject -> {
                (dataElem["duas"] as? JsonArray)
                    ?: (dataElem["items"] as? JsonArray)
                    ?: (dataElem["results"] as? JsonArray)
            }
            else -> null
        }

        val parsedDuas = itemsArray.orEmpty().mapNotNull { elem ->
            (elem as? JsonObject)?.let(::parseDuaObject)
        }

        val paginationObj = (rootObj?.get("pagination") as? JsonObject)
            ?: (rootObj?.get("meta") as? JsonObject)
            ?: ((dataElem as? JsonObject)?.get("pagination") as? JsonObject)
            ?: ((dataElem as? JsonObject)?.get("meta") as? JsonObject)

        val currentPage = paginationObj.intField("currentPage", "current_page", "page") ?: 1
        val totalPages = paginationObj.intField("totalPages", "total_pages", "last_page") ?: 1
        val explicitNext = paginationObj.intField("nextPage", "next_page")
        val nextPage = when {
            explicitNext != null && explicitNext > currentPage -> explicitNext
            totalPages > currentPage -> currentPage + 1
            else -> null
        }

        return UmmahApiDuasPage(
            duas = parsedDuas,
            currentPage = currentPage,
            totalPages = totalPages,
            nextPage = nextPage,
        )
    }

    fun parseSingleDuaResponse(rawJson: String): UmmahDuaDto? {
        if (rawJson.isBlank()) return null
        val root = json.parseToJsonElement(rawJson)
        val rootObj = root as? JsonObject ?: return null
        val dataObj = (rootObj["data"] as? JsonObject)
            ?: ((rootObj["data"] as? JsonArray)?.firstOrNull() as? JsonObject)
            ?: rootObj
        return parseDuaObject(dataObj)
    }

    fun parseCategoriesResponse(rawJson: String): List<UmmahCategoryDto> {
        if (rawJson.isBlank()) return emptyList()
        val root = json.parseToJsonElement(rawJson)
        val rootObj = root as? JsonObject
        val dataElem = rootObj?.get("data") ?: root
        val array = when (dataElem) {
            is JsonArray -> dataElem
            is JsonObject -> (dataElem["categories"] as? JsonArray) ?: (dataElem["items"] as? JsonArray)
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { elem ->
            when (elem) {
                is JsonPrimitive -> {
                    val v = elem.contentOrNull?.trim().orEmpty()
                    if (v.isEmpty()) null else UmmahCategoryDto(slug = v, name = formatCategoryTitle(v))
                }
                is JsonObject -> {
                    val slug = elem.stringField("slug", "id", "category_id", "category", "name")
                    val name = elem.stringField("name", "title", "category", "slug")
                    val count = elem.intField("count", "duaCount", "dua_count", "total") ?: 0
                    val effectiveSlug = slug.ifBlank { name }.trim()
                    if (effectiveSlug.isEmpty()) null
                    else UmmahCategoryDto(
                        slug = effectiveSlug,
                        name = formatCategoryTitle(name.ifBlank { effectiveSlug }),
                        duaCount = count,
                    )
                }
                else -> null
            }
        }
    }

    private fun parseDuaObject(obj: JsonObject): UmmahDuaDto? {
        val id = obj.stringField("id", "_id", "dua_id").trim()
        val arabic = obj.stringField("arabic", "arabicText", "arabic_text", "text").trim()
        if (id.isEmpty() || arabic.isEmpty()) return null

        val categoryRaw = obj.stringField("category", "category_name", "category_id", "categoryId").trim()
            .ifEmpty { "General" }
        val title = obj.stringField("title", "titleEn", "name").trim()
            .ifEmpty { formatCategoryTitle(categoryRaw) }
        val transliteration = obj.stringField("transliteration", "pronunciation").trim()
        val translation = obj.stringField("translation", "meaning", "englishTranslation", "english").trim()
        val reference = obj.stringField("reference", "source", "sourceReference", "hadith").trim()

        return UmmahDuaDto(
            id = id,
            title = title,
            category = formatCategoryTitle(categoryRaw),
            arabic = arabic,
            transliteration = transliteration,
            translation = translation,
            reference = reference,
        )
    }

    fun toDuaEntity(
        dto: UmmahDuaDto,
        preserveFavorite: Boolean = false,
        syncedAtMs: Long = System.currentTimeMillis(),
    ): DuaEntity {
        val hasCitation = dto.reference.isNotBlank()
        val translationStatus = when {
            dto.translation.isNotBlank() -> DuaTranslationStatus.ENGLISH_ONLY
            else -> DuaTranslationStatus.UNAVAILABLE
        }
        return DuaEntity(
            id = "ummah_${dto.id}",
            titleBn = dto.title,
            titleEn = dto.title,
            arabicText = dto.arabic,
            bengaliPronunciation = "",
            bengaliMeaning = "",
            englishTranslation = dto.translation,
            sourceReference = dto.reference.ifBlank { "Source unspecified (UmmahAPI #${dto.id})" },
            category = dto.category,
            contextTags = inferContextTags(dto.category, dto.title, dto.translation),
            isVerified = hasCitation,
            verificationNote = if (hasCitation) {
                "UmmahAPI verified source • ${dto.reference}"
            } else {
                "UmmahAPI entry missing source citation"
            },
            isFavorite = preserveFavorite,
            verificationStatus = if (hasCitation) DuaVerificationStatus.VERIFIED else DuaVerificationStatus.UNVERIFIED,
            sourceType = DuaSourceType.UMMAH_API,
            sourceAttribution = "UmmahAPI (ummahapi.com)",
            contentHash = DuaEntity.computeContentHash(dto.arabic, dto.reference),
            transliteration = dto.transliteration,
            translationStatus = translationStatus,
            remoteId = dto.id,
            providerUpdatedAt = syncedAtMs,
        )
    }

    fun toCategoryEntity(dto: UmmahCategoryDto, syncedAtMs: Long = System.currentTimeMillis()): DuaCategoryEntity =
        DuaCategoryEntity(
            slug = dto.slug,
            name = dto.name,
            duaCount = dto.duaCount,
            syncedAt = syncedAtMs,
        )

    private fun inferContextTags(category: String, title: String, translation: String): String {
        val combined = "$category $title $translation".lowercase()
        val tags = linkedSetOf<String>()
        tags.add(category.lowercase().replace(' ', '_'))
        if (combined.contains("morning") || combined.contains("waking") || combined.contains("fajr")) {
            tags.addAll(listOf("morning", "waking", "dawn"))
        }
        if (combined.contains("evening") || combined.contains("sunset") || combined.contains("maghrib")) {
            tags.addAll(listOf("evening", "sunset"))
        }
        if (combined.contains("sleep") || combined.contains("bed") || combined.contains("night") || combined.contains("dream")) {
            tags.addAll(listOf("sleep", "bedtime", "night"))
        }
        if (combined.contains("travel") || combined.contains("journey") || combined.contains("vehicle") || combined.contains("leaving")) {
            tags.addAll(listOf("travel", "commute"))
        }
        if (combined.contains("eat") || combined.contains("food") || combined.contains("meal") || combined.contains("drink") || combined.contains("fast")) {
            tags.addAll(listOf("meal", "eating", "daily"))
        }
        if (combined.contains("forgiv") || combined.contains("repent") || combined.contains("mercy") || combined.contains("istighfar")) {
            tags.addAll(listOf("forgiveness", "istighfar", "dhikr"))
        }
        if (combined.contains("protect") || combined.contains("anxiety") || combined.contains("grief") || combined.contains("fear") || combined.contains("distress")) {
            tags.addAll(listOf("protection", "calm"))
        }
        if (combined.contains("knowledge") || combined.contains("wisdom") || combined.contains("guidance") || combined.contains("study")) {
            tags.addAll(listOf("knowledge", "study", "work"))
        }
        if (combined.contains("friday") || combined.contains("jumuah")) {
            tags.add("friday")
        }
        if (combined.contains("masjid") || combined.contains("mosque") || combined.contains("prayer") || combined.contains("adhan") || combined.contains("wudu")) {
            tags.addAll(listOf("prayer", "dhikr"))
        }
        if (tags.size == 1) tags.add("general")
        return tags.joinToString(",")
    }

    private fun formatCategoryTitle(raw: String): String =
        raw.replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }

    private fun JsonObject.stringField(vararg keys: String): String {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull
            if (!v.isNullOrBlank()) return v
        }
        return ""
    }

    private fun JsonObject?.intField(vararg keys: String): Int? {
        if (this == null) return null
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.intOrNull
            if (v != null) return v
        }
        return null
    }
}
