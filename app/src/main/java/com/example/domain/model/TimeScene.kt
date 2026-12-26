package com.example.domain.model

import androidx.compose.runtime.Immutable

/**
 * How the current time scene and suggestions were produced.
 */
enum class TimeSceneSource(val key: String, val badgeLabelBn: String) {
    AI("AI", "AI দৃশ্য"),
    LOCAL("LOCAL", "লোকাল সময়"),
}

/**
 * Safe, whitelisted actions a time-scene suggestion card can trigger.
 */
enum class TimeSceneActionType(val key: String) {
    OPEN_DUA("OPEN_DUA"),
    OPEN_LIBRARY("OPEN_LIBRARY"),
    OPEN_QURAN("OPEN_QURAN"),
    OPEN_AI_CHAT("OPEN_AI_CHAT");

    companion object {
        fun fromKey(raw: String?): TimeSceneActionType = when (raw?.trim()?.uppercase()) {
            "OPEN_DUA", "DUA" -> OPEN_DUA
            "OPEN_LIBRARY", "LIBRARY" -> OPEN_LIBRARY
            "OPEN_QURAN", "QURAN" -> OPEN_QURAN
            "OPEN_AI_CHAT", "AI_CHAT", "CHAT" -> OPEN_AI_CHAT
            else -> OPEN_LIBRARY
        }
    }
}

/**
 * A single contextual suggestion tailored to the detected time scene
 * (e.g., wake-up reminder in the morning, Dua in the afternoon).
 */
@Immutable
data class TimeSceneSuggestion(
    val id: String,
    val titleBn: String,
    val subtitleBn: String,
    val actionType: TimeSceneActionType,
    val duaId: String? = null,
    val iconKey: String = "dua",
)

/**
 * Complete resolved time scene state shown on the Home screen.
 */
@Immutable
data class TimeSceneState(
    val scene: ContextTimeSlot,
    val source: TimeSceneSource,
    val headlineBn: String,
    val summaryBn: String,
    val formattedLocalTime: String,
    val suggestions: List<TimeSceneSuggestion>,
    val updatedAtMs: Long,
    val fallbackNoteBn: String? = null,
    val recommendedDuaId: String? = null,
)
