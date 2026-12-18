package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object DuaVerificationStatus {
    const val VERIFIED = "VERIFIED"
    const val UNVERIFIED = "UNVERIFIED"
}

object DuaSourceType {
    const val SEED = "SEED"
    const val IMPORTED = "IMPORTED"
    const val USER_ADDED = "USER_ADDED"
    const val ONLINE_SYNC = "ONLINE_SYNC"
    const val UMMAH_API = "UMMAH_API"
}

object DuaTranslationStatus {
    const val BENGALI_APPROVED = "BENGALI_APPROVED"
    const val ENGLISH_ONLY = "ENGLISH_ONLY"
    const val UNAVAILABLE = "UNAVAILABLE"
    const val AI_GENERATED = "AI_GENERATED"
}

@Serializable
@Entity(
    tableName = "duas",
    indices = [Index(value = ["category"]), Index(value = ["contentHash"])],
)
data class DuaEntity(
    @PrimaryKey val id: String,
    val titleBn: String,
    val titleEn: String,
    val arabicText: String,
    val bengaliPronunciation: String,
    val bengaliMeaning: String,
    val englishTranslation: String,
    val sourceReference: String,
    val category: String,
    val contextTags: String,
    val isVerified: Boolean,
    val verificationNote: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val verificationStatus: String = if (isVerified) DuaVerificationStatus.VERIFIED else DuaVerificationStatus.UNVERIFIED,
    val sourceType: String = DuaSourceType.SEED,
    val sourceAttribution: String = "",
    val contentHash: String = computeContentHash(arabicText, sourceReference),
    val transliteration: String = "",
    val translationStatus: String = if (bengaliMeaning.isNotBlank()) {
        DuaTranslationStatus.BENGALI_APPROVED
    } else if (englishTranslation.isNotBlank()) {
        DuaTranslationStatus.ENGLISH_ONLY
    } else {
        DuaTranslationStatus.UNAVAILABLE
    },
    val remoteId: String = "",
    val providerUpdatedAt: Long = 0L,
    val aiBengaliTranslation: String = "",
    val aiEnglishTranslation: String = "",
    val aiTranslationModel: String = "",
) {
    fun tagSet(): Set<String> =
        contextTags.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    val isEffectivelyVerified: Boolean
        get() = isVerified && verificationStatus == DuaVerificationStatus.VERIFIED

    val hasApprovedBengaliTranslation: Boolean
        get() = translationStatus == DuaTranslationStatus.BENGALI_APPROVED && bengaliMeaning.isNotBlank()

    fun effectiveBengaliMeaning(): Pair<String, Boolean> = when {
        hasApprovedBengaliTranslation -> bengaliMeaning to false
        aiBengaliTranslation.isNotBlank() -> aiBengaliTranslation to true
        else -> "" to false
    }

    fun effectiveEnglishTranslation(): Pair<String, Boolean> = when {
        englishTranslation.isNotBlank() -> englishTranslation to false
        aiEnglishTranslation.isNotBlank() -> aiEnglishTranslation to true
        else -> "" to false
    }

    fun primaryMeaningWithAiFlag(preferEnglishIfNoBengali: Boolean = true): Pair<String, Boolean> {
        val (bnText, bnIsAi) = effectiveBengaliMeaning()
        if (bnText.isNotBlank()) return bnText to bnIsAi
        if (preferEnglishIfNoBengali) {
            val (enText, enIsAi) = effectiveEnglishTranslation()
            if (enText.isNotBlank()) return enText to enIsAi
        }
        return "" to false
    }

    fun primaryDisplayMeaning(preferEnglishIfNoBengali: Boolean = true): String =
        primaryMeaningWithAiFlag(preferEnglishIfNoBengali).first

    fun primaryDisplayPronunciation(): String =
        bengaliPronunciation.ifBlank { transliteration }

    companion object {
        private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\s\\p{Punct}]+")

        fun normalizeArabicForDedup(arabic: String): String =
            arabic.replace(ARABIC_DIACRITICS_REGEX, "").trim()

        fun computeContentHash(arabicText: String, sourceReference: String): String {
            val normalized = "${normalizeArabicForDedup(arabicText)}|${sourceReference.trim().lowercase()}"
            return normalized.hashCode().toUInt().toString(16)
        }
    }
}
