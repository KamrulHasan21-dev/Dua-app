package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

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
    const val AL_QURAN_CLOUD = "AL_QURAN_CLOUD"
    const val QURAN_COM = "QURAN_COM"
    const val HISN_AL_MUSLIM = "HISN_AL_MUSLIM"
}

object DuaTranslationStatus {
    const val BENGALI_APPROVED = "BENGALI_APPROVED"
    const val ENGLISH_ONLY = "ENGLISH_ONLY"
    const val UNAVAILABLE = "UNAVAILABLE"
    const val AI_GENERATED = "AI_GENERATED"
}

enum class DuaAudioType(val key: String, val labelBn: String) {
    REAL("REAL", "প্রকৃত তিলাওয়াত"),
    AI_TTS("AI_TTS", "এআই/মেশিন ভয়েস"),
    NONE("NONE", "");

    companion object {
        const val AI_VOICE_FIRST_USE_NOTE_BN = "এটি মেশিনের তৈরি কণ্ঠ, তিলাওয়াত নয়"

        fun fromKey(key: String?): DuaAudioType =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

@Serializable
@Entity(
    tableName = "duas",
    indices = [
        Index(value = ["category"]),
        Index(value = ["contentHash"]),
        Index(value = ["quranRef"]),
        Index(value = ["audioType"]),
        Index(value = ["isVerified"]),
        Index(value = ["isFavorite"]),
        Index(value = ["verificationStatus"]),
    ],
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
    val quranRef: String = "",
    val audioUrl: String = "",
    val audioSource: String = "",
    val audioType: String = computeAudioType(audioUrl, arabicText),
    val sourceName: String = "",
    val searchBlob: String = buildSearchBlob(
        titleBn = titleBn,
        titleEn = titleEn,
        arabicText = arabicText,
        bengaliPronunciation = bengaliPronunciation,
        transliteration = transliteration,
        bengaliMeaning = bengaliMeaning,
        englishTranslation = englishTranslation,
        aiBengaliTranslation = aiBengaliTranslation,
        aiEnglishTranslation = aiEnglishTranslation,
        sourceReference = sourceReference,
        category = category,
        quranRef = quranRef,
        sourceName = sourceName,
    ),
) {
    fun tagSet(): Set<String> =
        contextTags.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    val isEffectivelyVerified: Boolean
        get() = isVerified && verificationStatus == DuaVerificationStatus.VERIFIED

    val hasRealAudio: Boolean
        get() = audioUrl.trim().let {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }

    fun effectiveAudioType(useAiVoiceFallback: Boolean = true): DuaAudioType = when {
        hasRealAudio -> DuaAudioType.REAL
        useAiVoiceFallback && arabicText.isNotBlank() -> DuaAudioType.AI_TTS
        else -> DuaAudioType.NONE
    }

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

    fun withRebuiltSearchBlob(): DuaEntity = copy(
        searchBlob = buildSearchBlob(
            titleBn = titleBn,
            titleEn = titleEn,
            arabicText = arabicText,
            bengaliPronunciation = bengaliPronunciation,
            transliteration = transliteration,
            bengaliMeaning = bengaliMeaning,
            englishTranslation = englishTranslation,
            aiBengaliTranslation = aiBengaliTranslation,
            aiEnglishTranslation = aiEnglishTranslation,
            sourceReference = sourceReference,
            category = category,
            quranRef = quranRef,
            sourceName = sourceName,
        ),
    )

    val effectiveSourceAttribution: String
        get() = sourceName.ifBlank { sourceAttribution }.ifBlank { sourceReference }

    companion object {
        private val ARABIC_DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\s\\p{Punct}]+")

        fun computeAudioType(audioUrl: String, arabicText: String): String {
            val trimmedUrl = audioUrl.trim()
            return when {
                trimmedUrl.startsWith("https://", ignoreCase = true) ||
                    trimmedUrl.startsWith("http://", ignoreCase = true) -> DuaAudioType.REAL.key
                arabicText.isNotBlank() -> DuaAudioType.AI_TTS.key
                else -> DuaAudioType.NONE.key
            }
        }

        fun normalizeArabicForDedup(arabic: String): String =
            arabic.replace(ARABIC_DIACRITICS_REGEX, "").trim()

        fun computeContentHash(arabicText: String, sourceReference: String): String {
            val unifiedArabic = normalizeForSearch(arabicText).replace(ARABIC_DIACRITICS_REGEX, "")
            val normalized = "$unifiedArabic|${sourceReference.trim().lowercase(Locale.ROOT)}"
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(normalized.toByteArray(StandardCharsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun normalizeForSearch(text: String): String {
            if (text.isBlank()) return ""
            val nfc = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            val sb = StringBuilder(nfc.length)
            var lastWasSpace = true
            for (ch in nfc) {
                when {
                    ch == '\u200C' || ch == '\u200D' || ch == '\u0640' -> Unit
                    ch in '\u064B'..'\u065F' || ch == '\u0670' || ch in '\u06D6'..'\u06ED' -> Unit
                    ch.isWhitespace() -> {
                        if (!lastWasSpace) {
                            sb.append(' ')
                            lastWasSpace = true
                        }
                    }
                    else -> {
                        val mapped = when (ch) {
                            '\u0623', '\u0625', '\u0622' -> '\u0627'
                            '\u0649' -> '\u064A'
                            '\u06A9' -> '\u0643'
                            else -> ch
                        }
                        sb.append(mapped)
                        lastWasSpace = false
                    }
                }
            }
            return sb.toString().trim()
        }

        fun buildSearchBlob(
            titleBn: String,
            titleEn: String,
            arabicText: String,
            bengaliPronunciation: String,
            transliteration: String,
            bengaliMeaning: String,
            englishTranslation: String,
            aiBengaliTranslation: String,
            aiEnglishTranslation: String,
            sourceReference: String,
            category: String,
            quranRef: String = "",
            sourceName: String = "",
        ): String = normalizeForSearch(
            listOf(
                titleBn,
                titleEn,
                arabicText,
                bengaliPronunciation,
                transliteration,
                bengaliMeaning,
                englishTranslation,
                aiBengaliTranslation,
                aiEnglishTranslation,
                sourceReference,
                category,
                quranRef,
                sourceName,
            ).filter { it.isNotBlank() }.joinToString(" "),
        )
    }
}
