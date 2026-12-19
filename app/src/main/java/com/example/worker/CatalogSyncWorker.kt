package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.widget.WidgetUpdater

/**
 * Weekly background catalog sync worker.
 * Runs strictly separate from WidgetUpdateWorker (rotation) with unmetered network
 * and battery-not-low constraints. Never fails the job permanently if one source is down.
 */
class CatalogSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val app = applicationContext as? AdaptiveDuaApplication ?: return Result.success()
            val summary = app.catalogSyncRepository.syncAllSources()
            if (summary.totalAdded > 0 || summary.totalMerged > 0) {
                WidgetUpdater.updateAllWidgets(app)
            }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }
}
