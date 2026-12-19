package com.example.domain.recommendation

import com.example.data.local.db.DuaEntity
import java.util.Calendar

/**
 * Pure local sleep-window evaluator (past-midnight safe).
 * Used by WidgetUpdateWorker and SettingsAgentExecutor.
 */
object SleepWindowEvaluator {
    private val HHMM_REGEX = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$")

    fun parseHHmmToMinutes(value: String): Int? {
        val match = HHMM_REGEX.matchEntire(value.trim()) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        return hour * 60 + minute
    }

    fun isValidHHmm(value: String): Boolean = parseHHmmToMinutes(value) != null

    fun isInsideWindow(
        nowMinutesOfDay: Int,
        startHHmm: String,
        endHHmm: String,
    ): Boolean {
        val start = parseHHmmToMinutes(startHHmm) ?: return false
        val end = parseHHmmToMinutes(endHHmm) ?: return false
        val now = ((nowMinutesOfDay % 1440) + 1440) % 1440
        return if (start == end) {
            false
        } else if (start < end) {
            // Same-day window (e.g., 01:00 -> 05:00)
            now in start until end
        } else {
            // Past-midnight wrap-around (e.g., 22:30 -> 05:30)
            now >= start || now < end
        }
    }

    fun isInsideWindow(
        nowMs: Long,
        startHHmm: String,
        endHHmm: String,
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isInsideWindow(mins, startHHmm, endHHmm)
    }

    fun isSleepCategoryDua(dua: DuaEntity): Boolean {
        val cat = dua.category.lowercase()
        val tags = dua.contextTags.lowercase()
        return cat.contains("sleep") ||
            cat.contains("bedtime") ||
            cat.contains("night") ||
            tags.contains("sleep") ||
            tags.contains("bedtime") ||
            tags.contains("night") ||
            dua.titleBn.contains("ঘুম")
    }
}
