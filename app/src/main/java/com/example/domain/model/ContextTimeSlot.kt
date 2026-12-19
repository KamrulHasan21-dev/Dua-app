package com.example.domain.model

import com.example.data.local.db.DuaEntity
import java.util.Calendar

enum class ContextTimeSlot(
    val key: String,
    val tag: String,
    val labelBn: String,
    val greetingSubtitleBn: String,
) {
    MORNING(
        key = "MORNING",
        tag = "morning",
        labelBn = "সকাল",
        greetingSubtitleBn = "সকালের বরকতময় সময়ে আপনার জন্য দোয়া প্রস্তুত আছে",
    ),
    AFTERNOON(
        key = "AFTERNOON",
        tag = "afternoon",
        labelBn = "দুপুর ও বিকেল",
        greetingSubtitleBn = "ব্যস্ত দিনের মাঝে প্রশান্তির জন্য উপযুক্ত দোয়া",
    ),
    EVENING(
        key = "EVENING",
        tag = "evening",
        labelBn = "সন্ধ্যা",
        greetingSubtitleBn = "সন্ধ্যার যিকির ও শুকরিয়ার দোয়া প্রস্তুত আছে",
    ),
    NIGHT(
        key = "NIGHT",
        tag = "night",
        labelBn = "রাত",
        greetingSubtitleBn = "রাতের প্রশান্তি ও বিশ্রামের জন্য উপযুক্ত দোয়া",
    );

    companion object {
        fun fromHour(hourOfDay: Int): ContextTimeSlot = when (hourOfDay) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..20 -> EVENING
            else -> NIGHT
        }

        fun current(calendar: Calendar = Calendar.getInstance()): ContextTimeSlot =
            fromHour(calendar.get(Calendar.HOUR_OF_DAY))
    }
}

data class RecommendationContext(
    val hourOfDay: Int,
    val dayOfWeek: Int,
    val dayOfMonth: Int,
    val timeSlot: ContextTimeSlot,
    val routineNote: String,
    val focusKeywords: String,
    val preferredSleepHour: Int,
    val preferredWakeHour: Int,
    val isFriday: Boolean = dayOfWeek == Calendar.FRIDAY,
) {
    fun signature(): String =
        "${timeSlot.key}|$dayOfWeek|${routineNote.trim().lowercase()}|${focusKeywords.trim().lowercase()}"

    companion object {
        fun now(
            routineNote: String = "",
            focusKeywords: String = "",
            preferredSleepHour: Int = 22,
            preferredWakeHour: Int = 5,
            calendar: Calendar = Calendar.getInstance(),
        ): RecommendationContext {
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            return RecommendationContext(
                hourOfDay = hour,
                dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK),
                dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH),
                timeSlot = ContextTimeSlot.fromHour(hour),
                routineNote = routineNote,
                focusKeywords = focusKeywords,
                preferredSleepHour = preferredSleepHour,
                preferredWakeHour = preferredWakeHour,
            )
        }
    }
}

data class RecommendationResult(
    val dua: DuaEntity,
    val source: String,
    val reason: String,
    val timeSlot: ContextTimeSlot,
)
