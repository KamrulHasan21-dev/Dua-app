package com.example.domain.recommendation

import com.example.data.local.db.AppUsageEventEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.repository.UserMemoryScorer
import com.example.domain.model.RecommendationContext
import com.example.domain.model.RecommendationResult
import kotlin.math.min
import kotlin.random.Random

data class RecommendationDecision(
    val selectedResult: RecommendationResult,
    val shouldChange: Boolean,
    val currentRelevanceScore: Double,
    val selectedRelevanceScore: Double,
)

/**
 * Adaptive, offline-first local recommendation engine.
 * - Uses personalization, feedback, previous interactions, local time/date, user routine (if provided),
 *   recently displayed duas, category preferences, and history.
 * - Does NOT impose rigid hardcoded category rotation or force a change when retaining the current
 *   relevant Dua preserves better relevance.
 * - Never invents religious content; strictly filters verified DuaEntity rows.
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
        userMemories: List<UserMemoryEntity> = emptyList(),
        random: Random = Random.Default,
    ): RecommendationResult? {
        return evaluateAdaptiveDecision(
            verifiedDuas = verifiedDuas,
            context = context,
            preferences = preferences,
            recentHistory = recentHistory,
            recentFeedback = recentFeedback,
            backgroundMode = backgroundMode,
            manualCategory = manualCategory,
            personalizationEnabled = personalizationEnabled,
            currentActiveDuaId = excludeDuaId,
            userInitiatedRefresh = excludeDuaId != null,
            recentUsageEvents = recentUsageEvents,
            userMemories = userMemories,
            random = random,
        )?.selectedResult
    }

    /**
     * Evaluates whether switching to a new verified Dua improves relevance over retaining
     * the currently active Dua (unless userInitiatedRefresh is true).
     */
    fun evaluateAdaptiveDecision(
        verifiedDuas: List<DuaEntity>,
        context: RecommendationContext,
        preferences: List<PreferenceProfileEntity>,
        recentHistory: List<RecommendationHistoryEntity>,
        recentFeedback: List<FeedbackEntity>,
        backgroundMode: BackgroundUpdateMode,
        manualCategory: String,
        personalizationEnabled: Boolean,
        currentActiveDuaId: String? = null,
        userInitiatedRefresh: Boolean = false,
        recentUsageEvents: List<AppUsageEventEntity> = emptyList(),
        userMemories: List<UserMemoryEntity> = emptyList(),
        random: Random = Random.Default,
    ): RecommendationDecision? {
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
            val nonExcluded = candidatePool.filter { it.id != currentActiveDuaId }.ifEmpty { candidatePool }
            val picked = nonExcluded[random.nextInt(nonExcluded.size)]
            val result = RecommendationResult(
                dua = picked,
                source = RecommendationSource.LOCAL,
                reason = "র‍্যান্ডম মোডে যাচাইকৃত সংগ্রহ থেকে নির্বাচিত",
                timeSlot = context.timeSlot,
            )
            return RecommendationDecision(
                selectedResult = result,
                shouldChange = picked.id != currentActiveDuaId,
                currentRelevanceScore = 0.0,
                selectedRelevanceScore = 1.0,
            )
        }

        val prefMap = preferences.associateBy { it.category }
        val recentDuaIds = recentHistory.take(6).map { it.duaId }
        val recentlyDislikedIds = recentFeedback
            .filter { it.actionType == FeedbackActionType.DISLIKE }
            .take(15)
            .map { it.duaId }
            .toSet()
        val recentlyLikedIds = recentFeedback
            .filter { it.actionType == FeedbackActionType.LIKE }
            .take(15)
            .map { it.duaId }
            .toSet()

        val usageCategoryAffinity = recentUsageEvents
            .filter { it.category.isNotBlank() }
            .groupingBy { it.category }
            .eachCount()
        val recentlyViewedDuaIds = recentUsageEvents
            .mapNotNull { it.duaId }
            .toSet()

        val userKeywords = extractKeywords("${context.routineNote} ${context.focusKeywords}")

        // Score every candidate based on pure relevance (WITHOUT fixed category rotation penalties)
        val scoredList = candidatePool.map { dua ->
            val (baseScoreRaw, reasonsRaw) = scoreRelevance(
                dua = dua,
                context = context,
                userKeywords = userKeywords,
                prefMap = prefMap,
                usageCategoryAffinity = usageCategoryAffinity,
                recentlyViewedDuaIds = recentlyViewedDuaIds,
                recentlyLikedIds = recentlyLikedIds,
                recentlyDislikedIds = recentlyDislikedIds,
                personalizationEnabled = personalizationEnabled,
            )
            val memScore = UserMemoryScorer.scoreDua(dua, userMemories)
            val baseScore = baseScoreRaw + memScore.delta
            val reasons = if (memScore.matchedReasons.isNotEmpty()) {
                reasonsRaw + memScore.matchedReasons
            } else reasonsRaw

            // Repetition penalty applies when seeking a fresh candidate (or when evaluating alternatives)
            val recencyIdx = recentDuaIds.indexOf(dua.id)
            val recencyPenalty = when {
                recencyIdx == 0 -> 1.8
                recencyIdx in 1..4 -> 1.1 - recencyIdx * 0.2
                else -> 0.0
            }
            val switchPenalty = if (userInitiatedRefresh && dua.id == currentActiveDuaId) 6.0 else 0.0

            val candidateScore = baseScore - recencyPenalty - switchPenalty
            ScoredCandidate(
                dua = dua,
                pureRelevance = baseScore,
                candidateScore = candidateScore,
                reasons = reasons,
            )
        }

        val currentCandidate = currentActiveDuaId?.let { id -> scoredList.firstOrNull { it.dua.id == id } }
        val bestSwitchCandidate = scoredList
            .filter { !userInitiatedRefresh || it.dua.id != currentActiveDuaId || candidatePool.size == 1 }
            .maxByOrNull { it.candidateScore }
            ?: return null

        // Decide whether to retain current Dua vs switch when evaluation is adaptive (non-forced)
        if (!userInitiatedRefresh && currentCandidate != null) {
            val currentDisliked = currentCandidate.dua.id in recentlyDislikedIds
            val alternativeScore = scoredList
                .filter { it.dua.id != currentActiveDuaId }
                .maxByOrNull { it.candidateScore }
            val alternativeBeatsWithMargin = alternativeScore != null &&
                alternativeScore.pureRelevance >= (currentCandidate.pureRelevance + SWITCH_HYSTERESIS_MARGIN)

            if (!currentDisliked && !alternativeBeatsWithMargin && currentCandidate.pureRelevance >= 0.0) {
                val retainedReason = if (currentCandidate.reasons.isNotEmpty()) {
                    "${currentCandidate.reasons.distinct().joinToString(" • ")} (প্রাসঙ্গিকতায় স্থির)"
                } else {
                    "বর্তমান দোয়াটি আপনার প্রসঙ্গের সাথে প্রাসঙ্গিক"
                }
                return RecommendationDecision(
                    selectedResult = RecommendationResult(
                        dua = currentCandidate.dua,
                        source = RecommendationSource.LOCAL,
                        reason = retainedReason,
                        timeSlot = context.timeSlot,
                    ),
                    shouldChange = false,
                    currentRelevanceScore = currentCandidate.pureRelevance,
                    selectedRelevanceScore = currentCandidate.pureRelevance,
                )
            }
        }

        val chosen = bestSwitchCandidate
        val reasonText = if (chosen.reasons.isNotEmpty()) {
            chosen.reasons.distinct().joinToString(" • ")
        } else {
            "${context.timeSlot.labelBn} ও আপনার ব্যবহারের প্রসঙ্গ অনুযায়ী"
        }

        return RecommendationDecision(
            selectedResult = RecommendationResult(
                dua = chosen.dua,
                source = RecommendationSource.LOCAL,
                reason = reasonText,
                timeSlot = context.timeSlot,
            ),
            shouldChange = chosen.dua.id != currentActiveDuaId,
            currentRelevanceScore = currentCandidate?.pureRelevance ?: 0.0,
            selectedRelevanceScore = chosen.pureRelevance,
        )
    }

    private fun scoreRelevance(
        dua: DuaEntity,
        context: RecommendationContext,
        userKeywords: Set<String>,
        prefMap: Map<String, PreferenceProfileEntity>,
        usageCategoryAffinity: Map<String, Int>,
        recentlyViewedDuaIds: Set<String>,
        recentlyLikedIds: Set<String>,
        recentlyDislikedIds: Set<String>,
        personalizationEnabled: Boolean,
    ): Pair<Double, List<String>> {
        var score = 0.0
        val tags = dua.tagSet()
        val reasons = mutableListOf<String>()

        // 1. Soft local time-of-day alignment (never assumes activity by itself)
        if (tags.contains(context.timeSlot.tag)) {
            score += 1.4
            reasons.add(context.timeSlot.labelBn)
        }

        // 2. Explicit user routine & personal context keywords (strongest signal when provided)
        val keywordMatches = userKeywords.count { kw ->
            tags.any { it.contains(kw) || kw.contains(it) } ||
                dua.category.lowercase().contains(kw) ||
                dua.titleEn.lowercase().contains(kw) ||
                dua.englishTranslation.lowercase().contains(kw) ||
                dua.titleBn.contains(kw)
        }
        if (keywordMatches > 0) {
            score += 2.6 * keywordMatches
            reasons.add("ব্যক্তিগত প্রসঙ্গ")
        }

        // 3. Routine sleep/wake hints only if user explicitly configured sleep/wake routine
        if (context.routineNote.isNotBlank() || context.focusKeywords.isNotBlank()) {
            if (isHourNear(context.hourOfDay, context.preferredSleepHour) &&
                (tags.contains("sleep") || tags.contains("bedtime"))
            ) {
                score += 1.3
                reasons.add("রুটিন বিশ্রাম সময়")
            }
            if (context.hourOfDay == context.preferredWakeHour && tags.contains("waking")) {
                score += 1.3
                reasons.add("সকাল জাগরণ সময়")
            }
        }

        // 4. Local date/day context (Friday / Jumu'ah supplications)
        if (context.isFriday && tags.contains("friday")) {
            score += 0.9
            reasons.add("জুমাবার")
        }

        // 5. Personalization: category preference profile, feedback, favorites, and in-app usage history
        if (personalizationEnabled) {
            val catPref = prefMap[dua.category]?.score ?: 0.0
            score += catPref
            if (catPref > 0.5) reasons.add("পছন্দ অনুযায়ী")

            val usageCount = usageCategoryAffinity[dua.category] ?: 0
            if (usageCount > 0) {
                score += min(1.0, usageCount * 0.25)
                if (usageCount >= 2) reasons.add("সাম্প্রতিক ব্যবহার")
            }

            if (dua.id in recentlyViewedDuaIds) {
                score += 0.45
            }
            if (dua.id in recentlyLikedIds) {
                score += 0.55
            }
            if (dua.isFavorite) {
                score += 0.45
            }
        }

        // 6. Strong dislike suppression
        if (dua.id in recentlyDislikedIds) {
            score -= 3.2
        }

        return score to reasons
    }

    private fun isHourNear(hour: Int, targetHour: Int): Boolean {
        val nextHour = (targetHour + 1) % 24
        val afterNext = (targetHour + 2) % 24
        return hour == targetHour || hour == nextHour || hour == afterNext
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

    private data class ScoredCandidate(
        val dua: DuaEntity,
        val pureRelevance: Double,
        val candidateScore: Double,
        val reasons: List<String>,
    )

    companion object {
        const val SWITCH_HYSTERESIS_MARGIN = 0.85
    }
}
