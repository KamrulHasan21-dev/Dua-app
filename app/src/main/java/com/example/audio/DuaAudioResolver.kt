package com.example.audio

import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.ReciterOption

enum class AudioStepKind {
    REMOTE_URL,
    ARABIC_TTS,
    BENGALI_MEANING_TTS,
}

data class AudioStep(
    val kind: AudioStepKind,
    val url: String? = null,
    val text: String? = null,
    val languageTag: String = "ar",
    val isFallback: Boolean = false,
)

data class DuaAudioPlaybackPlan(
    val duaId: String,
    val titleBn: String,
    val sourceSteps: List<AudioStep>,
    val meaningStep: AudioStep?,
    val missingBengaliTtsHint: Boolean,
    val reciterId: String,
    val resolvedAudioType: DuaAudioType = DuaAudioType.NONE,
) {
    /** Ordered primary-then-fallback chain used for unit testing and service execution. */
    val arabicFallbackOrder: List<AudioStep>
        get() = sourceSteps
}

/**
 * Pure audio source resolver enforcing the required playback priority order:
 * (1) dua's audioUrl (rewritten to selected Al Quran Cloud reciter when applicable, keeping original URL as secondary),
 * (2) Android TextToSpeech fallback in Arabic (only when useAiVoiceFallback is enabled),
 * (3) Optional Bengali meaning TTS ("অর্থ শুনুন") with bn-BD availability check.
 */
object DuaAudioResolver {

    private val AL_QURAN_CDN_REGEX =
        Regex("^(https?://cdn\\.islamic\\.network/quran/audio/\\d+/)([^/]+)(/\\d+\\.mp3.*)$", RegexOption.IGNORE_CASE)

    fun normalizeAudioUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val upgraded = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
        return upgraded.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    fun applyReciterToUrlIfSupported(rawUrl: String, reciterId: String): String {
        val safeReciter = ReciterOption.byId(reciterId).editionId
        val match = AL_QURAN_CDN_REGEX.matchEntire(rawUrl) ?: return rawUrl
        return "${match.groupValues[1]}$safeReciter${match.groupValues[3]}"
    }

    fun resolveAudioType(dua: DuaEntity, useAiVoiceFallback: Boolean = true): DuaAudioType {
        val hasValidUrl = normalizeAudioUrl(dua.audioUrl) != null
        return when {
            hasValidUrl -> DuaAudioType.REAL
            useAiVoiceFallback && dua.arabicText.isNotBlank() -> DuaAudioType.AI_TTS
            else -> DuaAudioType.NONE
        }
    }

    fun resolvePlaybackPlan(
        dua: DuaEntity,
        reciterId: String = ReciterOption.DEFAULT_EDITION_ID,
        readBengaliMeaning: Boolean = false,
        bengaliTtsAvailable: Boolean = true,
        useAiVoiceFallback: Boolean = true,
    ): DuaAudioPlaybackPlan {
        val safeReciter = ReciterOption.byId(reciterId).editionId
        val steps = mutableListOf<AudioStep>()

        val originalUrl = normalizeAudioUrl(dua.audioUrl)
        if (originalUrl != null) {
            val reciterUrl = applyReciterToUrlIfSupported(originalUrl, safeReciter)
            steps.add(
                AudioStep(
                    kind = AudioStepKind.REMOTE_URL,
                    url = reciterUrl,
                    isFallback = false,
                ),
            )
            if (reciterUrl != originalUrl) {
                steps.add(
                    AudioStep(
                        kind = AudioStepKind.REMOTE_URL,
                        url = originalUrl,
                        isFallback = true,
                    ),
                )
            }
        }

        if (useAiVoiceFallback && dua.arabicText.isNotBlank()) {
            steps.add(
                AudioStep(
                    kind = AudioStepKind.ARABIC_TTS,
                    text = dua.arabicText.trim(),
                    languageTag = "ar",
                    isFallback = originalUrl != null,
                ),
            )
        }

        val (bnMeaning, _) = dua.effectiveBengaliMeaning()
        val wantsMeaning = readBengaliMeaning && bnMeaning.isNotBlank()
        val meaningStep = if (wantsMeaning && bengaliTtsAvailable) {
            AudioStep(
                kind = AudioStepKind.BENGALI_MEANING_TTS,
                text = bnMeaning.trim(),
                languageTag = "bn-BD",
                isFallback = false,
            )
        } else {
            null
        }

        val missingBnHint = wantsMeaning && !bengaliTtsAvailable
        val resolvedType = when {
            originalUrl != null -> DuaAudioType.REAL
            useAiVoiceFallback && dua.arabicText.isNotBlank() -> DuaAudioType.AI_TTS
            else -> DuaAudioType.NONE
        }

        return DuaAudioPlaybackPlan(
            duaId = dua.id,
            titleBn = dua.titleBn.ifBlank { dua.titleEn.ifBlank { "দোয়া" } },
            sourceSteps = steps,
            meaningStep = meaningStep,
            missingBengaliTtsHint = missingBnHint,
            reciterId = safeReciter,
            resolvedAudioType = resolvedType,
        )
    }

    /** Utility to advance past a failed audio step during ExoPlayer error fallback. */
    fun nextFallbackAfter(plan: DuaAudioPlaybackPlan, failedIndex: Int): Pair<Int, AudioStep>? {
        val nextIdx = failedIndex + 1
        val nextStep = plan.sourceSteps.getOrNull(nextIdx) ?: return null
        return nextIdx to nextStep
    }
}
