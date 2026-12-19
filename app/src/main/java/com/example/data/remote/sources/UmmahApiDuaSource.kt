package com.example.data.remote.sources

import com.example.data.local.db.DuaSourceType
import com.example.data.remote.UmmahApiClient
import com.example.data.remote.UmmahApiFetchResult
import java.io.IOException

/**
 * Adapts the existing UmmahApiClient into the uniform DuaSource contract.
 */
class UmmahApiDuaSource(
    private val client: UmmahApiClient,
) : DuaSource {
    override val sourceKey: String = SOURCE_KEY
    override val sourceDisplayName: String = DISPLAY_NAME

    override suspend fun fetch(): List<DuaDto> {
        return when (val res = client.fetchAllDuas()) {
            is UmmahApiFetchResult.Success -> res.value.map { dto ->
                val refMatch = QURAN_REF_REGEX.find(dto.reference)?.value.orEmpty()
                DuaDto(
                    stableKey = refMatch.ifBlank { "ummah:${dto.id}" },
                    quranRef = refMatch,
                    titleBn = dto.title,
                    titleEn = dto.title,
                    arabicText = dto.arabic,
                    transliteration = dto.transliteration,
                    englishTranslation = dto.translation,
                    sourceReference = dto.reference,
                    category = dto.category,
                    contextTags = dto.category.lowercase().replace(' ', '_'),
                    sourceName = DISPLAY_NAME,
                    sourceType = DuaSourceType.UMMAH_API,
                    remoteId = dto.id,
                    isArabicFromVerifiedApi = dto.reference.isNotBlank(),
                )
            }
            is UmmahApiFetchResult.Error -> throw IOException(res.message)
        }
    }

    companion object {
        const val SOURCE_KEY = "https://ummahapi.com/api/duas"
        const val DISPLAY_NAME = "UmmahAPI"
        private val QURAN_REF_REGEX = Regex("\\b([1-9]\\d{0,2}:[1-9]\\d{0,2})\\b")
    }
}
