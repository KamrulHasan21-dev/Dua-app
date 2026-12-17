package com.example.domain.recommendation

import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.PersonalContextConfig
import java.util.Calendar

data class BedtimeStatus(
    val isBedtimeWindow: Boolean,
    val isProtectionActive: Boolean,
    val isOverridden: Boolean,
    val hasLearnedOrConfiguredSchedule: Boolean,
    val recommendedStartHour: Int,
    val recommendedEndHour: Int,
    val sleepingDua: DuaEntity?,
)

/**
 * Evaluates adaptive bedtime preferences from:
 * 1. Explicit editable user bedtime schedule (`bedtimeHasCustomSchedule`)
 * 2. User-provided routine & sleep preferences (`hasUserConfiguredSleepSchedule` or routine keywords)
 * 3. Learned night feedback patterns on verified sleep duas
 *
 * Does NOT impose a universal fixed bedtime schedule and never claims to know if the user is asleep.
 */
class BedtimeProtectionEngine {

    fun evaluate(
        behavior: AppBehaviorConfig,
        personalContext: PersonalContextConfig,
        verifiedDuas: List<DuaEntity>,
        recentFeedback: List<FeedbackEntity> = emptyList(),
        calendar: Calendar = Calendar.getInstance(),
    ): BedtimeStatus {
        val learnedWindow = deriveLearnedWindow(personalContext, verifiedDuas, recentFeedback)
        val hasSchedule = behavior.bedtimeHasCustomSchedule || learnedWindow != null

        val effectiveStartHour = when {
            behavior.bedtimeHasCustomSchedule -> behavior.bedtimeStartHour
            learnedWindow != null -> learnedWindow.first
            else -> behavior.bedtimeStartHour
        }
        val effectiveStartMin = if (behavior.bedtimeHasCustomSchedule) behavior.bedtimeStartMinute else 0
        val effectiveEndHour = when {
            behavior.bedtimeHasCustomSchedule -> behavior.bedtimeEndHour
            learnedWindow != null -> learnedWindow.second
            else -> behavior.bedtimeEndHour
        }
        val effectiveEndMin = if (behavior.bedtimeHasCustomSchedule) behavior.bedtimeEndMinute else 0

        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val inWindow = if (hasSchedule) {
            isWithinBedtimeWindow(
                hour = hour,
                minute = minute,
                startHour = effectiveStartHour,
                startMinute = effectiveStartMin,
                endHour = effectiveEndHour,
                endMinute = effectiveEndMin,
            )
        } else {
            false
        }

        val protectionActive = behavior.bedtimeProtectionEnabled && inWindow && !behavior.bedtimeOverrideActive
        val sleepingDua = resolveVerifiedSleepingDua(behavior.bedtimeDuaId, verifiedDuas)
        val (recStart, recEnd) = learnedWindow ?: recommendBedtimeHours(personalContext)

        return BedtimeStatus(
            isBedtimeWindow = inWindow,
            isProtectionActive = protectionActive,
            isOverridden = behavior.bedtimeOverrideActive,
            hasLearnedOrConfiguredSchedule = hasSchedule,
            recommendedStartHour = recStart,
            recommendedEndHour = recEnd,
            sleepingDua = sleepingDua,
        )
    }

    fun deriveLearnedWindow(
        personalContext: PersonalContextConfig,
        verifiedDuas: List<DuaEntity>,
        recentFeedback: List<FeedbackEntity>,
    ): Pair<Int, Int>? {
        val sleepDuaIds = verifiedDuas
            .filter { d ->
                val tags = d.tagSet()
                tags.contains("sleep") || tags.contains("bedtime") || d.category.contains("sleep", ignoreCase = true)
            }
            .map { it.id }
            .toSet()

        val nightFeedbackHours = recentFeedback.mapNotNull { fb ->
            if ((fb.actionType == FeedbackActionType.LIKE || fb.actionType == FeedbackActionType.FAVORITE) &&
                fb.duaId in sleepDuaIds &&
                fb.timestamp > 0L
            ) {
                val cal = Calendar.getInstance().apply { timeInMillis = fb.timestamp }
                val h = cal.get(Calendar.HOUR_OF_DAY)
                if (h >= 20 || h <= 4) h else null
            } else null
        }

        if (nightFeedbackHours.size >= 2) {
            val modalHour = nightFeedbackHours.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            if (modalHour != null) {
                val endHour = if (personalContext.hasUserConfiguredSleepSchedule) {
                    personalContext.preferredWakeHour.coerceIn(0, 23)
                } else {
                    (modalHour + 7) % 24
                }
                return modalHour to endHour
            }
        }

        val routineLower = "${personalContext.routineNote} ${personalContext.focusKeywords}".lowercase()
        val hasRoutineHint = personalContext.hasUserConfiguredSleepSchedule ||
            routineLower.contains("ঘুম") ||
            routineLower.contains("sleep") ||
            routineLower.contains("bedtime") ||
            routineLower.contains("তাহাজ্জুদ") ||
            routineLower.contains("tahajjud")

        if (hasRoutineHint) {
            return recommendBedtimeHours(personalContext)
        }
        return null
    }

    fun isWithinBedtimeWindow(
        hour: Int,
        minute: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ): Boolean {
        val nowTotal = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
        val startTotal = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endTotal = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)

        if (startTotal == endTotal) return false
        return if (startTotal < endTotal) {
            nowTotal in startTotal until endTotal
        } else {
            nowTotal >= startTotal || nowTotal < endTotal
        }
    }

    fun recommendBedtimeHours(personalContext: PersonalContextConfig): Pair<Int, Int> {
        val baseStart = personalContext.preferredSleepHour.coerceIn(0, 23)
        val baseEnd = personalContext.preferredWakeHour.coerceIn(0, 23)
        val noteLower = "${personalContext.routineNote} ${personalContext.focusKeywords}".lowercase()
        val adjustedStart = when {
            noteLower.contains("তাহাজ্জুদ") || noteLower.contains("tahajjud") -> if (baseStart > 22) 22 else baseStart
            noteLower.contains("late") || noteLower.contains("রাত ১২") -> 23
            else -> baseStart
        }
        return adjustedStart to baseEnd
    }

    fun resolveVerifiedSleepingDua(
        preferredBedtimeDuaId: String,
        verifiedDuas: List<DuaEntity>,
    ): DuaEntity? {
        val verifiedOnly = verifiedDuas.filter { it.isEffectivelyVerified }
        if (verifiedOnly.isEmpty()) return null
        return verifiedOnly.firstOrNull { it.id == preferredBedtimeDuaId }
            ?: verifiedOnly.firstOrNull { dua ->
                val tags = dua.tagSet()
                tags.contains("sleep") || tags.contains("bedtime") ||
                    dua.category.contains("sleep", ignoreCase = true)
            }
    }
}
