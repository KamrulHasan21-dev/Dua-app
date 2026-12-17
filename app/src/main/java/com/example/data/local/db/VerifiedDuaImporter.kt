package com.example.data.local.db

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class DuaImportReport(
    val imported: List<DuaEntity>,
    val rejectedCount: Int,
    val duplicateCount: Int = 0,
    val unverifiedCount: Int = 0,
    val errorMessage: String? = null,
)

@Serializable
private data class RawImportDua(
    val id: String = "",
    val titleBn: String = "",
    val titleEn: String = "",
    val arabicText: String = "",
    val bengaliPronunciation: String = "",
    val bengaliMeaning: String = "",
    val englishTranslation: String = "",
    val sourceReference: String = "",
    val category: String = "",
    val contextTags: String = "",
    val isVerified: Boolean = false,
    val verificationNote: String = "",
    val sourceAttribution: String = "",
)

/**
 * Validates and imports external dua packs in JSON format using pure-Kotlin serialization.
 * Enforces strict verification & duplicate detection:
 * - Entries without sourceReference or isVerified=true are never marked verified.
 * - Duplicates (matching existing ID or normalized Arabic+source hash) are detected and skipped.
 */
object VerifiedDuaImporter {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    const val SAMPLE_SCHEMA_JSON: String = """[
  {
    "id": "custom_verified_01",
    "titleBn": "দোয়ার শিরোনাম",
    "titleEn": "Dua Title",
    "arabicText": "رَبِّ زِدْنِي عِلْمًا",
    "bengaliPronunciation": "রাব্বি যিদনী ‘ইলমা",
    "bengaliMeaning": "হে আমার প্রতিপালক, আমার জ্ঞান বৃদ্ধি করে দিন।",
    "englishTranslation": "My Lord, increase me in knowledge.",
    "sourceReference": "Surah Taha 20:114",
    "category": "Quranic Duas",
    "contextTags": "study,morning,knowledge",
    "isVerified": true,
    "verificationNote": "Source-verified Quran 20:114"
  }
]"""

    fun parseAndValidate(
        rawJson: String,
        existingDuas: List<DuaEntity> = emptyList(),
        sourceType: String = DuaSourceType.IMPORTED,
        sourceAttributionDefault: String = "",
        allowUnverifiedImport: Boolean = false,
    ): DuaImportReport {
        if (rawJson.isBlank()) {
            return DuaImportReport(emptyList(), 0, errorMessage = "খালি ফাইল পাওয়া গেছে।")
        }
        return try {
            val rawItems = json.decodeFromString<List<RawImportDua>>(rawJson.trim())
            val existingIds = existingDuas.map { it.id }.toMutableSet()
            val existingHashes = existingDuas.map { it.contentHash }.toMutableSet()
            val existingNormalizedArabic = existingDuas.map {
                DuaEntity.normalizeArabicForDedup(it.arabicText)
            }.toMutableSet()

            val valid = mutableListOf<DuaEntity>()
            var rejected = 0
            var duplicates = 0
            var unverifiedCount = 0

            for (item in rawItems) {
                val id = item.id.trim()
                val arabic = item.arabicText.trim()
                val meaningBn = item.bengaliMeaning.trim()
                val source = item.sourceReference.trim()
                val category = item.category.trim()

                if (id.isEmpty() || arabic.isEmpty() || meaningBn.isEmpty() || category.isEmpty()) {
                    rejected++
                    continue
                }

                val hasAuthenticCitation = item.isVerified && source.isNotEmpty()
                if (!hasAuthenticCitation && !allowUnverifiedImport) {
                    rejected++
                    continue
                }

                val normalizedArabic = DuaEntity.normalizeArabicForDedup(arabic)
                val contentHash = DuaEntity.computeContentHash(arabic, source)
                if (id in existingIds || contentHash in existingHashes ||
                    (normalizedArabic.length >= 8 && normalizedArabic in existingNormalizedArabic)
                ) {
                    duplicates++
                    continue
                }

                existingIds.add(id)
                existingHashes.add(contentHash)
                if (normalizedArabic.length >= 8) {
                    existingNormalizedArabic.add(normalizedArabic)
                }

                val verified = hasAuthenticCitation
                if (!verified) unverifiedCount++

                val entity = DuaEntity(
                    id = id,
                    titleBn = item.titleBn.trim().ifEmpty { category },
                    titleEn = item.titleEn.trim().ifEmpty { category },
                    arabicText = arabic,
                    bengaliPronunciation = item.bengaliPronunciation.trim(),
                    bengaliMeaning = meaningBn,
                    englishTranslation = item.englishTranslation.trim(),
                    sourceReference = source.ifEmpty { "Unverified User Entry" },
                    category = category,
                    contextTags = item.contextTags.trim(),
                    isVerified = verified,
                    verificationStatus = if (verified) DuaVerificationStatus.VERIFIED else DuaVerificationStatus.UNVERIFIED,
                    verificationNote = if (verified) {
                        item.verificationNote.trim().ifEmpty { "Verified ($source)" }
                    } else {
                        "Unverified — lacks verified Hadith/Quran source confirmation"
                    },
                    sourceType = sourceType,
                    sourceAttribution = item.sourceAttribution.trim().ifEmpty { sourceAttributionDefault },
                    contentHash = contentHash,
                )
                valid.add(entity)
            }

            DuaImportReport(
                imported = valid,
                rejectedCount = rejected,
                duplicateCount = duplicates,
                unverifiedCount = unverifiedCount,
                errorMessage = if (valid.isEmpty() && rejected > 0 && duplicates == 0) {
                    "কোনো যাচাইকৃত (isVerified=true ও সঠিক সূত্রসহ) দোয়া পাওয়া যায়নি।"
                } else {
                    null
                },
            )
        } catch (e: Exception) {
            DuaImportReport(
                imported = emptyList(),
                rejectedCount = 0,
                errorMessage = "JSON ফরম্যাট সঠিক নয়: ${e.localizedMessage ?: "Parse error"}",
            )
        }
    }
}
