package com.example.audio

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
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

data class DuaPlaybackState(
    val activeDuaId: String? = null,
    val activeTitleBn: String = "",
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val activeSourceKind: AudioStepKind? = null,
    val currentRepeatIndex: Int = 1,
    val totalRepeats: Int = 1,
    val statusHint: String? = null,
    val isBengaliTtsHint: Boolean = false,
) {
    val isActive: Boolean
        get() = status == PlaybackStatus.BUFFERING || status == PlaybackStatus.PLAYING || status == PlaybackStatus.PAUSED

    fun isPlayingDua(duaId: String): Boolean =
        activeDuaId == duaId && (status == PlaybackStatus.PLAYING || status == PlaybackStatus.BUFFERING)

    fun isPausedDua(duaId: String): Boolean =
        activeDuaId == duaId && status == PlaybackStatus.PAUSED
}

/**
 * Single source of truth for dua audio playback state across Compose screens and Glance widgets.
 * Playback itself always runs inside DuaPlaybackService (MediaSessionService).
 */
class DuaPlaybackManager(private val appContext: Context) {

    private val _state = MutableStateFlow(DuaPlaybackState())
    val state: StateFlow<DuaPlaybackState> = _state.asStateFlow()

    fun updateState(transform: (DuaPlaybackState) -> DuaPlaybackState) {
        _state.update(transform)
    }

    fun clearHint() {
        _state.update { it.copy(statusHint = null, isBengaliTtsHint = false) }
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
        if (current.activeDuaId == duaId) {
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
