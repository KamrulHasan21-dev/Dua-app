package com.example.domain.recommendation

import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.PersonalContextConfig
import java.util.Calendar

data class BedtimeStatus(
    val isBedtimeWindow: Boolean,
    val isProtectionActive: Boolean,
    val isOverridden: Boolean,
    val recommendedStartHour: Int,
    val recommendedEndHour: Int,
    val sleepingDua: DuaEntity?,
)

/**
 * Evaluates Bedtime Protection state from local wall-clock time, user-configured window,
 * override state, and personal routine hints. Never fabricates religious text and always
 * resolves to an existing verified sleeping dua.
 */
class BedtimeProtectionEngine {

    fun evaluate(
        behavior: AppBehaviorConfig,
        personalContext: PersonalContextConfig,
        verifiedDuas: List<DuaEntity>,
        calendar: Calendar = Calendar.getInstance(),
    ): BedtimeStatus {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val inWindow = isWithinBedtimeWindow(
            hour = hour,
            minute = minute,
            startHour = behavior.bedtimeStartHour,
            startMinute = behavior.bedtimeStartMinute,
            endHour = behavior.bedtimeEndHour,
            endMinute = behavior.bedtimeEndMinute,
        )
        val protectionActive = behavior.bedtimeProtectionEnabled && inWindow && !behavior.bedtimeOverrideActive
        val sleepingDua = resolveVerifiedSleepingDua(behavior.bedtimeDuaId, verifiedDuas)
        val (recStart, recEnd) = recommendBedtimeHours(personalContext)

        return BedtimeStatus(
            isBedtimeWindow = inWindow,
            isProtectionActive = protectionActive,
            isOverridden = behavior.bedtimeOverrideActive,
            recommendedStartHour = recStart,
            recommendedEndHour = recEnd,
            sleepingDua = sleepingDua,
        )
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
            // Overnight wrap-around (e.g., 22:00 -> 05:00)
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
                    dua.category.equals("Sleep", ignoreCase = true)
            }
    }
}
