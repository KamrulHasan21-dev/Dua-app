package com.example.domain.recommendation

import com.example.data.local.db.AppUsageEventEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.RecommendationContext
import com.example.domain.model.RecommendationResult
import kotlin.math.min
import kotlin.random.Random

/**
 * Deterministic, offline-first local adaptive recommendation engine.
 * Never invents religious content; strictly filters, scores, and selects from verified DuaEntity rows.
 */
class RecommendationEngine {

    fun recommend(
        verifiedDuas: List<DuaEntity>,
        context: RecommendationContext,
        preferences: List<PreferenceProfileEntity>,
        recentHistory: List<RecommendationHistoryEntity>,
        recentFeedback: List<FeedbackEntity>,
        backgroundMode: BackgroundUpdateMode,
        manualCategory: String,
        personalizationEnabled: Boolean,
        excludeDuaId: String? = null,
        recentUsageEvents: List<AppUsageEventEntity> = emptyList(),
        random: Random = Random.Default,
    ): RecommendationResult? {
        val verifiedOnly = verifiedDuas.filter { it.isEffectivelyVerified }
        if (verifiedOnly.isEmpty()) return null

        val candidatePool = when (backgroundMode) {
            BackgroundUpdateMode.CATEGORY_BASED -> {
                val filtered = verifiedOnly.filter {
                    it.category.equals(manualCategory, ignoreCase = true)
                }
                filtered.ifEmpty { verifiedOnly }
            }
            else -> verifiedOnly
        }

        if (backgroundMode == BackgroundUpdateMode.RANDOM) {
            val nonExcluded = candidatePool.filter { it.id != excludeDuaId }.ifEmpty { candidatePool }
            val picked = nonExcluded[random.nextInt(nonExcluded.size)]
            return RecommendationResult(
                dua = picked,
                source = RecommendationSource.LOCAL,
                reason = "র‍্যান্ডম মোডে যাচাইকৃত সংগ্রহ থেকে নির্বাচিত",
                timeSlot = context.timeSlot,
            )
        }

        val prefMap = preferences.associateBy { it.category }
        val recentDuaIds = recentHistory.take(5).map { it.duaId }
        val lastCategory = recentHistory.firstOrNull()?.let { latest ->
            verifiedOnly.firstOrNull { it.id == latest.duaId }?.category
        }
        val recentlyDislikedIds = recentFeedback
            .filter { it.actionType == FeedbackActionType.DISLIKE }
            .take(12)
            .map { it.duaId }
            .toSet()

        // Aggregate recent in-app usage engagement signals by category (only from genuine in-app actions)
        val usageCategoryAffinity = recentUsageEvents
            .filter { it.category.isNotBlank() }
            .groupingBy { it.category }
            .eachCount()

        val userKeywords = extractKeywords("${context.routineNote} ${context.focusKeywords}")

        val scored = candidatePool.map { dua ->
            var score = 0.0
            val tags = dua.tagSet()
            val reasons = mutableListOf<String>()

            // 1. Time slot alignment (soft signal, never sole assumption)
            if (tags.contains(context.timeSlot.tag)) {
                score += 1.6
                reasons.add(context.timeSlot.labelBn)
            }

            // 2. Sleep / Wake routine window alignment
            val isSleepWindow = isHourInSleepWindow(context.hourOfDay, context.preferredSleepHour)
            if (isSleepWindow && (tags.contains("sleep") || tags.contains("bedtime"))) {
                score += 1.4
                reasons.add("রুটিন বিশ্রাম সময়")
            }
            if (context.hourOfDay == context.preferredWakeHour && tags.contains("waking")) {
                score += 1.4
                reasons.add("সকাল জাগরণ সময়")
            }

            // 3. Explicit user routine / personal context keyword matching (strongest context signal)
            val keywordMatches = userKeywords.count { kw ->
                tags.any { it.contains(kw) || kw.contains(it) } ||
                    dua.category.lowercase().contains(kw) ||
                    dua.titleEn.lowercase().contains(kw) ||
                    dua.titleBn.contains(kw)
            }
            if (keywordMatches > 0) {
                score += 2.6 * keywordMatches
                reasons.add("ব্যক্তিগত প্রসঙ্গ")
            }

            // 4. Friday special alignment
            if (context.isFriday && tags.contains("friday")) {
                score += 0.9
                reasons.add("জুমাবার")
            }

            // 5. Learned preference profile + favorite & in-app usage engagement
            if (personalizationEnabled) {
                val catPref = prefMap[dua.category]?.score ?: 0.0
                score += catPref
                if (catPref > 0.5) reasons.add("পছন্দ অনুযায়ী")

                val usageCount = usageCategoryAffinity[dua.category] ?: 0
                if (usageCount > 0) {
                    score += min(0.9, usageCount * 0.2)
                    if (usageCount >= 2) reasons.add("সাম্প্রতিক ব্যবহার")
                }

                if (dua.isFavorite) {
                    score += 0.35
                }
            }

            // 6. Recent dislike suppression
            if (dua.id in recentlyDislikedIds) {
                score -= 2.2
            }

            // 7. Repetition avoidance & category variety
            val recencyIdx = recentDuaIds.indexOf(dua.id)
            if (recencyIdx == 0) score -= 3.2
            else if (recencyIdx in 1..4) score -= (2.2 - recencyIdx * 0.35)

            if (dua.id == excludeDuaId) {
                score -= 4.5
            }

            if (lastCategory != null && dua.category == lastCategory && candidatePool.size > 1) {
                score -= 0.7
            }

            // Deterministic tie-breaker + subtle rotation by dayOfMonth
            val daySalt = ((dua.id.hashCode() + context.dayOfMonth * 31) and 0xFF) / 255.0
            val tieBreak = daySalt * 0.05
            Triple(dua, score + tieBreak, reasons)
        }

        val best = scored.maxByOrNull { it.second } ?: return null
        val reasonText = if (best.third.isNotEmpty()) {
            best.third.distinct().joinToString(" • ")
        } else {
            "${context.timeSlot.labelBn}ের জন্য উপযুক্ত"
        }

        return RecommendationResult(
            dua = best.first,
            source = RecommendationSource.LOCAL,
            reason = reasonText,
            timeSlot = context.timeSlot,
        )
    }

    private fun isHourInSleepWindow(hour: Int, sleepHour: Int): Boolean {
        val nextHour = (sleepHour + 1) % 24
        val afterNext = (sleepHour + 2) % 24
        return hour == sleepHour || hour == nextHour || hour == afterNext
    }

    private fun extractKeywords(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        val normalized = raw.lowercase()
        val tokens = normalized.split(Regex("[\\s,.;:/]+")).filter { it.length >= 2 }.toMutableSet()
        if (normalized.contains("ঘুম") || normalized.contains("শো") || normalized.contains("sleep") || normalized.contains("bed")) {
            tokens.addAll(listOf("sleep", "bedtime", "night"))
        }
        if (normalized.contains("ভ্রমণ") || normalized.contains("যাত্রা") || normalized.contains("রাস্তা") || normalized.contains("travel") || normalized.contains("commute")) {
            tokens.addAll(listOf("travel", "commute", "leaving"))
        }
        if (normalized.contains("পড়া") || normalized.contains("পরীক্ষা") || normalized.contains("কাজ") || normalized.contains("study") || normalized.contains("work")) {
            tokens.addAll(listOf("study", "work", "knowledge"))
        }
        if (normalized.contains("খাবার") || normalized.contains("খাওয়া") || normalized.contains("meal") || normalized.contains("eat")) {
            tokens.addAll(listOf("meal", "eating"))
        }
        if (normalized.contains("সকাল") || normalized.contains("ফজর") || normalized.contains("morning")) {
            tokens.add("morning")
        }
        if (normalized.contains("সন্ধ্যা") || normalized.contains("মাগরিব") || normalized.contains("evening")) {
            tokens.add("evening")
        }
        if (normalized.contains("ক্ষমা") || normalized.contains("তাওবা") || normalized.contains("istighfar")) {
            tokens.addAll(listOf("istighfar", "forgiveness"))
        }
        return tokens
    }
}
