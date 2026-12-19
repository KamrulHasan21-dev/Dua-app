package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.ContextTimeSlot
import com.example.widget.WidgetPinHelper
import com.example.widget.WidgetUpdater
import kotlin.math.max
import kotlin.random.Random

internal sealed class RotationWorkerOutcome {
    data object SkippedNoWidgets : RotationWorkerOutcome()
    data object SkippedManualLock : RotationWorkerOutcome()
    data object SkippedTooSoon : RotationWorkerOutcome()
    data object SkippedEmptyCatalog : RotationWorkerOutcome()
    data class Rotated(val duaId: String) : RotationWorkerOutcome()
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

            return if (activeWidgetCount == 0) {
                RotationWorkerOutcome.SkippedNoWidgets
            } else if (manualPinnedId != null || widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL) {
                RotationWorkerOutcome.SkippedManualLock
            } else if (nowMs - lastRotationAt < MIN_ROTATION_GAP_MS) {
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
                val pool = verifiedDuas.filter { it.id !in lastFiveIds }
                    .ifEmpty { verifiedDuas.filter { it.id != currentActiveId } }
                    .ifEmpty { verifiedDuas }

                val profiles = app.duaRepository.getPreferenceProfiles()
                val picked = pickNextLocalDua(pool = pool, profiles = profiles, random = random)
                val slot = ContextTimeSlot.current()
                val reason = "${slot.labelBn}ের নির্ধারিত দোয়া"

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
                app.prefsRepository.saveLastRotationAt(nowMs)
                app.backgroundRepository.selectAndApplyBackgroundForDua(
                    dua = picked,
                    timeSlot = slot,
                    forceChange = picked.id != currentActiveId,
                )
                if (updateWidgets) {
                    WidgetUpdater.updateAllWidgets(app)
                }
                RotationWorkerOutcome.Rotated(picked.id)
            }
        }

        internal fun pickNextLocalDua(
            pool: List<DuaEntity>,
            profiles: List<PreferenceProfileEntity>,
            random: Random = Random.Default,
        ): DuaEntity {
            if (pool.size <= 1) return pool.first()
            if (profiles.isEmpty()) {
                return pool[random.nextInt(pool.size)]
            }
            val scoreByCategory = profiles.associate { it.category to it.score }
            val weights = pool.map { dua ->
                val score = scoreByCategory[dua.category] ?: 0.0
                if (score >= 0.0) 1.0 + score * 0.5 else max(0.2, 1.0 / (1.0 - score))
            }
            val totalWeight = weights.sum()
            if (totalWeight <= 0.0) {
                return pool[random.nextInt(pool.size)]
            }
            var target = random.nextDouble() * totalWeight
            for (i in pool.indices) {
                target -= weights[i]
                if (target <= 0.0) {
                    return pool[i]
                }
            }
            return pool.last()
        }
    }
}

