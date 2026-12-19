package com.example.audio

import com.example.data.local.db.DuaAudioType
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.VoiceSettings
import java.util.Locale

enum class AyahPlaybackPhase {
    IDLE,
    ARABIC,
    GAP,
    BENGALI,
}

data class BengaliAudioSourceDecision(
    val audioType: DuaAudioType,
    val realAudioUrl: String?,
    val missingBengaliTtsHint: Boolean,
    val voiceKind: BengaliVoiceKind = when (audioType) {
        DuaAudioType.REAL -> BengaliVoiceKind.REAL
        DuaAudioType.AI_TTS -> BengaliVoiceKind.DEVICE_TTS
        DuaAudioType.NONE -> BengaliVoiceKind.NONE
    },
) {
    val labelBn: String
        get() = when (voiceKind) {
            BengaliVoiceKind.REAL -> "বাংলা: আসল অডিও"
            BengaliVoiceKind.CLOUD_TTS -> "বাংলা: এআই ভয়েস (ক্লাউড)"
            BengaliVoiceKind.DEVICE_TTS -> if (audioType == DuaAudioType.AI_TTS) "বাংলা: এআই ভয়েস" else ""
            BengaliVoiceKind.NONE -> ""
        }
}

sealed interface AyahStepCommand {
    data class PlayArabic(val ayahIndex: Int, val ayahNumber: Int) : AyahStepCommand
    data class WaitGap(val ayahIndex: Int, val ayahNumber: Int, val durationMs: Long) : AyahStepCommand
    data class PlayBengali(val ayahIndex: Int, val ayahNumber: Int) : AyahStepCommand
    data class SurahCompleted(val wrappedToStart: Boolean = false) : AyahStepCommand
    data object Idle : AyahStepCommand
}

/**
 * Pure state machine controlling Quran ayah-by-ayah playback:
 *  - quranWithBengali = false: ARABIC -> next ayah ARABIC (real reciter only, NEVER TTS)
 *  - quranWithBengali = true:  ARABIC -> GAP (gapBetweenArabicAndBengaliMs) -> BENGALI -> next ayah ARABIC
 *
 * Layered above Media3 ExoPlayer so lock-screen controls, notifications, pause/resume,
 * prev/next ayah, and the surah sleep timer continue to work uniformly.
 */
class AyahPlaybackController {

    var ayahCount: Int = 0
        private set

    var currentIndex: Int = 0
        private set

    var currentAyahNumber: Int = 1
        private set

    var phase: AyahPlaybackPhase = AyahPlaybackPhase.IDLE
        private set

    var quranWithBengali: Boolean = false
    var repeatMode: QuranRepeatMode = QuranRepeatMode.NONE
    var gapMs: Long = VoiceSettings.DEFAULT_GAP_MS

    private var ayahNumbers: List<Int> = emptyList()
    private var hasBengaliAudioForIndex: (Int) -> Boolean = { false }

    fun configure(
        ayahNumbers: List<Int>,
        startIndex: Int,
        withBengali: Boolean,
        repeatMode: QuranRepeatMode,
        gapMs: Long = VoiceSettings.DEFAULT_GAP_MS,
        hasBengaliAudioForIndex: (Int) -> Boolean = { false },
    ): AyahStepCommand {
        this.ayahNumbers = ayahNumbers
        this.ayahCount = ayahNumbers.size
        this.quranWithBengali = withBengali
        this.repeatMode = repeatMode
        this.gapMs = VoiceSettings.sanitizeGapMs(gapMs)
        this.hasBengaliAudioForIndex = hasBengaliAudioForIndex
        if (ayahNumbers.isEmpty()) {
            phase = AyahPlaybackPhase.IDLE
            return AyahStepCommand.Idle
        }
        currentIndex = startIndex.coerceIn(0, ayahNumbers.lastIndex)
        currentAyahNumber = ayahNumbers[currentIndex]
        phase = AyahPlaybackPhase.ARABIC
        return AyahStepCommand.PlayArabic(currentIndex, currentAyahNumber)
    }

    fun updateSettings(
        withBengali: Boolean,
        repeatMode: QuranRepeatMode,
        gapMs: Long,
        hasBengaliAudioForIndex: ((Int) -> Boolean)? = null,
    ) {
        this.quranWithBengali = withBengali
        this.repeatMode = repeatMode
        this.gapMs = VoiceSettings.sanitizeGapMs(gapMs)
        if (hasBengaliAudioForIndex != null) {
            this.hasBengaliAudioForIndex = hasBengaliAudioForIndex
        }
    }

    fun jumpToIndex(targetIndex: Int): AyahStepCommand {
        if (ayahNumbers.isEmpty()) {
            phase = AyahPlaybackPhase.IDLE
            return AyahStepCommand.Idle
        }
        currentIndex = targetIndex.coerceIn(0, ayahNumbers.lastIndex)
        currentAyahNumber = ayahNumbers[currentIndex]
        phase = AyahPlaybackPhase.ARABIC
        return AyahStepCommand.PlayArabic(currentIndex, currentAyahNumber)
    }

    fun prevAyah(): AyahStepCommand {
        if (ayahNumbers.isEmpty()) return AyahStepCommand.Idle
        val target = if (currentIndex > 0) currentIndex - 1 else 0
        return jumpToIndex(target)
    }

    fun nextAyah(): AyahStepCommand {
        if (ayahNumbers.isEmpty()) return AyahStepCommand.Idle
        return if (currentIndex < ayahNumbers.lastIndex) {
            jumpToIndex(currentIndex + 1)
        } else {
            if (repeatMode == QuranRepeatMode.SURAH) {
                jumpToIndex(0)
            } else {
                phase = AyahPlaybackPhase.IDLE
                AyahStepCommand.SurahCompleted(wrappedToStart = false)
            }
        }
    }

    fun onArabicCompleted(): AyahStepCommand {
        if (ayahNumbers.isEmpty()) return AyahStepCommand.Idle
        // ROOT CAUSE FIX: When quranWithBengali = true, NEVER silently skip the Bengali step
        // (even on the first/last ayah or when real audio / TTS is unavailable).
        // If no audio exists, DuaPlaybackService displays & highlights the Bengali text briefly before advancing.
        if (quranWithBengali) {
            return if (gapMs > 0L) {
                phase = AyahPlaybackPhase.GAP
                AyahStepCommand.WaitGap(currentIndex, currentAyahNumber, gapMs)
            } else {
                phase = AyahPlaybackPhase.BENGALI
                AyahStepCommand.PlayBengali(currentIndex, currentAyahNumber)
            }
        }
        return advanceAfterAyahFinished()
    }

    fun onGapCompleted(): AyahStepCommand {
        if (ayahNumbers.isEmpty()) return AyahStepCommand.Idle
        if (!quranWithBengali) {
            return advanceAfterAyahFinished()
        }
        phase = AyahPlaybackPhase.BENGALI
        return AyahStepCommand.PlayBengali(currentIndex, currentAyahNumber)
    }

    fun onBengaliCompleted(): AyahStepCommand {
        if (ayahNumbers.isEmpty()) return AyahStepCommand.Idle
        return advanceAfterAyahFinished()
    }

    fun reset() {
        phase = AyahPlaybackPhase.IDLE
        currentIndex = 0
        currentAyahNumber = 1
        ayahNumbers = emptyList()
        ayahCount = 0
    }

    private fun advanceAfterAyahFinished(): AyahStepCommand {
        return when (repeatMode) {
            QuranRepeatMode.AYAH -> {
                phase = AyahPlaybackPhase.ARABIC
                AyahStepCommand.PlayArabic(currentIndex, currentAyahNumber)
            }
            QuranRepeatMode.SURAH -> {
                if (currentIndex < ayahNumbers.lastIndex) {
                    jumpToIndex(currentIndex + 1)
                } else {
                    currentIndex = 0
                    currentAyahNumber = ayahNumbers[0]
                    phase = AyahPlaybackPhase.ARABIC
                    AyahStepCommand.SurahCompleted(wrappedToStart = true)
                }
            }
            QuranRepeatMode.NONE -> {
                if (currentIndex < ayahNumbers.lastIndex) {
                    jumpToIndex(currentIndex + 1)
                } else {
                    phase = AyahPlaybackPhase.IDLE
                    AyahStepCommand.SurahCompleted(wrappedToStart = false)
                }
            }
        }
    }

    companion object {
        /**
         * Per-ayah Bengali voice decision with full 4-tier priority:
         *  1. Verified REAL API audio URL (HEAD confirmed)
         *  2. Cloud neural TTS (Azure Speech bn-BD)
         *  3. Verified device TTS (setLanguage >= LANG_AVAILABLE AND test synthesis succeeded)
         *  4. NONE (proportional text hold + one-time banner)
         */
        fun decideBengaliSource(
            realAudioUrlForAyah: String?,
            hasBengaliText: Boolean,
            bengaliTtsAvailable: Boolean,
            cloudVoiceAvailable: Boolean = false,
            realAudioVerified: Boolean = true,
        ): BengaliAudioSourceDecision {
            val normalizedUrl = if (realAudioVerified) {
                realAudioUrlForAyah
                    ?.takeIf { it.isNotBlank() }
                    ?.let { DuaAudioResolver.normalizeAudioUrl(it) }
            } else {
                null
            }
            return when {
                normalizedUrl != null -> BengaliAudioSourceDecision(
                    audioType = DuaAudioType.REAL,
                    realAudioUrl = normalizedUrl,
                    missingBengaliTtsHint = false,
                    voiceKind = BengaliVoiceKind.REAL,
                )
                hasBengaliText && cloudVoiceAvailable -> BengaliAudioSourceDecision(
                    audioType = DuaAudioType.AI_TTS,
                    realAudioUrl = null,
                    missingBengaliTtsHint = false,
                    voiceKind = BengaliVoiceKind.CLOUD_TTS,
                )
                hasBengaliText && bengaliTtsAvailable -> BengaliAudioSourceDecision(
                    audioType = DuaAudioType.AI_TTS,
                    realAudioUrl = null,
                    missingBengaliTtsHint = false,
                    voiceKind = BengaliVoiceKind.DEVICE_TTS,
                )
                else -> BengaliAudioSourceDecision(
                    audioType = DuaAudioType.NONE,
                    realAudioUrl = null,
                    missingBengaliTtsHint = hasBengaliText && !cloudVoiceAvailable && !bengaliTtsAvailable,
                    voiceKind = BengaliVoiceKind.NONE,
                )
            }
        }

        fun computeTextHoldDurationMs(text: String): Long =
            BengaliVoiceCache.computeTextHoldDurationMs(text)

        fun buildBengaliTtsCacheFileName(
            surahNumber: Int,
            ayahNumber: Int,
            voiceKey: String,
            speed: Float,
        ): String {
            val safeVoice = voiceKey.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
            val speedTag = "%.1f".format(Locale.US, VoiceSettings.sanitizeBengaliSpeed(speed)).replace('.', 'p')
            return "bn_s${surahNumber}_a${ayahNumber}_${safeVoice}_$speedTag.wav"
        }

        const val DEFAULT_PREFETCH_AHEAD = 3

        fun nextLookaheadIndices(
            currentIndex: Int,
            totalCount: Int,
            aheadCount: Int = DEFAULT_PREFETCH_AHEAD,
        ): List<Int> {
            if (totalCount <= 0 || aheadCount <= 0) return emptyList()
            return (1..aheadCount)
                .map { currentIndex + it }
                .filter { it in 0 until totalCount }
        }
    }
}
