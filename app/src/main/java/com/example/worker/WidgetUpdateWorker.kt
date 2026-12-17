package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.ContextTimeSlot
import com.example.domain.recommendation.BackgroundIntervalEngine
import com.example.widget.WidgetUpdater

class WidgetUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AdaptiveDuaApplication ?: return Result.success()
        val widgetConfig = app.prefsRepository.getWidgetConfigSnapshot()
        if (widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL) {
            WidgetUpdater.updateAllWidgets(app)
            return Result.success()
        }

        // Let the adaptive engine (or configured AI respecting cooldown) decide whether to retain or switch
        app.recommendationRepository.evaluateAdaptiveBackgroundUpdate()
        WidgetUpdater.updateAllWidgets(app)

        if (widgetConfig.backgroundMode == BackgroundUpdateMode.RANDOM) {
            val nextDelay = BackgroundIntervalEngine.computeNextDelayMinutes(
                preferredBaseMinutes = widgetConfig.refreshIntervalMinutes,
                timeSlot = ContextTimeSlot.current(),
                isRandomMode = true,
            )
            WidgetRefreshScheduler.scheduleAdaptiveOneTimeRefresh(app, nextDelay)
        }
        return Result.success()
    }
}
