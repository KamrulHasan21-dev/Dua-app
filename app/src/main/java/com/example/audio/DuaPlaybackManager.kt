package com.example.audio

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.local.db.DuaAudioType
import com.example.data.local.prefs.QuranRepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    PAUSED,
    ERROR,
}

@Immutable
data class BengaliVoiceTestState(
    val isTesting: Boolean = false,
    val succeeded: Boolean? = null,
    val summaryBn: String? = null,
    val failureDetails: List<String> = emptyList(),
)

@Immutable
data class DuaPlaybackState(
    val activeDuaId: String? = null,
    val activeTitleBn: String = "",
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val activeSourceKind: AudioStepKind? = null,
    val activeAudioType: DuaAudioType = DuaAudioType.NONE,
    val currentRepeatIndex: Int = 1,
    val totalRepeats: Int = 1,
    val statusHint: String? = null,
    val isBengaliTtsHint: Boolean = false,
    // Quran listening queue & sleep timer fields
    val isQuranMode: Boolean = false,
    val quranSurahNumber: Int = 0,
    val quranAyahNumber: Int = 0,
    val quranAyahCount: Int = 0,
    val quranSurahNameBn: String = "",
    val quranSurahNameAr: String = "",
    val quranRepeatMode: QuranRepeatMode = QuranRepeatMode.NONE,
    val quranWithBengali: Boolean = false,
    val quranPhase: AyahPlaybackPhase = AyahPlaybackPhase.IDLE,
    val quranBengaliAudioType: DuaAudioType = DuaAudioType.NONE,
    val quranBengaliVoiceKind: BengaliVoiceKind = BengaliVoiceKind.NONE,
    val quranBengaliLabelBn: String = "",
    val quranBengaliPreparing: Boolean = false,
    val quranBengaliProviderReason: String? = null,
    val quranNoBengaliVoiceBanner: Boolean = false,
    val quranBengaliAttribution: String = "",
    val quranCurrentBengaliText: String = "",
    val quranProgressFraction: Float = 0f,
    val quranMissingBengaliTtsHint: Boolean = false,
    val audioUnavailable: Boolean = false,
    val sleepTimerOptionKey: String = "OFF",
    val sleepTimerRemainingMs: Long = 0L,
    val sleepTimerIsFading: Boolean = false,
    val sleepTimerSurahsRemaining: Int = 0,
) {
    val isActive: Boolean
        get() = status == PlaybackStatus.BUFFERING || status == PlaybackStatus.PLAYING || status == PlaybackStatus.PAUSED

    val isSleepTimerActive: Boolean
        get() = sleepTimerOptionKey != "OFF"

    fun isPlayingDua(duaId: String): Boolean =
        !isQuranMode && activeDuaId == duaId && (status == PlaybackStatus.PLAYING || status == PlaybackStatus.BUFFERING)

    fun isPausedDua(duaId: String): Boolean =
        !isQuranMode && activeDuaId == duaId && status == PlaybackStatus.PAUSED

    fun isPlayingQuranAyah(surahNumber: Int, ayahNumber: Int): Boolean =
        isQuranMode && quranSurahNumber == surahNumber && quranAyahNumber == ayahNumber &&
            (status == PlaybackStatus.PLAYING || status == PlaybackStatus.BUFFERING)

    fun isPlayingQuranSurah(surahNumber: Int): Boolean =
        isQuranMode && quranSurahNumber == surahNumber &&
            (status == PlaybackStatus.PLAYING || status == PlaybackStatus.BUFFERING)
}

/**
 * Single source of truth for dua and Quran audio playback state across Compose screens and Glance widgets.
 * Playback itself always runs inside DuaPlaybackService (MediaSessionService).
 */
class DuaPlaybackManager(private val appContext: Context) {

    private val _state = MutableStateFlow(DuaPlaybackState())
    val state: StateFlow<DuaPlaybackState> = _state.asStateFlow()

    private val _voiceTestState = MutableStateFlow(BengaliVoiceTestState())
    val voiceTestState: StateFlow<BengaliVoiceTestState> = _voiceTestState.asStateFlow()

    fun updateState(transform: (DuaPlaybackState) -> DuaPlaybackState) {
        _state.update(transform)
    }

    fun updateVoiceTestState(transform: (BengaliVoiceTestState) -> BengaliVoiceTestState) {
        _voiceTestState.update(transform)
    }

    fun dismissNoBengaliVoiceBanner() {
        _state.update { it.copy(quranNoBengaliVoiceBanner = false) }
    }

    fun clearHint() {
        _state.update { it.copy(statusHint = null, isBengaliTtsHint = false) }
    }

    fun testBengaliVoice() {
        _voiceTestState.value = BengaliVoiceTestState(isTesting = true, summaryBn = "বাংলা ভয়েস পরীক্ষা চলছে…")
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_TEST_BENGALI_VOICE
        }
        startPlaybackService(intent)
    }

    fun playDua(duaId: String, fromWidget: Boolean = false) {
        if (duaId.isBlank()) return
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_PLAY_DUA
            putExtra(DuaPlaybackService.EXTRA_DUA_ID, duaId)
            putExtra(DuaPlaybackService.EXTRA_FROM_WIDGET, fromWidget)
        }
        startPlaybackService(intent)
    }

    fun togglePlayPause(duaId: String, fromWidget: Boolean = false) {
        val current = _state.value
        if (!current.isQuranMode && current.activeDuaId == duaId) {
            when (current.status) {
                PlaybackStatus.PLAYING, PlaybackStatus.BUFFERING -> {
                    if (fromWidget) stop() else pause()
                    return
                }
                PlaybackStatus.PAUSED -> {
                    resume()
                    return
                }
                else -> Unit
            }
        }
        playDua(duaId, fromWidget = fromWidget)
    }

    fun playQuranSurah(surahNumber: Int, startAyahNumber: Int = 1) {
        if (surahNumber !in 1..114) return
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_PLAY_QURAN_SURAH
            putExtra(DuaPlaybackService.EXTRA_SURAH_NUMBER, surahNumber)
            putExtra(DuaPlaybackService.EXTRA_AYAH_NUMBER, startAyahNumber.coerceAtLeast(1))
        }
        startPlaybackService(intent)
    }

    fun toggleQuranSurahPlayPause(surahNumber: Int, startAyahNumber: Int = 1) {
        val current = _state.value
        if (current.isQuranMode && current.quranSurahNumber == surahNumber) {
            when (current.status) {
                PlaybackStatus.PLAYING, PlaybackStatus.BUFFERING -> {
                    pause()
                    return
                }
                PlaybackStatus.PAUSED -> {
                    resume()
                    return
                }
                else -> Unit
            }
        }
        playQuranSurah(surahNumber, startAyahNumber)
    }

    fun skipToQuranAyah(surahNumber: Int, ayahNumber: Int) {
        val current = _state.value
        if (current.isQuranMode && current.quranSurahNumber == surahNumber && current.isActive) {
            val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
                action = DuaPlaybackService.ACTION_SKIP_QURAN_AYAH
                putExtra(DuaPlaybackService.EXTRA_AYAH_NUMBER, ayahNumber.coerceAtLeast(1))
            }
            runCatching { appContext.startService(intent) }
        } else {
            playQuranSurah(surahNumber, ayahNumber)
        }
    }

    fun retryCurrentQuranAudio() {
        val current = _state.value
        if (current.quranSurahNumber in 1..114) {
            playQuranSurah(current.quranSurahNumber, current.quranAyahNumber.coerceAtLeast(1))
        }
    }

    fun skipPrevious() {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_PREV_ITEM
        }
        runCatching { appContext.startService(intent) }
    }

    fun skipNext() {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_NEXT_ITEM
        }
        runCatching { appContext.startService(intent) }
    }

    fun reloadSettings(reciterChanged: Boolean = false) {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_RELOAD_SETTINGS
            putExtra(DuaPlaybackService.EXTRA_RECITER_CHANGED, reciterChanged)
        }
        runCatching { appContext.startService(intent) }
    }

    fun setQuranRepeatMode(mode: QuranRepeatMode) {
        _state.update { it.copy(quranRepeatMode = mode) }
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_SET_QURAN_REPEAT
            putExtra(DuaPlaybackService.EXTRA_REPEAT_MODE, mode.key)
        }
        runCatching { appContext.startService(intent) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        val current = _state.value
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_SET_SLEEP_TIMER
            putExtra(DuaPlaybackService.EXTRA_SLEEP_TIMER_KEY, option.key)
            putExtra(DuaPlaybackService.EXTRA_SURAH_NUMBER, current.quranSurahNumber)
        }
        runCatching { appContext.startService(intent) }
        _state.update {
            it.copy(
                sleepTimerOptionKey = option.key,
                sleepTimerRemainingMs = if (option is SleepTimerOption.DurationMinutes) option.minutes * 60_000L else 0L,
                sleepTimerSurahsRemaining = when (option) {
                    SleepTimerOption.EndOfSurah -> 1
                    is SleepTimerOption.AfterNSurahs -> option.count
                    else -> 0
                },
                sleepTimerIsFading = false,
            )
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(SleepTimerOption.Off)
    }

    fun pause() {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_PAUSE
        }
        runCatching { appContext.startService(intent) }
    }

    fun resume() {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_RESUME
        }
        startPlaybackService(intent)
    }

    fun stop() {
        val intent = Intent(appContext, DuaPlaybackService::class.java).apply {
            action = DuaPlaybackService.ACTION_STOP
        }
        runCatching { appContext.startService(intent) }
        _state.value = DuaPlaybackState()
    }

    private fun startPlaybackService(intent: Intent) {
        runCatching {
            ContextCompat.startForegroundService(appContext, intent)
        }.onFailure {
            _state.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    statusHint = "অডিও সার্ভিস চালু করা যায়নি।",
                )
            }
        }
    }
}
