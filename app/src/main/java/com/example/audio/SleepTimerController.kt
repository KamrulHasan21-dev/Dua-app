package com.example.audio

import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.SleepTimerPersistedState

/**
 * Sleep timer options for Quran surah listening:
 * - Off
 * - Duration in minutes (15, 30, 45, 60)
 * - EndOfSurah ("এই সূরা শেষে")
 * - AfterNSurahs ("n সূরা পরে")
 */
sealed class SleepTimerOption(val key: String) {
    data object Off : SleepTimerOption("OFF")
    data class DurationMinutes(val minutes: Int) : SleepTimerOption("MIN_${minutes.coerceAtLeast(1)}")
    data object EndOfSurah : SleepTimerOption("END_OF_SURAH")
    data class AfterNSurahs(val count: Int) : SleepTimerOption("AFTER_N_SURAHS:${count.coerceIn(1, 30)}")

    fun labelBn(): String = when (this) {
        Off -> "বন্ধ"
        is DurationMinutes -> "${QuranSurahEntity.toBengaliDigits(minutes)} মিনিট"
        EndOfSurah -> "এই সূরা শেষে"
        is AfterNSurahs -> "${QuranSurahEntity.toBengaliDigits(count)} সূরা পরে"
    }

    companion object {
        val DURATION_PRESETS: List<Int> = listOf(15, 30, 45, 60)

        fun fromKey(rawKey: String?): SleepTimerOption {
            val key = rawKey?.trim().orEmpty()
            return when {
                key.isBlank() || key == "OFF" -> Off
                key == "END_OF_SURAH" -> EndOfSurah
                key.startsWith("MIN_") -> {
                    val mins = key.removePrefix("MIN_").toIntOrNull()?.coerceIn(1, 240)
                    if (mins != null) DurationMinutes(mins) else Off
                }
                key.startsWith("AFTER_N_SURAHS:") -> {
                    val n = key.removePrefix("AFTER_N_SURAHS:").toIntOrNull()?.coerceIn(1, 30)
                    if (n != null) AfterNSurahs(n) else Off
                }
                else -> Off
            }
        }
    }
}

sealed interface SleepTimerAction {
    data object Continue : SleepTimerAction
    data class FadeVolume(val volumeFactor: Float) : SleepTimerAction
    data object StopNow : SleepTimerAction
}

data class SleepTimerTickResult(
    val active: Boolean,
    val option: SleepTimerOption,
    val remainingMs: Long,
    val surahsRemaining: Int,
    val isFading: Boolean,
    val volumeFactor: Float,
    val shouldStop: Boolean,
)

/**
 * Pure, AlarmManager-free, WakeLock-free sleep timer state machine.
 * Uses an injectable clock and absolute epoch endTimeMs so timers survive app kills and pause cleanly.
 */
class SleepTimerController(
    private val clock: () -> Long = System::currentTimeMillis,
    val fadeDurationMs: Long = DEFAULT_FADE_DURATION_MS,
) {
    var activeOption: SleepTimerOption = SleepTimerOption.Off
        private set

    var endTimeEpochMs: Long = 0L
        private set

    var pausedRemainingMs: Long = 0L
        private set

    var surahsRemaining: Int = 0
        private set

    var targetSurahNumber: Int = 0
        private set

    val isActive: Boolean
        get() = activeOption != SleepTimerOption.Off

    fun start(option: SleepTimerOption, currentSurahNumber: Int = 0) {
        activeOption = option
        targetSurahNumber = currentSurahNumber
        pausedRemainingMs = 0L
        when (option) {
            SleepTimerOption.Off -> {
                endTimeEpochMs = 0L
                surahsRemaining = 0
                targetSurahNumber = 0
            }
            is SleepTimerOption.DurationMinutes -> {
                endTimeEpochMs = clock() + option.minutes * 60_000L
                surahsRemaining = 0
            }
            SleepTimerOption.EndOfSurah -> {
                endTimeEpochMs = 0L
                surahsRemaining = 1
            }
            is SleepTimerOption.AfterNSurahs -> {
                endTimeEpochMs = 0L
                surahsRemaining = option.count.coerceIn(1, 30)
            }
        }
    }

    /**
     * Restores a persisted snapshot after app/service restart or process kill.
     * Re-evaluates absolute endTimeEpochMs against the current clock immediately.
     */
    fun restore(snapshot: SleepTimerPersistedState): SleepTimerTickResult {
        val option = SleepTimerOption.fromKey(snapshot.optionKey)
        activeOption = option
        targetSurahNumber = snapshot.targetSurahNumber
        when (option) {
            SleepTimerOption.Off -> {
                cancel()
            }
            is SleepTimerOption.DurationMinutes -> {
                endTimeEpochMs = snapshot.endTimeEpochMs
                pausedRemainingMs = snapshot.pausedRemainingMs.coerceAtLeast(0L)
                surahsRemaining = 0
            }
            SleepTimerOption.EndOfSurah -> {
                endTimeEpochMs = 0L
                pausedRemainingMs = 0L
                surahsRemaining = snapshot.surahsRemaining.coerceAtLeast(1)
            }
            is SleepTimerOption.AfterNSurahs -> {
                endTimeEpochMs = 0L
                pausedRemainingMs = 0L
                surahsRemaining = snapshot.surahsRemaining.coerceAtLeast(1)
            }
        }
        return evaluateTick()
    }

    fun onPlaybackPaused() {
        if (activeOption is SleepTimerOption.DurationMinutes && endTimeEpochMs > 0L) {
            pausedRemainingMs = (endTimeEpochMs - clock()).coerceAtLeast(0L)
            endTimeEpochMs = 0L
        }
    }

    fun onPlaybackResumed() {
        if (activeOption is SleepTimerOption.DurationMinutes && pausedRemainingMs > 0L) {
            endTimeEpochMs = clock() + pausedRemainingMs
            pausedRemainingMs = 0L
        }
    }

    fun evaluateTick(): SleepTimerTickResult {
        val option = activeOption
        if (option !is SleepTimerOption.DurationMinutes) {
            return SleepTimerTickResult(
                active = option != SleepTimerOption.Off,
                option = option,
                remainingMs = 0L,
                surahsRemaining = surahsRemaining,
                isFading = false,
                volumeFactor = 1.0f,
                shouldStop = false,
            )
        }

        val remaining = when {
            endTimeEpochMs > 0L -> (endTimeEpochMs - clock()).coerceAtLeast(0L)
            pausedRemainingMs > 0L -> pausedRemainingMs
            else -> 0L
        }

        if (remaining <= 0L) {
            return SleepTimerTickResult(
                active = true,
                option = option,
                remainingMs = 0L,
                surahsRemaining = 0,
                isFading = true,
                volumeFactor = 0.0f,
                shouldStop = true,
            )
        }

        val isFading = remaining <= fadeDurationMs && fadeDurationMs > 0L
        val volumeFactor = if (isFading) {
            (remaining.toFloat() / fadeDurationMs.toFloat()).coerceIn(0.0f, 1.0f)
        } else {
            1.0f
        }

        return SleepTimerTickResult(
            active = true,
            option = option,
            remainingMs = remaining,
            surahsRemaining = 0,
            isFading = isFading,
            volumeFactor = volumeFactor,
            shouldStop = false,
        )
    }

    /**
     * Called when an ayah ends. If it is the last ayah in the surah, handles EndOfSurah / AfterNSurahs.
     */
    fun onAyahCompleted(isLastAyahInSurah: Boolean): SleepTimerAction {
        if (!isActive) return SleepTimerAction.Continue
        val option = activeOption
        if (option is SleepTimerOption.DurationMinutes) {
            val tick = evaluateTick()
            return when {
                tick.shouldStop -> SleepTimerAction.StopNow
                tick.isFading -> SleepTimerAction.FadeVolume(tick.volumeFactor)
                else -> SleepTimerAction.Continue
            }
        }
        if (isLastAyahInSurah) {
            return onSurahCompleted()
        }
        return SleepTimerAction.Continue
    }

    fun onSurahCompleted(): SleepTimerAction {
        return when (activeOption) {
            SleepTimerOption.EndOfSurah -> {
                surahsRemaining = 0
                SleepTimerAction.StopNow
            }
            is SleepTimerOption.AfterNSurahs -> {
                surahsRemaining = (surahsRemaining - 1).coerceAtLeast(0)
                if (surahsRemaining <= 0) SleepTimerAction.StopNow else SleepTimerAction.Continue
            }
            else -> {
                val tick = evaluateTick()
                if (tick.shouldStop) SleepTimerAction.StopNow else SleepTimerAction.Continue
            }
        }
    }

    fun cancel() {
        activeOption = SleepTimerOption.Off
        endTimeEpochMs = 0L
        pausedRemainingMs = 0L
        surahsRemaining = 0
        targetSurahNumber = 0
    }

    fun toSnapshot(): SleepTimerPersistedState = SleepTimerPersistedState(
        optionKey = activeOption.key,
        endTimeEpochMs = endTimeEpochMs,
        pausedRemainingMs = pausedRemainingMs,
        surahsRemaining = surahsRemaining,
        targetSurahNumber = targetSurahNumber,
    )

    companion object {
        const val DEFAULT_FADE_DURATION_MS: Long = 20_000L

        fun formatRemainingBn(remainingMs: Long, optionKey: String = "OFF", surahsRemaining: Int = 0): String {
            val option = SleepTimerOption.fromKey(optionKey)
            return when (option) {
                SleepTimerOption.Off -> ""
                SleepTimerOption.EndOfSurah -> "এই সূরা শেষে"
                is SleepTimerOption.AfterNSurahs -> {
                    val left = surahsRemaining.coerceAtLeast(1)
                    "${QuranSurahEntity.toBengaliDigits(left)} সূরা বাকি"
                }
                is SleepTimerOption.DurationMinutes -> {
                    val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()
                    val hours = totalSeconds / 3600
                    val minutes = (totalSeconds % 3600) / 60
                    val seconds = totalSeconds % 60
                    val formatted = if (hours > 0) {
                        String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
                    } else {
                        String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds)
                    }
                    toBengaliTimeString(formatted)
                }
            }
        }

        private fun toBengaliTimeString(raw: String): String {
            val digits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
            return raw.map { ch -> if (ch in '0'..'9') digits[ch - '0'] else ch }.joinToString("")
        }
    }
}
