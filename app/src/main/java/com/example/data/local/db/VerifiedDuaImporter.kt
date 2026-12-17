package com.example.data.local.db

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class DuaImportReport(
    val imported: List<DuaEntity>,
    val rejectedCount: Int,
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
)

/**
 * Validates and imports external verified dua packs in JSON format using pure-Kotlin serialization.
 * Entries without isVerified=true or missing canonical fields/sourceReference are rejected.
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

    fun parseAndValidate(rawJson: String): DuaImportReport {
        if (rawJson.isBlank()) {
            return DuaImportReport(emptyList(), 0, "খালি ফাইল পাওয়া গেছে।")
        }
        return try {
            val rawItems = json.decodeFromString<List<RawImportDua>>(rawJson.trim())
            val valid = mutableListOf<DuaEntity>()
            var rejected = 0
            for (item in rawItems) {
                val parsed = validateItem(item)
                if (parsed != null) {
                    valid.add(parsed)
                } else {
                    rejected++
                }
            }
            DuaImportReport(
                imported = valid,
                rejectedCount = rejected,
                errorMessage = if (valid.isEmpty() && rejected > 0) {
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

    private fun validateItem(item: RawImportDua): DuaEntity? {
        if (!item.isVerified) return null

        val id = item.id.trim()
        val arabic = item.arabicText.trim()
        val meaningBn = item.bengaliMeaning.trim()
        val source = item.sourceReference.trim()
        val category = item.category.trim()
        if (id.isEmpty() || arabic.isEmpty() || meaningBn.isEmpty() || source.isEmpty() || category.isEmpty()) {
            return null
        }

        return DuaEntity(
            id = id,
            titleBn = item.titleBn.trim().ifEmpty { category },
            titleEn = item.titleEn.trim().ifEmpty { category },
            arabicText = arabic,
            bengaliPronunciation = item.bengaliPronunciation.trim(),
            bengaliMeaning = meaningBn,
            englishTranslation = item.englishTranslation.trim(),
            sourceReference = source,
            category = category,
            contextTags = item.contextTags.trim(),
            isVerified = true,
            verificationNote = item.verificationNote.trim().ifEmpty { "Imported verified entry ($source)" },
        )
    }
}
