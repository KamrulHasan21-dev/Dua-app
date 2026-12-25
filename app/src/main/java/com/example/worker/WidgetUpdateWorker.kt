package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.repository.UserMemoryScorer
import com.example.domain.model.ContextTimeSlot
import com.example.domain.recommendation.SleepWindowEvaluator
import com.example.widget.WidgetPinHelper
import com.example.widget.WidgetUpdater
import kotlin.math.max
import kotlin.random.Random

internal sealed class RotationWorkerOutcome {
    data object SkippedNoWidgets : RotationWorkerOutcome()
    data object SkippedManualLock : RotationWorkerOutcome()
    data object SkippedTooSoon : RotationWorkerOutcome()
    data object SkippedEmptyCatalog : RotationWorkerOutcome()
    data class Rotated(val duaId: String, val sleepWindowActive: Boolean = false) : RotationWorkerOutcome()
}

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? AdaptiveDuaApplication ?: return Result.success()
            executeRotation(app = app)
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }

    companion object {
        const val MIN_ROTATION_GAP_MS = 19L * 60L * 1000L

        internal suspend fun executeRotation(
            app: AdaptiveDuaApplication,
            nowMs: Long = System.currentTimeMillis(),
            updateWidgets: Boolean = true,
            activeWidgetCount: Int = WidgetPinHelper.getActiveWidgetCount(app),
            random: Random = Random.Default,
        ): RotationWorkerOutcome {
            val widgetConfig = app.prefsRepository.getWidgetConfigSnapshot()
            val manualPinnedId = app.prefsRepository.getManualPinnedDuaIdSnapshot()
            val lastRotationAt = app.prefsRepository.getLastRotationAtSnapshot()
            val sleepSchedule = app.prefsRepository.getSleepScheduleSnapshot()
            val minGapMs = RotationScheduler.computeWorkerMinGapMs(widgetConfig.refreshIntervalMinutes)

            return if (activeWidgetCount == 0) {
                RotationWorkerOutcome.SkippedNoWidgets
            } else if (manualPinnedId != null || widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL) {
                RotationWorkerOutcome.SkippedManualLock
            } else if (nowMs - lastRotationAt < minGapMs) {
                RotationWorkerOutcome.SkippedTooSoon
            } else {
                app.duaRepository.ensureSeededIfFirstLaunch()
                app.backgroundRepository.ensureSeededIfFirstLaunch()
                val verifiedDuas = app.duaRepository.getVerifiedDuas()
                if (verifiedDuas.isEmpty()) {
                    return RotationWorkerOutcome.SkippedEmptyCatalog
                }

                val currentActiveId = app.prefsRepository.getActiveDuaIdSnapshot()
                val lastFiveIds = app.duaRepository.getRecentHistory(5).map { it.duaId }.toSet()
                val profiles = app.duaRepository.getPreferenceProfiles()
                val userMemories = app.aiMemoryRepository.getAllMemories()

                val inSleepWindow = sleepSchedule.enabled && SleepWindowEvaluator.isInsideWindow(
                    nowMs = nowMs,
                    startHHmm = sleepSchedule.startHHmm,
                    endHHmm = sleepSchedule.endHHmm,
                )

                val candidateBase = if (inSleepWindow) {
                    verifiedDuas.filter { SleepWindowEvaluator.isSleepCategoryDua(it) }
                        .ifEmpty { verifiedDuas }
                } else {
                    verifiedDuas
                }

                val nonRecentPool = candidateBase.filter { it.id !in lastFiveIds }
                    .ifEmpty { candidateBase.filter { it.id != currentActiveId } }
                    .ifEmpty { candidateBase }

                val picked = pickNextLocalDua(
                    pool = nonRecentPool,
                    profiles = profiles,
                    memories = userMemories,
                    random = random,
                )
                val slot = ContextTimeSlot.current()
                val reason = if (inSleepWindow) {
                    "ঘুমের সময়ের নির্ধারিত দোয়া"
                } else {
                    "${slot.labelBn}ের নির্ধারিত দোয়া"
                }

                app.prefsRepository.setActiveDua(
                    duaId = picked.id,
                    reason = reason,
                    source = RecommendationSource.LOCAL,
                )
                app.duaRepository.recordRecommendation(
                    duaId = picked.id,
                    timeSlot = slot.key,
                    source = RecommendationSource.LOCAL,
                    reason = reason,
                )
                // Updates both lastRotationAt and nextRotationAt = nowMs + interval
                app.prefsRepository.saveLastRotationAt(nowMs)
                app.backgroundRepository.selectAndApplyBackgroundForDua(
                    dua = picked,
                    timeSlot = slot,
                    forceChange = picked.id != currentActiveId,
                )
                if (updateWidgets) {
                    WidgetUpdater.updateAllWidgets(app, force = true)
                }
                RotationWorkerOutcome.Rotated(picked.id, sleepWindowActive = inSleepWindow)
            }
        }

        internal fun pickNextLocalDua(
            pool: List<DuaEntity>,
            profiles: List<PreferenceProfileEntity>,
            memories: List<UserMemoryEntity> = emptyList(),
            random: Random = Random.Default,
        ): DuaEntity {
            if (pool.size <= 1) return pool.first()

            // Heavily exclude disliked duas if non-disliked alternatives exist
            val memResults = pool.associate { dua -> dua.id to UserMemoryScorer.scoreDua(dua, memories) }
            val filteredPool = pool.filter { !(memResults[it.id]?.stronglyDisliked ?: false) }
                .ifEmpty { pool }
            if (filteredPool.size == 1) return filteredPool.first()

            val scoreByCategory = profiles.associate { it.category to it.score }
            val weights = filteredPool.map { dua ->
                val catScore = scoreByCategory[dua.category] ?: 0.0
                val memDelta = memResults[dua.id]?.delta ?: 0.0
                val combined = catScore + memDelta
                if (combined >= 0.0) {
                    1.0 + combined * 0.6
                } else {
                    max(0.05, 1.0 / (1.0 - combined * 1.5))
                }
            }
            val totalWeight = weights.sum()
            if (totalWeight <= 0.0) {
                return filteredPool[random.nextInt(filteredPool.size)]
            }
            var target = random.nextDouble() * totalWeight
            for (i in filteredPool.indices) {
                target -= weights[i]
                if (target <= 0.0) {
                    return filteredPool[i]
                }
            }
            return filteredPool.last()
        }
    }
}
