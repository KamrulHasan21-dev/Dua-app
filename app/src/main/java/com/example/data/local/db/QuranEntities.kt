package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Separate table storing metadata for all 114 Quranic surahs.
 * Intentionally isolated from the `duas` table (never shown in widgets, dua search, or AI recs).
 */
@Serializable
@Entity(
    tableName = "quran_surah",
    indices = [
        Index(value = ["startJuz"]),
        Index(value = ["revelationType"]),
    ],
)
data class QuranSurahEntity(
    @PrimaryKey val number: Int,
    val arabicName: String,
    val bengaliName: String,
    val englishName: String,
    val englishNameTranslation: String = "",
    val ayahCount: Int,
    val revelationType: String, // "Meccan" or "Medinan"
    val startJuz: Int,
    val isDownloaded: Boolean = false,
    val downloadedAt: Long = 0L,
    val audioDownloaded: Boolean = false,
    val searchBlob: String = buildSearchBlob(
        number = number,
        arabicName = arabicName,
        bengaliName = bengaliName,
        englishName = englishName,
        englishNameTranslation = englishNameTranslation,
        revelationType = revelationType,
    ),
) {
    val isMeccan: Boolean
        get() = revelationType.equals("Meccan", ignoreCase = true)

    val revelationLabelBn: String
        get() = if (isMeccan) "মাক্কী" else "মাদানী"

    companion object {
        fun buildSearchBlob(
            number: Int,
            arabicName: String,
            bengaliName: String,
            englishName: String,
            englishNameTranslation: String,
            revelationType: String,
        ): String {
            val revBn = if (revelationType.equals("Meccan", ignoreCase = true)) "মাক্কী মক্কা meccan" else "মাদানী মদিনা medinan"
            val parts = listOf(
                number.toString(),
                toBengaliDigits(number),
                arabicName,
                bengaliName,
                englishName,
                englishNameTranslation,
                revBn,
            )
            return parts.joinToString(" ") { DuaEntity.normalizeForSearch(it) }.trim()
        }

        fun toBengaliDigits(value: Int): String {
            val digits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
            return value.toString().map { ch ->
                if (ch in '0'..'9') digits[ch - '0'] else ch
            }.joinToString("")
        }
    }
}

/**
 * Separate table storing all 6236 Quranic ayahs (Arabic Uthmani + Bengali + English + metadata).
 * Intentionally isolated from `duas` — Arabic text is NEVER AI-generated or edited.
 */
@Serializable
@Entity(
    tableName = "quran_ayah",
    primaryKeys = ["surahNumber", "ayahNumber"],
    indices = [
        Index(value = ["surahNumber"]),
        Index(value = ["juz"]),
        Index(value = ["page"]),
        Index(value = ["isBookmarked"]),
    ],
)
data class QuranAyahEntity(
    val surahNumber: Int,
    val ayahNumber: Int,
    val globalNumber: Int = 0,
    val arabicText: String,
    val bengaliText: String,
    val englishText: String,
    val juz: Int,
    val page: Int,
    val audioUrl: String = "",
    val isBookmarked: Boolean = false,
    val sourceName: String = "Al Quran Cloud",
)
