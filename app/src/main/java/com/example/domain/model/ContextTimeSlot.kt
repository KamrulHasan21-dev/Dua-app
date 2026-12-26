package com.example.domain.model

import com.example.data.local.db.DuaEntity
import java.util.Calendar

enum class ContextTimeSlot(
    val key: String,
    val tag: String,
    val labelBn: String,
    val greetingSubtitleBn: String,
    val sceneCueBn: String,
) {
    MORNING(
        key = "MORNING",
        tag = "morning",
        labelBn = "সকাল",
        greetingSubtitleBn = "সকালের বরকতময় সময়ে আপনার জন্য দোয়া প্রস্তুত আছে",
        sceneCueBn = "জেগে ওঠার ও সকালের সময়",
    ),
    AFTERNOON(
        key = "AFTERNOON",
        tag = "afternoon",
        labelBn = "দুপুর ও বিকেল",
        greetingSubtitleBn = "ব্যস্ত দিনের মাঝে প্রশান্তির জন্য উপযুক্ত দোয়া",
        sceneCueBn = "দোয়া ও প্রশান্তির সময়",
    ),
    EVENING(
        key = "EVENING",
        tag = "evening",
        labelBn = "সন্ধ্যা",
        greetingSubtitleBn = "সন্ধ্যার যিকির ও শুকরিয়ার দোয়া প্রস্তুত আছে",
        sceneCueBn = "যিকির ও সুরক্ষার সময়",
    ),
    NIGHT(
        key = "NIGHT",
        tag = "night",
        labelBn = "রাত",
        greetingSubtitleBn = "রাতের প্রশান্তি ও বিশ্রামের জন্য উপযুক্ত দোয়া",
        sceneCueBn = "বিশ্রাম ও ঘুমের সময়",
    );

    companion object {
        const val MORNING_START_HOUR = 5
        const val AFTERNOON_START_HOUR = 12
        const val EVENING_START_HOUR = 17
        const val NIGHT_START_HOUR = 21

        fun fromHour(hourOfDay: Int): ContextTimeSlot = when (hourOfDay) {
            in MORNING_START_HOUR until AFTERNOON_START_HOUR -> MORNING
            in AFTERNOON_START_HOUR until EVENING_START_HOUR -> AFTERNOON
            in EVENING_START_HOUR until NIGHT_START_HOUR -> EVENING
            else -> NIGHT
        }

        fun current(calendar: Calendar = Calendar.getInstance()): ContextTimeSlot =
            fromHour(calendar.get(Calendar.HOUR_OF_DAY))

        /**
         * Returns milliseconds until the next time-scene boundary
         * (05:00, 12:00, 17:00, or 21:00 local time), with a 60s minimum floor.
         */
        fun nextTransitionDelayMs(calendar: Calendar = Calendar.getInstance()): Long {
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val target = (calendar.clone() as Calendar).apply {
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
                when {
                    hour < MORNING_START_HOUR -> set(Calendar.HOUR_OF_DAY, MORNING_START_HOUR)
                    hour < AFTERNOON_START_HOUR -> set(Calendar.HOUR_OF_DAY, AFTERNOON_START_HOUR)
                    hour < EVENING_START_HOUR -> set(Calendar.HOUR_OF_DAY, EVENING_START_HOUR)
                    hour < NIGHT_START_HOUR -> set(Calendar.HOUR_OF_DAY, NIGHT_START_HOUR)
                    else -> {
                        add(Calendar.DAY_OF_YEAR, 1)
                        set(Calendar.HOUR_OF_DAY, MORNING_START_HOUR)
                    }
                }
            }
            return (target.timeInMillis - calendar.timeInMillis).coerceAtLeast(60_000L)
        }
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
