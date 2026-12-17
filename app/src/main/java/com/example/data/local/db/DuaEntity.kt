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
) {
    fun tagSet(): Set<String> =
        contextTags.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    val isEffectivelyVerified: Boolean
        get() = isVerified && verificationStatus == DuaVerificationStatus.VERIFIED

    companion object {
        private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\s]+")

        fun normalizeArabicForDedup(arabic: String): String =
            arabic.replace(ARABIC_DIACRITICS_REGEX, "").trim()

        fun computeContentHash(arabicText: String, sourceReference: String): String {
            val normalized = "${normalizeArabicForDedup(arabicText)}|${sourceReference.trim().lowercase()}"
            return normalized.hashCode().toUInt().toString(16)
        }
    }
}
